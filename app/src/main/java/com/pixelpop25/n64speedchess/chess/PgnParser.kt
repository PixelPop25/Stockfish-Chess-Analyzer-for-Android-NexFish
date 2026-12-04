package com.pixelpop25.n64speedchess.chess

object PgnParser {

    data class ParsedGame(
        val headers: Map<String, String>,
        val startingFen: String,
        val moves: List<String>,
        val startingColor: PieceColor,
        val startingMoveNumber: Int,
        val sourceApp: String,
        val result: String?
    )

    // Matches PGN header tag pairs like [Site "Checkmate Chess"], [WhiteElo "744"], etc.
    private val TAG_PAIR_REGEX = Regex("\[([A-Za-z0-9_]+)\s+"([^"]*)"\]")
    // Strips brace comments { ... }, line comments ; ..., and NAGs ($1, $14)
    private val COMMENT_REGEX = Regex("\{[^}]*\}|;[^\r\n]*")
    private val NAG_REGEX = Regex("\$\d+")
    // Matches move numbers like "1.", "12.", "1..."
    private val MOVE_NUM_PREFIX_REGEX = Regex("^(\d+)(\.\.\.|\.)?")
    // Matches standard & Checkmate Chess SAN tokens: e4, Nf3, Qxd7+, O-O, O-O-O, e8=Q#, Nbd7, R1a3
    private val SAN_TOKEN_REGEX = Regex(
        "^(?:O-O-O|O-O|0-0-0|0-0|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](?:=[QRBN])?)[+#!?]*$"
    )
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun parseRawPgn(rawText: String): ParsedGame {
        val headers = mutableMapOf<String, String>()
        TAG_PAIR_REGEX.findAll(rawText).forEach { match ->
            headers[match.groupValues[1]] = match.groupValues[2]
        }

        val site = headers["Site"].orEmpty()
        val sourceApp = when {
            site.contains("Checkmate", ignoreCase = true) -> "Checkmate Chess"
            site.contains("lichess", ignoreCase = true) -> "Lichess"
            site.contains("chess.com", ignoreCase = true) -> "Chess.com"
            site.contains("fide", ignoreCase = true) || headers.containsKey("FideId") -> "FIDE"
            site.isNotBlank() -> site
            else -> "Standard PGN"
        }

        val customFen = headers["FEN"] ?: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val fenParts = customFen.split(" ")
        val initialColor = if (fenParts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        var firstMoveNum = fenParts.getOrNull(5)?.toIntOrNull() ?: 1

        var body = TAG_PAIR_REGEX.replace(rawText, " ")
        body = COMMENT_REGEX.replace(body, " ")
        body = NAG_REGEX.replace(body, " ")
        body = stripNestedParentheses(body)

        val tokens = body.trim().split(Regex("\s+")).filter { it.isNotBlank() }
        val cleanMoves = mutableListOf<String>()
        var detectedStartColor = initialColor
        var foundFirstMoveNumber = false
        var parsedResult: String? = headers["Result"]

        for (token in tokens) {
            if (token in RESULT_TOKENS) {
                parsedResult = token
                break
            }

            val numMatch = MOVE_NUM_PREFIX_REGEX.find(token)
            val candidate = if (numMatch != null) {
                val num = numMatch.groupValues[1].toIntOrNull()
                val dots = numMatch.groupValues[2]
                if (!foundFirstMoveNumber && num != null) {
                    firstMoveNum = num
                    if (dots == "...") detectedStartColor = PieceColor.BLACK
                    foundFirstMoveNumber = true
                }
                token.substring(numMatch.value.length)
            } else {
                token
            }

            if (candidate.isNotBlank() && SAN_TOKEN_REGEX.matches(candidate)) {
                cleanMoves.add(cleanSanToken(candidate))
            }
        }

        return ParsedGame(
            headers = headers,
            startingFen = customFen,
            moves = cleanMoves,
            startingColor = detectedStartColor,
            startingMoveNumber = firstMoveNum,
            sourceApp = sourceApp,
            result = parsedResult
        )
    }

    private fun cleanSanToken(token: String): String {
        return token.replace(Regex("[!?]+$"), "").trim()
    }

    private fun stripNestedParentheses(input: String): String {
        val sb = StringBuilder()
        var depth = 0
        for (ch in input) {
            when (ch) {
                '(' -> depth++
                ')' -> if (depth > 0) depth--
                else -> if (depth == 0) sb.append(ch)
            }
        }
        return sb.toString()
    }
}
