package com.pixelpop25.n64speedchess.chess

/**
 * End-of-game accuracy report for White or Black.
 * Prefer real centipawn loss stored on MoveRecord.evalCp; fall back to
 * classification bucket estimates when CPL was never written.
 */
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

object GameAccuracy {

    fun reportFor(side: PieceColor, moves: List<MoveRecord>): AccuracyReport {
        val sideMoves = moves.filter { it.color == side }
        if (sideMoves.isEmpty()) {
            return AccuracyReport(
                side = side,
                movesPlayed = 0,
                averageCpl = 0.0,
                accuracyPercent = 100.0,
                brilliant = 0, great = 0, best = 0,
                inaccuracy = 0, mistake = 0, blunder = 0,
                summary = "No moves recorded for ${side.name.lowercase()}."
            )
        }

        var brilliant = 0; var great = 0; var best = 0
        var inaccuracy = 0; var mistake = 0; var blunder = 0
        var cplSum = 0.0

        for (m in sideMoves) {
            when (m.classification) {
                MoveClassification.BRILLIANT -> brilliant++
                MoveClassification.GREAT -> great++
                MoveClassification.BEST, MoveClassification.BOOK -> best++
                MoveClassification.INACCURACY -> inaccuracy++
                MoveClassification.MISTAKE -> mistake++
                MoveClassification.BLUNDER -> blunder++
            }
            cplSum += when {
                m.evalCp > 0 -> m.evalCp.toDouble()
                m.classification == MoveClassification.INACCURACY -> 40.0
                m.classification == MoveClassification.MISTAKE -> 90.0
                m.classification == MoveClassification.BLUNDER -> 180.0
                else -> 0.0
            }
        }

        val acpl = cplSum / sideMoves.size
        val accuracy = (100.0 - acpl * 0.35).coerceIn(0.0, 100.0)

        val label = when {
            accuracy >= 95 -> "Elite precision"
            accuracy >= 85 -> "Strong play"
            accuracy >= 70 -> "Solid"
            accuracy >= 55 -> "Inconsistent"
            else -> "Rough game — review blunders"
        }

        val sideName = side.name.lowercase().replaceFirstChar { it.uppercase() }
        return AccuracyReport(
            side = side,
            movesPlayed = sideMoves.size,
            averageCpl = acpl,
            accuracyPercent = accuracy,
            brilliant = brilliant,
            great = great,
            best = best,
            inaccuracy = inaccuracy,
            mistake = mistake,
            blunder = blunder,
            summary = "$sideName: ${"%.1f".format(accuracy)}% · ACPL ${"%.0f".format(acpl)} · $label"
        )
    }

    fun bothSides(moves: List<MoveRecord>): Pair<AccuracyReport, AccuracyReport> =
        reportFor(PieceColor.WHITE, moves) to reportFor(PieceColor.BLACK, moves)
}
