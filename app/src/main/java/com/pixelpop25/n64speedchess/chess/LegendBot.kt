package com.pixelpop25.n64speedchess.chess

/**
 * Legendary-player "bots". Without a multi-gigabyte game database on device we approximate
 * each legend's style by biasing engine multi-PV choices:
 *  - aggression / sacrifice willingness
 *  - preference for open vs closed positions
 *  - tactical vs positional scoring
 *  - a small set of signature opening moves they favoured historically
 *
 * The engine still picks a legal strong move; the style bias chooses among top candidates.
 */
enum class LegendBot(
    val displayName: String,
    val era: String,
    val style: String,
    /** 0 = pure positional, 100 = max aggression */
    val aggression: Int,
    /** Prefer sacrifices / speculative attacks */
    val sacrificeBias: Int,
    /** Prefer simplifying trades into endgames */
    val endgameBias: Int,
    /** Target playing strength (Elo-like) */
    val strength: Int,
    /** Signature first-move SANs they often played as White (weighted) */
    val whiteRepertoire: List<String>,
    /** Signature replies as Black */
    val blackRepertoire: List<String>
) {
    MAGNUS(
        "Magnus Carlsen", "Modern", "Universal precision",
        aggression = 55, sacrificeBias = 35, endgameBias = 80, strength = 2850,
        whiteRepertoire = listOf("e4", "d4", "c4", "Nf3"),
        blackRepertoire = listOf("e5", "c5", "e6", "g6", "c6")
    ),
    KASPAROV(
        "Garry Kasparov", "1980s–2000s", "Dynamic attack",
        aggression = 90, sacrificeBias = 75, endgameBias = 40, strength = 2800,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "g6", "Nf6")
    ),
    FISCHER(
        "Bobby Fischer", "1950s–1970s", "Classical clarity",
        aggression = 70, sacrificeBias = 45, endgameBias = 65, strength = 2780,
        whiteRepertoire = listOf("e4"),
        blackRepertoire = listOf("c5", "e5", "Nf6")
    ),
    TAL(
        "Mikhail Tal", "1950s–1960s", "Wizard of Riga — sacrifices",
        aggression = 98, sacrificeBias = 95, endgameBias = 20, strength = 2700,
        whiteRepertoire = listOf("e4"),
        blackRepertoire = listOf("e5", "c5", "e6", "c6")
    ),
    CAPABLANCA(
        "José Raúl Capablanca", "1910s–1930s", "Effortless endgames",
        aggression = 30, sacrificeBias = 15, endgameBias = 95, strength = 2720,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("e5", "c5", "e6")
    ),
    PETROSIAN(
        "Tigran Petrosian", "1960s", "Iron defence",
        aggression = 20, sacrificeBias = 10, endgameBias = 70, strength = 2680,
        whiteRepertoire = listOf("d4", "c4", "Nf3"),
        blackRepertoire = listOf("e6", "g6", "c5", "e5")
    ),
    LASKER(
        "Emanuel Lasker", "1890s–1920s", "Psychological practicality",
        aggression = 60, sacrificeBias = 40, endgameBias = 55, strength = 2680,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("e5", "c5", "e6", "d5")
    ),
    DANYA(
        "Daniel Naroditsky", "Modern", "Educational clarity",
        aggression = 50, sacrificeBias = 30, endgameBias = 60, strength = 2650,
        whiteRepertoire = listOf("e4", "d4", "Nf3"),
        blackRepertoire = listOf("e5", "c5", "e6", "c6")
    );

    companion object {
        fun byName(name: String): LegendBot? =
            entries.firstOrNull { it.name.equals(name, true) || it.displayName.equals(name, true) }
    }
}

/**
 * Rank multi-PV engine lines for a legend style. Higher score = more "in character".
 */
object LegendStylePicker {

    fun pickUci(
        bot: LegendBot,
        lines: List<Pair<String, Int>>, // uci to White-POV score
        mover: PieceColor,
        ply: Int,
        fen: String
    ): String? {
        if (lines.isEmpty()) return null
        if (lines.size == 1) return lines[0].first

        // Opening repertoire nudge for the first few plies
        if (ply < 6) {
            val book = if (mover == PieceColor.WHITE) bot.whiteRepertoire else bot.blackRepertoire
            // If any top line starts with a repertoire idea, soft-prefer it via score bonus later
        }

        fun moverScore(cp: Int) = if (mover == PieceColor.WHITE) cp else -cp

        val best = lines.maxOf { moverScore(it.second) }
        val scored = lines.map { (uci, cp) ->
            val ms = moverScore(cp)
            val drop = best - ms // how much worse than engine #1
            var style = 1000 - drop // stay near the best move

            // Aggression: prefer moves that change the eval a lot (risky/active) when close in strength
            if (bot.aggression >= 70 && drop <= 40) style += bot.aggression / 5
            // Positional: heavily penalise drops
            if (bot.aggression <= 35) style -= drop * 2
            // Sacrifice bias: if this is not the top engine move but close, Tal-types still take it
            if (bot.sacrificeBias >= 70 && drop in 10..80) style += bot.sacrificeBias / 4
            // Petrosian: prefer the safest (highest mover score)
            if (bot.endgameBias >= 70) style += ms / 20

            // Tiny repertoire bonus on very early moves
            if (ply < 4) {
                val dest = uci.take(4)
                // crude: prefer e2e4 / d2d4 etc by matching file-rank patterns of repertoire SANs
                val rep = if (mover == PieceColor.WHITE) bot.whiteRepertoire else bot.blackRepertoire
                if (rep.any { san ->
                        (san == "e4" && dest == "e2e4") ||
                        (san == "d4" && dest == "d2d4") ||
                        (san == "c4" && dest == "c2c4") ||
                        (san == "Nf3" && dest == "g1f3") ||
                        (san == "c5" && dest == "c7c5") ||
                        (san == "e5" && dest == "e7e5") ||
                        (san == "e6" && dest == "e7e6") ||
                        (san == "c6" && dest == "c7c6") ||
                        (san == "g6" && dest == "g7g6") ||
                        (san == "d5" && dest == "d7d5") ||
                        (san == "Nf6" && dest == "g8f6")
                    }) style += 80
            }
            uci to style
        }
        return scored.maxByOrNull { it.second }?.first
    }
}
