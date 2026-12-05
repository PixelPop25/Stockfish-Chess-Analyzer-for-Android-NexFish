import com.pixelpop25.n64speedchess.chess.*

fun perft(c: ChessBoardController, d: Int): Long {
    if (d == 0) return 1
    val moves = c.generateLegal()
    if (d == 1) return moves.size.toLong()
    var n = 0L
    for (m in moves) { val u = c.doMove(m); n += perft(c, d - 1); c.undoDo(u) }
    return n
}

fun check(name: String, fen: String, vararg expected: Long) {
    val c = ChessBoardController(GameVariant.STANDARD)
    require(c.tryLoadFen(fen)) { "bad fen $fen" }
    val t = System.currentTimeMillis()
    for ((i, e) in expected.withIndex()) {
        val got = perft(c, i + 1)
        println("$name perft(${i + 1}) = $got expected $e ${if (got == e) "OK" else "FAIL"}")
        if (got != e) System.exit(1)
    }
    require(c.toFen().startsWith(fen.split(" ")[0])) { "state corrupted after perft: ${c.toFen()}" }
    println("  ${System.currentTimeMillis() - t} ms")
}

fun main() {
    check("start", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", 20, 400, 8902, 197281)
    check("kiwipete", "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2039, 97862)
    check("pos3", "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)
    check("pos4", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)
    check("pos5", "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)
    check("pos6", "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10", 46, 2079, 89890)
    println("ALL PERFT OK")
}
