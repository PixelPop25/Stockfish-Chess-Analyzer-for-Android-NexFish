package com.pixelpop25.n64speedchess.chess

/**
 * Legend bots backed by real-game SAN books in assets/legends/{NAME}.san.txt
 * (up to 10k games each). When the live line matches the book, that move is played;
 * otherwise Stockfish multi-PV + style bias.
 */
enum class LegendBot(
    val displayName: String,
    val era: String,
    val style: String,
    val aggression: Int,
    val sacrificeBias: Int,
    val endgameBias: Int,
    val strength: Int,
    val whiteRepertoire: List<String>,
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
    KARPOV(
        "Anatoly Karpov", "1970s–1990s", "Positional squeeze",
        aggression = 35, sacrificeBias = 20, endgameBias = 90, strength = 2780,
        whiteRepertoire = listOf("e4", "d4", "c4", "Nf3"),
        blackRepertoire = listOf("e5", "c5", "e6", "c6", "Nf6")
    ),
    FISCHER(
        "Bobby Fischer", "1950s–1970s", "Classical clarity",
        aggression = 70, sacrificeBias = 45, endgameBias = 65, strength = 2780,
        whiteRepertoire = listOf("e4"),
        blackRepertoire = listOf("c5", "e5", "Nf6")
    ),
    TAL(
        "Mikhail Tal", "1950s–1960s", "Wizard of Riga",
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
        aggression = 25, sacrificeBias = 10, endgameBias = 85, strength = 2680,
        whiteRepertoire = listOf("d4", "c4", "Nf3"),
        blackRepertoire = listOf("e5", "c6", "e6", "Nf6")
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
    ),
    NEPO(
        "Ian Nepomniachtchi", "Modern", "Sharp preparation",
        aggression = 85, sacrificeBias = 70, endgameBias = 45, strength = 2790,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "e6", "g6")
    ),
    ANAND(
        "Viswanathan Anand", "1990s–2010s", "Speed & intuition",
        aggression = 65, sacrificeBias = 50, endgameBias = 60, strength = 2800,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "Nf6", "e6")
    ),
    SINDAROV(
        "Javokhir Sindarov", "Modern", "Young attack",
        aggression = 75, sacrificeBias = 55, endgameBias = 50, strength = 2700,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "Nf6")
    ),
    GUKESH(
        "Gukesh D", "Modern", "World Champion grit",
        aggression = 70, sacrificeBias = 50, endgameBias = 65, strength = 2780,
        whiteRepertoire = listOf("e4", "d4", "Nf3"),
        blackRepertoire = listOf("c5", "e5", "Nf6", "e6")
    ),
    PRAG(
        "Praggnanandhaa", "Modern", "Resourceful counter",
        aggression = 72, sacrificeBias = 55, endgameBias = 55, strength = 2750,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "g6", "Nf6")
    ),
    DING(
        "Ding Liren", "Modern", "Solid calculation",
        aggression = 50, sacrificeBias = 35, endgameBias = 75, strength = 2780,
        whiteRepertoire = listOf("d4", "Nf3", "c4", "e4"),
        blackRepertoire = listOf("Nf6", "e6", "c5", "g6")
    ),
    CARUANA(
        "Fabiano Caruana", "Modern", "Deep preparation",
        aggression = 60, sacrificeBias = 45, endgameBias = 70, strength = 2800,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "Nf6", "e6")
    ),
    BASSEM(
        "Bassem Amin", "Modern", "African #1 practical",
        aggression = 65, sacrificeBias = 45, endgameBias = 55, strength = 2650,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "Nf6")
    ),
    KASIM(
        "Rustam Kasimdzhanov", "2000s", "FIDE World Champion",
        aggression = 55, sacrificeBias = 40, endgameBias = 65, strength = 2680,
        whiteRepertoire = listOf("e4", "d4", "Nf3"),
        blackRepertoire = listOf("c5", "e5", "e6", "c6")
    ),
    KRAMNIK(
        "Vladimir Kramnik", "1990s–2010s", "Classical solidity",
        aggression = 45, sacrificeBias = 30, endgameBias = 85, strength = 2800,
        whiteRepertoire = listOf("d4", "e4", "Nf3"),
        blackRepertoire = listOf("e5", "c5", "Nf6", "e6")
    ),
    TUSHAR(
        "Tushar Anand", "Modern", "YouTube entertainer",
        aggression = 80, sacrificeBias = 60, endgameBias = 40, strength = 2000,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("c5", "e5", "e6")
    ),
    SPASSKY(
        "Boris Spassky", "1960s–1970s", "Universal style",
        aggression = 65, sacrificeBias = 50, endgameBias = 60, strength = 2740,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("e5", "c5", "e6", "Nf6")
    ),
    SULTAN_KHAN(
        "Sultan Khan", "1920s–1930s", "Natural genius",
        aggression = 70, sacrificeBias = 50, endgameBias = 55, strength = 2550,
        whiteRepertoire = listOf("e4", "d4"),
        blackRepertoire = listOf("e5", "d5", "c5")
    );

    companion object {
        fun byName(name: String): LegendBot? =
            entries.firstOrNull { it.name.equals(name, true) || it.displayName.equals(name, true) }
    }
}

object LegendStylePicker {
    fun pickUci(
        bot: LegendBot,
        lines: List<Pair<String, Int>>,
        mover: PieceColor,
        ply: Int,
        fen: String
    ): String? {
        if (lines.isEmpty()) return null
        if (lines.size == 1) return lines[0].first

        fun moverScore(cp: Int) = if (mover == PieceColor.WHITE) cp else -cp
        val best = lines.maxOf { moverScore(it.second) }
        val scored = lines.map { (uci, cp) ->
            val ms = moverScore(cp)
            val drop = best - ms
            var style = 1000 - drop
            if (bot.aggression >= 70 && drop <= 40) style += bot.aggression / 5
            if (bot.aggression <= 35) style -= drop * 2
            if (bot.sacrificeBias >= 70 && drop in 10..80) style += bot.sacrificeBias / 4
            if (bot.endgameBias >= 70) style += ms / 20
            if (ply < 4) {
                val dest = uci.take(4)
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
