package com.pixelpop25.n64speedchess.chess

/**
 * Offline PGN / move-text parser. Accepts PGN exported by Lichess, Chess.com, FIDE tools, ChessBase,
 * copied web text, figurine notation (♘f3), coordinate moves (e2e4, e2-e4) and typical OCR damage
 * (0-0 / O-O, l for 1, stray punctuation). No network needed.
 */
object PgnParser {

    data class ParsedGame(
        val headers: Map<String, String>,
        /** Move tokens in order, comments / variations / numbers already removed. */
        val moves: List<String>,
        val result: String?
    ) {
        val variant: GameVariant get() = variantFromHeaders(headers)
    }

    class ReplayResult(
        val applied: Int,
        val total: Int,
        /** Token that could not be played, if any. */
        val failedToken: String?,
        val repaired: Int
    ) {
        val complete: Boolean get() = applied == total
    }

    private val headerRegex = Regex("""\[\s*(\w+)\s+"((?:[^"\\]|\\.)*)"\s*]""")
    private val resultTokens = setOf("1-0", "0-1", "1/2-1/2", "*", "½-½")
    private val figurines = mapOf(
        '♔' to 'K', '♕' to 'Q', '♖' to 'R', '♗' to 'B', '♘' to 'N',
        '♚' to 'K', '♛' to 'Q', '♜' to 'R', '♝' to 'B', '♞' to 'N'
    )

    fun variantFromHeaders(h: Map<String, String>): GameVariant {
        val v = (h["Variant"] ?: "").lowercase().replace("-", "").replace(" ", "")
        return when {
            v.isBlank() || v == "standard" || v == "fromposition" -> GameVariant.STANDARD
            v.contains("chess960") || v.contains("fischerandom") -> GameVariant.CHESS_960
            v.contains("atomic") -> GameVariant.ATOMIC
            v.contains("antichess") || v.contains("losing") || v.contains("giveaway") -> GameVariant.ANTICHESS
            v.contains("threecheck") -> GameVariant.THREE_CHECK
            v.contains("kingofthehill") -> GameVariant.KING_OF_THE_HILL
            v.contains("racingkings") -> GameVariant.RACING_KINGS
            v.contains("horde") -> GameVariant.HORDE
            else -> GameVariant.STANDARD
        }
    }

    fun parse(raw: String): ParsedGame {
        val headers = linkedMapOf<String, String>()
        headerRegex.findAll(raw).forEach { m -> headers[m.groupValues[1]] = m.groupValues[2] }

        var body = headerRegex.replace(raw, " ")
        body = stripNested(body)
        body = body.replace(Regex(";[^\n]*"), " ")                 // ; line comments
        body = body.replace(Regex("""\$\d+"""), " ")                // NAGs
        body = body.replace(Regex("""\[%[^\]]*]"""), " ")           // stray [%clk ...]
        for ((fig, letter) in figurines) body = body.replace(fig, letter)
        body = body.replace('–', '-').replace('—', '-').replace('−', '-').replace('‐', '-')
            .replace("…", "...").replace('×', 'x')

        var result: String? = headers["Result"]
        val tokens = ArrayList<String>()
        for (rawTok in body.split(Regex("\\s+"))) {
            var tok = rawTok.trim()
            if (tok.isEmpty()) continue
            if (tok in resultTokens || tok == "1/2") { result = tok; continue }
            // "1.e4" / "12...Nf6" / "3.Nf3"
            tok = tok.replace(Regex("""^\d+\s*\.{1,3}"""), "")
            if (tok.isEmpty() || tok.all { it == '.' }) continue
            if (tok.matches(Regex("""\d+\.*"""))) continue
            tokens.add(tok)
        }
        return ParsedGame(headers, tokens, result)
    }

    /** Removes {comments} and (variations), nesting aware. */
    private fun stripNested(s: String): String {
        val sb = StringBuilder(s.length)
        var brace = 0
        var paren = 0
        for (ch in s) {
            when {
                ch == '{' -> brace++
                ch == '}' && brace > 0 -> brace--
                brace > 0 -> {}
                ch == '(' -> paren++
                ch == ')' && paren > 0 -> paren--
                paren > 0 -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun cleanToken(tok: String): String {
        var t = tok.trim().trimEnd('!', '?', '+', '#', '.', ',', ';').trim()
        t = t.replace("0-0-0", "O-O-O").replace("0-0", "O-O").replace("o-o-o", "O-O-O").replace("o-o", "O-O")
        return t
    }

    /** Tries to understand [tokenIn] as a move in the current position. Returns the move and whether a repair was needed. */
    private fun resolve(c: ChessBoardController, tokenIn: String): Pair<Move, Boolean>? {
        val token = cleanToken(tokenIn)
        if (token.isEmpty()) return null
        c.findMoveBySan(token)?.let { return it to false }
        // coordinate notation e2e4 / e2-e4 / e7e8q
        val coord = Regex("^([a-h][1-8])-?([a-h][1-8])=?([qrbnQRBN])?$").matchEntire(token)
        if (coord != null) {
            val uci = coord.groupValues[1] + coord.groupValues[2] + coord.groupValues[3].lowercase()
            c.findLegalMove(uci)?.let { return it to false }
        }
        // ---- OCR-style repairs ----
        val variants = LinkedHashSet<String>()
        variants.add(token.replace('l', '1').replace('I', '1').replace('|', '1'))
        variants.add(token.replace('è', 'e').replace('é', 'e'))
        variants.add(token.replace(Regex("[^A-Za-z0-9=\\-]"), ""))
        for (v in variants) {
            if (v == token || v.isEmpty()) continue
            c.findMoveBySan(v)?.let { return it to true }
        }
        // Capitalisation: "nf3" / "BC4"
        if (token.length >= 3 && token[0] in "nrqkNRQK") {
            c.findMoveBySan(token[0].uppercaseChar() + token.drop(1))?.let { return it to true }
        }
        // Destination-only fallback: exactly one legal move reaches that square
        Regex("([a-h][1-8])$").find(token.removeSuffix("=Q").removeSuffix("=R").removeSuffix("=B").removeSuffix("=N"))?.let { mt ->
            val dest = mt.groupValues[1]
            val tc = dest[0] - 'a'
            val tr = 8 - (dest[1] - '0')
            val hits = c.generateLegal().filter { it.tr == tr && it.tc == tc && (it.promo == null || it.promo == PieceType.QUEEN) }
            if (hits.size == 1) return hits[0] to true
        }
        return null
    }

    /** Replays [game] onto [controller]; stops at the first unreadable move. */
    fun replay(controller: ChessBoardController, game: ParsedGame): ReplayResult {
        controller.resetBoard(game.variant)
        val fen = game.headers["FEN"]
        if (fen != null && (game.headers["SetUp"] != "0")) controller.loadFen(fen)
        var ok = 0
        var repaired = 0
        var failed: String? = null
        for (tok in game.moves) {
            val r = resolve(controller, tok)
            if (r == null || !controller.makeMove(r.first)) { failed = tok; break }
            if (r.second) repaired++
            ok++
        }
        return ReplayResult(ok, game.moves.size, failed, repaired)
    }

    /** Convenience: normalised PGN text of whatever is on [controller] (headers + SAN). */
    fun export(controller: ChessBoardController, white: String = "White", black: String = "Black", result: String = "*"): String {
        val sb = StringBuilder()
        sb.append("[Event \"N64 Speedchess\"]\n[White \"$white\"]\n[Black \"$black\"]\n[Result \"$result\"]\n")
        if (controller.variant != GameVariant.STANDARD) sb.append("[Variant \"${controller.variant.displayName}\"]\n")
        if (controller.startFen != STANDARD_FEN) sb.append("[SetUp \"1\"]\n[FEN \"${controller.startFen}\"]\n")
        sb.append('\n')
        val sans = controller.moveHistorySan
        val startWhite = controller.startFen.split(" ").getOrNull(1) != "b"
        var num = controller.startFen.split(" ").getOrNull(5)?.toIntOrNull() ?: 1
        var white2 = startWhite
        for ((i, s) in sans.withIndex()) {
            if (white2) sb.append(num).append(". ") else if (i == 0) sb.append(num).append("... ")
            sb.append(s).append(' ')
            if (!white2) num++
            white2 = !white2
        }
        sb.append(result)
        return sb.toString().trim()
    }
}
