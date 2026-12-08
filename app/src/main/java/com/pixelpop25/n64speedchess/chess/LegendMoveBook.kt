package com.pixelpop25.n64speedchess.chess

import android.content.Context
import kotlin.random.Random

/**
 * 500 real games per legend, stored as space-separated SAN under assets/legends/{BOT}.san.txt.
 * Lookup matches the longest prefix of the current SAN history and samples the next move by frequency.
 *
 * Sources (bundled offline):
 * - Magnus / Danya: Chess.com public game archives
 * - Kasparov, Fischer, Tal, Capablanca, Petrosian, Lasker: PGN Mentor historical collections
 */
object LegendMoveBook {

    @Volatile private var loaded = false
    private val books = HashMap<LegendBot, List<List<String>>>()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            for (bot in LegendBot.entries) {
                val path = "legends/${bot.name}.san.txt"
                try {
                    context.assets.open(path).bufferedReader().use { reader ->
                        val games = ArrayList<List<String>>(520)
                        reader.forEachLine { line ->
                            val moves = line.trim().split(' ').filter { it.isNotBlank() }
                            if (moves.size >= 4) games.add(moves)
                        }
                        books[bot] = games
                    }
                } catch (_: Exception) {
                    books[bot] = emptyList()
                }
            }
            loaded = true
        }
    }

    fun gameCount(bot: LegendBot): Int = books[bot]?.size ?: 0

    /**
     * Next SAN if the current history matches book lines. [historySan] is the live board's
     * [ChessBoardController.moveHistorySan].
     */
    fun suggestSan(bot: LegendBot, historySan: List<String>): String? {
        val games = books[bot] ?: return null
        if (games.isEmpty()) return null
        val counts = HashMap<String, Int>()
        val n = historySan.size
        for (game in games) {
            if (n >= game.size) continue
            var match = true
            for (i in 0 until n) {
                if (normalize(game[i]) != normalize(historySan[i])) {
                    match = false
                    break
                }
            }
            if (!match) continue
            val next = game[n]
            counts[next] = (counts[next] ?: 0) + 1
        }
        if (counts.isEmpty()) return null
        val total = counts.values.sum()
        var r = Random.nextInt(total)
        for ((san, c) in counts) {
            r -= c
            if (r < 0) return san
        }
        return counts.keys.first()
    }

    /** Strip check/mate markers for tolerant matching. */
    private fun normalize(san: String): String =
        san.trim().trimEnd('+', '#', '!', '?')
}
