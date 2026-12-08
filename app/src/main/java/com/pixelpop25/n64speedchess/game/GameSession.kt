package com.pixelpop25.n64speedchess.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelpop25.n64speedchess.audio.Feedback
import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.GameVariant
import com.pixelpop25.n64speedchess.chess.MoveLanguage
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.chess.PieceType
import com.pixelpop25.n64speedchess.chess.Sq
import com.pixelpop25.n64speedchess.engine.EngineEval
import com.pixelpop25.n64speedchess.engine.EngineManager
import com.pixelpop25.n64speedchess.review.GameReviewResult
import com.pixelpop25.n64speedchess.review.ReviewRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class TimeControl(val label: String, val baseSec: Int, val incrementSec: Int) {
    BULLET_1_0("1+0", 60, 0),
    BLITZ_3_2("3+2", 180, 2),
    BLITZ_5_0("5+0", 300, 0),
    RAPID_10_5("10+5", 600, 5),
    CLASSICAL_10("10+0", 600, 0),
    CLASSICAL_30("30+0", 1800, 0)
}

enum class MatchState { FREE, SETUP, RUNNING, OVER }
enum class ColorChoice { WHITE, BLACK, RANDOM }

/** Arrow drawn on the board. [argb] is 0xAARRGGBB so this model stays free of UI types. */
data class BoardArrow(val from: Sq, val to: Sq, val argb: Long, val knight: Boolean)

data class GameEnd(val title: String, val detail: String, val winner: PieceColor?)

sealed interface ReviewState {
    data object Idle : ReviewState
    class Running(val done: Int, val total: Int) : ReviewState
    class Done(val result: GameReviewResult) : ReviewState
    class Failed(val message: String) : ReviewState
}

class PendingPromotion(val from: Sq, val to: Sq, val choices: List<PieceType>)

class Suggestion(val uci: String, val english: String, val score: String, val line: String)

/**
 * Everything the Play tab needs. The UI only reads these fields and calls the functions; the board
 * never changes size or position because nothing here adds or removes content above it.
 */
class GameSession(
    private val scope: CoroutineScope,
    private val engine: EngineManager,
    private val feedback: Feedback,
    /** Called once when a game with moves ends and its accuracy review finishes. */
    private val onReviewed: (GameReviewResult, PieceColor?, GameEnd) -> Unit = { _, _, _ -> }
) {
    val controller = ChessBoardController(GameVariant.STANDARD)

    // ---- board interaction state
    var version by mutableIntStateOf(0); private set
    var selected by mutableStateOf<Sq?>(null); private set
    var targets by mutableStateOf<List<Sq>>(emptyList()); private set
    var lastFrom by mutableStateOf<Sq?>(null); private set
    var lastTo by mutableStateOf<Sq?>(null); private set
    var flipped by mutableStateOf(false)
    var premove by mutableStateOf<Pair<Sq, Sq>?>(null); private set
    var pendingPromotion by mutableStateOf<PendingPromotion?>(null); private set

    // ---- match / settings
    var vsEngine by mutableStateOf(true); private set
    var paused by mutableStateOf(false); private set
    var matchState by mutableStateOf(MatchState.SETUP); private set
    var colorChoice by mutableStateOf(ColorChoice.WHITE)
    var humanColor by mutableStateOf(PieceColor.WHITE); private set
    var engineElo by mutableIntStateOf(2000)
    /** When set, the engine side plays in this legend's style. */
    var opponentBot by mutableStateOf<com.pixelpop25.n64speedchess.chess.LegendBot?>(null)
    var timeControl by mutableStateOf(TimeControl.CLASSICAL_10)
    var whiteMs by mutableLongStateOf(0L); private set
    var blackMs by mutableLongStateOf(0L); private set
    var thinking by mutableStateOf(false); private set
    var showPvHold by mutableStateOf(false); private set
    var holdPvArrows by mutableStateOf<List<BoardArrow>>(emptyList()); private set

    // ---- evaluation
    var liveEval by mutableStateOf<EngineEval?>(null); private set
    /** Eval of the position *before* the last move (for live classification glyphs). */
    private var evalBeforeLastMove: EngineEval? = null
    private var bestUciBeforeLastMove: String? = null
    private var moverOfLastMove: PieceColor? = null

    // ---- preview / branch
    var previewing by mutableStateOf(false); private set
    var previewController by mutableStateOf<ChessBoardController?>(null); private set
    var previewArrows by mutableStateOf<List<BoardArrow>>(emptyList()); private set
    var previewCaption by mutableStateOf(""); private set
    var branchMode by mutableStateOf(false); private set
    private var branchStartFen: String? = null
    private var branchUcis: List<String> = emptyList()
    private var branchVariant: GameVariant = GameVariant.STANDARD

    // ---- end of game
    var gameEnd by mutableStateOf<GameEnd?>(null); private set
    var gameEndHidden by mutableStateOf(false); private set
    var reviewState by mutableStateOf<ReviewState>(ReviewState.Idle); private set

    // ---- imported-game teaching review (Games tab)
    /** Full list of SANs from a pasted game (before analysis finishes). */
    var importedSans by mutableStateOf<List<String>>(emptyList()); private set
    /** Opening name detected from the first plies, or empty. */
    var importedOpening by mutableStateOf(""); private set
    /** Current ply index while stepping through an imported game (0 = start position). */
    var reviewPly by mutableIntStateOf(0); private set
    /** Classification badge for the move that led to the current ply (null at ply 0). */
    var currentMoveClass by mutableStateOf<com.pixelpop25.n64speedchess.chess.MoveClassification?>(null); private set
    /** Human-readable explanation for the current move. */
    var currentMoveNote by mutableStateOf(""); private set
    /** True while an imported game is being analysed / stepped through. */
    var teachingMode by mutableStateOf(false); private set
    var importLoading by mutableStateOf(false); private set
    var importProgress by mutableStateOf("" ); private set
    var reviewAutoplaying by mutableStateOf(false); private set
    /** Square of the piece that just moved (for glyph overlay). */
    var classGlyphSq by mutableStateOf<Sq?>(null); private set

    private var analysisJob: Job? = null
    private var classifyJob: Job? = null
    private var engineJob: Job? = null
    private var previewJob: Job? = null
    private var reviewJob: Job? = null
    private var reviewAutoJob: Job? = null
    private var lastTickNs = System.nanoTime()
    private var importedUcis: List<String> = emptyList()
    private var importedStartFen: String = com.pixelpop25.n64speedchess.chess.STANDARD_FEN
    private var importedVariant: GameVariant = GameVariant.STANDARD
    private var reviewedMoves: List<com.pixelpop25.n64speedchess.chess.MoveRecord> = emptyList()

    init {
        scope.launch {
            while (isActive) {
                delay(100)
                tickClock()
            }
        }
        requestAnalysis()
    }

    // ------------------------------------------------------------------ derived state

    fun displayController(): ChessBoardController = previewController ?: controller

    fun currentKey(): String = EngineEval.keyFor(controller.variant, controller.positionKey())

    /** The engine verdict, but only if it was computed for the position that is on the board now. */
    fun evalForCurrent(): EngineEval? = liveEval?.takeIf { it.positionKey == currentKey() }

    val engineColor: PieceColor get() = humanColor.opposite

    fun isHumanTurn(): Boolean = when (matchState) {
        MatchState.RUNNING -> controller.activeColor == humanColor
        MatchState.FREE -> true
        else -> false
    }

    fun statusLine(): String {
        val over = controller.isGameOver
        return when {
            // Preview caption is rendered once by the UI — do not also return it here.
            previewing -> ""
            paused -> "Paused"
            thinking -> "Engine is thinking…"
            premove != null -> "Premove set — tap the board to cancel"
            branchMode -> "Branch mode — explore side lines"
            matchState == MatchState.SETUP -> "Choose your colour, then start the match"
            !teachingMode && currentMoveNote.isNotBlank() -> currentMoveNote
            controller.isInCheck && !over -> "Check!"
            matchState == MatchState.RUNNING && isHumanTurn() && !over -> "Your move"
            else -> ""
        }
    }

    /** Validated suggestions: every move is checked against the position on the board right now. */
    fun suggestions(): List<Suggestion> {
        // Strictly bound to the live position key so we never show "ghost" moves from a prior board
        val e = evalForCurrent() ?: return emptyList()
        val out = ArrayList<Suggestion>()
        for (l in e.lines) {
            if (l.uci.isBlank()) continue
            // Must still be legal in the current board
            if (controller.findLegalMove(l.uci) == null && !controller.isLegalUci(l.uci)) continue
            val english = MoveLanguage.describe(controller, l.uci) ?: continue
            val pvText = MoveLanguage.numberedLine(controller, l.pv, 6)
            out.add(Suggestion(l.uci, english, com.pixelpop25.n64speedchess.engine.EvalText.score(l.scoreCp, l.mateIn), pvText))
            if (out.size >= 4) break
        }
        return out
    }

    // ------------------------------------------------------------------ tapping the board

    fun onSquareTap(r: Int, c: Int) {
        if (pendingPromotion != null) { pendingPromotion = null; bump(); return }
        if (previewing) { stopPreview(); return }
        if (premove != null) { // any tap cancels a queued premove
            premove = null
            selected = null; targets = emptyList()
            bump()
            return
        }
        if (matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        if (controller.isGameOver) return

        // In a real match, ignore taps while the engine is thinking.
        // Branch mode is free exploration: both colours may be moved.
        val racing = matchState == MatchState.RUNNING && !branchMode && controller.activeColor != humanColor
        if (racing) return

        val sel = selected
        if (sel != null && (r to c) in targets) {
            tryHumanMove(sel, r to c)
            return
        }
        val p = controller.board[r][c]
        val maySelect = p != null && p.color == controller.activeColor &&
            (branchMode || matchState != MatchState.RUNNING || p.color == humanColor)
        if (maySelect) {
            selected = r to c
            targets = controller.getLegalTargets(r, c)
        } else {
            selected = null
            targets = emptyList()
        }
        bump()
    }

    private fun handlePremoveTap(r: Int, c: Int) {
        val sel = selected
        if (sel != null) {
            if ((r to c) in targets) {
                premove = sel to (r to c)
                selected = null; targets = emptyList()
            } else {
                val p = controller.board[r][c]
                if (p != null && p.color == humanColor) {
                    selected = r to c
                    targets = controller.pseudoTargets(r, c)
                } else {
                    selected = null; targets = emptyList()
                }
            }
        } else {
            val p = controller.board[r][c]
            if (p != null && p.color == humanColor) {
                selected = r to c
                targets = controller.pseudoTargets(r, c)
            }
        }
        bump()
    }

    private fun tryHumanMove(from: Sq, to: Sq) {
        if (controller.isPromotionMove(from.first, from.second, to.first, to.second)) {
            val choices = controller.promotionChoices(from.first, from.second, to.first, to.second)
            pendingPromotion = PendingPromotion(from, to, choices)
            bump()
            return
        }
        playCoords(from, to, PieceType.QUEEN)
    }

    fun choosePromotion(type: PieceType) {
        val p = pendingPromotion ?: return
        pendingPromotion = null
        playCoords(p.from, p.to, type)
    }

    private fun playCoords(from: Sq, to: Sq, promo: PieceType) {
        // Capture eval of the position we are leaving so we can classify the move
        captureEvalBeforeMove()
        val uci = controller.makeMove(from.first, from.second, to.first, to.second, promo)
        if (uci == null) { feedback.onIllegal(); selected = null; targets = emptyList(); bump(); return }
        lastFrom = from; lastTo = to
        afterMove(playedUci = uci)
    }

    private fun bump() { version++ }

    private fun captureEvalBeforeMove() {
        val e = liveEval?.takeIf { it.positionKey == currentKey() }
        evalBeforeLastMove = e
        bestUciBeforeLastMove = e?.bestMove
        moverOfLastMove = controller.activeColor
    }

    // ------------------------------------------------------------------ after every move

    private fun afterMove(playedUci: String? = null) {
        val info = controller.lastMoveInfo
        selected = null; targets = emptyList()
        if (matchState == MatchState.RUNNING && !branchMode && info != null &&
            controller.activeColor != info.mover
        ) addIncrement(info.mover)
        // Live classification glyph on the destination square
        classGlyphSq = lastTo
        if (!teachingMode) {
            currentMoveClass = null // filled async below
            currentMoveNote = ""
        }
        bump()

        val over = controller.isGameOver
        when {
            // Branch mode is exploratory — never end the real game on a branch mate
            over && !branchMode -> feedback.onGameOver()
            over && branchMode -> feedback.onCheck() // soft cue only
            info?.givesCheck == true -> feedback.onCheck()
            info?.capture == true -> feedback.onCapture()
            else -> feedback.onMove()
        }
        if (over && !branchMode) {
            val r = controller.result
            finish(GameEnd(titleFor(r?.kind, r?.winner), controller.gameOverReason ?: "", r?.winner))
            return
        }
        if (over && branchMode) {
            // Stay in branch; allow undo / exit branch. No match end.
            requestAnalysis()
            return
        }

        // Classify the move that was just played (async), then analyse the new position
        val uciForClass = playedUci ?: controller.moveHistoryUci.lastOrNull()
        if (uciForClass != null && !teachingMode) classifyPlayedMove(uciForClass)

        // Drop stale eval immediately so the UI never shows ghost suggestions from the previous board
        liveEval = null

        // Always analyse the new position (free play AND vs-engine). Engine search uses a board snapshot
        // so concurrent analysis is safe; human-side suggestions stay live.
        requestAnalysis()

        if (premove != null && matchState == MatchState.RUNNING && controller.activeColor == humanColor) {
            val (a, b) = premove!!
            premove = null
            captureEvalBeforeMove()
            val ok = controller.makeMove(a.first, a.second, b.first, b.second)
            if (ok != null) {
                lastFrom = a; lastTo = b
                afterMove(playedUci = ok)
                return
            } else feedback.onIllegal()
        }
        maybeEngineMove()
    }

    /**
     * Classify the last move using the eval we held before it and a fresh eval of the position after it.
     * Updates [currentMoveClass] / [classGlyphSq] for the board glyph.
     */
    private fun classifyPlayedMove(playedUci: String) {
        val before = evalBeforeLastMove
        val bestBefore = bestUciBeforeLastMove
        val mover = moverOfLastMove ?: return
        val dest = lastTo
        val snap = controller.copyForSearch()
        val key = currentKey()
        classifyJob?.cancel()
        classifyJob = scope.launch {
            try {
                val after = engine.analyze(snap, depth = 10, multiPv = 1)
                if (currentKey() != key) return@launch
                // Prefer deeper multiPV analysis if it already finished; otherwise use this
                if (liveEval?.positionKey != key) liveEval = after
                if (before != null) {
                    val second = before.lines.getOrNull(1)?.scoreCp
                    val (cls, _) = com.pixelpop25.n64speedchess.chess.MoveClassifier.classify(
                        playedUci = playedUci,
                        bestUciBefore = bestBefore,
                        evalCpBefore = before.scoreCp,
                        evalCpAfter = after.scoreCp,
                        mover = mover,
                        secondBestCpBefore = second
                    )
                    val badge = com.pixelpop25.n64speedchess.chess.MoveClassifier.badgeOrNull(cls)
                    currentMoveClass = badge
                    if (badge != null) classGlyphSq = dest
                    currentMoveNote = when (cls) {
                        com.pixelpop25.n64speedchess.chess.MoveClassification.BRILLIANT -> "Brilliant!!"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.GREAT -> "Great move!"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.BLUNDER -> "Blunder??"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.MISTAKE -> "Mistake?"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.INACCURACY -> "Inaccuracy?!"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.BEST -> "Best move"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.EXCELLENT -> "Excellent"
                        com.pixelpop25.n64speedchess.chess.MoveClassification.GOOD -> "Good"
                    }
                    bump()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // ignore classification failures
            }
        }
    }

    private fun titleFor(kind: com.pixelpop25.n64speedchess.chess.GameResult.Kind?, winner: PieceColor?): String = when {
        kind == com.pixelpop25.n64speedchess.chess.GameResult.Kind.CHECKMATE -> "Checkmate"
        winner != null -> "${if (winner == PieceColor.WHITE) "White" else "Black"} wins"
        else -> "Draw"
    }

    // ------------------------------------------------------------------ engine

    private fun maybeEngineMove() {
        if (matchState != MatchState.RUNNING || branchMode || previewing || paused) return
        if (controller.isGameOver || controller.activeColor == humanColor) return
        if (engineJob?.isActive == true) return
        analysisJob?.cancel()
        val snapshot = controller.copyForSearch()
        val key = currentKey()
        thinking = true
        engineJob = scope.launch {
            var cancelled = false
            var madeMove = false
            try {
                val t0 = System.nanoTime()
                val bot = opponentBot
                val mv = if (bot != null) {
                    // 1) Real-game SAN book when the line matches
                    val bookSan = com.pixelpop25.n64speedchess.chess.LegendMoveBook.suggestSan(bot, snapshot.moveHistorySan)
                    val bookUci = bookSan?.let { snapshot.findMoveBySan(it)?.uci() }
                    if (bookUci != null && snapshot.isLegalUci(bookUci)) {
                        bookUci
                    } else {
                        // 2) Off-book: half of legend Elo so personality bias beats pure engine strength
                        val offBookElo = (bot.strength / 2).coerceIn(800, 2000)
                        val e = engine.analyze(snapshot, depth = 12, multiPv = 4)
                        val lines = e.lines.map { it.uci to it.scoreCp }
                        val styled = com.pixelpop25.n64speedchess.chess.LegendStylePicker.pickUci(
                            bot, lines, snapshot.activeColor, snapshot.moveHistoryUci.size, snapshot.toFen()
                        )
                        styled ?: engine.chooseMove(snapshot, offBookElo, thinkTimeMs().coerceAtLeast(400))
                            ?: e.bestMove.ifBlank { null }
                    }
                } else {
                    engine.chooseMove(snapshot, engineElo, thinkTimeMs().coerceAtLeast(400))
                }
                val spent = (System.nanoTime() - t0) / 1_000_000
                if (spent < 400) delay(400 - spent)
                if (mv != null && currentKey() == key && matchState == MatchState.RUNNING && !branchMode) {
                    val m = controller.findLegalMove(mv)
                    if (m != null) {
                        captureEvalBeforeMove()
                        if (controller.makeMove(m)) {
                            madeMove = true
                            lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
                            thinking = false
                            afterMove(playedUci = mv)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                cancelled = true
                throw ce
            } finally {
                thinking = false
                if (!cancelled) {
                    engineJob = null
                    if (madeMove && matchState == MatchState.RUNNING && !branchMode &&
                        !controller.isGameOver && controller.activeColor != humanColor
                    ) {
                        maybeEngineMove()
                    }
                }
            }
        }
    }

    private fun thinkTimeMs(): Long {
        if (!vsEngine) return 900
        val remaining = if (engineColor == PieceColor.WHITE) whiteMs else blackMs
        val inc = timeControl.incrementSec * 1000L
        return (remaining / 35 + inc * 6 / 10).coerceIn(250L, 3500L)
    }

    /** Free play: let the engine choose a move for the side to move. */
    fun engineMoveNow() {
        if (matchState == MatchState.RUNNING || matchState == MatchState.SETUP || controller.isGameOver || previewing) return
        if (engineJob?.isActive == true) return
        // Instant path: if we already have a max-strength analysis for THIS position, play its best move
        val ready = evalForCurrent()?.bestMove?.takeIf { it.isNotBlank() && controller.isLegalUci(it) }
        if (ready != null) {
            captureEvalBeforeMove()
            val m = controller.findLegalMove(ready)
            if (m != null && controller.makeMove(m)) {
                lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
                afterMove(playedUci = ready)
                return
            }
            if (controller.applyUciMove(ready)) {
                if (ready.length >= 4) {
                    fun sq(s: String): Sq? {
                        if (s.length < 2) return null
                        val c = s[0] - 'a'; val r = 8 - (s[1] - '0')
                        return if (c in 0..7 && r in 0..7) r to c else null
                    }
                    lastFrom = sq(ready.substring(0, 2)); lastTo = sq(ready.substring(2, 4))
                }
                afterMove(playedUci = ready)
                return
            }
        }
        analysisJob?.cancel()
        val snapshot = controller.copyForSearch()
        val key = currentKey()
        thinking = true
        engineJob = scope.launch {
            try {
                // Full strength fallback when no live analysis is ready yet
                val mv = engine.chooseMove(snapshot, elo = 3200, timeMs = 2500)
                if (mv != null && currentKey() == key) {
                    val m = controller.findLegalMove(mv)
                    if (m != null) {
                        captureEvalBeforeMove()
                        if (controller.makeMove(m)) {
                            lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
                            thinking = false
                            afterMove(playedUci = mv)
                        }
                    }
                }
            } finally {
                thinking = false
            }
        }
    }

    fun playSuggestion(s: Suggestion) {
        if (previewing || controller.isGameOver) return
        if (matchState == MatchState.RUNNING && controller.activeColor != humanColor && !branchMode) return
        if (matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        val m = controller.findLegalMove(s.uci) ?: return // stale or illegal: ignore
        captureEvalBeforeMove()
        if (controller.makeMove(m)) {
            lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
            afterMove(playedUci = s.uci)
        }
    }

    // ------------------------------------------------------------------ live evaluation

    fun requestAnalysis() {
        analysisJob?.cancel()
        val snap = controller.copyForSearch()
        val key = currentKey()
        analysisJob = scope.launch {
            try {
                var e = engine.analyze(snap, depth = 10, multiPv = 4)
                // Online APIs often return a single line — fill multipv from the built-in engine so the UI shows 5–7 ideas
                if (e.lines.size < 3 && snap.variant.standardRules &&
                    engine.currentMode() != com.pixelpop25.n64speedchess.engine.EngineMode.ONLINE_ONLY
                ) {
                    val local = engine.analyze(snap, depth = 8, multiPv = 4, allowOnline = false)
                    if (local.lines.size > e.lines.size) {
                        e = e.copy(
                            lines = (listOfNotNull(e.lines.firstOrNull()) + local.lines)
                                .distinctBy { it.uci.take(4) }
                                .take(7),
                            multiPv = 4
                        )
                    }
                }
                if (currentKey() == key) liveEval = e
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // engines can fail (no network, process died); the next position will try again
            }
        }
    }

    /** Apply a SAN move and force a board recomposition (needed for Academy watch/train). */
    fun applySanRefresh(san: String): Boolean {
        val ok = controller.applySanMove(san)
        if (ok) {
            val hist = controller.moveHistoryUci
            if (hist.isNotEmpty()) {
                // best-effort last-move highlight from UCI
                val u = hist.last()
                if (u.length >= 4) {
                    fun sq(s: String): Sq? {
                        if (s.length < 2) return null
                        val c = s[0] - 'a'; val r = 8 - (s[1] - '0')
                        return if (c in 0..7 && r in 0..7) r to c else null
                    }
                    lastFrom = sq(u.substring(0, 2)); lastTo = sq(u.substring(2, 4))
                }
            }
            selected = null; targets = emptyList()
            bump()
        }
        return ok
    }

    fun applyUciRefresh(uci: String): Boolean {
        val ok = controller.applyUciMove(uci)
        if (ok) {
            if (uci.length >= 4) {
                fun sq(s: String): Sq? {
                    if (s.length < 2) return null
                    val c = s[0] - 'a'; val r = 8 - (s[1] - '0')
                    return if (c in 0..7 && r in 0..7) r to c else null
                }
                lastFrom = sq(uci.substring(0, 2)); lastTo = sq(uci.substring(2, 4))
            }
            selected = null; targets = emptyList()
            bump()
        }
        return ok
    }

    fun undoRefresh(): Boolean {
        val ok = controller.undoMove()
        if (ok) {
            lastFrom = null; lastTo = null
            selected = null; targets = emptyList()
            bump()
        }
        return ok
    }

    fun refreshBoard() = bump()

    // ------------------------------------------------------------------ new game / match flow

    fun newGame(variant: GameVariant) {
        cancelAll()
        if (teachingMode) exitTeaching()
        controller.resetBoard(variant)
        resetBoardState()
        matchState = if (vsEngine) MatchState.SETUP else MatchState.FREE
        flipped = false
        bump()
        if (!vsEngine) requestAnalysis()
    }

    fun changeVsEngine(on: Boolean) {
        vsEngine = on
        newGame(controller.variant)
    }

    fun startMatch() {
        if (matchState != MatchState.SETUP) return
        humanColor = when (colorChoice) {
            ColorChoice.WHITE -> PieceColor.WHITE
            ColorChoice.BLACK -> PieceColor.BLACK
            ColorChoice.RANDOM -> if (kotlin.random.Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        }
        flipped = humanColor == PieceColor.BLACK
        whiteMs = timeControl.baseSec * 1000L
        blackMs = whiteMs
        lastTickNs = System.nanoTime()
        matchState = MatchState.RUNNING
        bump()
        if (controller.activeColor == humanColor) requestAnalysis() else maybeEngineMove()
    }

    fun rematch() = newGame(controller.variant)

    fun resign() {
        if (matchState != MatchState.RUNNING || controller.isGameOver) return
        val winner = engineColor
        finish(GameEnd("You resigned", "${if (winner == PieceColor.WHITE) "White" else "Black"} wins", winner))
    }

    fun togglePause() {
        if (matchState != MatchState.RUNNING) return
        paused = !paused
        if (!paused) {
            lastTickNs = System.nanoTime()
            if (controller.activeColor != humanColor && !branchMode) maybeEngineMove()
            else requestAnalysis()
        } else {
            engineJob?.cancel(); thinking = false
        }
        bump()
    }

    fun newGameSameSettings() {
        paused = false
        newGame(controller.variant)
    }

    private fun resetBoardState() {
        selected = null; targets = emptyList()
        lastFrom = null; lastTo = null
        premove = null
        pendingPromotion = null
        liveEval = null
        evalBeforeLastMove = null
        bestUciBeforeLastMove = null
        moverOfLastMove = null
        if (!teachingMode) {
            currentMoveClass = null
            currentMoveNote = ""
            classGlyphSq = null
        }
        gameEnd = null
        gameEndHidden = false
        reviewState = ReviewState.Idle
        branchMode = false
        thinking = false
    }

    private fun cancelAll() {
        analysisJob?.cancel(); classifyJob?.cancel(); engineJob?.cancel(); reviewJob?.cancel(); reviewAutoJob?.cancel(); reviewAutoplaying = false
        stopPreviewInternal()
    }

    /** Puts an arbitrary position on the board (used by the image importer). */
    fun loadPosition(fen: String, variant: GameVariant = GameVariant.STANDARD): Boolean {
        cancelAll()
        controller.resetBoard(variant)
        if (!controller.tryLoadFen(fen)) { controller.resetBoard(variant); resetBoardState(); bump(); return false }
        resetBoardState()
        vsEngine = false
        matchState = MatchState.FREE
        flipped = false
        bump()
        requestAnalysis()
        return true
    }

    // ------------------------------------------------------------------ undo / branch

    fun undo() {
        if (previewing) stopPreview()
        val undoingTerminalMatch = matchState == MatchState.OVER && controller.isGameOver
        if (matchState == MatchState.SETUP || (matchState == MatchState.OVER && !undoingTerminalMatch)) return
        engineJob?.cancel(); thinking = false
        premove = null
        var n = 0
        if ((matchState == MatchState.RUNNING || undoingTerminalMatch) && !branchMode) {
            // take back until it is the human's turn again
            while (controller.canUndo() &&
                (controller.activeColor != humanColor || n == 0 || !controller.isAtTurnStart)
            ) {
                if (!controller.undoMove()) break
                n++
                if (controller.activeColor == humanColor && controller.isAtTurnStart) break
            }
        } else if (controller.canUndo()) { controller.undoMove(); n = 1 }
        if (n == 0) return
        if (undoingTerminalMatch) {
            matchState = MatchState.RUNNING
            gameEnd = null
            gameEndHidden = false
            reviewJob?.cancel()
            reviewState = ReviewState.Idle
            lastTickNs = System.nanoTime()
        }
        lastFrom = null; lastTo = null
        selected = null; targets = emptyList()
        currentMoveClass = null
        currentMoveNote = ""
        classGlyphSq = null
        classifyJob?.cancel()
        bump()
        requestAnalysis()
    }

    fun toggleBranch() {
        if (matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        if (previewing) stopPreview()
        if (!branchMode) {
            engineJob?.cancel(); thinking = false
            branchStartFen = controller.startFen
            branchUcis = controller.moveHistoryUci
            branchVariant = controller.variant
            branchMode = true
        } else {
            val start = branchStartFen
            controller.resetBoard(branchVariant)
            if (start != null) controller.loadFen(start)
            for (u in branchUcis) controller.applyUciMove(u)
            branchMode = false
            lastFrom = null; lastTo = null
            selected = null; targets = emptyList()
            lastTickNs = System.nanoTime()
            bump()
            requestAnalysis()
            maybeEngineMove()
        }
        bump()
    }

    // ------------------------------------------------------------------ 10-move paced preview

    fun setPvHold(on: Boolean) {
        showPvHold = on
        if (!on) {
            holdPvArrows = emptyList()
            bump()
            return
        }
        val e = liveEval
        val arrows = ArrayList<BoardArrow>()
        val pc = controller.copyForSearch()
        for (uci in (e?.pv ?: emptyList()).take(4)) {
            val m = pc.findLegalMove(uci) ?: break
            val pieceType = pc.board[m.fr][m.fc]?.type
            arrows.add(BoardArrow(m.fr to m.fc, m.tr to m.tc, 0xFF4FC3F7, pieceType == PieceType.KNIGHT && !m.isCastle))
            if (!pc.makeMove(m)) break
        }
        holdPvArrows = arrows
        bump()
    }

    fun togglePreview() {
        if (previewing) stopPreview() else startPreview()
    }

    private fun startPreview() {
        if (controller.isGameOver || matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        previewJob?.cancel()
        selected = null; targets = emptyList()
        previewing = true
        val pc = controller.copyForSearch()
        previewController = pc
        previewArrows = emptyList()
        previewCaption = "Calculating the best line…"
        bump()
        previewJob = scope.launch {
            try {
                val queue = ArrayDeque<String>()
                evalForCurrent()?.pv?.let { queue.addAll(it) }
                val arrows = ArrayList<BoardArrow>()
                var shown = 0
                while (shown < PREVIEW_PLIES && !pc.isGameOver) {
                    var uci = queue.removeFirstOrNull()
                    if (uci == null || !pc.isLegalUci(uci)) {
                        queue.clear()
                        val e = engine.analyze(pc.copyForSearch(), depth = 12, multiPv = 1)
                        queue.addAll(e.pv)
                        uci = queue.removeFirstOrNull()
                        if (uci == null || !pc.isLegalUci(uci)) break
                    }
                    val m = pc.findLegalMove(uci) ?: break
                    val pieceType = pc.board[m.fr][m.fc]?.type
                    val mover = pc.activeColor
                    val san = MoveLanguage.toSan(pc, uci) ?: uci
                    if (!pc.makeMove(m)) break
                    shown++
                    arrows.add(
                        BoardArrow(
                            m.fr to m.fc, m.tr to m.tc,
                            if (mover == PieceColor.WHITE) 0xFF1BADA6 else 0xFFE6912C,
                            pieceType == PieceType.KNIGHT && !m.isCastle
                        )
                    )
                    previewArrows = arrows.takeLast(4).mapIndexed { i, a ->
                        val fade = i < arrows.takeLast(4).size - 1
                        if (fade) a.copy(argb = (a.argb and 0x00FFFFFFL) or 0x55000000L) else a
                    }
                    previewCaption = "Preview $shown/$PREVIEW_PLIES · ${if (mover == PieceColor.WHITE) "White" else "Black"}: $san"
                    lastFrom = m.fr to m.fc
                    lastTo = m.tr to m.tc
                    bump()
                    feedback.onMove()
                    delay(PREVIEW_STEP_MS)
                }
                if (shown == 0) { previewCaption = "No line available"; delay(900) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // fall through to cleanup
            } finally {
                previewing = false
                previewController = null
                previewArrows = emptyList()
                previewCaption = ""
                bump()
            }
        }
    }

    fun stopPreview() {
        stopPreviewInternal()
        bump()
    }

    private fun stopPreviewInternal() {
        previewJob?.cancel()
        previewJob = null
        previewing = false
        previewController = null
        previewArrows = emptyList()
        previewCaption = ""
    }

    // ------------------------------------------------------------------ clocks

    private fun addIncrement(mover: PieceColor) {
        val inc = timeControl.incrementSec * 1000L
        if (inc == 0L) return
        if (mover == PieceColor.WHITE) whiteMs += inc else blackMs += inc
    }

    private fun tickClock() {
        if (paused) return
        val now = System.nanoTime()
        val dt = (now - lastTickNs) / 1_000_000
        lastTickNs = now
        if (matchState != MatchState.RUNNING || branchMode || controller.isGameOver || gameEnd != null) return
        if (controller.activeColor == PieceColor.WHITE) {
            whiteMs = (whiteMs - dt).coerceAtLeast(0)
            if (whiteMs == 0L) flag(PieceColor.WHITE)
        } else {
            blackMs = (blackMs - dt).coerceAtLeast(0)
            if (blackMs == 0L) flag(PieceColor.BLACK)
        }
    }

    private fun flag(loser: PieceColor) {
        val winner = loser.opposite
        finish(GameEnd("Time out", "${if (loser == PieceColor.WHITE) "White" else "Black"} ran out of time", winner))
    }

    // ------------------------------------------------------------------ end of game + accuracy

    private fun finish(end: GameEnd) {
        if (gameEnd != null) return
        engineJob?.cancel(); analysisJob?.cancel()
        thinking = false
        premove = null
        gameEnd = end
        if (matchState == MatchState.RUNNING) matchState = MatchState.OVER
        if (end.title == "Time out" || end.title == "You resigned") feedback.onGameOver()
        bump()
        startReview(end)
    }

    /** Scores the game that just ended; the overlay shows the accuracy of both sides when it is done. */
    private fun startReview(end: GameEnd) {
        val ucis = controller.moveHistoryUci
        if (ucis.isEmpty()) { reviewState = ReviewState.Idle; return }
        val sans = controller.moveHistorySan
        val variant = controller.variant
        val startFen = controller.startFen
        reviewJob?.cancel()
        reviewState = ReviewState.Running(0, ucis.size + 1)
        reviewJob = scope.launch {
            try {
                val result = ReviewRunner.run(engine, variant, startFen, ucis, sans, depth = 10) { d, t ->
                    reviewState = ReviewState.Running(d, t)
                }
                reviewState = ReviewState.Done(result)
                onReviewed(result, if (matchState == MatchState.OVER) humanColor else null, end)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                reviewState = ReviewState.Failed(e.message ?: "Review failed")
            }
        }
    }

    /** Hides the end-of-game card (the board and accuracy stay available in the Games tab). */
    fun dismissEnd() {
        gameEndHidden = true
        bump()
    }

    // ------------------------------------------------------------------ imported game teaching

    /**
     * Load a list of SAN moves (and optional starting FEN) into teaching mode.
     * The board starts at ply 0; call [reviewNext] / [reviewPrev] to step.
     * Analysis runs in the background and fills classifications as it completes.
     */
    fun loadImportedGame(
        sans: List<String>,
        startFen: String? = null,
        variant: GameVariant = GameVariant.STANDARD,
        openingHint: String = ""
    ) {
        cancelAll()
        // Analyse the whole game BEFORE the board is shown
        importLoading = true
        importProgress = "Parsing moves…"
        teachingMode = false
        branchMode = false
        vsEngine = false
        matchState = MatchState.FREE
        gameEnd = null
        gameEndHidden = false
        reviewState = ReviewState.Running(0, 1)
        importedSans = sans
        importedOpening = openingHint
        importedStartFen = startFen?.takeIf { it.isNotBlank() } ?: com.pixelpop25.n64speedchess.chess.STANDARD_FEN
        importedVariant = variant
        reviewedMoves = emptyList()
        currentMoveClass = null
        currentMoveNote = "Analysing game…"
        classGlyphSq = null
        reviewPly = 0
        liveEval = null
        bump()

        reviewJob = scope.launch {
            try {
                importProgress = "Replaying moves…"
                val probe = ChessBoardController(variant, autoInit = false)
                if (startFen != null && startFen.isNotBlank()) probe.loadFen(startFen)
                else probe.resetBoard(variant)
                val ucis = ArrayList<String>()
                for (san in sans) {
                    val before = probe.moveHistoryUci.size
                    if (!probe.applySanMove(san)) break
                    val after = probe.moveHistoryUci
                    if (after.size > before) ucis.add(after.last())
                }
                importedUcis = ucis
                importProgress = "Deep analysis 0/${ucis.size + 1}"

                val fen = importedStartFen
                val result = ReviewRunner.run(
                    engine, variant, fen, ucis, sans.take(ucis.size), depth = 10
                ) { d, total ->
                    reviewState = ReviewState.Running(d, total)
                    importProgress = "Deep analysis $d/$total"
                }
                reviewedMoves = result.moves
                reviewState = ReviewState.Done(result)

                // Opening detection
                if (openingHint.isBlank() && sans.isNotEmpty()) {
                    val matched = com.pixelpop25.n64speedchess.chess.OpeningBook.openings.firstOrNull { op ->
                        op.san.size <= sans.size && op.san.indices.all { i ->
                            op.san[i].replace("+", "").replace("#", "")
                                .equals(sans[i].replace("+", "").replace("#", ""), ignoreCase = true)
                        }
                    }
                    if (matched != null) {
                        importedOpening = "${matched.eco} ${matched.name}"
                    }
                }

                // Now reveal the board at ply 0 with analysis ready
                controller.resetBoard(variant)
                if (startFen != null && startFen.isNotBlank()) controller.loadFen(startFen)
                resetBoardState()
                lastFrom = null; lastTo = null
                reviewPly = 0
                teachingMode = true
                currentMoveNote = if (importedOpening.isNotBlank()) "Opening: $importedOpening" else "Analysis complete — step through moves"
                importLoading = false
                importProgress = ""
                bump()
                requestAnalysis()
            } catch (ce: CancellationException) {
                importLoading = false
                importProgress = ""
                throw ce
            } catch (e: Exception) {
                reviewState = ReviewState.Failed(e.message ?: "Review failed")
                importLoading = false
                importProgress = e.message ?: "Failed"
                teachingMode = true // still show board so user isn't stuck
                controller.resetBoard(variant)
                if (startFen != null && startFen.isNotBlank()) controller.loadFen(startFen)
                resetBoardState()
                bump()
            }
        }
    }


    fun reviewGoTo(ply: Int) {
        if (!teachingMode) return
        val target = ply.coerceIn(0, importedUcis.size)
        controller.resetBoard(importedVariant)
        if (importedStartFen.isNotBlank()) controller.loadFen(importedStartFen)
        var lastF: Sq? = null; var lastT: Sq? = null
        for (i in 0 until target) {
            val uci = importedUcis[i]
            val m = controller.findLegalMove(uci)
            if (m != null && controller.makeMove(m)) {
                lastF = m.fr to m.fc; lastT = m.tr to m.tc
            } else {
                controller.applyUciMove(uci)
                // best-effort last squares from UCI
                if (uci.length >= 4) {
                    fun sq(s: String): Sq? {
                        if (s.length < 2) return null
                        val c = s[0] - 'a'; val r = 8 - (s[1] - '0')
                        return if (c in 0..7 && r in 0..7) r to c else null
                    }
                    lastF = sq(uci.substring(0, 2)); lastT = sq(uci.substring(2, 4))
                }
            }
        }
        reviewPly = target
        lastFrom = lastF; lastTo = lastT
        selected = null; targets = emptyList()
        classGlyphSq = lastT
        applyReviewNoteForPly(target)
        bump()
        requestAnalysis()
    }

    fun reviewNext() {
        if (!teachingMode) return
        if (reviewPly < importedUcis.size) reviewGoTo(reviewPly + 1)
    }

    fun reviewPrev() {
        if (!teachingMode) return
        if (reviewPly > 0) reviewGoTo(reviewPly - 1)
    }

    fun reviewFirst() = reviewGoTo(0)
    fun reviewLast() = reviewGoTo(importedUcis.size)

    private fun applyReviewNoteForPly(ply: Int) {
        if (ply <= 0) {
            currentMoveClass = null
            classGlyphSq = null
            currentMoveNote = when {
                importedOpening.isNotBlank() -> "Starting position · $importedOpening"
                else -> "Starting position — advance to see each move explained"
            }
            return
        }
        val rec = reviewedMoves.getOrNull(ply - 1)
        if (rec != null) {
            currentMoveClass = rec.classification
            val side = if (rec.color == PieceColor.WHITE) "White" else "Black"
            val bestHint = if (!rec.bestUci.isNullOrBlank() && rec.bestUci != rec.uci)
                " Best was ${rec.bestUci}." else ""
            currentMoveNote = when (rec.classification) {
                com.pixelpop25.n64speedchess.chess.MoveClassification.BRILLIANT ->
                    "$side played ${rec.san} — Brilliant!!$bestHint"
                com.pixelpop25.n64speedchess.chess.MoveClassification.GREAT ->
                    "$side played ${rec.san} — Great move!$bestHint"
                com.pixelpop25.n64speedchess.chess.MoveClassification.BEST,
                com.pixelpop25.n64speedchess.chess.MoveClassification.EXCELLENT ->
                    "$side played ${rec.san} — ${rec.classification.label}."
                com.pixelpop25.n64speedchess.chess.MoveClassification.GOOD ->
                    "$side played ${rec.san} — solid."
                com.pixelpop25.n64speedchess.chess.MoveClassification.INACCURACY ->
                    "$side played ${rec.san} — Inaccuracy (?!).$bestHint"
                com.pixelpop25.n64speedchess.chess.MoveClassification.MISTAKE ->
                    "$side played ${rec.san} — Mistake (?).$bestHint"
                com.pixelpop25.n64speedchess.chess.MoveClassification.BLUNDER ->
                    "$side played ${rec.san} — Blunder (??).$bestHint"
            }
            if (ply <= 12 && importedOpening.isNotBlank()) {
                currentMoveNote = "$currentMoveNote · $importedOpening"
            }
        } else {
            currentMoveClass = null
            val san = importedSans.getOrNull(ply - 1) ?: "?"
            val analyzing = reviewState is ReviewState.Running
            currentMoveNote = if (analyzing) "Move $ply: $san — analysing…"
            else "Move $ply: $san"
        }
    }


    fun toggleReviewAutoplay(forward: Boolean = true) {
        if (!teachingMode) return
        if (reviewAutoplaying) {
            stopReviewAutoplay()
            return
        }
        // Wait for full-game analysis so eval / classifications are ready during autoplay
        if (reviewState is ReviewState.Running) return
        reviewAutoplaying = true
        reviewAutoJob = scope.launch {
            try {
                while (isActive) {
                    val previousPly = reviewPly
                    if (forward) {
                        if (reviewPly >= importedUcis.size) break
                        reviewNext()
                    } else {
                        if (reviewPly <= 0) break
                        reviewPrev()
                    }
                    if (reviewPly == previousPly) break
                    if (reviewPly in 1 until importedUcis.size) delay(1400)
                }
            } finally {
                reviewAutoplaying = false
            }
        }
    }

    fun stopReviewAutoplay() {
        reviewAutoJob?.cancel()
        reviewAutoJob = null
        reviewAutoplaying = false
    }

    fun exitTeaching() {
        stopReviewAutoplay()
        teachingMode = false
        importedSans = emptyList()
        importedUcis = emptyList()
        reviewedMoves = emptyList()
        currentMoveClass = null
        currentMoveNote = ""
        classGlyphSq = null
        importedOpening = ""
        reviewPly = 0
        reviewState = ReviewState.Idle
    }

    fun close() {
        cancelAll()
    }

    companion object {
        const val PREVIEW_PLIES = 10
        const val PREVIEW_STEP_MS = 750L
    }
}
