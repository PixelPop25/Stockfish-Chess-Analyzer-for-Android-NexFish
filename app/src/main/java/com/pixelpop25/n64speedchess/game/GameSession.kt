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
    var matchState by mutableStateOf(MatchState.SETUP); private set
    var colorChoice by mutableStateOf(ColorChoice.WHITE)
    var humanColor by mutableStateOf(PieceColor.WHITE); private set
    var engineElo by mutableIntStateOf(1500)
    var timeControl by mutableStateOf(TimeControl.BLITZ_3_2)
    var whiteMs by mutableLongStateOf(0L); private set
    var blackMs by mutableLongStateOf(0L); private set
    var thinking by mutableStateOf(false); private set

    // ---- evaluation
    var liveEval by mutableStateOf<EngineEval?>(null); private set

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

    private var analysisJob: Job? = null
    private var engineJob: Job? = null
    private var previewJob: Job? = null
    private var reviewJob: Job? = null
    private var lastTickNs = System.nanoTime()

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
            previewing -> previewCaption
            thinking -> "Engine is thinking…"
            premove != null -> "Premove set — tap the board to cancel"
            branchMode -> "Branch mode — explore side lines"
            matchState == MatchState.SETUP -> "Choose your colour, then start the match"
            controller.isInCheck && !over -> "Check!"
            matchState == MatchState.RUNNING && isHumanTurn() && !over -> "Your move"
            else -> ""
        }
    }

    /** Validated suggestions: every move is checked against the position on the board right now. */
    fun suggestions(): List<Suggestion> {
        val e = evalForCurrent() ?: return emptyList()
        val out = ArrayList<Suggestion>()
        for (l in e.lines) {
            val english = MoveLanguage.describe(controller, l.uci) ?: continue
            val pvText = MoveLanguage.numberedLine(controller, l.pv, 6)
            out.add(Suggestion(l.uci, english, com.pixelpop25.n64speedchess.engine.EvalText.score(l.scoreCp, l.mateIn), pvText))
            if (out.size >= 3) break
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

        // Premoves disabled — ignore taps while the engine is thinking
        val racing = matchState == MatchState.RUNNING && controller.activeColor != humanColor
        if (racing) return

        val sel = selected
        if (sel != null && (r to c) in targets) {
            tryHumanMove(sel, r to c)
            return
        }
        val p = controller.board[r][c]
        if (p != null && p.color == controller.activeColor && (matchState != MatchState.RUNNING || p.color == humanColor)) {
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
        val uci = controller.makeMove(from.first, from.second, to.first, to.second, promo)
        if (uci == null) { feedback.onIllegal(); selected = null; targets = emptyList(); bump(); return }
        lastFrom = from; lastTo = to
        afterMove()
    }

    private fun bump() { version++ }

    // ------------------------------------------------------------------ after every move

    private fun afterMove() {
        val info = controller.lastMoveInfo
        selected = null; targets = emptyList()
        if (matchState == MatchState.RUNNING && info != null) addIncrement(info.mover)
        bump()

        val over = controller.isGameOver
        when {
            over -> feedback.onGameOver()
            info?.givesCheck == true -> feedback.onCheck()
            info?.capture == true -> feedback.onCapture()
            else -> feedback.onMove()
        }
        if (over) {
            val r = controller.result
            finish(GameEnd(titleFor(r?.kind, r?.winner), controller.gameOverReason ?: "", r?.winner))
            return
        }

        // engine to move in a running match: it needs the CPU, so skip live analysis for now
        val engineToMove = matchState == MatchState.RUNNING && controller.activeColor != humanColor && !branchMode
        if (!engineToMove) requestAnalysis()

        if (premove != null && matchState == MatchState.RUNNING && controller.activeColor == humanColor) {
            val (a, b) = premove!!
            premove = null
            val ok = controller.makeMove(a.first, a.second, b.first, b.second)
            if (ok != null) {
                lastFrom = a; lastTo = b
                afterMove()
                return
            } else feedback.onIllegal()
        }
        maybeEngineMove()
    }

    private fun titleFor(kind: com.pixelpop25.n64speedchess.chess.GameResult.Kind?, winner: PieceColor?): String = when {
        kind == com.pixelpop25.n64speedchess.chess.GameResult.Kind.CHECKMATE -> "Checkmate"
        winner != null -> "${if (winner == PieceColor.WHITE) "White" else "Black"} wins"
        else -> "Draw"
    }

    // ------------------------------------------------------------------ engine

    private fun maybeEngineMove() {
        if (matchState != MatchState.RUNNING || branchMode || previewing) return
        if (controller.isGameOver || controller.activeColor == humanColor) return
        if (engineJob?.isActive == true) return
        analysisJob?.cancel()
        val snapshot = controller.copyForSearch()
        val key = currentKey()
        thinking = true
        engineJob = scope.launch {
            try {
                val t0 = System.nanoTime()
                val mv = engine.chooseMove(snapshot, engineElo, thinkTimeMs())
                val spent = (System.nanoTime() - t0) / 1_000_000
                if (spent < 400) delay(400 - spent)
                if (mv != null && currentKey() == key && matchState == MatchState.RUNNING && !branchMode) {
                    val m = controller.findLegalMove(mv)
                    if (m != null && controller.makeMove(m)) {
                        lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
                        thinking = false
                        afterMove()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                thinking = false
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
        analysisJob?.cancel()
        val snapshot = controller.copyForSearch()
        val key = currentKey()
        thinking = true
        engineJob = scope.launch {
            try {
                val mv = engine.chooseMove(snapshot, engineElo, 900)
                if (mv != null && currentKey() == key) {
                    val m = controller.findLegalMove(mv)
                    if (m != null && controller.makeMove(m)) {
                        lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
                        thinking = false
                        afterMove()
                    }
                }
            } finally {
                thinking = false
            }
        }
    }

    fun playSuggestion(s: Suggestion) {
        if (previewing || controller.isGameOver) return
        if (matchState == MatchState.RUNNING && controller.activeColor != humanColor) return
        if (matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        val m = controller.findLegalMove(s.uci) ?: return // stale or illegal: ignore
        if (controller.makeMove(m)) {
            lastFrom = m.fr to m.fc; lastTo = m.tr to m.tc
            afterMove()
        }
    }

    // ------------------------------------------------------------------ live evaluation

    fun requestAnalysis() {
        analysisJob?.cancel()
        val snap = controller.copyForSearch()
        val key = currentKey()
        analysisJob = scope.launch {
            try {
                val e = engine.analyze(snap, depth = 12, multiPv = 3)
                if (currentKey() == key) liveEval = e
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // engines can fail (no network, process died); the next position will try again
            }
        }
    }

    // ------------------------------------------------------------------ new game / match flow

    fun newGame(variant: GameVariant) {
        cancelAll()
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

    private fun resetBoardState() {
        selected = null; targets = emptyList()
        lastFrom = null; lastTo = null
        premove = null
        pendingPromotion = null
        liveEval = null
        gameEnd = null
        gameEndHidden = false
        reviewState = ReviewState.Idle
        branchMode = false
        thinking = false
    }

    private fun cancelAll() {
        analysisJob?.cancel(); engineJob?.cancel(); reviewJob?.cancel()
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
        if (matchState == MatchState.SETUP || matchState == MatchState.OVER) return
        engineJob?.cancel(); thinking = false
        premove = null
        var n = 0
        if (matchState == MatchState.RUNNING && !branchMode) {
            // take back until it is the human's turn again
            while (controller.canUndo() && (controller.activeColor != humanColor || n == 0)) {
                if (!controller.undoMove()) break
                n++
                if (controller.activeColor == humanColor) break
            }
        } else if (controller.canUndo()) { controller.undoMove(); n = 1 }
        if (n == 0) return
        lastFrom = null; lastTo = null
        selected = null; targets = emptyList()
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
                    lastFrom = null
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
        if (ucis.size < 2) { reviewState = ReviewState.Idle; return }
        val sans = controller.moveHistorySan
        val variant = controller.variant
        val startFen = controller.startFen
        reviewJob?.cancel()
        reviewState = ReviewState.Running(0, ucis.size + 1)
        reviewJob = scope.launch {
            try {
                val result = ReviewRunner.run(engine, variant, startFen, ucis, sans, depth = 12) { d, t ->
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

    fun close() {
        cancelAll()
    }

    companion object {
        const val PREVIEW_PLIES = 10
        const val PREVIEW_STEP_MS = 1000L
    }
}
