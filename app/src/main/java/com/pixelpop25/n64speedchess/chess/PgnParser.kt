package com.pixelpop25.n64speedchess.chess

/**
 * Offline multi-source PGN parser:
 * Lichess, Chess.com, FIDE, Checkmate Chess, and plain move lists.
 */
object PgnParser {

    data class ParsedGame(
        val headers: Map<String, String>,
        val moves: List<String>,
        val result: String?
    )

    fun parse(raw: String): ParsedGame {
        val headers = linkedMapOf<String, String>()
        val headerRegex = Regex("""\[(\w+)\s+"([^"]*)"\]""")
        headerRegex.findAll(raw).forEach { m ->
            headers[m.groupValues[1]] = m.groupValues[2]
        }

        // Drop header lines, keep move text
        var body = raw.lines()
            .filterNot { it.trim().startsWith("[") }
            .joinToString(" ")

        // Strip comments {…}, (;…), NAGs $n, result tokens at end
        body = body
            .replace(Regex("""\{[^}]*}"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\$\d+"""), " ")
            .replace(Regex("""\b(1-0|0-1|1/2-1/2|\*)\b"""), " ")

        // Remove move numbers: "1." "12..." "3…"
        body = body.replace(Regex("""\d+\.{1,3}"""), " ")
        body = body.replace(Regex("""\s+"""), " ").trim()

        val tokens = body.split(" ").filter { tok ->
            tok.isNotBlank() &&
                !tok.matches(Regex("""\d+""")) &&
                tok.matches(Regex("""[O0o]-[O0o](-[O0o])?|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](=[QRBN])?[+#]?|=[QRBN]"""))
        }.map { it.replace("0-0-0", "O-O-O").replace("0-0", "O-O").replace("o-o-o", "O-O-O").replace("o-o", "O-O") }

        val result = headers["Result"]
        return ParsedGame(headers, tokens, result)
    }

    /** Replay parsed SANs onto controller; returns number of plies applied. */
    fun replay(controller: ChessBoardController, game: ParsedGame): Int {
        val fen = game.headers["FEN"]
        if (fen != null) controller.loadFen(fen)
        else controller.resetBoard(GameVariant.STANDARD)
        var ok = 0
        for (san in game.moves) {
            if (controller.applySanMove(san)) ok++ else break
        }
        return ok
    }
}
