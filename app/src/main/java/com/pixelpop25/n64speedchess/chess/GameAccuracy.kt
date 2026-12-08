package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * End-of-game accuracy from reviewed [MoveRecord]s.
 * CPL is derived from [MoveRecord.evalBeforeCp] / [MoveRecord.evalAfterCp]
 * (White-POV evals) and the side that moved — there is no [MoveRecord.evalCp].
 */
object GameAccuracy {

    data class SideReport(
        val accuracyPercent: Double,
        val acpl: Int,
        val label: String,
        val counts: Map<MoveClassification, Int>
    )

    data class GameReport(
        val white: SideReport,
        val black: SideReport,
        val moves: List<MoveRecord>
    )

    /** Centipawn loss for the side that just moved (always ≥ 0). */
    fun cplFor(m: MoveRecord): Int {
        // eval* are from White's POV. Loss for the mover is how much *their* eval got worse.
        val before = m.evalBeforeCp
        val after = m.evalAfterCp
        val loss = when (m.color) {
            PieceColor.WHITE -> before - after   // white wants higher scores
            PieceColor.BLACK -> after - before   // black wants lower (more negative) scores
        }
        return max(0, loss)
    }

    fun classifyCpl(cpl: Int, isSacrifice: Boolean = false): MoveClassification {
        if (isSacrifice && cpl <= 20) return MoveClassification.BRILLIANT
        return when {
            cpl <= 10 -> MoveClassification.BEST
            cpl <= 25 -> MoveClassification.EXCELLENT
            cpl <= 50 -> MoveClassification.GOOD
            cpl <= 90 -> MoveClassification.INACCURACY
            cpl <= 180 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
    }

    /** Badge-worthy only — ordinary BEST/EXCELLENT/GOOD stay quiet on the board. */
    fun badgeOrNull(c: MoveClassification): MoveClassification? = when (c) {
        MoveClassification.BRILLIANT,
        MoveClassification.GREAT,
        MoveClassification.INACCURACY,
        MoveClassification.MISTAKE,
        MoveClassification.BLUNDER -> c
        MoveClassification.BEST,
        MoveClassification.EXCELLENT,
        MoveClassification.GOOD -> null
    }

    fun report(moves: List<MoveRecord>): GameReport {
        fun side(color: PieceColor): SideReport {
            val sideMoves = moves.filter { it.color == color }
            val cpls = sideMoves.map { cplFor(it) }
            val acpl = if (cpls.isEmpty()) 0 else (cpls.average()).roundToInt()
            val accuracy = Accuracy.fromAverageCpl(cpls.map { it.toDouble() }.let {
                if (it.isEmpty()) 0.0 else it.average()
            })
            val counts = linkedMapOf<MoveClassification, Int>()
            for (c in MoveClassification.entries) counts[c] = 0
            for (m in sideMoves) {
                val c = m.classification
                counts[c] = (counts[c] ?: 0) + 1
            }
            return SideReport(
                accuracyPercent = accuracy,
                acpl = acpl,
                label = Accuracy.labelForAcpl(acpl),
                counts = counts
            )
        }
        return GameReport(white = side(PieceColor.WHITE), black = side(PieceColor.BLACK), moves = moves)
    }

    /** Aggregate ACPL + accuracy% without needing full MoveRecord list. */
    fun fromCplLists(whiteCpls: List<Int>, blackCpls: List<Int>): Pair<SideReport, SideReport> {
        fun one(cpls: List<Int>): SideReport {
            val acpl = if (cpls.isEmpty()) 0 else cpls.average().roundToInt()
            return SideReport(
                accuracyPercent = Accuracy.fromAverageCpl(if (cpls.isEmpty()) 0.0 else cpls.average().toDouble()),
                acpl = acpl,
                label = Accuracy.labelForAcpl(acpl),
                counts = emptyMap()
            )
        }
        return one(whiteCpls) to one(blackCpls)
    }
}
