import com.pixelpop25.n64speedchess.chess.*
fun expect(n: String, b: Boolean) { println((if (b) "PASS " else "FAIL ") + n) }
fun main() {
    // opening book legality
    for (o in OpeningBook.openings) {
        val c = ChessBoardController(GameVariant.STANDARD)
        var ok = true
        for (s in o.san) if (!c.applySanMove(s)) { ok = false; println("   ${o.name}: cannot play $s at ${c.toFen()}"); break }
        expect("book ${o.name}", ok)
    }
    // Lichess-style PGN with clocks, NAGs, variations
    val pgn = """
[Event "Rated Blitz game"]
[White "alice"]
[Black "bob"]
[Result "1-0"]

1. e4 { [%clk 0:03:00] } e5 2. Nf3 ${'$'}1 Nc6 3. Bb5 (3. Bc4 Bc5) a6 4. Ba4 Nf6 5. O-O Be7 1-0
"""
    val g = PgnParser.parse(pgn)
    println(g.moves)
    val c = ChessBoardController(GameVariant.STANDARD)
    val r = PgnParser.replay(c, g)
    expect("lichess pgn complete", r.complete && r.applied == 10)
    // chess.com style, glued numbers, 0-0
    val g2 = PgnParser.parse("1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.c3 Nf6 5.d4 exd4 6.cxd4 Bb4+ 7.Nc3 Nxe4 8.0-0 Bxc3 9.d5 Bf6 10.Re1 Ne7 11.Rxe4 d6")
    val r2 = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), g2)
    expect("chesscom glued + 0-0 (${r2.applied}/${r2.total} fail=${r2.failedToken})", r2.complete)
    // figurine + OCR junk
    val g3 = PgnParser.parse("1. e4 e5 2. ♘f3 ♞c6 3. Bb5 a6 4. Ba4 Nf6 5. 0-0 Be7")
    val r3 = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), g3)
    expect("figurine (${r3.applied}/${r3.total})", r3.complete)
    // OCR: "l" for 1, "Nf3!?" annotations
    val g4 = PgnParser.parse("1. e4 e5 2. Nf3! Nc6?! 3. Bb5 a6 4. Ba4 Nf6 5. Qe2 b5 6. Bb3 Bc5 7. c3 d6 8. d4 Bb6 9. Bg5 h6 10. Bh4 g5 11. Bg3 Bg4")
    val r4 = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), g4)
    expect("annotations (${r4.applied}/${r4.total} ${r4.failedToken})", r4.complete)
    // coordinate notation
    val g5 = PgnParser.parse("e2e4 e7e5 g1f3 b8c6")
    val r5 = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), g5)
    expect("coordinate moves", r5.complete)
    // OCR repair: lowercase piece letter and l-for-1
    val g6 = PgnParser.parse("1. e4 e5 2. nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. 0-0 Be7")
    val r6 = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), g6)
    expect("lowercase piece letter repaired (${r6.applied}/${r6.total} repaired=${r6.repaired})", r6.complete)
    // variant header
    val g7 = PgnParser.parse("[Variant \"Atomic\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Nxe5 Nxe5")
    val c7 = ChessBoardController(GameVariant.STANDARD)
    val r7 = PgnParser.replay(c7, g7)
    expect("atomic variant replay (${r7.applied}/${r7.total}) variant=${c7.variant}", r7.complete && c7.variant == GameVariant.ATOMIC)
    // export roundtrip
    val ex = PgnParser.export(c, "alice", "bob", "1-0")
    val back = PgnParser.replay(ChessBoardController(GameVariant.STANDARD), PgnParser.parse(ex))
    expect("export roundtrip", back.complete && back.applied == 10)
    // MoveLanguage
    val s = ChessBoardController(GameVariant.STANDARD)
    expect("describe e2e4", MoveLanguage.describe(s, "e2e4") == "Pawn to e4")
    expect("describe knight", MoveLanguage.describe(s, "g1f3") == "Knight to f3")
    expect("illegal move -> null (ghost fix)", MoveLanguage.describe(s, "b3b4") == null)
    expect("empty origin -> null", MoveLanguage.describe(s, "e4e5") == null)
    val t = ChessBoardController(GameVariant.STANDARD); t.loadFen("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2")
    println(MoveLanguage.describe(t, "d8h4"))
    expect("mate described", MoveLanguage.describe(t, "d8h4")!!.endsWith("checkmate"))
    val u = ChessBoardController(GameVariant.STANDARD); u.loadFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
    expect("castle desc", MoveLanguage.describe(u, "e1g1") == "Castles kingside")
    println(MoveLanguage.numberedLine(s, listOf("e2e4","e7e5","g1f3","b8c6","f1b5")))
}
