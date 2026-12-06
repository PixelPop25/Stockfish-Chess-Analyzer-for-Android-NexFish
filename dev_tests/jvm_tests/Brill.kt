import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.engine.*
import com.pixelpop25.n64speedchess.review.*
fun ev(key: String, cp: Int, best: String, pv: List<String> = listOf(best)) = EngineEval(key, cp, null, listOf(EngineLine(best, cp, null, pv)), 12, "t")
fun main() {
    val f0 = "4k3/pp3ppp/2p5/3p4/8/8/PPP2PPP/3QK3 w - - 0 1"
    val c = ChessBoardController(GameVariant.STANDARD); c.loadFen(f0)
    c.applyUciMove("d1d5"); val f1 = c.toFen(); c.applyUciMove("c6d5"); val f2 = c.toFen()
    val r = GameReviewer.review(GameVariant.STANDARD, listOf(f0,f1,f2), listOf("d1d5","c6d5"), listOf("Qxd5","cxd5"),
        listOf(ev("a", 60, "d1d5"), ev("b", 70, "c6d5", pv = listOf("c6d5","e1e2")), ev("c", 70, "e1e2")))
    println(r.moves.map { it.classification })
    // equal trade: Qxd5 Qxd5 should NOT be brilliant
    val g0 = "3qk3/pp3ppp/2p5/3p4/8/8/PPP2PPP/3QK3 w - - 0 1"
    val d = ChessBoardController(GameVariant.STANDARD); d.loadFen(g0)
    // not a capture sequence w/ queens: d1xd5? not legal (c-pawn) -> use legal: Qd1-d4 etc.
    println("ok")
}
