import android.content.Context
import com.pixelpop25.n64speedchess.audio.Feedback
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.data.*
import com.pixelpop25.n64speedchess.engine.*
import com.pixelpop25.n64speedchess.game.*
import kotlinx.coroutines.*

class FakeDao : AnalysisDao {
    val m = HashMap<String, AnalyzedPositionEntity>()
    override suspend fun find(key: String) = m[key]
    override suspend fun put(e: AnalyzedPositionEntity) { m[e.positionKey] = e }
    override suspend fun count() = m.size
    override suspend fun clear() { m.clear() }
    override suspend fun trim(keep: Int) {}
}
fun expect(n: String, b: Boolean) = println((if (b) "PASS " else "FAIL ") + n)
fun sq(s: String): Pair<Int, Int> = (8 - (s[1] - '0')) to (s[0] - 'a')
suspend fun waitUntil(ms: Long, c: () -> Boolean): Boolean { val t = System.currentTimeMillis(); while (System.currentTimeMillis() - t < ms) { if (c()) return true; delay(50) }; return c() }

fun main() = runBlocking {
    val ctx = Context()
    val engine = EngineManager(ctx, FakeDao())
    waitUntil(8000) { engine.status.value.offlineReady }
    val s = GameSession(this, engine, Feedback(ctx))
    expect("starts in SETUP", s.matchState == MatchState.SETUP)
    s.onSquareTap(sq("e2").first, sq("e2").second)
    expect("taps ignored before start", s.selected == null)
    s.engineElo = 1800
    s.colorChoice = ColorChoice.WHITE
    s.startMatch()
    expect("match running, human white", s.matchState == MatchState.RUNNING && s.humanColor == PieceColor.WHITE && !s.flipped)
    expect("30-minute clock is the default", s.timeControl == TimeControl.CLASSICAL_30 && s.whiteMs == 1_800_000L)

    // human plays e4 via taps
    s.onSquareTap(sq("e2").first, sq("e2").second)
    expect("e2 pawn selected, 2 targets", s.selected == sq("e2") && s.targets.size == 2)
    s.onSquareTap(sq("e4").first, sq("e4").second)
    expect("move played", s.controller.moveHistoryUci == listOf("e2e4"))
    expect("engine thinking right after move", s.thinking)
    // premove while engine thinks: knight g1-f3
    s.onSquareTap(sq("g1").first, sq("g1").second)
    s.onSquareTap(sq("f3").first, sq("f3").second)
    expect("premove queued", s.premove == (sq("g1") to sq("f3")))
    s.onSquareTap(sq("a3").first, sq("a3").second)
    expect("any tap cancels premove", s.premove == null)
    // queue again, let it execute
    s.onSquareTap(sq("g1").first, sq("g1").second)
    s.onSquareTap(sq("f3").first, sq("f3").second)
    val ok = waitUntil(8000) { s.controller.plyCount >= 3 }
    println("   history: ${s.controller.moveHistorySan}")
    expect("engine replied and premove executed", ok && s.controller.moveHistoryUci[2] == "g1f3" && s.premove == null)
    // eval validity: right after a move there is no eval for the new position until analysis returns
    waitUntil(8000) { s.evalForCurrent() != null || s.controller.activeColor != PieceColor.WHITE }
    val sg = s.suggestions()
    println("   suggestions: ${sg.map { it.english }}")
    expect("all suggestions legal now", sg.all { s.controller.isLegalUci(it.uci) })
    expect("clock ticking", s.whiteMs < 180_000L + 2000 && s.blackMs < 182_000L)

    // resign -> game end + review
    s.resign()
    expect("resigned", s.gameEnd?.title == "You resigned" && s.matchState == MatchState.OVER)
    val done = waitUntil(30000) { s.reviewState is ReviewState.Done }
    val rs = s.reviewState
    if (rs is ReviewState.Done) println("   accuracy W=${"%.1f".format(rs.result.whiteAccuracy)} B=${"%.1f".format(rs.result.blackAccuracy)} classes=${rs.result.moves.map { it.classification.label }}")
    expect("review finished with accuracy", done)

    // free play: fool's mate by taps
    s.changeVsEngine(false)
    expect("free play", s.matchState == MatchState.FREE)
    fun mv(a: String, b: String) { s.onSquareTap(sq(a).first, sq(a).second); s.onSquareTap(sq(b).first, sq(b).second) }
    mv("f2","f3"); mv("e7","e5"); mv("g2","g4"); mv("d8","h4")
    expect("checkmate detected", s.controller.isCheckmate && s.gameEnd?.title == "Checkmate")
    val done2 = waitUntil(30000) { s.reviewState is ReviewState.Done }
    val r2 = s.reviewState
    if (r2 is ReviewState.Done) println("   fool's mate accuracy W=${"%.1f".format(r2.result.whiteAccuracy)} B=${"%.1f".format(r2.result.blackAccuracy)} ${r2.result.moves.map { it.classification.label }}")
    expect("fool's mate review: white < black accuracy", done2 && (r2 as ReviewState.Done).result.whiteAccuracy < r2.result.blackAccuracy)

    // Undoing a checkmating move in a live match must reopen play and restore the human's turn.
    s.changeVsEngine(true)
    s.colorChoice = ColorChoice.WHITE
    s.controller.tryLoadFen("k7/8/1QK5/8/8/8/8/8 w - - 0 1")
    s.startMatch()
    s.onSquareTap(sq("b6").first, sq("b6").second)
    s.onSquareTap(sq("b7").first, sq("b7").second)
    expect("checkmate ends live match", s.controller.isCheckmate && s.matchState == MatchState.OVER)
    s.undo()
    expect(
        "undo reopens checkmated match",
        s.matchState == MatchState.RUNNING && s.gameEnd == null && !s.controller.isGameOver &&
            s.controller.activeColor == PieceColor.WHITE && s.controller.legalMoves().isNotEmpty()
    )

    // branch mode
    s.newGame(GameVariant.STANDARD)
    mv("e2","e4"); mv("e7","e5")
    s.toggleBranch(); mv("g1","f3"); mv("b8","c6")
    expect("branch exploring", s.branchMode && s.controller.plyCount == 4)
    s.toggleBranch()
    expect("branch restored mainline", !s.branchMode && s.controller.moveHistoryUci == listOf("e2e4","e7e5"))

    // 10-move preview
    waitUntil(8000) { s.evalForCurrent() != null }
    val t0 = System.currentTimeMillis()
    s.togglePreview()
    expect("preview started", s.previewing && s.previewController != null)
    delay(3500)
    println("   caption: ${s.previewCaption} arrows=${s.previewArrows.size} (knight arrows: ${s.previewArrows.count { it.knight }})")
    expect("preview advances ~1/sec", s.previewArrows.size in 2..4)
    expect("real board untouched during preview", s.controller.plyCount == 2)
    waitUntil(15000) { !s.previewing }
    val dt = System.currentTimeMillis() - t0
    expect("preview finished after ~10s (${dt}ms) and cleaned up", !s.previewing && s.previewController == null && dt in 9000..16000)
    // tap stops preview
    s.togglePreview(); delay(1500); s.onSquareTap(0, 0); delay(200)
    expect("tap stops preview", !s.previewing)

    // variant: atomic via built-in engine, engine plays
    s.changeVsEngine(true)
    s.newGame(GameVariant.ATOMIC)
    s.colorChoice = ColorChoice.BLACK; s.engineElo = 1200; s.startMatch()
    expect("black human flips board", s.flipped && s.humanColor == PieceColor.BLACK)
    val first = waitUntil(8000) { s.controller.plyCount >= 1 }
    expect("engine (white) opened automatically in atomic: ${s.controller.moveHistorySan}", first)
    s.close(); engine.close()
    println("done"); System.exit(0)
}
