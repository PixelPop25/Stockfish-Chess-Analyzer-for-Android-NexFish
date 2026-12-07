package com.pixelpop25.n64speedchess.chess

/** What the player has to achieve. */
enum class PuzzleGoal { MATE, WIN_MATERIAL }

data class ChessPuzzle(
    val id: String,
    val fen: String,
    val theme: String,
    val goal: PuzzleGoal,
    val mateIn: Int = 1,
    val accept: List<String> = emptyList()
) {
    val playerColor: PieceColor
        get() = if (fen.split(" ").getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
}

sealed class PuzzleVerdict {
    class Correct(val solved: Boolean, val reply: String?) : PuzzleVerdict()
    object Wrong : PuzzleVerdict()
}

object PuzzleChecker {
    fun judge(puzzle: ChessPuzzle, after: ChessBoardController, userUci: String, movesLeft: Int): PuzzleVerdict {
        return when (puzzle.goal) {
            PuzzleGoal.WIN_MATERIAL ->
                if (puzzle.accept.any { it.take(4).equals(userUci.take(4), ignoreCase = true) })
                    PuzzleVerdict.Correct(true, null) else PuzzleVerdict.Wrong
            PuzzleGoal.MATE -> {
                val end = after.terminalResult(after.generateLegal())
                if (end?.kind == GameResult.Kind.CHECKMATE) return PuzzleVerdict.Correct(true, null)
                if (movesLeft <= 1 || end != null) return PuzzleVerdict.Wrong
                val need = movesLeft - 1
                val res = SimpleEngine.search(after.copyForSearch(), need * 2, 6000)
                val best = res.best ?: return PuzzleVerdict.Wrong
                val mate = best.mateIn ?: return PuzzleVerdict.Wrong
                val moverIsWhite = after.activeColor == PieceColor.BLACK
                val good = if (moverIsWhite) mate in 1..need else mate in -need..-1
                if (good) PuzzleVerdict.Correct(false, best.uci) else PuzzleVerdict.Wrong
            }
        }
    }
    fun solution(puzzle: ChessPuzzle, current: ChessBoardController, movesLeft: Int): String? {
        if (puzzle.goal == PuzzleGoal.WIN_MATERIAL) return puzzle.accept.firstOrNull { current.isLegalUci(it) }
        if (puzzle.accept.isNotEmpty()) {
            val a = puzzle.accept.firstOrNull { current.isLegalUci(it) }
            if (a != null) return a
        }
        return SimpleEngine.search(current.copyForSearch(), movesLeft * 2 - 1, 8000).best?.uci
    }
}

object PuzzleBank {
    val puzzles: List<ChessPuzzle> = listOf(
        ChessPuzzle("m1-01", "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Mate in 1 · Back rank", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-02", "7k/6pp/8/8/8/8/6PP/R6K w - - 0 1", "Mate in 1 · a-file", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-03", "6k1/6pp/8/8/8/8/6PP/2R3K1 w - - 0 1", "Mate in 1 · c-file", PuzzleGoal.MATE, 1, listOf("c1c8")),
        ChessPuzzle("m1-04", "5k2/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Mate in 1 · d-file", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-05", "r5k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Mate in 1 · Open e", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-06", "6k1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1", "Mate in 1 · Doubled", PuzzleGoal.MATE, 1, listOf("a1a8", "e1e8")),
        ChessPuzzle("m1-07", "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1", "Mate in 1 · Queen", PuzzleGoal.MATE, 1, listOf("f7f8", "f7g7", "f7h7")),
        ChessPuzzle("m1-08", "6k1/8/6K1/8/8/8/8/1R6 w - - 0 1", "Mate in 1 · Rook", PuzzleGoal.MATE, 1, listOf("b1b8")),
        ChessPuzzle("m1-09", "5k2/8/5K2/8/8/8/8/5Q2 w - - 0 1", "Mate in 1 · Queen close", PuzzleGoal.MATE, 1, listOf("f1f7", "f1a6", "f1f8", "f1h3")),
        ChessPuzzle("m1-10", "7k/6pp/8/8/8/8/6PP/3Q2K1 w - - 0 1", "Mate in 1 · Queen BR", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-11", "k7/8/1K6/8/8/8/8/7R w - - 0 1", "Mate in 1 · Edge", PuzzleGoal.MATE, 1, listOf("h1a1", "h1h8")),
        ChessPuzzle("m1-12", "4k3/8/4K3/8/8/8/8/4R3 w - - 0 1", "Mate in 1 · Opposition", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-13", "6k1/5p1p/6p1/8/8/5Q2/5PPP/6K1 w - - 0 1", "Mate in 1 · Entry", PuzzleGoal.MATE, 1, listOf("f3f7", "f3c6", "f3a8")),
        ChessPuzzle("m1-14", "2k5/1pp5/8/8/8/8/8/R3K3 w Q - 0 1", "Mate in 1 · Queenside", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-15", "5rk1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "Mate in 1 · a-file 2", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-16", "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Mate in 1 · Trade", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-17", "2r3k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1", "Mate in 1 · Skewer", PuzzleGoal.MATE, 1, listOf("b1b8")),
        ChessPuzzle("m1-18", "6k1/4Rppp/8/8/8/8/5PPP/6K1 w - - 0 1", "Mate in 1 · 7th", PuzzleGoal.MATE, 1, listOf("e7e8")),
        ChessPuzzle("m1-19", "5k2/4Rppp/8/8/8/8/5PPP/6K1 w - - 0 1", "Mate in 1 · 7th 2", PuzzleGoal.MATE, 1, listOf("e7e8")),
        ChessPuzzle("m1-20", "2k5/8/1K6/8/8/8/8/3R4 w - - 0 1", "Mate in 1 · Box", PuzzleGoal.MATE, 1, listOf("d1d8", "d1c1")),
        ChessPuzzle("m1-21", "kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1", "Mate in 1 · Support", PuzzleGoal.MATE, 1, listOf("a1a8", "a1a7")),
        ChessPuzzle("m1-22", "6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1", "Mate in 1 · Knight", PuzzleGoal.MATE, 1, listOf("g5f7", "g5h7")),
        ChessPuzzle("m1-23", "5rk1/pp3ppp/8/8/8/8/PP3PPP/3R2K1 w - - 0 1", "Mate in 1 · d-rook", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-24", "4k3/R7/4K3/8/8/8/8/8 w - - 0 1", "Mate in 1 · a7", PuzzleGoal.MATE, 1, listOf("a7a8", "a7e7")),
        ChessPuzzle("m1-25", "6k1/5ppp/8/8/8/4R3/5PPP/6K1 w - - 0 1", "Mate in 1 · Lift", PuzzleGoal.MATE, 1, listOf("e3e8")),
        ChessPuzzle("m1-26", "6k1/5ppp/8/8/4R3/8/5PPP/6K1 w - - 0 1", "Mate in 1 · 4th", PuzzleGoal.MATE, 1, listOf("e4e8")),
        ChessPuzzle("m1-27", "6k1/5ppp/8/4R3/8/8/5PPP/6K1 w - - 0 1", "Mate in 1 · 5th", PuzzleGoal.MATE, 1, listOf("e5e8")),
        ChessPuzzle("m1-28", "6k1/5ppp/4R3/8/8/8/5PPP/6K1 w - - 0 1", "Mate in 1 · 6th", PuzzleGoal.MATE, 1, listOf("e6e8")),
        ChessPuzzle("m1-29", "3k4/8/3K4/8/8/8/8/3R4 w - - 0 1", "Mate in 1 · d-box", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-30", "2k5/8/2K5/8/8/8/8/2R5 w - - 0 1", "Mate in 1 · c-box", PuzzleGoal.MATE, 1, listOf("c1c8")),
        ChessPuzzle("m1-31", "1k6/8/1K6/8/8/8/8/1R6 w - - 0 1", "Mate in 1 · b-box", PuzzleGoal.MATE, 1, listOf("b1b8")),
        ChessPuzzle("m1-32", "k7/8/K7/8/8/8/8/R7 w - - 0 1", "Mate in 1 · a-box", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-33", "5k2/8/5K2/8/8/8/8/5R2 w - - 0 1", "Mate in 1 · f-box", PuzzleGoal.MATE, 1, listOf("f1f8")),
        ChessPuzzle("m1-34", "6k1/8/6K1/8/8/8/8/6R1 w - - 0 1", "Mate in 1 · g-box", PuzzleGoal.MATE, 1, listOf("g1g8")),
        ChessPuzzle("m1-35", "7k/8/7K/8/8/8/8/7R w - - 0 1", "Mate in 1 · h-box", PuzzleGoal.MATE, 1, listOf("h1h8")),
        ChessPuzzle("m1-36", "4k3/8/4K3/8/8/8/8/R7 w - - 0 1", "Mate in 1 · Distant a", PuzzleGoal.MATE, 1, listOf("a1a8", "a1e1")),
        ChessPuzzle("m1-37", "4k3/8/4K3/8/8/8/8/7R w - - 0 1", "Mate in 1 · Distant h", PuzzleGoal.MATE, 1, listOf("h1h8", "h1e1")),
        ChessPuzzle("m1-38", "4k3/8/4K3/8/8/8/4R3/8 w - - 0 1", "Mate in 1 · e2", PuzzleGoal.MATE, 1, listOf("e2e8")),
        ChessPuzzle("m1-39", "6k1/8/5Q2/8/8/8/8/6K1 w - - 0 1", "Mate in 1 · Qf6", PuzzleGoal.MATE, 1, listOf("f6f7", "f6g7", "f6h6", "f6a6")),
        ChessPuzzle("m1-40", "7k/6p1/6Q1/8/8/8/8/6K1 w - - 0 1", "Mate in 1 · Qg6", PuzzleGoal.MATE, 1, listOf("g6g7", "g6h6", "g6h5", "g6f7")),
        ChessPuzzle("t-01", "r3k3/8/8/1N6/8/8/P7/4K3 w - - 0 1", "Fork · Knight", PuzzleGoal.WIN_MATERIAL, 1, listOf("b5c7")),
        ChessPuzzle("t-02", "2r3k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1", "Skewer · Rook", PuzzleGoal.WIN_MATERIAL, 1, listOf("b1b8")),
        ChessPuzzle("t-03", "5rk1/5ppp/8/2B5/8/8/5PPP/5RK1 w - - 0 1", "Pin · Bishop", PuzzleGoal.WIN_MATERIAL, 1, listOf("c5f8")),
        ChessPuzzle("t-04", "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "Attack · Scholar", PuzzleGoal.WIN_MATERIAL, 1, listOf("h5f7")),
        ChessPuzzle("t-05", "6k1/5ppp/8/3q4/8/5Q2/5PPP/6K1 w - - 0 1", "Queen · Dual", PuzzleGoal.WIN_MATERIAL, 1, listOf("f3f7", "f3c6", "f3a8")),
        ChessPuzzle("t-06", "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Trade · Rooks", PuzzleGoal.WIN_MATERIAL, 1, listOf("d1d8")),
        ChessPuzzle("t-07", "r5k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Back rank threat", PuzzleGoal.WIN_MATERIAL, 1, listOf("e1e8")),
        ChessPuzzle("t-08", "2k5/1pp5/8/8/8/8/8/R3K3 w Q - 0 1", "Endgame · Entry", PuzzleGoal.WIN_MATERIAL, 1, listOf("a1a8")),
        ChessPuzzle("t-09", "6k1/6pp/8/8/8/8/6PP/2R3K1 w - - 0 1", "Endgame · Cut", PuzzleGoal.WIN_MATERIAL, 1, listOf("c1c8")),
        ChessPuzzle("t-10", "5k2/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Endgame · File", PuzzleGoal.WIN_MATERIAL, 1, listOf("d1d8")),
        ChessPuzzle("o-01", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "Opening · First move", PuzzleGoal.WIN_MATERIAL, 1, listOf("e2e4", "d2d4", "c2c4", "g1f3")),
        ChessPuzzle("o-02", "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1", "Opening · Reply to e4", PuzzleGoal.WIN_MATERIAL, 1, listOf("e7e5", "c7c5", "e7e6", "c7c6", "d7d5", "g8f6")),
        ChessPuzzle("o-03", "rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR b KQkq - 0 1", "Opening · Reply to d4", PuzzleGoal.WIN_MATERIAL, 1, listOf("d7d5", "g8f6", "e7e6", "c7c5", "f7f5")),
        ChessPuzzle("o-04", "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 0 1", "Opening · After Nf3", PuzzleGoal.WIN_MATERIAL, 1, listOf("b8c6", "g8f6", "d7d6")),
        ChessPuzzle("o-05", "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Opening · After Nc6", PuzzleGoal.WIN_MATERIAL, 1, listOf("f1b5", "d2d4", "b1c3", "f1c4")),
        ChessPuzzle("o-06", "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Opening · Petroff path", PuzzleGoal.WIN_MATERIAL, 1, listOf("f3e5", "d2d4", "b1c3")),
        ChessPuzzle("o-07", "rnbqkbnr/pp1ppppp/8/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 0 1", "Sicilian · Choose", PuzzleGoal.WIN_MATERIAL, 1, listOf("d7d6", "b8c6", "e7e6", "g7g6")),
        ChessPuzzle("o-08", "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1", "Scandinavian", PuzzleGoal.WIN_MATERIAL, 1, listOf("e4d5", "e4e5", "b1c3")),
        ChessPuzzle("o-09", "rnbqkbnr/pppp1ppp/4p3/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1", "French", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "b1c3", "g1f3")),
        ChessPuzzle("o-10", "rnbqkbnr/pp1ppppp/2p5/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1", "Caro-Kann", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "b1c3", "g1f3")),
        ChessPuzzle("o-11", "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 0 1", "Italian · Black", PuzzleGoal.WIN_MATERIAL, 1, listOf("g8f6", "f8c5", "d7d6")),
        ChessPuzzle("o-12", "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 1", "Italian · White", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d3", "d2d4", "e1g1", "b1c3")),
        ChessPuzzle("o-13", "r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 0 1", "Ruy · Black", PuzzleGoal.WIN_MATERIAL, 1, listOf("a7a6", "g8f6", "d7d6", "f8c5")),
        ChessPuzzle("o-14", "r1bqkb1r/1ppp1ppp/p1n2n2/4p3/B3P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 1", "Ruy · Main", PuzzleGoal.WIN_MATERIAL, 1, listOf("e1g1", "d2d3", "c2c3")),
        ChessPuzzle("o-15", "rnbqkb1r/ppp2ppp/4pn2/3p4/2PP4/2N2N2/PP2PPPP/R1BQKB1R w KQkq - 0 1", "QGD", PuzzleGoal.WIN_MATERIAL, 1, listOf("c1g5", "e2e3", "c4d5")),
        ChessPuzzle("m1-41", "r6k/6pp/8/8/8/8/6PP/4R1K1 w - - 0 1", "Mate in 1 · BR open", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-42", "5r1k/6pp/8/8/8/8/6PP/4R1K1 w - - 0 1", "Mate in 1 · Deflected", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-43", "6k1/5p2/6p1/7p/8/5Q2/5PPP/6K1 w - - 0 1", "Mate in 1 · Holes", PuzzleGoal.MATE, 1, listOf("f3f7", "f3a8", "f3c6")),
        ChessPuzzle("m1-44", "5k2/8/4Q3/8/8/8/8/5K2 w - - 0 1", "Mate in 1 · Qe6", PuzzleGoal.MATE, 1, listOf("e6e7", "e6f7", "e6f5", "e6e8")),
        ChessPuzzle("m1-45", "8/5k2/8/5Q2/8/8/8/5K2 w - - 0 1", "Mate in 1 · Qf5", PuzzleGoal.MATE, 1, listOf("f5f7", "f5f6", "f5e6", "f5g6")),
        ChessPuzzle("m1-46", "8/8/5k2/8/5Q2/8/8/5K2 w - - 0 1", "Mate in 1 · Chase", PuzzleGoal.MATE, 1, listOf("f4f5", "f4f6", "f4e5", "f4g5")),
        ChessPuzzle("m1-47", "6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1", "Mate in 1 · Qd1", PuzzleGoal.MATE, 1, listOf("d1d8", "d1a4", "d1d7")),
        ChessPuzzle("m1-48", "6k1/5ppp/8/8/8/5R2/5PPP/6K1 w - - 0 1", "Mate in 1 · Rf3", PuzzleGoal.MATE, 1, listOf("f3f8", "f3a3")),
        ChessPuzzle("m1-49", "6k1/5ppp/8/8/5R2/8/5PPP/6K1 w - - 0 1", "Mate in 1 · Rf4", PuzzleGoal.MATE, 1, listOf("f4f8")),
        ChessPuzzle("m1-50", "6k1/5ppp/8/5R2/8/8/5PPP/6K1 w - - 0 1", "Mate in 1 · Rf5", PuzzleGoal.MATE, 1, listOf("f5f8")),
        ChessPuzzle("t-11", "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3", "Develop · e4 e5 Nf3 Nf6", PuzzleGoal.WIN_MATERIAL, 1, listOf("f3e5", "d2d4", "b1c3")),
        ChessPuzzle("t-12", "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4", "Italian · Two knights out", PuzzleGoal.WIN_MATERIAL, 1, listOf("c2c3", "d2d3", "e1g1")),
        ChessPuzzle("t-13", "rnbqkbnr/ppp2ppp/8/3pp3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 3", "Center · Capture", PuzzleGoal.WIN_MATERIAL, 1, listOf("e4d5", "f3e5")),
        ChessPuzzle("t-14", "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5", "Italian · Quiet", PuzzleGoal.WIN_MATERIAL, 1, listOf("c2c3", "e1g1", "b1c3")),
        ChessPuzzle("t-15", "rnbqkb1r/ppp2ppp/4pn2/3p4/2PP4/2N2N2/PP2PPPP/R1BQKB1R w KQkq - 0 5", "QGD · Main line", PuzzleGoal.WIN_MATERIAL, 1, listOf("c1g5", "e2e3", "c4d5")),
        ChessPuzzle("t-16", "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7", "Italian · Castled", PuzzleGoal.WIN_MATERIAL, 1, listOf("c1g5", "h2h3", "a2a4")),
        ChessPuzzle("t-17", "rnbq1rk1/pp2ppbp/3p1np1/2p5/2PPP3/2N2N2/PP2BPPP/R1BQK2R w KQ - 0 7", "KID · Classical", PuzzleGoal.WIN_MATERIAL, 1, listOf("e1g1", "d4d5", "c1e3")),
        ChessPuzzle("t-18", "r1bqkbnr/pp1ppppp/2n5/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Sicilian · Nc6", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "b1c3", "f1b5")),
        ChessPuzzle("t-19", "rnbqkbnr/pp2pppp/3p4/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Sicilian · d6", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "b1c3", "c2c3")),
        ChessPuzzle("t-20", "rnbqkbnr/pp1p1ppp/4p3/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Sicilian · e6", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "b1c3", "c2c3")),
        ChessPuzzle("t-21", "rnbqkbnr/pp1ppp1p/6p1/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Sicilian · g6", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "c2c3", "b1c3")),
        ChessPuzzle("t-22", "rnbqkbnr/ppp2ppp/3p4/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Philidor", PuzzleGoal.WIN_MATERIAL, 1, listOf("d2d4", "f1c4", "b1c3")),
        ChessPuzzle("t-23", "rnbqkbnr/pppp2pp/8/4pp2/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", "Latvian-ish", PuzzleGoal.WIN_MATERIAL, 1, listOf("f3e5", "d2d4", "e4f5")),
        ChessPuzzle("t-24", "rnbqkb1r/pppppp1p/5np1/8/2PP4/8/PP2PPPP/RNBQKBNR w KQkq - 0 1", "KID / Grunfeld setup", PuzzleGoal.WIN_MATERIAL, 1, listOf("b1c3", "g1f3", "g2g3")),
        ChessPuzzle("t-25", "rnbqkbnr/pp2pppp/2p5/3p4/3PP3/8/PPP2PPP/RNBQKBNR w KQkq - 0 1", "Caro after d4", PuzzleGoal.WIN_MATERIAL, 1, listOf("e4e5", "e4d5", "b1c3")),
        ChessPuzzle("t-26", "rnbqkbnr/ppp2ppp/4p3/3p4/3PP3/8/PPP2PPP/RNBQKBNR w KQkq - 0 1", "French after d4", PuzzleGoal.WIN_MATERIAL, 1, listOf("e4e5", "e4d5", "b1c3", "b1d2")),
        ChessPuzzle("t-27", "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5", "Italian · Develop", PuzzleGoal.WIN_MATERIAL, 1, listOf("c2c3", "e1g1", "b1c3")),
        ChessPuzzle("t-28", "rnbqk2r/ppp1bppp/4pn2/3p2B1/2PP4/2N2N2/PP2PPPP/R2QKB1R w KQkq - 0 6", "QGD · Pin", PuzzleGoal.WIN_MATERIAL, 1, listOf("e2e3", "c4d5", "d1c2")),
        ChessPuzzle("t-29", "r1bqkb1r/1ppp1ppp/p1n2n2/4p3/B3P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 5", "Ruy · a6 Nf6", PuzzleGoal.WIN_MATERIAL, 1, listOf("e1g1", "d2d3", "c2c3")),
        ChessPuzzle("t-30", "rnbq1rk1/ppp1ppbp/3p1np1/8/2PPP3/2N2N2/PP3PPP/R1BQKB1R w KQ - 0 1", "KID · Castle", PuzzleGoal.WIN_MATERIAL, 1, listOf("f1e2", "c1e3", "e1g1")),
    )

    fun random(): ChessPuzzle = puzzles.random()
    fun next(afterId: String?): ChessPuzzle {
        if (afterId == null) return puzzles.first()
        val idx = puzzles.indexOfFirst { it.id == afterId }
        return puzzles.getOrElse(idx + 1) { puzzles.first() }
    }
    fun byTier(tier: String): List<ChessPuzzle> = when (tier.lowercase()) {
        "beginner" -> puzzles.filter { it.theme.contains("Mate in 1", true) }
        "intermediate" -> puzzles.filter { it.theme.contains("Mate in 2", true) || it.theme.contains("Fork", true) || it.theme.contains("Skewer", true) || it.theme.contains("Pin", true) }
        else -> puzzles
    }
}
