package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs

/**
 * Single source of truth for move quality labels (Chess.com / Lichess style).
 *
 * Uses mover-POV centipawn loss plus "was it the engine's best move?".
 * Brilliant is rare: best move + genuine sacrifice / big swing, not eval noise.
 */
object MoveClassifier {

    fun classify(
        playedUci: String,
        bestUciBefore: String?,
        evalCpBefore: Int,   // White-centric
        evalCpAfter: Int,    // White-centric
        mover: PieceColor,
        /** Optional: second-best score before the move (White-POV). Used for GREAT. */
        secondBestCpBefore: Int? = null,
        /** True if the move gave up material that is not trivially regained. */
        isSacrifice: Boolean = false,
        /** Optional mover-side win-percent loss from a full before/after review. */
        winPercentLoss: Double? = null
    ): Pair<MoveClassification, Int> {
        val cpl = when (mover) {
            PieceColor.WHITE -> (evalCpBefore - evalCpAfter).coerceAtLeast(0)
            PieceColor.BLACK -> (evalCpAfter - evalCpBefore).coerceAtLeast(0)
        }
        val gain = when (mover) {
            PieceColor.WHITE -> evalCpAfter - evalCpBefore
            PieceColor.BLACK -> evalCpBefore - evalCpAfter
        }
        val matchedBest = !bestUciBefore.isNullOrBlank() &&
            normalizeUci(playedUci) == normalizeUci(bestUciBefore!!)

        // Only-move margin: best was clearly better than second best
        val onlyMove = secondBestCpBefore != null && matchedBest && run {
            val bestMover = if (mover == PieceColor.WHITE) evalCpBefore else -evalCpBefore
            val secondMover = if (mover == PieceColor.WHITE) secondBestCpBefore else -secondBestCpBefore
            bestMover - secondMover >= 150 // ≥1.5 pawns better than runner-up
        }

        val classification = when {
            // Brilliant: rare. Best (or only) move that is a real sacrifice or huge forced swing.
            matchedBest && isSacrifice && cpl <= 30 && gain >= 0 ->
                MoveClassification.BRILLIANT
            matchedBest && isSacrifice && gain >= 50 ->
                MoveClassification.BRILLIANT
            matchedBest && onlyMove && gain >= 40 ->
                MoveClassification.BRILLIANT

            // Great: best move and clearly the only good one
            matchedBest && onlyMove ->
                MoveClassification.GREAT
            matchedBest && cpl == 0 && gain >= 30 ->
                MoveClassification.GREAT

            matchedBest ->
                MoveClassification.BEST
            winPercentLoss != null -> when {
                winPercentLoss <= 0.5 -> MoveClassification.EXCELLENT
                winPercentLoss <= 2.0 -> MoveClassification.GOOD
                winPercentLoss <= 5.0 -> MoveClassification.INACCURACY
                winPercentLoss <= 10.0 -> MoveClassification.MISTAKE
                else -> MoveClassification.BLUNDER
            }
            cpl <= 10 -> MoveClassification.BEST
            cpl <= 25 -> MoveClassification.EXCELLENT
            cpl <= 50 -> MoveClassification.GOOD
            cpl <= 90 -> MoveClassification.INACCURACY
            cpl <= 180 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
        return classification to cpl
    }

    /** Badge-worthy only — ordinary BEST/EXCELLENT/GOOD stay quiet on the board. */
    fun badgeOrNull(c: MoveClassification): MoveClassification? = when (c) {
        MoveClassification.BRILLIANT,
        MoveClassification.GREAT,
        MoveClassification.INACCURACY,
        MoveClassification.MISTAKE,
        MoveClassification.BLUNDER -> c
        else -> null
    }

    fun matchesUci(first: String?, second: String?): Boolean =
        !first.isNullOrBlank() && !second.isNullOrBlank() &&
            normalizeUci(first) == normalizeUci(second)

    private fun normalizeUci(uci: String): String =
        uci.trim().lowercase().let { if (it.length >= 5) it.take(5) else it.take(4) }
}
