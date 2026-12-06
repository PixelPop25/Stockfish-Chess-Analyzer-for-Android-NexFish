package com.pixelpop25.n64speedchess.chess

/** A short main line the player trains by playing [side] while the app answers the other colour. */
data class Opening(
    val eco: String,
    val name: String,
    val side: PieceColor,
    val san: List<String>
) {
    val id: String get() = eco
}

object OpeningBook {
    private fun l(s: String) = s.split(" ").filter { it.isNotBlank() }

    val openings: List<Opening> = listOf(
        Opening("C60", "Ruy Lopez", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O")),
        Opening("B90", "Sicilian Najdorf", PieceColor.BLACK, l("e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e5 Nb3 Be6")),
        Opening("D06", "Queen's Gambit", PieceColor.WHITE, l("d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 Nbd7")),
        Opening("C50", "Italian Game", PieceColor.WHITE, l("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O")),
        Opening("C00", "French Defense", PieceColor.BLACK, l("e4 e6 d4 d5 Nc3 Bb4 e5 c5 a3 Bxc3+ bxc3 Ne7")),
        Opening("B12", "Caro-Kann", PieceColor.BLACK, l("e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6")),
        Opening("E60", "King's Indian", PieceColor.BLACK, l("d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5")),
        Opening("A10", "English Opening", PieceColor.WHITE, l("c4 e5 Nc3 Nf6 Nf3 Nc6 g3 d5 cxd5 Nxd5 Bg2 Nb6")),
        Opening("B01", "Scandinavian", PieceColor.BLACK, l("e4 d5 exd5 Qxd5 Nc3 Qa5 d4 Nf6 Nf3 c6 Bc4 Bf5")),
        Opening("D02", "London System", PieceColor.WHITE, l("d4 d5 Bf4 Nf6 e3 e6 Nf3 c5 c3 Nc6 Nbd2 Bd6"))
    )

    /** The expected move (UCI) at [ply] of [opening] from the position on [controller], or null if the line is over. */
    fun expectedUci(opening: Opening, controller: ChessBoardController, ply: Int): String? {
        val san = opening.san.getOrNull(ply) ?: return null
        return controller.findMoveBySan(san)?.uci()
    }
}
