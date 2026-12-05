package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs

/**
 * Sparse board badges: ordinary best/good moves stay silent.
 * Full ladder including EXCELLENT / GOOD lives in [GameAccuracy.classifyCpl].
 */
object Accuracy {

    /**
     * @param cpl centipawn loss vs engine best (0 = best)
     * @param isBook true if still in opening book line (suppress badges)
     * @param isSacrifice material drop with non-negative eval swing
     */
    fun classify(cpl: Int, isBook: Boolean = false, isSacrifice: Boolean = false): MoveClassification? {
        if (isBook && cpl <= 30) return null
        val full = GameAccuracy.classifyCpl(cpl, isSacrifice)
        return GameAccuracy.badgeOrNull(full)
    }

    fun fromAverageCpl(avgCpl: Double): Double {
        val x = avgCpl.coerceIn(0.0, 300.0)
        return (100.0 * Math.exp(-0.01 * x)).coerceIn(0.0, 100.0)
    }

    fun sideAverageCpl(losses: List<Int>): Double =
        if (losses.isEmpty()) 0.0 else losses.map { abs(it) }.average()

    fun labelForAcpl(acpl: Int): String = when {
        acpl <= 10 -> "Elite precision"
        acpl <= 20 -> "Strong"
        acpl <= 40 -> "Solid"
        acpl <= 60 -> "Inconsistent"
        acpl <= 90 -> "Shaky"
        else -> "Rough"
    }
}
