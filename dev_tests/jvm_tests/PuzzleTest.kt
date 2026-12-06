import com.pixelpop25.n64speedchess.chess.*
fun main() {
    for (p in PuzzleBank.puzzles) {
        val c = ChessBoardController(GameVariant.STANDARD)
        val ok = c.tryLoadFen(p.fen)
        val legal = c.legalMoves()
        val res = SimpleEngine.search(c.copyForSearch(), if (p.goal == PuzzleGoal.MATE) p.mateIn*2-1 else 4, 8000, multiPv = 6)
        println("${p.id} loaded=$ok side=${c.activeColor} legal=${legal.size}")
        for (l in res.lines) println("     ${l.uci} cp=${l.scoreCp} mate=${l.mateIn}")
        if (p.goal == PuzzleGoal.MATE) {
            // verify which first moves are accepted
            val accepted = legal.filter { m ->
                val d = c.copyForSearch(); d.makeMove(m.fr,m.fc,m.tr,m.tc, m.promo ?: PieceType.QUEEN)
                val v = PuzzleChecker.judge(p, d, m.uci(), p.mateIn)
                v is PuzzleVerdict.Correct
            }.map { it.uci() }
            println("   accepted=$accepted")
        }
    }
}
