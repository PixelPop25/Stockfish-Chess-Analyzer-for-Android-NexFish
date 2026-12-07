package com.pixelpop25.n64speedchess.chess

import kotlin.random.Random

/**
 * On-device puzzle generator. Builds tactical positions from seed FENs and lets the
 * built-in engine pick a strong move as the solution. Difficulty scales with [rating].
 */
object PuzzleGenerator {

    private val seeds = listOf(
        // Classic tactics
        "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
        "6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
        "r3k3/8/8/1N6/8/8/P7/4K3 w - - 0 1",
        "2r3k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1",
        "6k1/5ppp/8/3q4/8/5Q2/5PPP/6K1 w - - 0 1",
        "5rk1/5ppp/8/2B5/8/8/5PPP/5RK1 w - - 0 1",
        "7k/6pp/8/8/8/8/6PP/R6K w - - 0 1",
        "6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1",
        "rnbqkb1r/pppp1ppp/5n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3",
        "3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
        "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4",
        "rnbqkbnr/ppp2ppp/8/3pp3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 3",
        "2k5/1pp5/8/8/8/8/8/R3K3 w Q - 0 1",
        "6k1/6pp/8/8/8/8/6PP/2R3K1 w - - 0 1",
        "5k2/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
        "r5k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1",
        "kbK5/pp6/1P6/8/8/8/8/R7 w - - 0 1",
        "2k5/8/1K6/8/8/8/8/3R4 w - - 0 1",
        "5rk1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1",
        "6k1/5ppp/8/8/8/5Q2/5PPP/6K1 w - - 0 1",
        "4k3/8/4K3/8/8/8/8/4R3 w - - 0 1",
        "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1",
        "6k1/8/6K1/8/8/8/8/1R6 w - - 0 1",
        "5k2/8/5K2/8/8/8/8/5Q2 w - - 0 1",
        "4k3/8/4K3/8/8/8/8/7Q w - - 0 1",
        "7k/6pp/8/8/8/8/6PP/3Q2K1 w - - 0 1",
        "6k1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1",
        "5rk1/pp3ppp/8/8/8/8/PP3PPP/3R2K1 w - - 0 1",
        "r3k2r/ppp2ppp/2n5/3q4/3P4/2N5/PPP2PPP/R2QK2R w KQkq - 0 1",
        "6k1/5p1p/6p1/8/8/5Q2/5PPP/6K1 w - - 0 1",
        "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 0 5",
        "rnbqkb1r/ppp2ppp/4pn2/3p4/2PP4/2N2N2/PP2PPPP/R1BQKB1R w KQkq - 0 5",
        "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7",
        "2rq1rk1/pp3ppp/2n1pn2/3p4/1bPP4/2N1PN2/PP1B1PPP/R2Q1RK1 w - - 0 10",
        "r2q1rk1/ppp2ppp/2n1bn2/3pp3/8/2NP1NP1/PPP1PPBP/R1BQ1RK1 w - - 0 8",
        "r1bqr1k1/pp1n1ppp/2pbpn2/3p4/2PP4/1PN1PN2/P1Q1BPPP/R1B2RK1 w - - 0 10",
        "rnb1k2r/ppppqppp/4pn2/8/1bPP4/2N2N2/PP2PPPP/R1BQKB1R w KQkq - 0 5",
        "r1bqkb1r/1ppp1ppp/p1n2n2/4p3/B3P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 5",
        "rnbqk2r/ppp1bppp/4pn2/3p2B1/2PP4/2N2N2/PP2PPPP/R2QKB1R w KQkq - 0 6",
        "r2qk2r/ppp2ppp/2n1bn2/2bpp3/4P3/2PP1N2/PP1N1PPP/R1BQKB1R w KQkq - 0 7",
        "3r1rk1/1pq2ppp/p1n1pn2/8/2bN4/2P1B1P1/PP2PPBP/R2Q1RK1 w - - 0 14",
        "r4rk1/pp1n1ppp/2p1pn2/q2p4/1bPP4/2NBPN2/PP1B1PPP/R2Q1RK1 w - - 0 11",
        "2rr2k1/pp2qppp/2n1pn2/3p4/1bPP4/2N1PN2/PP1BQPPP/2RR2K1 w - - 0 13",
        "r1bq1rk1/1p2bppp/p1n1pn2/3p4/3P1B2/2N1PN2/PP2BPPP/R2Q1RK1 w - - 0 10",
        "r2q1rk1/1pp1bppp/p1np1n2/4p3/B3P1b1/2PP1N2/PP1N1PPP/R1BQ1RK1 w - - 0 9",
        "rnbq1rk1/pp2ppbp/3p1np1/2p5/2PPP3/2N2N2/PP2BPPP/R1BQK2R w KQ - 0 7",
        "r1b2rk1/pp1nqppp/2p1p3/3p4/2PP4/2N1PN2/PPQ2PPP/R3KB1R w KQ - 0 9",
        "r2qkb1r/pp1n1ppp/2p1pn2/3p1b2/2PP4/1QN1PN2/PP3PPP/R1B1KB1R w KQkq - 0 7",
        "rnb1kb1r/pp3ppp/4pn2/2pq4/3P4/2P2N2/PP3PPP/RNBQKB1R w KQkq - 0 6",
        "r1bq1rk1/ppp1nppp/3p1n2/1B2p3/4P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 8",

    )

    /**
     * @param rating approximate difficulty (800–2200). Higher → deeper search, prefers non-mate-in-1.
     */
    fun generate(rating: Int = 1200): ChessPuzzle {
        val depth = when {
            rating < 1000 -> 2
            rating < 1400 -> 3
            rating < 1800 -> 4
            else -> 5
        }
        // Try a few seeds until the engine finds a decisive move
        repeat(8) {
            val fen = seeds.random()
            val ctl = ChessBoardController(GameVariant.STANDARD, autoInit = false)
            if (!ctl.tryLoadFen(fen)) return@repeat
            if (ctl.isGameOver) return@repeat
            val res = SimpleEngine.search(ctl.copyForSearch(), depth, 2500)
            val best = res.best ?: return@repeat
            val uci = best.uci
            if (uci.length < 4) return@repeat
            val mate = best.mateIn
            val isMate = mate != null && mate > 0
            // For low rating, prefer mates; for high rating, accept material swings
            if (rating < 1100 && !isMate && kotlin.math.abs(best.scoreCp) < 200) return@repeat
            return ChessPuzzle(
                id = "gen-${System.currentTimeMillis() % 100000}-${Random.nextInt(999)}",
                fen = fen,
                theme = buildString {
                    append(if (isMate) "Mate in ${mate!!.coerceAtMost(5)}" else "Find the best move")
                    append(" · ~$rating")
                },
                goal = if (isMate) PuzzleGoal.MATE else PuzzleGoal.WIN_MATERIAL,
                mateIn = mate?.coerceIn(1, 5) ?: 1,
                accept = listOf(uci)
            )
        }
        // Absolute fallback from the static bank
        return PuzzleBank.random()
    }
}
