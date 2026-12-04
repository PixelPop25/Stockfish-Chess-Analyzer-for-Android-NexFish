package com.pixelpop25.n64speedchess.chess

/**
 * Lightweight puzzle bank — mate-in-1 / mate-in-2 / tactics seeds.
 * Solution is a list of UCI moves (player may be either color).
 * Engine can also verify / solve from the FEN when the bank is exhausted.
 */
data class ChessPuzzle(
    val id: String,
    val fen: String,
    val solutionUci: List<String>,
    val theme: String,
    val playerColor: PieceColor = PieceColor.WHITE
)

object PuzzleBank {
    val puzzles: List<ChessPuzzle> = listOf(
        // Mate in 1
        ChessPuzzle("m1-01", "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", listOf("e1e8"), "Back-rank mate"),
        ChessPuzzle("m1-02", "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", listOf("h5f7"), "Scholar's mate pattern"),
        ChessPuzzle("m1-03", "5rk1/6pp/8/8/8/8/5PPP/4R1K1 w - - 0 1", listOf("e1e8"), "Back-rank"),
        ChessPuzzle("m1-04", "2bqkbnr/2pppppp/8/8/8/8/2PPPPPP/1NBQKBNR w Kk - 0 1", listOf("d1d8"), "Corridor mate"),
        ChessPuzzle("m1-05", "6k1/5ppp/8/8/8/5Q2/5PPP/6K1 w - - 0 1", listOf("f3f7", "f3a8", "f3c6"), "Queen mate threats"),
        ChessPuzzle("m1-06", "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", listOf("d8h4"), "Fool's mate"),
        ChessPuzzle("m1-07", "4k3/8/8/8/8/8/4R3/4K3 w - - 0 1", listOf("e2e8"), "King + rook mate"),
        ChessPuzzle("m1-08", "7k/6pp/8/8/8/8/6PP/R6K w - - 0 1", listOf("a1a8"), "Rook file mate"),
        // Mate in 2
        ChessPuzzle("m2-01", "r1bq2r1/b4pk1/p1pp1p2/1p2pP2/1P2P1PB/3P4/P1PQ4/R3K2R w KQ - 0 1", listOf("h4f6", "d2h6"), "Greek gift style"),
        ChessPuzzle("m2-02", "5rk1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1", listOf("a1a8", "e1e8"), "Double rook lift"),
        ChessPuzzle("m2-03", "6k1/5ppp/8/8/8/4Q3/5PPP/6K1 w - - 0 1", listOf("e3e8", "e3a7"), "Queen infiltration"),
        // Tactics / forks
        ChessPuzzle("t-01", "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 4 4", listOf("f3f7"), "Queen fork on f7"),
        ChessPuzzle("t-02", "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3", listOf("f3e5"), "Knight central capture"),
        ChessPuzzle("t-03", "2kr3r/ppp2ppp/2n5/3q4/3P4/2P2N2/PP3PPP/R2QKB1R w KQ - 0 1", listOf("f3e5", "d1a4"), "Central pressure"),
        ChessPuzzle("t-04", "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 1", listOf("c4f7"), "Bishop sac on f7"),
        ChessPuzzle("t-05", "6k1/ppp2ppp/8/8/8/8/PPP2PPP/3R2K1 w - - 0 1", listOf("d1d8"), "Back rank again"),
        ChessPuzzle("t-06", "r3k2r/ppp2ppp/2n5/3q4/3P4/2P2N2/PP3PPP/R2QKB1R b KQkq - 0 1", listOf("d5e4", "c6d4"), "Central counter"),
        ChessPuzzle("t-07", "8/5pk1/6p1/8/8/6P1/5PK1/4R3 w - - 0 1", listOf("e1e7", "e1a7"), "Rook seventh"),
        ChessPuzzle("t-08", "5k2/5ppp/8/8/8/8/5PPP/2B3K1 w - - 0 1", listOf("c1a3", "c1h6"), "Bishop check"),
        ChessPuzzle("t-09", "r2qkb1r/ppp2ppp/2n1bn2/3pp3/3PP3/2N1BN2/PPP2PPP/R2QKB1R w KQkq - 0 1", listOf("e4d5", "c3d5"), "Central break"),
        ChessPuzzle("t-10", "4r1k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", listOf("e1e8"), "Trade into mate threat")
    )

    fun random(): ChessPuzzle = puzzles.random()

    fun next(afterId: String?): ChessPuzzle {
        if (afterId == null) return puzzles.first()
        val idx = puzzles.indexOfFirst { it.id == afterId }
        return puzzles.getOrElse(idx + 1) { puzzles.first() }
    }
}
