import android.content.Context
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.data.*
import com.pixelpop25.n64speedchess.engine.*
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

fun main() = runBlocking {
    val dao = FakeDao()
    val em = EngineManager(Context(), dao)
    expect("bundled Stockfish auto mode is the default", em.currentMode() == EngineMode.AUTO)
    em.setMode(EngineMode.AUTO)
    var tries = 0
    while (!em.status.value.offlineReady && tries++ < 100) delay(100)
    println("status: ${em.status.value}")
    expect("offline engine started", em.status.value.offlineReady)

    val c = ChessBoardController(GameVariant.STANDARD)
    val t0 = System.currentTimeMillis()
    val e1 = em.analyze(c.copyForSearch(), depth = 10, multiPv = 3)
    println("startpos: best=${e1.bestMove} cp=${e1.scoreCp} depth=${e1.depth} lines=${e1.lines.size} src=${e1.source} ${System.currentTimeMillis()-t0}ms")
    expect("3 multipv lines", e1.lines.size == 3)
    expect("key matches position", e1.positionKey == EngineEval.keyFor(GameVariant.STANDARD, c.positionKey()))
    expect("best move legal", c.isLegalUci(e1.bestMove))
    val t1 = System.currentTimeMillis()
    val e2 = em.analyze(c.copyForSearch(), depth = 10, multiPv = 3)
    expect("second call from cache (${System.currentTimeMillis()-t1}ms)", e2.fromCache && e2.bestMove == e1.bestMove)
    expect("room row written", dao.m.size == 1)

    // White up a queen but BLACK to move -> White POV must still be strongly positive
    val q = ChessBoardController(GameVariant.STANDARD); q.loadFen("rnb1kbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1")
    val e3 = em.analyze(q.copyForSearch(), depth = 8, multiPv = 1)
    println("queen-up (black to move): cp=${e3.scoreCp}")
    expect("White-POV sign correct with black to move", e3.scoreCp > 500)

    // mate score sign
    val m = ChessBoardController(GameVariant.STANDARD); m.loadFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1")
    val e4 = em.analyze(m.copyForSearch(), depth = 10, multiPv = 1)
    expect("mate in 1 for white", e4.mateIn == 1 && e4.bestMove == "e1e8")
    val m2 = ChessBoardController(GameVariant.STANDARD); m2.loadFen("4r1k1/5ppp/8/8/8/8/5PPP/6K1 b - - 0 1")
    val e5 = em.analyze(m2.copyForSearch(), depth = 10, multiPv = 1)
    expect("mate for black is negative: ${e5.mateIn}", e5.mateIn != null && e5.mateIn!! < 0)

    // cancellation then immediate reuse
    val busy = ChessBoardController(GameVariant.STANDARD); busy.loadFen("r1bq1rk1/pp2bppp/2n1pn2/2pp4/3P1B2/2PBPN2/PP1N1PPP/R2QK2R w KQ - 0 8")
    val job = launch { try { em.analyze(busy.copyForSearch(), depth = 24, multiPv = 2, useCache = false) } catch (ce: CancellationException) { println("   cancelled ok"); throw ce } }
    delay(400); job.cancelAndJoin()
    val t2 = System.currentTimeMillis()
    val e6 = em.analyze(c.copyForSearch().also { it.applyUciMove("e2e4") }, depth = 8, multiPv = 1)
    expect("engine usable right after cancel (${System.currentTimeMillis()-t2}ms), bm=${e6.bestMove}", e6.bestMove.isNotEmpty())

    // playing at different strengths
    for (elo in listOf(800, 1500, 2600)) {
        val mv = em.chooseMove(c.copyForSearch(), elo, 300)
        expect("chooseMove elo=$elo -> $mv", mv != null && c.isLegalUci(mv))
    }
    // limited then analysis returns to full strength (no crash)
    val e7 = em.analyze(m.copyForSearch(), depth = 8, multiPv = 1, useCache = false)
    expect("full strength restored", e7.mateIn == 1)

    // variant -> built-in engine
    val a = ChessBoardController(GameVariant.ATOMIC)
    val e8 = em.analyze(a.copyForSearch(), depth = 3, multiPv = 3)
    expect("atomic uses built-in (${e8.source})", e8.source == "Built-in engine" && e8.lines.isNotEmpty())
    // terminal
    val t = ChessBoardController(GameVariant.STANDARD); for (s in listOf("f3","e5","g4","Qh4#")) t.applySanMove(s)
    val e9 = em.analyze(t.copyForSearch())
    expect("terminal checkmate black wins", e9.scoreCp == -10000 && e9.mateIn == 0 && e9.lines.isEmpty())
    em.close()
    println("done")
    exitProcessCompat()
}
fun exitProcessCompat() { System.exit(0) }
