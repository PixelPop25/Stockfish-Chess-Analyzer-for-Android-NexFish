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

enum class GameVariant(
    val displayName: String,
    val description: String,
    val category: String,
    val winRule: String
) {
    STANDARD("Standard Chess", "Classic FIDE rules", "Classic", "Checkmate"),
    CHESS_960("Fischer Random 960", "Random back-rank", "Classic", "Checkmate"),
    CHESS_960_2("Chess960 #2", "Another random 960 start", "Classic", "Checkmate"),
    CHESS_960_3("Chess960 #3", "Another random 960 start", "Classic", "Checkmate"),
    KING_OF_THE_HILL("King of the Hill", "King to d4/d5/e4/e5 wins", "Race", "King reaches center"),
    THREE_CHECK("Three-Check", "First to deliver 3 checks", "Race", "3 checks"),
    RACING_KINGS("Racing Kings", "Race kings to 8th rank", "Race", "King to 8th"),
    HORDE("Peasant Horde", "White pawns vs Black army", "Asymmetric", "Checkmate / wipe pawns"),
    PAWN_ARMY("Pawn Storm", "White: King + many pawns", "Asymmetric", "Checkmate"),
    NO_KNIGHTS("No Knights", "Knights removed", "Handicap", "Checkmate"),
    NO_CASTLING("No Castling", "Castling disabled", "Handicap", "Checkmate"),
    QUEEN_ODDS("Queen Odds", "White plays without queen", "Handicap", "Checkmate"),
    ROOK_ODDS("Rook Odds", "White without a-rook", "Handicap", "Checkmate"),
    KNIGHT_ODDS("Knight Odds", "White without b-knight", "Handicap", "Checkmate"),
    MANDATORY_CAPTURE("Bloodlust", "Captures are forced", "Wild", "Checkmate"),
    ATOMIC("Atomic", "Captures explode surrounding pieces", "Wild", "Explode enemy king"),
    NUCLEAR_BISHOPS("Nuclear Bishops", "Bishop captures detonate 3×3", "Wild", "Explode enemy king"),
    ANTICHESS("Antichess", "Lose all pieces to win", "Wild", "Lose all / stalemate"),
    UPSIDE_DOWN("Upside Down", "Pawns start on opponent side", "Wild", "Checkmate"),
    HALF_BOARD("Half Board", "Pieces only on files a–d", "Wild", "Checkmate"),
    ONLY_KNIGHTS_BISHOPS("Minor Pieces", "No queens or rooks", "Wild", "Checkmate"),
    ENDGAME_KPK("K+P vs K", "Classic king and pawn endgame", "Endgame", "Promote / mate"),
    ENDGAME_KRK("K+R vs K", "King and rook mate drill", "Endgame", "Checkmate"),
    ENDGAME_KQK("K+Q vs K", "King and queen mate drill", "Endgame", "Checkmate"),
    ENDGAME_KBNK("K+B+N vs K", "Bishop + knight mate", "Endgame", "Checkmate"),
    BISHOPS_ONLY("Bishops Only", "Only bishops + kings + pawns", "Themed", "Checkmate"),
    KNIGHTS_ONLY("Knights Only", "Only knights + kings + pawns", "Themed", "Checkmate"),
    ROOKS_ONLY("Rooks Only", "Only rooks + kings + pawns", "Themed", "Checkmate"),
    QUEENS_DUEL("Queens Duel", "Extra queens, fewer minors", "Themed", "Checkmate"),
    PAWN_ENDGAME("Pawn Endgame", "Kings + pawns only", "Endgame", "Promote / mate"),
    BLITZ_START("Open Center", "d and e pawns already traded", "Classic", "Checkmate"),
    FIANCHETTO_BOTH("Double Fianchetto", "Both sides bishops developed", "Classic", "Checkmate");

    companion object {
        fun byCategory(): Map<String, List<GameVariant>> =
            entries.groupBy { it.category }
    }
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
