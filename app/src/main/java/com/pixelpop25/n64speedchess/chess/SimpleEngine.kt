package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.random.Random

/** One ranked root move from [SimpleEngine]. Scores are from White's point of view. */
class SearchLine(
    val uci: String,
    val scoreCp: Int,
    /** Positive: White mates in N moves; negative: Black mates in N moves; null: no forced mate seen. */
    val mateIn: Int?,
    val pv: List<String>
)

class SearchResult(val lines: List<SearchLine>, val depth: Int, val nodes: Long) {
    val best: SearchLine? get() = lines.firstOrNull()
}

/**
 * Small, dependency-free alpha-beta engine that understands every rule in [ChessBoardController],
 * including all variants. It is the fallback when there is no network / local Stockfish and the
 * only engine used for variants a normal Stockfish cannot play.
 * Strengthened with quiescence, MVV-LVA, killers and history heuristics.
 * At depth 8-10 it reaches strong club / low master level on-device (still far from Stockfish)
 * but remains the only engine that understands every house-rule variant.
 */
object SimpleEngine {
    private const val INF = 1_000_000
    private const val MATE = 100_000
    private const val MAX_PLY = 64

    /** Runs a search on [root], which must be exclusively owned (use [ChessBoardController.copyForSearch]). */
    fun search(
        root: ChessBoardController,
        maxDepth: Int,
        timeMs: Long,
        multiPv: Int = 1,
        shouldStop: () -> Boolean = { false }
    ): SearchResult = Searcher(root, timeMs, shouldStop).run(maxDepth.coerceIn(1, 14), multiPv.coerceIn(1, 8))

    /**
     * Picks a move for engine play at roughly [elo] strength. Weaker levels search shallower and
     * sometimes choose a near-best alternative so the engine plays human-like mistakes.
     */
    fun chooseMove(
        root: ChessBoardController,
        elo: Int,
        timeMs: Long,
        random: Random = Random.Default,
        shouldStop: () -> Boolean = { false }
    ): String? {
        val depth = when {
            elo < 1000 -> 2
            elo < 1400 -> 3
            elo < 1800 -> 4
            elo < 2200 -> 6
            elo < 2600 -> 8
            else -> 10
        }
        val margin = when {
            elo < 1000 -> 260
            elo < 1400 -> 130
            elo < 1800 -> 50
            else -> 0
        }
        val k = if (margin == 0) 1 else 4
        val res = search(root, depth, timeMs, k, shouldStop)
        val lines = res.lines
        if (lines.isEmpty()) return null
        val best = lines[0]
        val sign = if (root.activeColor == PieceColor.WHITE) 1 else -1
        val ownMate = (best.mateIn ?: 0) * sign
        if (margin == 0 || (ownMate > 0 && ownMate <= 2)) return best.uci
        val pool = lines.filter { (best.scoreCp - it.scoreCp) * sign <= margin }
        return pool[random.nextInt(pool.size)].uci
    }

    // ------------------------------------------------------------------------------------------

    private class Abort : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class Searcher(
        val g: ChessBoardController,
        val timeMs: Long,
        val shouldStop: () -> Boolean
    ) {
        private val start = System.nanoTime()
        private var nodes = 0L
        private val pv = Array(MAX_PLY) { arrayOfNulls<Move>(MAX_PLY) }
        private val pvLen = IntArray(MAX_PLY)
        private val killers = Array(MAX_PLY) { arrayOfNulls<Move>(2) }
        private val history = Array(64) { IntArray(64) }

        private fun checkTime() {
            if ((nodes and 255L) == 0L) {
                if (shouldStop() || (System.nanoTime() - start) / 1_000_000 >= timeMs) throw Abort()
            }
        }

        fun run(maxDepth: Int, multiPv: Int): SearchResult {
            var completed: List<ScoredLine> = emptyList()
            var doneDepth = 0
            val rootMoves = g.generateLegal()
            if (rootMoves.isEmpty()) return SearchResult(emptyList(), 0, 0)
            var order: List<Move> = orderMoves(rootMoves, null)
            val k = minOf(multiPv, rootMoves.size)
            try {
                for (depth in 1..maxDepth) {
                    val scored = ArrayList<ScoredLine>()
                    for (m in order) {
                        val alphaRoot = if (scored.size >= k) scored[k - 1].score else -INF
                        val rootSide = g.activeColor
                        val u = g.doMove(m)
                        pvLen[1] = 0
                        val sc = try {
                            if (g.activeColor == rootSide) {
                                negamax(depth - 1, alphaRoot, INF, 1)
                            } else {
                                -negamax(depth - 1, -INF, -alphaRoot, 1)
                            }
                        } finally {
                            g.undoDo(u)
                        }
                        if (sc > alphaRoot || scored.size < k) {
                            val line = ArrayList<Move>()
                            line.add(m)
                            for (i in 0 until pvLen[1]) pv[1][i]?.let { line.add(it) }
                            scored.add(ScoredLine(m, sc, line))
                            scored.sortByDescending { it.score }
                            while (scored.size > k) scored.removeAt(scored.size - 1)
                        }
                    }
                    completed = scored.toList()
                    doneDepth = depth
                    order = orderMoves(rootMoves, completed.firstOrNull()?.move)
                    if (completed.isNotEmpty() && abs(completed[0].score) > MATE - 200 && depth >= 2) break
                }
            } catch (_: Abort) {
                // keep the last fully searched depth
            }
            if (completed.isEmpty()) {
                // Out of time before depth 1 finished: fall back to the best-looking capture / first move
                val m = order.first()
                return SearchResult(listOf(SearchLine(m.uci(), 0, null, listOf(m.uci()))), 0, nodes)
            }
            val whiteSign = if (g.activeColor == PieceColor.WHITE) 1 else -1
            val lines = completed.map { sl ->
                val sc = sl.score
                val mate = if (abs(sc) > MATE - 1000) {
                    val plies = MATE - abs(sc)
                    val moves = (plies + 1) / 2
                    if (sc * whiteSign > 0) moves else -moves
                } else null
                SearchLine(
                    uci = sl.move.uci(),
                    scoreCp = if (mate != null) (if (mate > 0) 10000 else -10000) else sc * whiteSign,
                    mateIn = mate,
                    pv = sl.line.map { it.uci() }
                )
            }
            return SearchResult(lines, doneDepth, nodes)
        }

        private class ScoredLine(val move: Move, val score: Int, val line: List<Move>)

        private fun orderMoves(moves: List<Move>, first: Move?, ply: Int = 0): List<Move> {
            val scored = moves.map { m -> m to moveScore(m, first, ply) }
            return scored.sortedByDescending { it.second }.map { it.first }
        }

        private fun moveScore(m: Move, first: Move?, ply: Int = 0): Int {
            var s = 0
            if (first != null && m.sameAs(first)) s += 1_000_000
            if (m.isCapture) {
                val victim = if (m.isEnPassant) PieceType.PAWN else g.board[m.tr][m.tc]?.type
                val attacker = g.board[m.fr][m.fc]?.type
                s += 10_000 + (victim?.centipawns ?: 0) * 10 - (attacker?.centipawns ?: 0)
            }
            if (m.promo != null) s += 9_000 + m.promo.centipawns
            if (!m.isCapture && m.promo == null && ply in killers.indices) {
                if (killers[ply][0]?.sameAs(m) == true) s += 8_500
                else if (killers[ply][1]?.sameAs(m) == true) s += 8_000
            }
            val from = m.fr * 8 + m.fc
            val to = m.tr * 8 + m.tc
            if (from in 0..63 && to in 0..63) s += history[from][to].coerceIn(0, 7_000)
            return s
        }

        private fun negamax(depth: Int, alphaIn: Int, beta: Int, ply: Int): Int {
            nodes++
            checkTime()
            var alpha = alphaIn
            pvLen[ply] = 0
            val moves = g.generateLegal()
            val res = g.terminalResult(moves)
            if (res != null) {
                val w = res.winner
                return when {
                    w == null -> 0
                    w == g.activeColor -> MATE - ply
                    else -> -(MATE - ply)
                }
            }
            if (depth <= 0) return quiesce(alpha, beta, ply, 0, moves)
            if (ply >= MAX_PLY - 2) return evaluate()

            val ordered = orderMoves(moves, null, ply)
            var best = -INF
            for (m in ordered) {
                val sideToMove = g.activeColor
                val u = g.doMove(m)
                val sc = try {
                    if (g.activeColor == sideToMove) {
                        negamax(depth - 1, alpha, beta, ply + 1)
                    } else {
                        -negamax(depth - 1, -beta, -alpha, ply + 1)
                    }
                } finally {
                    g.undoDo(u)
                }
                if (sc > best) {
                    best = sc
                    if (sc > alpha) {
                        alpha = sc
                        pv[ply][0] = m
                        val childLen = pvLen[ply + 1]
                        for (i in 0 until childLen) pv[ply][i + 1] = pv[ply + 1][i]
                        pvLen[ply] = childLen + 1
                        if (alpha >= beta) {
                            if (!m.isCapture && m.promo == null && ply in killers.indices) {
                                if (killers[ply][0]?.sameAs(m) != true) {
                                    killers[ply][1] = killers[ply][0]
                                    killers[ply][0] = m
                                }
                                val from = m.fr * 8 + m.fc
                                val to = m.tr * 8 + m.tc
                                if (from in 0..63 && to in 0..63) {
                                    history[from][to] = (history[from][to] + depth * depth).coerceAtMost(12_000)
                                }
                            }
                            break
                        }
                    }
                }
            }
            return best
        }

        private fun quiesce(alphaIn: Int, beta: Int, ply: Int, qd: Int, legalIn: List<Move>?): Int {
            nodes++
            checkTime()
            var alpha = alphaIn
            val forced = g.variant == GameVariant.ANTICHESS ||
                g.variant == GameVariant.MANDATORY_CAPTURE ||
                g.variant == GameVariant.FORCE_CAPTURE
            val standPat = evaluate()
            if (!forced) {
                if (standPat >= beta) return standPat
                if (standPat > alpha) alpha = standPat
            }
            if (qd >= 6 || ply >= MAX_PLY - 2) return standPat
            val legal = legalIn ?: g.generateLegal()
            val caps = legal.filter { it.isCapture || it.promo != null }
            if (caps.isEmpty()) return standPat
            var best = if (forced) -INF else standPat
            for (m in orderMoves(caps, null)) {
                val sideToMove = g.activeColor
                val u = g.doMove(m)
                val child = g.generateLegal()
                val res = g.terminalResult(child)
                val childScore = if (res != null) {
                    val w = res.winner
                    when {
                        w == null -> 0
                        w == g.activeColor -> MATE - ply
                        else -> -(MATE - ply)
                    }
                } else null
                val sc = if (childScore != null) {
                    if (g.activeColor == sideToMove) childScore else -childScore
                } else if (g.activeColor == sideToMove) {
                    quiesce(alpha, beta, ply + 1, qd + 1, child)
                } else {
                    -quiesce(-beta, -alpha, ply + 1, qd + 1, child)
                }
                g.undoDo(u)
                if (sc > best) best = sc
                if (sc > alpha) alpha = sc
                if (alpha >= beta) break
            }
            return if (best == -INF) standPat else best
        }

        /** Static evaluation from the side to move's point of view. */
        private fun evaluate(): Int {
            val w = evalWhite(g)
            return if (g.activeColor == PieceColor.WHITE) w else -w
        }
    }

    // ------------------------------------------------------------------ evaluation

    /** Static evaluation in centipawns from White's point of view. */
    fun evalWhite(g: ChessBoardController): Int {
        val b = g.board
        var nonPawn = 0
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c] ?: continue
            if (p.type != PieceType.PAWN && p.type != PieceType.KING) nonPawn += p.type.centipawns
        }
        val endgame = nonPawn < 2600
        var score = 0
        var wBishops = 0
        var bBishops = 0
        var wKing: Sq? = null
        var bKing: Sq? = null
        val anti = g.variant == GameVariant.ANTICHESS
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c] ?: continue
            val white = p.color == PieceColor.WHITE
            val rel = if (white) 7 - r else r // 0 = own back rank
            var value = when (g.variant) {
                GameVariant.ROTATED_SLIDERS -> when (p.type) {
                    PieceType.ROOK -> 330
                    PieceType.BISHOP -> 320
                    PieceType.KNIGHT -> 500
                    else -> p.type.centipawns
                }
                GameVariant.SNIPER_BISHOPS ->
                    if (p.type == PieceType.BISHOP) 500 else p.type.centipawns
                GameVariant.LONG_KNIGHTS ->
                    if (p.type == PieceType.KNIGHT) 450 else p.type.centipawns
                else -> p.type.centipawns
            }
            if (p.type != PieceType.KING && g.variant == GameVariant.FIVE_MOVE_LIFE) {
                value = (value * (1.0 - 0.08 * g.pieceMoveCountAt(r, c))).toInt()
            }
            if (p.type != PieceType.KING && g.variant == GameVariant.IDLE_VANISH) {
                value = (value * (1.0 - 0.1 * g.pieceIdlePliesAt(r, c))).toInt()
            }
            var v = if (p.type == PieceType.KING && anti) 280 else value
            if (!anti) v += pst(p.type, rel, c, endgame)
            if (p.type == PieceType.BISHOP) { if (white) wBishops++ else bBishops++ }
            if (p.type == PieceType.KING) { if (white) wKing = r to c else bKing = r to c }
            score += if (white) v else -v
        }
        if (anti) return -score
        if (wBishops >= 2) score += 30
        if (bBishops >= 2) score -= 30
        when (g.variant) {
            GameVariant.THREE_CHECK -> score += 140 * (g.whiteChecks - g.blackChecks)
            GameVariant.KING_OF_THE_HILL -> {
                wKing?.let { score += hillBonus(it) }
                bKing?.let { score -= hillBonus(it) }
            }
            GameVariant.RACING_KINGS -> {
                wKing?.let { score += 160 * (7 - it.first) }
                bKing?.let { score -= 160 * (7 - it.first) }
            }
            else -> {}
        }
        return score
    }

    private fun hillBonus(k: Sq): Int {
        val d = maxOf(abs(k.first - 3.5), abs(k.second - 3.5)) // 0.5 on the hill, 3.5 in a corner
        return ((3.5 - d) * 45).toInt()
    }

    private fun pst(t: PieceType, rel: Int, c: Int, endgame: Boolean): Int {
        val file = abs(c - 3.5)
        return when (t) {
            PieceType.PAWN -> {
                val adv = rel * 7
                val centre = if (c == 3 || c == 4) 10 else if (c == 2 || c == 5) 4 else 0
                adv + (if (rel in 2..5) centre else 0) + (if (rel >= 5) 25 * (rel - 4) else 0)
            }
            PieceType.KNIGHT -> {
                val rc = abs(rel - 3.5)
                (26 - 11 * maxOf(file, rc)).toInt() - (if (rel == 0) 10 else 0)
            }
            PieceType.BISHOP -> {
                val rc = abs(rel - 3.5)
                (18 - 7 * maxOf(file, rc)).toInt() - (if (rel == 0) 8 else 0)
            }
            PieceType.ROOK -> if (rel == 6) 18 else if (c == 3 || c == 4) 5 else 0
            PieceType.QUEEN -> {
                val rc = abs(rel - 3.5)
                (8 - 3 * maxOf(file, rc)).toInt()
            }
            PieceType.KING -> {
                if (endgame) {
                    val rc = abs(rel - 3.5)
                    (24 - 9 * maxOf(file, rc)).toInt()
                } else {
                    val shelter = if (rel == 0) 18 else if (rel == 1) 0 else -22 * (rel - 1)
                    val castled = if (rel == 0 && (c <= 2 || c >= 6)) 22 else 0
                    shelter + castled
                }
            }
        }
    }
}
