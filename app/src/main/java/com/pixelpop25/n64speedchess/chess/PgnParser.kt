package com.pixelpop25.n64speedchess.chess

/**
 * Offline multi-source PGN parser:
 * Lichess, Chess.com, FIDE, Checkmate Chess, and plain move lists.
 * Hardened against empty input and nested-comment edge cases that used to crash UI.
 */
object PgnParser {

    data class ParsedGame(
        val headers: Map<String, String>,
        val moves: List<String>,
        val result: String?
    )

    fun parse(raw: String): ParsedGame {
        if (raw.isBlank()) return ParsedGame(emptyMap(), emptyList(), null)

        val headers = linkedMapOf<String, String>()
        try {
            val headerRegex = Regex("""\[(\w+)\s+"([^"]*)"\]""")
            headerRegex.findAll(raw).forEach { m ->
                headers[m.groupValues[1]] = m.groupValues[2]
            }
        } catch (_: Exception) { /* keep going */ }

        // Drop header lines, keep move text
        var body = raw.lines()
            .filterNot { it.trim().startsWith("[") }
            .joinToString(" ")

        // Strip comments / variations / NAGs / results (non-greedy, length-capped)
        body = try {
            body
                .replace(Regex("""\{[^{}]{0,400}\}"""), " ")
                .replace(Regex("""\([^()]{0,400}\)"""), " ")
                .replace(Regex("""\$\d+"""), " ")
                .replace(Regex("""\b(1-0|0-1|1/2-1/2|\*)\b"""), " ")
                .replace(Regex("""\d+\.{1,3}"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        } catch (_: Exception) {
            body.replace(Regex("""\s+"""), " ").trim()
        }

        val moveRe = Regex("""^(O-O-O|O-O|0-0-0|0-0|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](=[QRBN])?[+#]?)$""")
        val tokens = body.split(" ").mapNotNull { tok ->
            val t = tok.trim().trimEnd('!', '?')
            if (t.isBlank()) return@mapNotNull null
            val norm = t
                .replace("0-0-0", "O-O-O")
                .replace("0-0", "O-O")
                .replace("o-o-o", "O-O-O")
                .replace("o-o", "O-O")
            if (moveRe.matches(norm)) norm else null
        }

        return ParsedGame(headers, tokens, headers["Result"])
    }

    /** Replay parsed SANs onto controller; returns number of plies applied. Never throws. */
    fun replay(controller: ChessBoardController, game: ParsedGame): Int {
        return try {
            val fen = game.headers["FEN"]
            if (!fen.isNullOrBlank()) controller.loadFen(fen)
            else controller.resetBoard(GameVariant.STANDARD)
            var ok = 0
            for (san in game.moves) {
                if (controller.applySanMove(san)) ok++ else break
            }
            ok
        } catch (_: Exception) {
            0
        }
    }
}
