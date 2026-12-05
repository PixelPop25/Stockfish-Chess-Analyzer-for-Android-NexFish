package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs

/**
 * Simple game-review accuracy from centipawn loss vs engine best.
 * Returns 0..100 percentage for the chosen side.
 */
object Accuracy {
    fun classify(cpl: Int): MoveClassification = when {
        cpl <= 5 -> MoveClassification.BEST
        cpl <= 20 -> MoveClassification.GREAT
        cpl <= 50 -> MoveClassification.INACCURACY
        cpl <= 100 -> MoveClassification.MISTAKE
        else -> MoveClassification.BLUNDER
    }

    /** Approximate Lichess-style accuracy from average CPL. */
    fun fromAverageCpl(avgCpl: Double): Double {
        // Cap and map: 0 cpl ~ 100%, 200+ cpl ~ ~20%
        val x = avgCpl.coerceIn(0.0, 300.0)
        return (100.0 * Math.exp(-0.01 * x)).coerceIn(0.0, 100.0)
    }

    fun sideAverageCpl(losses: List<Int>): Double =
        if (losses.isEmpty()) 0.0 else losses.map { abs(it) }.average()
}
