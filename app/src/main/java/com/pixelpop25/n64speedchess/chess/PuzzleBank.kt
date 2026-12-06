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
    /** First-line solution moves (UCI). Used by UI for Hint / Solve. */
    val solutionUci: List<String> get() = accept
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
                if (puzzle.accept.any { it.take(4) == userUci.take(4) }) PuzzleVerdict.Correct(true, null) else PuzzleVerdict.Wrong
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
        val res = SimpleEngine.search(current.copyForSearch(), movesLeft * 2 - 1, 8000)
        return res.best?.uci
    }
}

object PuzzleBank {
    val puzzles: List<ChessPuzzle> = listOf(
        // ---- Mate in 1 ----
        ChessPuzzle("m1-01", "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", "Back-rank mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-02", "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "Scholar's mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-03", "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", "Fool's mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-04", "7k/6pp/8/8/8/8/6PP/R6K w - - 0 1", "Rook on the back rank", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-05", "k7/8/1K6/8/8/8/8/7R w - - 0 1", "King and rook mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-06", "6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1", "Smothered mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-07", "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1", "Queen and king mate", PuzzleGoal.MATE, 1),
        ChessPuzzle("m1-08", "6k1/8/6K1/8/8/8/8/1R6 w - - 0 1", "Rook ladder finish", PuzzleGoal.MATE, 1),
        // ---- Mate in 2 ----
        ChessPuzzle("m2-01", "kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1", "Rook sacrifice, then pawn mate", PuzzleGoal.MATE, 2),
        ChessPuzzle("m2-02", "2k5/8/1K6/8/8/8/8/3R4 w - - 0 1", "King and rook mate in two", PuzzleGoal.MATE, 2),
        // ---- Tactics ----
        ChessPuzzle("t-01", "r3k3/8/8/1N6/8/8/P7/4K3 w - - 0 1", "Knight fork wins the rook", PuzzleGoal.WIN_MATERIAL, accept = listOf("b5c7"))
    )

    fun random(): ChessPuzzle = puzzles.random()

    fun next(afterId: String?): ChessPuzzle {
        if (afterId == null) return puzzles.first()
        val idx = puzzles.indexOfFirst { it.id == afterId }
        return puzzles.getOrElse(idx + 1) { puzzles.first() }
    }
}
