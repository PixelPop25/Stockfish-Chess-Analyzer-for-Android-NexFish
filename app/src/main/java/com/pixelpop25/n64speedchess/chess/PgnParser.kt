package com.pixelpop25.n64speedchess.chess

object PgnParser {

    data class ParsedGame(
        val headers: Map<String, String>,
        val startingFen: String,
        val moves: List<String>,
        val startingColor: PieceColor,
        val startingMoveNumber: Int
    )

    private val HEADER_REGEX = Regex("\\[(\\w+)\\s+\"([^\"]*)\"\\]")
    private val COMMENT_REGEX = Regex("\\{[^}]*\\}|;[^\\r\\n]*")
    private val NAG_REGEX = Regex("\\$\\d+")
    private val MOVE_NUMBER_REGEX = Regex("^(\\d+)(\\.\\.\\.|\\.)?")
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun parseRawPgn(rawText: String): ParsedGame {
        val headers = mutableMapOf<String, String>()
        HEADER_REGEX.findAll(rawText).forEach { match ->
            headers[match.groupValues[1]] = match.groupValues[2]
        }

        val customFen = headers["FEN"] ?: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val fenParts = customFen.split(" ")
        val initialColor = if (fenParts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        var firstMoveNum = fenParts.getOrNull(5)?.toIntOrNull() ?: 1

        var body = HEADER_REGEX.replace(rawText, " ")
        body = COMMENT_REGEX.replace(body, " ")
        body = NAG_REGEX.replace(body, " ")
        body = stripNestedParentheses(body)

        val tokens = body.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val cleanMoves = mutableListOf<String>()
        var detectedStartColor = initialColor
        var foundFirstMoveNumber = false

        for (token in tokens) {
            if (token in RESULT_TOKENS) break

            val numMatch = MOVE_NUMBER_REGEX.find(token)
            if (numMatch != null) {
                val num = numMatch.groupValues[1].toIntOrNull()
                val dots = numMatch.groupValues[2]
                if (!foundFirstMoveNumber && num != null) {
                    firstMoveNum = num
                    if (dots == "...") detectedStartColor = PieceColor.BLACK
                    foundFirstMoveNumber = true
                }
                val remainder = token.substring(numMatch.value.length)
                if (remainder.isNotBlank()) {
                    cleanMoves.add(cleanSanToken(remainder))
                }
            } else {
                cleanMoves.add(cleanSanToken(token))
            }
        }

        return ParsedGame(
            headers = headers,
            startingFen = customFen,
            moves = cleanMoves.filter { it.isNotBlank() },
            startingColor = detectedStartColor,
            startingMoveNumber = firstMoveNum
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
