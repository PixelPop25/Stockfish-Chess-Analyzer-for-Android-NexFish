package com.pixelpop25.n64speedchess.chess

/** Translate UCI (and optional board context) into plain English for the suggestion cards. */
object MoveLanguage {

    fun describeUci(uci: String, controller: ChessBoardController? = null): String {
        if (uci.length < 4) return uci
        val fromC = uci[0] - 'a'
        val fromR = 8 - (uci[1] - '0')
        val toC = uci[2] - 'a'
        val toR = 8 - (uci[3] - '0')
        if (fromC !in 0..7 || fromR !in 0..7 || toC !in 0..7 || toR !in 0..7) return uci

        val toSq = "${'a' + toC}${8 - toR}"
        val fromSq = "${'a' + fromC}${8 - fromR}"

        // Castling
        val piece = controller?.board?.getOrNull(fromR)?.getOrNull(fromC)
        if (piece?.type == PieceType.KING && kotlin.math.abs(toC - fromC) == 2) {
            return if (toC > fromC) "Castles kingside" else "Castles queenside"
        }
        // Also detect from UCI alone when king moves two files
        if (piece == null && fromC == 4 && (toC == 6 || toC == 2) && fromR == toR) {
            return if (toC == 6) "Castles kingside" else "Castles queenside"
        }

        val name = when (piece?.type) {
            PieceType.KING -> "King"
            PieceType.QUEEN -> "Queen"
            PieceType.ROOK -> "Rook"
            PieceType.BISHOP -> "Bishop"
            PieceType.KNIGHT -> "Knight"
            PieceType.PAWN -> "Pawn"
            null -> {
                // Infer from promo or assume piece letter if present
                if (uci.length >= 5) "Pawn" else "Piece"
            }
        }

        val isCapture = controller?.board?.getOrNull(toR)?.getOrNull(toC) != null
        val promo = if (uci.length >= 5) {
            when (uci[4].lowercaseChar()) {
                'q' -> " and promotes to Queen"
                'r' -> " and promotes to Rook"
                'b' -> " and promotes to Bishop"
                'n' -> " and promotes to Knight"
                else -> ""
            }
        } else ""

        return when {
            isCapture && piece?.type == PieceType.PAWN ->
                "Pawn takes $toSq$promo"
            isCapture ->
                "$name takes $toSq$promo"
            piece?.type == PieceType.PAWN ->
                "Pawn to $toSq$promo"
            else ->
                "$name to $toSq$promo"
        }
    }

    /** Format a multipv engine line into English + score. */
    fun formatSuggestion(index: Int, uciOrLine: String, scoreLabel: String, controller: ChessBoardController?): String {
        // Line may already be "1. e2e4  (+0.32  d14)" — extract first UCI token
        val token = uciOrLine
            .removePrefix("$index.")
            .trim()
            .split(Regex("\\s+"))
            .firstOrNull { it.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")) }
            ?: uciOrLine.split(Regex("\\s+")).firstOrNull().orEmpty()

        val english = describeUci(token, controller)
        return if (scoreLabel.isNotBlank()) "$english  ·  $scoreLabel" else english
    }
}
