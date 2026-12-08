package com.pixelpop25.n64speedchess.chess

/** A short main line the player trains by playing [side] while the app answers the other colour. */
data class Opening(
    val eco: String,
    val name: String,
    val side: PieceColor,
    val san: List<String>,
    /** Approximate master-level win % for the side that plays the line (0–100). */
    val winPct: Int = 50,
    /** How punishing mistakes are in training (1–5). Higher = more expensive academy drills. */
    val difficulty: Int = 2
) {
    val id: String get() = eco + name
}

object OpeningBook {
    private fun l(s: String) = s.split(" ").filter { it.isNotBlank() }

    val openings: List<Opening> = listOf(
        // Open games
        Opening("C60", "Ruy Lopez", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O"), winPct=54, difficulty=3),
        Opening("C50", "Italian Game", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O")),
        Opening("C53", "Giuoco Piano", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4 exd4 cxd4 Bb4+ Bd2 Bxd2+ Nbxd2")),
        Opening("C45", "Scotch Game", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6 Nxc6 bxc6 e5 Qe7 Qe2 Nd5")),
        Opening("C25", "Vienna Game", PieceColor.WHITE, l("e4 e5 Nc3 Nf6 f4 d5 fxe5 Nxe4 Nf3 Be7 d3 Nxc3 bxc3")),
        Opening("C30", "King's Gambit", PieceColor.WHITE, l("e4 e5 f4 exf4 Nf3 g5 h4 g4 Ne5 Nf6 d4 d6 Nd3"), winPct=48, difficulty=5),
        Opening("C20", "Bishop's Opening", PieceColor.WHITE, l("e4 e5 Bc4 Nf6 d3 c6 Nf3 d5 Bb3 Bd6 O-O O-O")),
        // Semi-open
        Opening("B90", "Sicilian Najdorf", PieceColor.BLACK, l("e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e5 Nb3 Be6"), winPct=52, difficulty=4),
        Opening("B70", "Sicilian Dragon", PieceColor.BLACK, l("e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6 Be3 Bg7 f3 O-O")),
        Opening("B20", "Sicilian Defense", PieceColor.BLACK, l("e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6")),
        Opening("C00", "French Defense", PieceColor.BLACK, l("e4 e6 d4 d5 Nc3 Bb4 e5 c5 a3 Bxc3+ bxc3 Ne7")),
        Opening("C02", "French Advance", PieceColor.BLACK, l("e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6 a3 c4")),
        Opening("B12", "Caro-Kann", PieceColor.BLACK, l("e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6")),
        Opening("B01", "Scandinavian", PieceColor.BLACK, l("e4 d5 exd5 Qxd5 Nc3 Qa5 d4 Nf6 Nf3 c6 Bc4 Bf5")),
        Opening("C40", "Latvian Gambit", PieceColor.BLACK, l("e4 e5 Nf3 f5 Nxe5 Qf6 d4 d6 Nc4 fxe4")),
        Opening("B02", "Alekhine Defense", PieceColor.BLACK, l("e4 Nf6 e5 Nd5 d4 d6 Nf3 Bg4 Be2 e6 O-O Be7")),
        Opening("B06", "Modern Defense", PieceColor.BLACK, l("e4 g6 d4 Bg7 Nc3 d6 f4 Nf6 Nf3 O-O Bd3")),
        Opening("B07", "Pirc Defense", PieceColor.BLACK, l("e4 d6 d4 Nf6 Nc3 g6 f4 Bg7 Nf3 O-O Bd3")),
        // Closed / Queen pawn
        Opening("D06", "Queen's Gambit", PieceColor.WHITE, l("d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 Nbd7")),
        Opening("D20", "Queen's Gambit Accepted", PieceColor.BLACK, l("d4 d5 c4 dxc4 e3 e5 Bxc4 exd4 exd4 Nf6 Nf3")),
        Opening("D30", "Queen's Gambit Declined", PieceColor.BLACK, l("d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3")),
        Opening("D02", "London System", PieceColor.WHITE, l("d4 d5 Bf4 Nf6 e3 e6 Nf3 c5 c3 Nc6 Nbd2 Bd6")),
        Opening("D00", "Jobava London", PieceColor.WHITE, l("d4 d5 Nc3 Nf6 Bf4 c5 e3 cxd4 exd4 a6 Nf3")),
        Opening("A45", "Trompowsky", PieceColor.WHITE, l("d4 Nf6 Bg5 Ne4 Bf4 c5 f3 Qa5+ c3 Nf6 d5")),
        Opening("E60", "King's Indian", PieceColor.BLACK, l("d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5")),
        Opening("E90", "King's Indian Classical", PieceColor.BLACK, l("d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5 O-O Nc6")),
        Opening("E20", "Nimzo-Indian", PieceColor.BLACK, l("d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O Bd3 d5 Nf3 c5"), winPct=53, difficulty=3),
        Opening("A50", "Queen's Indian", PieceColor.BLACK, l("d4 Nf6 c4 e6 Nf3 b6 g3 Bb7 Bg2 Be7 O-O O-O")),
        Opening("D70", "Grünfeld", PieceColor.BLACK, l("d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3 Bg7")),
        Opening("A40", "Dutch Defense", PieceColor.BLACK, l("d4 f5 c4 Nf6 Nc3 e6 Nf3 Bb4 Bd2 O-O e3")),
        Opening("A80", "Dutch Leningrad", PieceColor.BLACK, l("d4 f5 g3 Nf6 Bg2 g6 Nf3 Bg7 O-O O-O c4 d6")),
        // Flank
        Opening("A10", "English Opening", PieceColor.WHITE, l("c4 e5 Nc3 Nf6 Nf3 Nc6 g3 d5 cxd5 Nxd5 Bg2 Nb6")),
        Opening("A15", "English Symmetrical", PieceColor.WHITE, l("c4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7 Nf3 Nf6 O-O O-O")),
        Opening("A00", "Réti Opening", PieceColor.WHITE, l("Nf3 d5 c4 e6 g3 Nf6 Bg2 Be7 O-O O-O")),
        Opening("A01", "Larsen Opening", PieceColor.WHITE, l("b3 e5 Bb2 Nc6 e3 Nf6 Bb5 Bd6 Ne2 O-O")),
        Opening("A02", "Bird Opening", PieceColor.WHITE, l("f4 d5 Nf3 Nf6 e3 c5 b3 Nc6 Bb5 Bd7")),
        Opening("A04", "Zukertort", PieceColor.WHITE, l("Nf3 Nf6 g3 g6 Bg2 Bg7 O-O O-O d3 d6")),
        // Gambits & fun
        Opening("C21", "Danish Gambit", PieceColor.WHITE, l("e4 e5 d4 exd4 c3 dxc3 Bc4 cxb2 Bxb2")),
        Opening("C44", "Göring Gambit", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 d4 exd4 c3 dxc3 Bc4 cxb2 Bxb2")),
        Opening("D08", "Albin Countergambit", PieceColor.BLACK, l("d4 d5 c4 e5 dxe5 d4 Nf3 Nc6 g3 Nge7 Bg2 Ng6")),
        Opening("A52", "Budapest Gambit", PieceColor.BLACK, l("d4 Nf6 c4 e5 dxe5 Ng4 Bf4 Nc6 Nf3 Bb4+ Nbd2")),
        Opening("E00", "Catalan", PieceColor.WHITE, l("d4 Nf6 c4 e6 g3 d5 Bg2 Be7 Nf3 O-O O-O")),
        Opening("C41", "Philidor Defense", PieceColor.BLACK, l("e4 e5 Nf3 d6 d4 exd4 Nxd4 Nf6 Nc3 Be7"))
    )

    /** The expected move (UCI) at [ply] of [opening] from the position on [controller], or null if the line is over. */
    fun expectedUci(opening: Opening, controller: ChessBoardController, ply: Int): String? {
        val san = opening.san.getOrNull(ply) ?: return null
        return controller.findMoveBySan(san)?.uci()
    }
}
