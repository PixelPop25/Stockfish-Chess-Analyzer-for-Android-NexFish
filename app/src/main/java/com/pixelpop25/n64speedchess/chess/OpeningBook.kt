package com.pixelpop25.n64speedchess.chess

/**
 * Tiny opening book keyed by space-separated SAN mainline prefixes.
 * First matching longest line wins.
 */
object OpeningBook {
    data class Opening(val name: String, val line: List<String>)

    private val book = listOf(
        Opening("Italian Game", listOf("e4", "e5", "Nf3", "Nc6", "Bc4")),
        Opening("Ruy Lopez", listOf("e4", "e5", "Nf3", "Nc6", "Bb5")),
        Opening("Sicilian Defense", listOf("e4", "c5")),
        Opening("Sicilian Najdorf", listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6")),
        Opening("French Defense", listOf("e4", "e6")),
        Opening("Caro-Kann", listOf("e4", "c6")),
        Opening("Queen's Gambit", listOf("d4", "d5", "c4")),
        Opening("Queen's Gambit Declined", listOf("d4", "d5", "c4", "e6")),
        Opening("King's Indian Defense", listOf("d4", "Nf6", "c4", "g6")),
        Opening("English Opening", listOf("c4")),
        Opening("London System", listOf("d4", "d5", "Nf3", "Nf6", "Bf4")),
        Opening("Scandinavian Defense", listOf("e4", "d5")),
        Opening("Scotch Game", listOf("e4", "e5", "Nf3", "Nc6", "d4")),
        Opening("Four Knights Game", listOf("e4", "e5", "Nf3", "Nc6", "Nc3", "Nf6")),
        Opening("Vienna Game", listOf("e4", "e5", "Nc3")),
        Opening("Bishop's Opening", listOf("e4", "e5", "Bc4")),
        Opening("Center Game", listOf("e4", "e5", "d4")),
        Opening("Alekhine Defense", listOf("e4", "Nf6")),
        Opening("Modern Defense", listOf("e4", "g6")),
        Opening("Pirc Defense", listOf("e4", "d6", "d4", "Nf6", "Nc3", "g6")),
        Opening("Dutch Defense", listOf("d4", "f5")),
        Opening("Benoni Defense", listOf("d4", "Nf6", "c4", "c5")),
        Opening("Grünfeld Defense", listOf("d4", "Nf6", "c4", "g6", "Nc3", "d5")),
        Opening("Nimzo-Indian Defense", listOf("d4", "Nf6", "c4", "e6", "Nc3", "Bb4")),
        Opening("Queen's Indian Defense", listOf("d4", "Nf6", "c4", "e6", "Nf3", "b6")),
        Opening("Catalan Opening", listOf("d4", "Nf6", "c4", "e6", "g3")),
        Opening("Reti Opening", listOf("Nf3", "d5", "c4")),
        Opening("Bird's Opening", listOf("f4")),
        Opening("King's Gambit", listOf("e4", "e5", "f4")),
        Opening("Danish Gambit", listOf("e4", "e5", "d4", "exd4", "c3"))
    ).sortedByDescending { it.line.size }

    fun identify(sanMoves: List<String>): String? {
        if (sanMoves.isEmpty()) return null
        for (o in book) {
            if (sanMoves.size >= o.line.size &&
                sanMoves.take(o.line.size).map { it.trim().trimEnd('+', '#') } == o.line
            ) return o.name
        }
        // prefix match shorter
        var best: Opening? = null
        for (o in book) {
            val n = minOf(o.line.size, sanMoves.size)
            if (n >= 2 && sanMoves.take(n).map { it.trim().trimEnd('+', '#') } == o.line.take(n)) {
                if (best == null || n > best.line.size) best = o.copy(name = o.name, line = o.line.take(n))
            }
        }
        return best?.name
    }
}
