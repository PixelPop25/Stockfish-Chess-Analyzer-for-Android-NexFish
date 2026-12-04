package com.pixelpop25.n64speedchess.chess

enum class PieceColor { WHITE, BLACK }

enum class PieceType(val symbol: Char) {
    PAWN('P'), KNIGHT('N'), BISHOP('B'), ROOK('R'), QUEEN('Q'), KING('K')
}

data class ChessPiece(
    val type: PieceType,
    val color: PieceColor
) {
    fun unicodeSymbol(): String = when (color) {
        PieceColor.WHITE -> when (type) {
            PieceType.KING -> "♔"
            PieceType.QUEEN -> "♕"
            PieceType.ROOK -> "♖"
            PieceType.BISHOP -> "♗"
            PieceType.KNIGHT -> "♘"
            PieceType.PAWN -> "♙"
        }
        PieceColor.BLACK -> when (type) {
            PieceType.KING -> "♚"
            PieceType.QUEEN -> "♛"
            PieceType.ROOK -> "♜"
            PieceType.BISHOP -> "♝"
            PieceType.KNIGHT -> "♞"
            PieceType.PAWN -> "♟"
        }
    }
}

enum class GameVariant(val displayName: String, val description: String) {
    STANDARD("Standard Chess", "Classic FIDE rules and starting setup"),
    CHESS_960("Fischer Random 960", "Randomized symmetrical back-rank pieces"),
    NO_KNIGHTS("Cavalry Banished", "All knights removed from the starting board"),
    MANDATORY_CAPTURE("Bloodlust (Forced Capture)", "If a capture is available, you MUST take it"),
    HORDE("Peasant Horde", "36 White Pawns vs. a standard Black army"),
    ATOMIC("Atomic Chess", "Captures explode surrounding pieces (king included)"),
    THREE_CHECK("Three-Check", "First side to deliver three checks wins"),
    KING_OF_THE_HILL("King of the Hill", "Move your king to the center to win"),
    ANTICHESS("Antichess / Losing Chess", "Capture is mandatory; lose all pieces or be stalemated to win"),
    PAWN_ARMY("Pawn Army", "White has only king + pawns; Black has full army")
}

enum class MoveClassification(val badge: String, val label: String) {
    BRILLIANT("!!", "Brilliant"),
    GREAT("!", "Great Move"),
    BEST("★", "Best"),
    BOOK("📖", "Book"),
    INACCURACY("?!", "Inaccuracy"),
    MISTAKE("?", "Mistake"),
    BLUNDER("??", "Blunder")
}

data class MoveRecord(
    val ply: Int,
    val moveNumber: Int,
    val color: PieceColor,
    val san: String,
    val uci: String,
    val fenAfter: String,
    val evalCp: Int = 0,
    val classification: MoveClassification = MoveClassification.BEST
)
