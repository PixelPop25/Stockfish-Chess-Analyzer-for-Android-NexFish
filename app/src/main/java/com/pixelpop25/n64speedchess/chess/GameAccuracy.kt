package com.pixelpop25.n64speedchess.chess

/** End-of-game accuracy summary for one side. Evaluations are White-centric centipawns. */
data class AccuracyReport(
    val side: PieceColor,
    val movesPlayed: Int,
    val averageCpl: Double,
    val accuracyPercent: Double,
    val brilliant: Int,
    val great: Int,
    val best: Int,
    val inaccuracy: Int,
    val mistake: Int,
    val blunder: Int,
    val summary: String
)

/**
 * Derives centipawn loss from each move's before/after evaluations. A positive CPL always means
 * the player made the position worse, regardless of which colour moved. Since old records do not
 * carry an explicit CPL field, classifications provide a conservative fallback when the evals
 * are identical/defaulted.
 */
object GameAccuracy {
    fun reportFor(side: PieceColor, moves: List<MoveRecord>): AccuracyReport {
        val sideMoves = moves.filter { it.color == side }
        if (sideMoves.isEmpty()) return AccuracyReport(
            side, 0, 0.0, 100.0, 0, 0, 0, 0, 0, 0,
            "No moves recorded for ${side.name.lowercase()}."
        )

        var brilliant = 0
        var great = 0
        var best = 0
        var inaccuracy = 0
        var mistake = 0
        var blunder = 0
        var cplSum = 0.0

        for (move in sideMoves) {
            when (move.classification) {
                MoveClassification.BRILLIANT -> brilliant++
                MoveClassification.GREAT -> great++
                MoveClassification.BEST,
                MoveClassification.EXCELLENT,
                MoveClassification.GOOD -> best++
                MoveClassification.INACCURACY -> inaccuracy++
                MoveClassification.MISTAKE -> mistake++
                MoveClassification.BLUNDER -> blunder++
            }

            val measuredCpl = when (side) {
                PieceColor.WHITE -> (move.evalBeforeCp - move.evalAfterCp).coerceAtLeast(0)
                PieceColor.BLACK -> (move.evalAfterCp - move.evalBeforeCp).coerceAtLeast(0)
            }
            val cpl = if (measuredCpl > 0) measuredCpl.toDouble() else when (move.classification) {
                MoveClassification.INACCURACY -> 40.0
                MoveClassification.MISTAKE -> 90.0
                MoveClassification.BLUNDER -> 180.0
                else -> 0.0
            }
            cplSum += cpl
        }

        val acpl = cplSum / sideMoves.size
        // Smooth, bounded score: zero loss is 100%, and accuracy falls progressively with CPL.
        val accuracy = (100.0 * kotlin.math.exp(-0.0035 * acpl)).coerceIn(0.0, 100.0)
        val label = when {
            accuracy >= 95 -> "Elite precision"
            accuracy >= 85 -> "Strong play"
            accuracy >= 70 -> "Solid"
            accuracy >= 55 -> "Inconsistent"
            else -> "Rough game — review blunders"
        }
        val sideName = side.name.lowercase().replaceFirstChar { it.uppercase() }
        return AccuracyReport(
            side, sideMoves.size, acpl, accuracy, brilliant, great, best, inaccuracy, mistake, blunder,
            "$sideName: ${"%.1f".format(accuracy)}% · ACPL ${"%.0f".format(acpl)} · $label"
        )
    }

    fun bothSides(moves: List<MoveRecord>): Pair<AccuracyReport, AccuracyReport> =
        reportFor(PieceColor.WHITE, moves) to reportFor(PieceColor.BLACK, moves)
}
