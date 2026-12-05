package com.pixelpop25.n64speedchess.chess

/**
 * Tolerant PGN / pasted-move importer. It removes comments, nested variations and NAGs while
 * retaining headers (including FEN setups), then leaves legality validation to the board rules.
 * SAN and coordinate UCI move tokens are accepted; malformed tokens are exposed as warnings
 * instead of being silently mistaken for moves.
 */
object PgnParser {
    data class ParsedGame(
        val headers: Map<String, String>,
        val moves: List<String>,
        val result: String?,
        val warnings: List<String> = emptyList()
    )

    data class ReplayResult(
        val appliedPlies: Int,
        val totalPlies: Int,
        val failedMove: String? = null,
        val error: String? = null
    ) {
        val complete: Boolean get() = appliedPlies == totalPlies && failedMove == null
    }

    private val headerRegex = Regex("""^\\s*\\[([A-Za-z0-9_+#-]+)\\s+"((?:\\\\.|[^"])*)"\\s*]\\s*$""")
    private val resultTokens = setOf("1-0", "0-1", "1/2-1/2", "*")
    private val uciRegex = Regex("""[a-h][1-8][a-h][1-8][qrbn]?""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ParsedGame {
        if (raw.isBlank()) return ParsedGame(emptyMap(), emptyList(), null)
        val headers = linkedMapOf<String, String>()
        val bodyLines = ArrayList<String>()
        for (line in raw.lines()) {
            val match = headerRegex.matchEntire(line)
            if (match != null) {
                headers[match.groupValues[1]] = unescapeHeader(match.groupValues[2])
            } else if (!line.trimStart().startsWith("%")) {
                bodyLines += line
            }
        }

        val cleaned = stripCommentsAndVariations(bodyLines.joinToString("\n"))
        val tokens = cleaned.split(Regex("\\s+")).filter(String::isNotBlank)
        val moves = ArrayList<String>()
        val warnings = ArrayList<String>()
        var result: String? = headers["Result"]?.takeIf { it in resultTokens }

        for (rawToken in tokens) {
            var token = rawToken.trim().trim(',', ';')
            if (token.isEmpty()) continue
            // Accept common move-number forms: 1.e4, 1...e5 and standalone 1. / 1... .
            token = token.replace(Regex("^\\d+\\.(?:\\.\\.)?"), "")
            if (token.isEmpty()) continue
            token = token.replace(Regex("\\$\\d+"), "")
            if (token.isEmpty()) continue
            if (token in resultTokens) {
                result = token
                continue
            }
            token = normalizeCastling(token).trimEnd('!', '?')
            // Some sources append annotations/check markers or use e.p.; the controller resolves
            // actual legality and SAN disambiguation.
            token = token.replace(Regex("(?i)e\\.p\\.?$"), "")
            if (token.matches(uciRegex) || looksLikeSan(token)) {
                moves += token
            } else {
                warnings += "Ignored unrecognized token: $rawToken"
            }
        }
        return ParsedGame(headers, moves, result, warnings)
    }

    /** Replay parsed moves and stop at the first illegal/ambiguous token. */
    fun replayDetailed(controller: ChessBoardController, game: ParsedGame): ReplayResult {
        return try {
            val fen = game.headers["FEN"]
            if (!fen.isNullOrBlank()) {
                if (!controller.tryLoadFen(fen)) return ReplayResult(0, game.moves.size, error = "Invalid FEN header")
            } else {
                controller.resetBoard(GameVariant.STANDARD)
            }
            for ((index, move) in game.moves.withIndex()) {
                val applied = if (move.matches(uciRegex)) controller.applyUciMove(move)
                else controller.applySanMove(move)
                if (!applied) return ReplayResult(index, game.moves.size, move, "Illegal or ambiguous move '$move' at ply ${index + 1}")
            }
            ReplayResult(game.moves.size, game.moves.size)
        } catch (e: Exception) {
            ReplayResult(0, game.moves.size, error = e.message ?: "Unable to replay game")
        }
    }

    /** Backwards-compatible API used by the UI. Returns the number of plies successfully applied. */
    fun replay(controller: ChessBoardController, game: ParsedGame): Int = replayDetailed(controller, game).appliedPlies

    private fun looksLikeSan(token: String): Boolean {
        val san = token.trimEnd('+', '#', '!', '?')
        return san.matches(Regex("""(?:O-O-O|O-O|0-0-0|0-0|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](?:=?[QRBN])?)"""))
    }

    private fun normalizeCastling(token: String): String = when (token.lowercase()) {
        "0-0" -> "O-O"
        "0-0-0" -> "O-O-O"
        "o-o" -> "O-O"
        "o-o-o" -> "O-O-O"
        else -> token
    }

    private fun unescapeHeader(value: String): String = value.replace(Regex("\\\\([\\\\\"] )"), "$1")
        .replace("\\\"", "\"").replace("\\\\", "\\")

    /** Removes brace/semicolon comments and nested parenthesized variations with a single scan. */
    private fun stripCommentsAndVariations(input: String): String {
        val out = StringBuilder(input.length)
        var braceDepth = 0
        var variationDepth = 0
        var inLineComment = false
        var escaped = false
        for (ch in input) {
            if (inLineComment) {
                if (ch == '\n' || ch == '\r') {
                    inLineComment = false
                    if (braceDepth == 0 && variationDepth == 0) out.append(' ')
                }
                continue
            }
            if (braceDepth > 0) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '{') braceDepth++
                else if (ch == '}') braceDepth--
                continue
            }
            if (variationDepth > 0) {
                when (ch) {
                    '(' -> variationDepth++
                    ')' -> variationDepth--
                }
                continue
            }
            when (ch) {
                '{' -> braceDepth = 1
                '(' -> variationDepth = 1
                ';' -> inLineComment = true
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
}
