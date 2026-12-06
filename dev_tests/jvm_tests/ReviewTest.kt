import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.engine.*
import com.pixelpop25.n64speedchess.review.*
fun expect(n: String, b: Boolean) { println((if (b) "PASS " else "FAIL ") + n) }
fun ev(key: String, cp: Int, best: String, second: Int? = null, pv: List<String> = listOf(best)): EngineEval {
    val ls = mutableListOf(EngineLine(best, cp, null, pv))
    if (second != null) ls.add(EngineLine("a2a3", second, null, listOf("a2a3")))
    return EngineEval(key, cp, null, ls, 12, "test")
}
fun main() {
    // win% sanity
    expect("win% at 0 = 50", Math.abs(Accuracy.winPercent(0) - 50.0) < 0.01)
    expect("win% at +300 ~ 75", Accuracy.winPercent(300) in 70.0..80.0)
    expect("mate = 100", Accuracy.winPercent(10000, 3) == 100.0)
    expect("no drop -> ~100 acc", Accuracy.moveAccuracy(50.0, 50.0) > 99.0)
    expect("30% drop -> low acc", Accuracy.moveAccuracy(80.0, 50.0) < 40.0)

    // Perfect game: 4 plies, all best
    val g = ChessBoardController(GameVariant.STANDARD)
    for (s in listOf("e4","e5","Nf3","Nc6")) g.applySanMove(s)
    val fens = g.positionFens(); val ucis = g.moveHistoryUci; val sans = g.moveHistorySan
    val evals = fens.indices.map { i -> ev("k$i", if (i % 2 == 0) 20 else -10, if (i < ucis.size) ucis[i] else "a2a3") }
    val r = GameReviewer.review(GameVariant.STANDARD, fens, ucis, sans, evals)
    println("perfect: W=${r.whiteAccuracy} B=${r.blackAccuracy}")
    expect("perfect game ~100", r.whiteAccuracy > 97 && r.blackAccuracy > 97)
    expect("all best", r.moves.all { it.classification == MoveClassification.BEST })

    // Blunder: white's 3rd move (Nf3 index 2) loses a queen-ish: eval swings from +30 to -600
    val evals2 = fens.indices.map { i ->
        when (i) { 0 -> ev("a0", 20, ucis[0]); 1 -> ev("a1", 20, ucis[1]); 2 -> ev("a2", 30, "d2d4"); 3 -> ev("a3", -600, ucis[3]); else -> ev("a4", -600, "a2a3") }
    }
    val r2 = GameReviewer.review(GameVariant.STANDARD, fens, ucis, sans, evals2)
    println("blunder: W=${r2.whiteAccuracy} B=${r2.blackAccuracy} cls=${r2.moves.map { it.classification }}")
    expect("white move 3 is a blunder", r2.moves[2].classification == MoveClassification.BLUNDER)
    expect("white accuracy dropped", r2.whiteAccuracy < 85 && r2.blackAccuracy > r2.whiteAccuracy)

    // Black POV sign: black blunders when eval swings towards white
    val evals3 = fens.indices.map { i ->
        when (i) { 0 -> ev("b0", 20, ucis[0]); 1 -> ev("b1", 20, ucis[1]); 2 -> ev("b2", 20, ucis[2]); 3 -> ev("b3", 20, "g8f6"); else -> ev("b4", 700, "a2a3") }
    }
    val r3 = GameReviewer.review(GameVariant.STANDARD, fens, ucis, sans, evals3)
    expect("black move 4 (Nc6 index3) = blunder when eval jumps to +700", r3.moves[3].classification.let { it == MoveClassification.BLUNDER })

    // Great move: best, runner-up much worse
    val evals4 = fens.indices.map { i -> if (i == 0) ev("c0", 40, ucis[0], second = -300) else ev("c$i", 40, if (i < ucis.size) ucis[i] else "a2a3") }
    val r4 = GameReviewer.review(GameVariant.STANDARD, fens, ucis, sans, evals4)
    expect("only-move is GREAT", r4.moves[0].classification == MoveClassification.GREAT)

    // Brilliant: queen sacrifice that stays good. Position: white Qxf7?? contrived: Qd1-d8+ style: Rxd8? simple: queen to attacked square, opponent takes
    val c = ChessBoardController(GameVariant.STANDARD)
    c.loadFen("r3k3/8/8/8/8/8/3q4/R2QK3 w - - 0 1")  // contrived
    val f0 = c.toFen(); c.applyUciMove("d1d2"); val f1 = c.toFen(); c.applyUciMove("a8a1"); val f2 = c.toFen()
    println("sac test fens ok: ${f0 != f1}")
    // whatever: just ensure no crash on odd inputs
    val r5 = GameReviewer.review(GameVariant.STANDARD, listOf(f0, f1, f2), listOf("d1d2","a8a1"), listOf("Qxd2+","Rxa1+"),
        listOf(ev("d0", 100, "d1d2", pv = listOf("d1d2","a8a1")), ev("d1", 100, "a8a1", pv = listOf("a8a1")), ev("d2", 100, "a2a3")))
    println("sac cls=${r5.moves.map { it.classification }}")
    // serialize roundtrip
    val e = EngineEval("k", 31, null, listOf(EngineLine("e2e4", 31, null, listOf("e2e4","e7e5")), EngineLine("d2d4", 25, 3, listOf("d2d4"))), 14, "t")
    val back = EngineEval.parseLines(e.serializeLines())
    expect("serialize roundtrip", back == e.lines)
    // UCI parse
    val info = UciParser.parseInfo("info depth 14 seldepth 20 multipv 2 score cp 35 nodes 1 pv e2e4 e7e5 g1f3", false)
    expect("uci parse black-to-move flips sign", info != null && info.scoreCp == -35 && info.multiPv == 2 && info.pv.size == 3)
    val m = UciParser.parseInfo("info depth 9 multipv 1 score mate 3 pv d1h5", true)
    expect("uci mate", m != null && m.mateIn == 3 && m.scoreCp == 10000)
    val acc = UciParser.Accumulator(true)
    acc.feed("info depth 5 multipv 1 score cp 10 pv e2e4 e7e5"); acc.feed("info depth 6 multipv 1 score cp 12 pv e2e4 e7e5 g1f3"); acc.feed("info depth 6 multipv 2 score cp 5 pv d2d4"); acc.feed("bestmove e2e4 ponder e7e5")
    val ee = acc.toEval("k","t",2)!!
    expect("accumulator", ee.depth == 6 && ee.lines.size == 2 && ee.bestMove == "e2e4" && ee.scoreCp == 12)
}
