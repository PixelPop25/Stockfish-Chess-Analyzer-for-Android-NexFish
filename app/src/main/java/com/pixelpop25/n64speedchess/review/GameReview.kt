package com.pixelpop25.n64speedchess.review

import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.engine.EngineEval
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Game review maths: win probability, per-move accuracy, move classification and per-player game
 * accuracy. The formulas follow the open Lichess accuracy model (win% from centipawns, exponential
 * accuracy per move, volatility-weighted + harmonic mean per player).
 */
object Accuracy {

    /** White's winning chance 0..100 from a White-POV evaluation. */
    fun winPercent(cp: Int, mate: Int? = null): Double {
        if (mate != null) {
            return when {
                mate > 0 -> 100.0
                mate < 0 -> 0.0
                else -> if (cp >= 0) 100.0 else 0.0
            }
        }
        val c = cp.coerceIn(-1000, 1000)
        return 50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * c)) - 1.0)
    }

    /** Accuracy 0..100 of one move given the mover's win% before and after it. */
    fun moveAccuracy(winBefore: Double, winAfter: Double): Double {
        val drop = (winBefore - winAfter).coerceAtLeast(0.0)
        val raw = 103.1668100711649 * exp(-0.04354415386753951 * drop) - 3.166924740191411 + 1.0
        return raw.coerceIn(0.0, 100.0)
    }

    /** Lichess-style blend of volatility-weighted mean and harmonic mean. */
    fun gameAccuracy(accuracies: List<Double>, weights: List<Double>): Double {
        if (accuracies.isEmpty()) return 100.0
        var wsum = 0.0
        var asum = 0.0
        for (i in accuracies.indices) {
            val w = weights.getOrElse(i) { 1.0 }
            wsum += w
            asum += accuracies[i] * w
        }
        val weighted = if (wsum > 0) asum / wsum else accuracies.average()
        val harmonic = accuracies.size / accuracies.sumOf { 1.0 / it.coerceAtLeast(1.0) }
        return ((weighted + harmonic) / 2.0).coerceIn(0.0, 100.0)
    }

    /** Volatility weight for each move, from the White win% curve of the whole game. */
    fun volatilityWeights(whiteWin: List<Double>, moveCount: Int): List<Double> {
        if (whiteWin.size < 2) return List(moveCount) { 1.0 }
        val windowSize = (whiteWin.size / 10).coerceIn(2, 8)
        val windows = ArrayList<List<Double>>()
        if (whiteWin.size >= windowSize) {
            for (i in 0..(whiteWin.size - windowSize)) windows.add(whiteWin.subList(i, i + windowSize))
        } else windows.add(whiteWin)
        val padded = ArrayList<List<Double>>()
        repeat((windowSize - 2).coerceAtLeast(0)) { padded.add(windows.first()) }
        padded.addAll(windows)
        return List(moveCount) { i ->
            val w = padded.getOrElse(i) { padded.last() }
            val mean = w.average()
            val sd = sqrt(w.sumOf { (it - mean) * (it - mean) } / w.size)
            sd.coerceIn(0.5, 12.0)
        }
    }
}

class GameReviewResult(
    val moves: List<MoveRecord>,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val whiteAcpl: Int,
    val blackAcpl: Int,
    /** White-POV centipawns (clamped to ±1000) for each position 0..n, for the eval graph. */
    val evalGraph: List<Int>,
    val variant: GameVariant
) {
    fun accuracy(color: PieceColor) = if (color == PieceColor.WHITE) whiteAccuracy else blackAccuracy
    fun acpl(color: PieceColor) = if (color == PieceColor.WHITE) whiteAcpl else blackAcpl
    fun count(color: PieceColor, c: MoveClassification): Int = moves.count { it.color == color && it.classification == c }

    fun coachSummary(color: PieceColor): List<String> {
        val sideMoves = moves.filter { it.color == color }
        val errors = sideMoves
            .filter {
                it.classification == MoveClassification.INACCURACY ||
                    it.classification == MoveClassification.MISTAKE ||
                    it.classification == MoveClassification.BLUNDER
            }
            .sortedByDescending { it.winPercentLoss }
        val strongMoves = sideMoves.count {
            it.classification == MoveClassification.BRILLIANT ||
                it.classification == MoveClassification.GREAT ||
                it.classification == MoveClassification.BEST ||
                it.classification == MoveClassification.EXCELLENT ||
                it.classification == MoveClassification.GOOD
        }
        if (errors.isEmpty()) {
            return listOf(
                if (strongMoves > 0) {
                    "No major mistakes. You found $strongMoves strong moves."
                } else {
                    "No major evaluation swings stood out in this game."
                }
            )
        }

        val focus = when {
            errors.any { it.classification == MoveClassification.BLUNDER } ->
                "Before committing, check for hanging pieces and forcing replies."
            errors.any { it.classification == MoveClassification.MISTAKE } ->
                "Compare a few candidate moves before committing."
            else -> "Look for a more active or safer continuation in the critical positions."
        }
        return buildList {
            add(focus)
            errors.take(2).forEach { move ->
                val best = move.bestUci?.takeIf { it.isNotBlank() }?.let { " Engine preferred $it." }.orEmpty()
                add("Move ${move.moveNumber} ${move.san}: ${move.classification.label}.$best")
            }
            if (strongMoves > 0) add("You also found $strongMoves strong moves.")
        }
    }
}

object GameReviewer {

    private const val CLAMP = 1000

    private fun moverWin(e: EngineEval, moverWhite: Boolean): Double {
        val w = Accuracy.winPercent(e.scoreCp, e.mateIn)
        return if (moverWhite) w else 100.0 - w
    }

    private fun lineWin(cp: Int, mate: Int?, moverWhite: Boolean): Double {
        val w = Accuracy.winPercent(cp, mate)
        return if (moverWhite) w else 100.0 - w
    }

    private fun material(c: ChessBoardController, color: PieceColor): Int {
        var mine = 0
        var theirs = 0
        for (r in 0..7) for (col in 0..7) {
            val p = c.board[r][col] ?: continue
            if (p.type == PieceType.KING) continue
            if (p.color == color) mine += p.type.centipawns else theirs += p.type.centipawns
        }
        return mine - theirs
    }

    /**
     * @param fens position before each move followed by the final position (size = moves + 1)
     * @param evals engine evaluation of each of those positions (same size)
     */
    fun review(
        variant: GameVariant,
        fens: List<String>,
        ucis: List<String>,
        sans: List<String>,
        evals: List<EngineEval>
    ): GameReviewResult {
        require(fens.size == ucis.size + 1 && evals.size == fens.size) { "review inputs out of sync" }
        val n = ucis.size
        val records = ArrayList<MoveRecord>(n)
        val accW = ArrayList<Double>()
        val accB = ArrayList<Double>()
        val wtsAll = Accuracy.volatilityWeights(evals.map { Accuracy.winPercent(it.scoreCp, it.mateIn) }, n)
        val wW = ArrayList<Double>()
        val wB = ArrayList<Double>()
        var cplW = 0L; var cntW = 0
        var cplB = 0L; var cntB = 0

        val probe = ChessBoardController(variant, autoInit = false)

        for (i in 0 until n) {
            val beforeFen = fens[i].split(Regex("\\s+"))
            val moverWhite = beforeFen.getOrNull(1) != "b"
            val color = if (moverWhite) PieceColor.WHITE else PieceColor.BLACK
            val before = evals[i]
            val after = evals[i + 1]
            val played = ucis[i]
            val best = before.bestMove.ifBlank { null }
            val isBest = MoveClassifier.matchesUci(best, played)

            val winBefore = moverWin(before, moverWhite)
            var winAfter = moverWin(after, moverWhite)
            if (isBest) winAfter = winBefore
            val loss = if (isBest) 0.0 else (winBefore - winAfter).coerceAtLeast(0.0)
            val acc = Accuracy.moveAccuracy(winBefore, winAfter)

            // ----- centipawn loss (clamped), mover POV
            fun moverCp(e: EngineEval): Int {
                val c = if (e.mateIn != null) (if (e.mateIn > 0) CLAMP else if (e.mateIn < 0) -CLAMP else (if (e.scoreCp >= 0) CLAMP else -CLAMP)) else e.scoreCp.coerceIn(-CLAMP, CLAMP)
                return if (moverWhite) c else -c
            }
            val cpl = if (isBest) 0 else (moverCp(before) - moverCp(after)).coerceAtLeast(0)

            // ----- classification (single shared classifier)
            val sacrifice = variant.standardRules && isRealSacrifice(probe, fens[i], played, after, color)
            val (cls, _) = MoveClassifier.classify(
                playedUci = played,
                bestUciBefore = best,
                evalCpBefore = before.scoreCp.coerceIn(-CLAMP, CLAMP),
                evalCpAfter = after.scoreCp.coerceIn(-CLAMP, CLAMP),
                mover = color,
                secondBestCpBefore = before.lines.getOrNull(1)?.scoreCp,
                isSacrifice = sacrifice,
                winPercentLoss = loss
            )

            val ply = i + 1
            val fullMove = beforeFen.getOrNull(5)?.toIntOrNull() ?: (i / 2 + 1)
            val rec = MoveRecord(
                ply = ply,
                moveNumber = fullMove,
                color = color,
                san = sans.getOrElse(i) { played },
                uci = played,
                evalBeforeCp = evals[i].scoreCp.coerceIn(-CLAMP, CLAMP),
                evalAfterCp = evals[i + 1].scoreCp.coerceIn(-CLAMP, CLAMP),
                bestUci = best,
                winPercentLoss = loss,
                accuracy = acc,
                classification = cls
            )
            records.add(rec)
            if (moverWhite) { accW.add(acc); wW.add(wtsAll[i]); cplW += cpl; cntW++ }
            else { accB.add(acc); wB.add(wtsAll[i]); cplB += cpl; cntB++ }
        }

        return GameReviewResult(
            moves = records,
            whiteAccuracy = Accuracy.gameAccuracy(accW, wW),
            blackAccuracy = Accuracy.gameAccuracy(accB, wB),
            whiteAcpl = if (cntW > 0) (cplW / cntW).toInt() else 0,
            blackAcpl = if (cntB > 0) (cplB / cntB).toInt() else 0,
            evalGraph = evals.map { e ->
                if (e.mateIn != null) (if (e.mateIn > 0 || (e.mateIn == 0 && e.scoreCp > 0)) CLAMP else -CLAMP)
                else e.scoreCp.coerceIn(-CLAMP, CLAMP)
            },
            variant = variant
        )
    }

    /**
     * True when [played] leaves the mover at least two pawns down after the engine's expected next
     * few moves (so it is a genuine sacrifice, not an exchange that gets repaid).
     */
    private fun isRealSacrifice(
        probe: ChessBoardController,
        fenBefore: String,
        played: String,
        after: EngineEval,
        mover: PieceColor
    ): Boolean {
        if (!probe.tryLoadFen(fenBefore)) return false
        if (played.length >= 5) return false // promotions are not sacrifices
        val movedType = probe.board.getOrNull(8 - (played[1] - '0'))?.getOrNull(played[0] - 'a')?.type ?: return false
        if (movedType == PieceType.PAWN || movedType == PieceType.KING) return false
        val base = material(probe, mover)
        if (!probe.applyUciMove(played)) return false
        val line = after.pv.take(3)
        for (u in line) if (!probe.applyUciMove(u)) break
        val end = material(probe, mover)
        return end <= base - 200
    }
}
