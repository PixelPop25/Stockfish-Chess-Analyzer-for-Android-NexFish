package com.pixelpop25.n64speedchess.chess

/**
 * Classify a played move using engine eval before/after (White-centric cp)
 * and whether it matched the engine's previous best move.
 *
 * Thresholds (approximate Chess.com-style):
 *  - Best / Book: matched best or CPL ≤ 15
 *  - Great: CPL ≤ 30
 *  - Inaccuracy: CPL ≤ 60
 *  - Mistake: CPL ≤ 120
 *  - Blunder: CPL > 120
 *  - Brilliant: matched best AND improved eval by ≥ 80cp (swing)
 */
object MoveClassifier {

    fun classify(
        playedUci: String,
        bestUciBefore: String?,
        evalCpBefore: Int,   // White-centric, position before the move
        evalCpAfter: Int,    // White-centric, position after the move
        mover: PieceColor
    ): Pair<MoveClassification, Int> {
        // Centipawn loss from the mover's perspective
        val cpl = when (mover) {
            PieceColor.WHITE -> (evalCpBefore - evalCpAfter).coerceAtLeast(0)
            PieceColor.BLACK -> (evalCpAfter - evalCpBefore).coerceAtLeast(0)
        }
        val gain = when (mover) {
            PieceColor.WHITE -> evalCpAfter - evalCpBefore
            PieceColor.BLACK -> evalCpBefore - evalCpAfter
        }

        val matchedBest = !bestUciBefore.isNullOrBlank() &&
            normalizeUci(playedUci) == normalizeUci(bestUciBefore)

        val classification = when {
            matchedBest && gain >= 80 -> MoveClassification.BRILLIANT
            matchedBest || cpl <= 15 -> MoveClassification.BEST
            cpl <= 30 -> MoveClassification.GREAT
            cpl <= 60 -> MoveClassification.INACCURACY
            cpl <= 120 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
        return classification to cpl
    }

    private fun normalizeUci(uci: String): String =
        uci.trim().lowercase().take(5) // include promo char if present
}
