package com.pixelpop25.n64speedchess.chess

/** What the player has to achieve. */
enum class PuzzleGoal { MATE, WIN_MATERIAL }

/**
 * A puzzle. For [PuzzleGoal.MATE] any move that keeps a forced mate within [mateIn] moves is accepted
 * (checked live with the built-in engine). For [PuzzleGoal.WIN_MATERIAL] the move must be in [accept].
 */
data class ChessPuzzle(
    val id: String,
    val fen: String,
    val theme: String,
    val goal: PuzzleGoal,
    val mateIn: Int = 1,
    val accept: List<String> = emptyList()
) {
    val playerColor: PieceColor get() = if (fen.split(" ").getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
}

sealed class PuzzleVerdict {
    /** [solved] true when the puzzle is finished; otherwise the opponent answers with [reply] and play continues. */
    class Correct(val solved: Boolean, val reply: String?) : PuzzleVerdict()
    object Wrong : PuzzleVerdict()
}

object PuzzleChecker {

    /**
     * Judge a move the player has just made. [after] is the position AFTER the player's move; it may be
     * a [ChessBoardController.copyForSearch] snapshot, so this can run off the UI thread.
     * [movesLeft] is how many mating moves the player had left BEFORE this move.
     */
    fun judge(puzzle: ChessPuzzle, after: ChessBoardController, userUci: String, movesLeft: Int): PuzzleVerdict {
        return when (puzzle.goal) {
            PuzzleGoal.WIN_MATERIAL ->
                if (puzzle.accept.any { it.take(4).equals(userUci.take(4), ignoreCase = true) })
                    PuzzleVerdict.Correct(true, null)
                else PuzzleVerdict.Wrong
            PuzzleGoal.MATE -> {
                val end = after.terminalResult(after.generateLegal())
                if (end?.kind == GameResult.Kind.CHECKMATE) return PuzzleVerdict.Correct(true, null)
                if (movesLeft <= 1 || end != null) return PuzzleVerdict.Wrong
                val need = movesLeft - 1
                val res = SimpleEngine.search(after.copyForSearch(), depth(need), 6000)
                val best = res.best ?: return PuzzleVerdict.Wrong
                val mate = best.mateIn ?: return PuzzleVerdict.Wrong
                val moverIsWhite = after.activeColor == PieceColor.BLACK
                val good = if (moverIsWhite) mate in 1..need else mate in -need..-1
                if (good) PuzzleVerdict.Correct(false, best.uci) else PuzzleVerdict.Wrong
            }
        }
    }

    private fun depth(movesLeft: Int) = movesLeft * 2

    /** The move to show for Hint / Solve. */
    fun solution(puzzle: ChessPuzzle, current: ChessBoardController, movesLeft: Int): String? {
        if (puzzle.goal == PuzzleGoal.WIN_MATERIAL) return puzzle.accept.firstOrNull { current.isLegalUci(it) }
        if (puzzle.accept.isNotEmpty()) {
            val a = puzzle.accept.firstOrNull { current.isLegalUci(it) }
            if (a != null) return a
        }
        val res = SimpleEngine.search(current.copyForSearch(), movesLeft * 2 - 1, 8000)
        return res.best?.uci
    }
}

object PuzzleBank {
    val puzzles: List<ChessPuzzle> = listOf(
        // ---- Mate in 1 (beginner) ----
        ChessPuzzle("m1-01", "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Beginner · Back-rank mate", PuzzleGoal.MATE, 1, listOf("e1e8")),
        ChessPuzzle("m1-02", "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "Beginner · Scholar's mate", PuzzleGoal.MATE, 1, listOf("h5f7")),
        ChessPuzzle("m1-03", "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", "Beginner · Fool's mate", PuzzleGoal.MATE, 1, listOf("d8h4")),
        ChessPuzzle("m1-04", "7k/6pp/8/8/8/8/6PP/R6K w - - 0 1", "Beginner · Rook on the back rank", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-05", "k7/8/1K6/8/8/8/8/7R w - - 0 1", "Beginner · King and rook mate", PuzzleGoal.MATE, 1, listOf("h1a1")),
        ChessPuzzle("m1-06", "6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1", "Beginner · Smothered mate", PuzzleGoal.MATE, 1, listOf("g5f7")),
        ChessPuzzle("m1-07", "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1", "Beginner · Queen and king mate", PuzzleGoal.MATE, 1, listOf("f7f8", "f7g7", "f7h7")),
        ChessPuzzle("m1-08", "6k1/8/6K1/8/8/8/8/1R6 w - - 0 1", "Beginner · Rook ladder finish", PuzzleGoal.MATE, 1, listOf("b1b8")),
        ChessPuzzle("m1-09", "5k2/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Beginner · Back-rank again", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m1-10", "2k5/1pp5/8/8/8/8/8/R3K3 w Q - 0 1", "Beginner · Rook vs king", PuzzleGoal.MATE, 1, listOf("a1a8")),
        ChessPuzzle("m1-11", "6k1/6pp/8/8/8/8/6PP/2R3K1 w - - 0 1", "Beginner · File mate", PuzzleGoal.MATE, 1, listOf("c1c8")),
        ChessPuzzle("m1-12", "r5k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Beginner · Open file mate", PuzzleGoal.MATE, 1, listOf("e1e8")),

        // ---- Mate in 2 (intermediate) ----
        ChessPuzzle("m2-01", "kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1", "Intermediate · Rook sac then pawn", PuzzleGoal.MATE, 2, listOf("a1a7")),
        ChessPuzzle("m2-02", "2k5/8/1K6/8/8/8/8/3R4 w - - 0 1", "Intermediate · Rook mate in two", PuzzleGoal.MATE, 2, listOf("d1d8", "d1c1", "d1a1")),
        ChessPuzzle("m2-03", "5rk1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "Intermediate · Back-rank setup", PuzzleGoal.MATE, 2, listOf("a1a8")),
        ChessPuzzle("m2-04", "6k1/5ppp/8/8/8/5Q2/5PPP/6K1 w - - 0 1", "Intermediate · Queen mating net", PuzzleGoal.MATE, 2, listOf("f3c6", "f3a8", "f3f7")),
        ChessPuzzle("m2-05", "4k3/8/4K3/8/8/8/8/4R3 w - - 0 1", "Intermediate · Opposition mate", PuzzleGoal.MATE, 2, listOf("e1e5", "e1d1", "e1f1")),

        // ---- Tactics / material (intermediate → advanced) ----
        ChessPuzzle("t-01", "r3k3/8/8/1N6/8/8/P7/4K3 w - - 0 1", "Intermediate · Knight fork", PuzzleGoal.WIN_MATERIAL, accept = listOf("b5c7")),
        ChessPuzzle("t-02", "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "Intermediate · Fork the king and rook", PuzzleGoal.WIN_MATERIAL, accept = listOf("f3f7")),
        ChessPuzzle("t-03", "2r3k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1", "Intermediate · Skewer on the rank", PuzzleGoal.WIN_MATERIAL, accept = listOf("b1b8")),
        ChessPuzzle("t-04", "6k1/5ppp/8/3q4/8/5Q2/5PPP/6K1 w - - 0 1", "Intermediate · Queen trade or pin", PuzzleGoal.WIN_MATERIAL, accept = listOf("f3d5", "f3f7")),
        ChessPuzzle("t-05", "r3k2r/ppp2ppp/2n5/3q4/3P4/2N5/PPP2PPP/R2QK2R w KQkq - 0 1", "Advanced · Discovered ideas", PuzzleGoal.WIN_MATERIAL, accept = listOf("c3d5", "c3b5")),
        ChessPuzzle("t-06", "5rk1/5ppp/8/2B5/8/8/5PPP/5RK1 w - - 0 1", "Intermediate · Bishop discovers on rook", PuzzleGoal.WIN_MATERIAL, accept = listOf("c5f8", "c5d6", "c5e7")),
        ChessPuzzle("t-07", "2kr4/ppp2ppp/8/8/8/8/PPP2PPP/2KR4 w - - 0 1", "Intermediate · Open file trade", PuzzleGoal.WIN_MATERIAL, accept = listOf("d1d8")),
        ChessPuzzle("t-08", "6k1/5p1p/6p1/8/8/5Q2/5PPP/6K1 w - - 0 1", "Advanced · Queen infiltration", PuzzleGoal.WIN_MATERIAL, accept = listOf("f3f7", "f3a8", "f3c6")),
        ChessPuzzle("t-09", "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3", "Beginner · Develop with tempo", PuzzleGoal.WIN_MATERIAL, accept = listOf("f3e5")),
        ChessPuzzle("t-10", "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Beginner · Equal trade", PuzzleGoal.WIN_MATERIAL, accept = listOf("d1d8")),

        // ---- More mates ----
        ChessPuzzle("m1-13", "5k2/8/5K2/8/8/8/8/5Q2 w - - 0 1", "Beginner · Queen close mate", PuzzleGoal.MATE, 1, listOf("f1f7", "f1a6", "f1f8")),
        ChessPuzzle("m1-14", "4k3/8/4K3/8/8/8/8/7Q w - - 0 1", "Beginner · Edge mate", PuzzleGoal.MATE, 1, listOf("h1h8", "h1a8", "h1e8")),
        ChessPuzzle("m1-15", "7k/6pp/8/8/8/8/6PP/3Q2K1 w - - 0 1", "Beginner · Queen back rank", PuzzleGoal.MATE, 1, listOf("d1d8")),
        ChessPuzzle("m3-01", "6k1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1", "Advanced · Double rook mate net", PuzzleGoal.MATE, 2, listOf("a1a8", "e1e8")),
        ChessPuzzle("m3-02", "5rk1/pp3ppp/8/8/8/8/PP3PPP/3R2K1 w - - 0 1", "Advanced · Back-rank with lure", PuzzleGoal.MATE, 2, listOf("d1d8"))
    )

    fun random(): ChessPuzzle = puzzles.random()

    fun next(afterId: String?): ChessPuzzle {
        if (afterId == null) return puzzles.first()
        val idx = puzzles.indexOfFirst { it.id == afterId }
        return puzzles.getOrElse(idx + 1) { puzzles.first() }
    }

    fun byTier(tier: String): List<ChessPuzzle> = when (tier.lowercase()) {
        "beginner" -> puzzles.filter { it.theme.contains("Beginner", ignoreCase = true) }
        "intermediate" -> puzzles.filter { it.theme.contains("Intermediate", ignoreCase = true) }
        "advanced" -> puzzles.filter { it.theme.contains("Advanced", ignoreCase = true) }
        else -> puzzles
    }
}
