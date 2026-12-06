import com.pixelpop25.n64speedchess.chess.*
fun expect(n: String, b: Boolean) = println((if (b) "PASS " else "FAIL ") + n)
fun main() {
    val p = PuzzleBank.puzzles.first { it.id == "m2-01" }
    val c = ChessBoardController(GameVariant.STANDARD); c.loadFen(p.fen)
    // wrong first move
    val w = c.copyForSearch(); w.applyUciMove("a1a2")
    expect("wrong move rejected", PuzzleChecker.judge(p, w, "a1a2", 2) is PuzzleVerdict.Wrong)
    // right first move
    c.applyUciMove("a1a6")
    val v = PuzzleChecker.judge(p, c, "a1a6", 2)
    expect("Ra6 accepted", v is PuzzleVerdict.Correct && !v.solved)
    val reply = (v as PuzzleVerdict.Correct).reply
    println("   opponent reply = $reply")
    c.applyUciMove(reply!!)
    val sol = PuzzleChecker.solution(p, c, 1)
    expect("solution b6b7", sol == "b6b7")
    c.applyUciMove("b6b7")
    expect("mate delivered", c.isCheckmate && PuzzleChecker.judge(p, c, "b6b7", 1) is PuzzleVerdict.Correct)
    // all puzzles load & solution exists
    for (q in PuzzleBank.puzzles) {
        val d = ChessBoardController(GameVariant.STANDARD); expect("load ${q.id}", d.tryLoadFen(q.fen))
        val s = PuzzleChecker.solution(q, d, q.mateIn)
        expect("solution ${q.id} = $s", s != null && d.isLegalUci(s))
    }
}
