package com.pixelpop25.n64speedchess.chess

/** Board square as (row, col). Row 0 = rank 8, col 0 = file a. */
typealias Sq = Pair<Int, Int>

enum class PieceColor {
    WHITE, BLACK;

    val opposite: PieceColor get() = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val symbol: Char, val centipawns: Int) {
    PAWN('P', 100),
    KNIGHT('N', 320),
    BISHOP('B', 330),
    ROOK('R', 500),
    QUEEN('Q', 900),
    KING('K', 0);

    companion object {
        fun fromSymbol(ch: Char): PieceType? = entries.firstOrNull { it.symbol == ch.uppercaseChar() }
    }
}

class ChessPiece private constructor(val type: PieceType, val color: PieceColor) {

    /** FEN letter: upper-case = White, lower-case = Black. */
    fun fenChar(): Char = if (color == PieceColor.WHITE) type.symbol else type.symbol.lowercaseChar()

    fun unicodeSymbol(): String {
        val white = color == PieceColor.WHITE
        return when (type) {
            PieceType.KING -> if (white) "♔" else "♚"
            PieceType.QUEEN -> if (white) "♕" else "♛"
            PieceType.ROOK -> if (white) "♖" else "♜"
            PieceType.BISHOP -> if (white) "♗" else "♝"
            PieceType.KNIGHT -> if (white) "♘" else "♞"
            PieceType.PAWN -> if (white) "♙" else "♟"
        }
    }

    override fun toString(): String = "${color.name.first()}${type.symbol}"

    companion object {
        private val cache: Array<Array<ChessPiece>> = Array(PieceColor.entries.size) { c ->
            Array(PieceType.entries.size) { t -> ChessPiece(PieceType.entries[t], PieceColor.entries[c]) }
        }

        /** Pieces are immutable, so a single shared instance exists for each (type, colour). */
        fun of(type: PieceType, color: PieceColor): ChessPiece = cache[color.ordinal][type.ordinal]
    }
}

const val STANDARD_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/**
 * Every playable mode. [standardRules] means the position can be handed unchanged to a normal
 * Stockfish (legal FEN, normal chess rules). Everything else is played/analysed by the built-in
 * rules-aware engine, because a standard engine would suggest illegal moves in those modes.
 */
enum class GameVariant(
    val displayName: String,
    val description: String,
    val category: String,
    val winRule: String,
    val startFen: String,
    val standardRules: Boolean = true
) {
    // ---- Classic ----
    STANDARD("Standard Chess", "Classic FIDE rules", "Classic", "Checkmate", STANDARD_FEN),
    CHESS_960("Chess960", "Random back rank (no castling)", "Classic", "Checkmate", STANDARD_FEN),
    OPEN_CENTER("Open Center", "d- and e-pawns already traded", "Classic", "Checkmate",
        "rnbqkbnr/ppp2ppp/8/8/8/8/PPP2PPP/RNBQKBNR w KQkq - 0 1"),
    DOUBLE_FIANCHETTO("Double Fianchetto", "Both sides start with bishops on b2/g2", "Classic", "Checkmate",
        "rn1qk1nr/pbppppbp/1p4p1/8/8/1P4P1/PBPPPPBP/RN1QK1NR w KQkq - 0 1"),

    // ---- I Want Checkmate style chaos ----
    NUCLEAR_BISHOPS("Nuclear Bishops", "Bishop captures blow up the whole 3x3 area", "Chaos", "Check or explode the king",
        STANDARD_FEN, standardRules = false),
    ATOMIC("Atomic", "Captures explode; pawns survive blasts", "Chaos", "Explode the enemy king",
        STANDARD_FEN, standardRules = false),
    ANTICHESS("Anti-Chess", "Captures forced; lose everything to win", "Chaos", "Lose all pieces / get stalemated",
        STANDARD_FEN, standardRules = false),
    MANDATORY_CAPTURE("Bloodlust", "If you can capture, you must", "Chaos", "Checkmate",
        STANDARD_FEN, standardRules = false),

    // ---- Race ----
    THREE_CHECK("Three-Check", "Give check three times", "Race", "3 checks or checkmate",
        STANDARD_FEN, standardRules = false),
    KING_OF_THE_HILL("King of the Hill", "March your king to d4/d5/e4/e5", "Race", "King reaches the centre",
        STANDARD_FEN, standardRules = false),
    RACING_KINGS("Racing Kings", "No checks allowed. First king to the 8th rank", "Race", "King reaches rank 8",
        "8/8/8/8/8/8/krbnNBRK/qrbnNBRQ w - - 0 1", standardRules = false),

    // ---- Asymmetric ----
    HORDE("Horde", "36 White pawns vs a full Black army", "Asymmetric", "Mate the horde / capture every pawn",
        "rnbqkbnr/pppppppp/8/1PP2PP1/PPPPPPPP/PPPPPPPP/PPPPPPPP/PPPPPPPP w kq - 0 1", standardRules = false),
    PAWN_STORM("Pawn Storm", "White: king + 16 pawns vs full army", "Asymmetric", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/PPPPPPPP/PPPPPPPP/4K3 w kq - 0 1"),

    // ---- Swapped armies ----
    SWAP_BISHOP_KNIGHT("Swap Army: Bishops and Knights", "Bishops and knights trade starting squares", "Swapped Armies", "Checkmate",
        "rbnqknbr/pppppppp/8/8/8/8/PPPPPPPP/RBNQKNBR w KQkq - 0 1"),
    CORNER_KNIGHTS("Swap Army: Corner Knights", "Knights in the corners, rooks beside them", "Swapped Armies", "Checkmate",
        "nrbqkbrn/pppppppp/8/8/8/8/PPPPPPPP/NRBQKBRN w - - 0 1"),
    BISHOP_ARMY_VS_KNIGHT_ARMY("Swap Army: Bishops vs Knights", "White has four bishops, Black four knights", "Swapped Armies", "Checkmate",
        "rnnqknnr/pppppppp/8/8/8/8/PPPPPPPP/RBBQKBBR w KQkq - 0 1"),
    QUEENS_DUEL("Swap Army: Queens Duel", "Four queens each, no minor pieces", "Swapped Armies", "Checkmate",
        "rqbqkbqr/pppppppp/8/8/8/8/PPPPPPPP/RQBQKBQR w KQkq - 0 1"),

    // ---- Handicap ----
    NO_KNIGHTS("No Knights", "Knights removed for both sides", "Handicap", "Checkmate",
        "r1bqkb1r/pppppppp/8/8/8/8/PPPPPPPP/R1BQKB1R w KQkq - 0 1"),
    NO_CASTLING("No Castling", "Castling disabled", "Handicap", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w - - 0 1"),
    QUEEN_ODDS("Queen Odds", "White starts without the queen", "Handicap", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNB1KBNR w KQkq - 0 1"),
    ROOK_ODDS("Rook Odds", "White starts without the a1 rook", "Handicap", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/1NBQKBNR w Kkq - 0 1"),
    KNIGHT_ODDS("Knight Odds", "White starts without the b1 knight", "Handicap", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/R1BQKBNR w KQkq - 0 1"),

    // ---- Themed ----
    MINOR_PIECES("Minor Pieces", "No queens or rooks", "Themed", "Checkmate",
        "1nb1kbn1/pppppppp/8/8/8/8/PPPPPPPP/1NB1KBN1 w - - 0 1"),
    BISHOPS_ONLY("Bishops Only", "Kings, pawns and bishops", "Themed", "Checkmate",
        "2b1kb2/pppppppp/8/8/8/8/PPPPPPPP/2B1KB2 w - - 0 1"),
    KNIGHTS_ONLY("Knights Only", "Kings, pawns and knights", "Themed", "Checkmate",
        "1n2k1n1/pppppppp/8/8/8/8/PPPPPPPP/1N2K1N1 w - - 0 1"),
    ROOKS_ONLY("Rooks Only", "Kings, pawns and rooks", "Themed", "Checkmate",
        "r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1"),

    // ---- Endgames ----
    ENDGAME_KPK("K+P vs K", "Classic king and pawn endgame", "Endgame", "Promote / mate",
        "4k3/8/8/8/4P3/8/8/4K3 w - - 0 1"),
    ENDGAME_KRK("K+R vs K", "King and rook mate drill", "Endgame", "Checkmate",
        "4k3/8/8/8/8/8/8/R3K3 w - - 0 1"),
    ENDGAME_KQK("K+Q vs K", "King and queen mate drill", "Endgame", "Checkmate",
        "4k3/8/8/8/8/8/8/3QK3 w - - 0 1"),
    ENDGAME_KBNK("K+B+N vs K", "Bishop and knight mate", "Endgame", "Checkmate",
        "6k1/8/8/8/8/8/8/1NB1K3 w - - 0 1"),
    PAWN_ENDGAME("Pawn Endgame", "Kings and pawns only", "Endgame", "Promote / mate",
        "4k3/pppppppp/8/8/8/8/PPPPPPPP/4K3 w - - 0 1");

    companion object {
        fun byCategory(): Map<String, List<GameVariant>> = entries.groupBy { it.category }
    }
}

/** Quality label of a move in game review. Drawn as a small Canvas badge (no emoji/glyph fonts). */
enum class MoveClassification(val badge: String, val label: String) {
    BRILLIANT("!!", "Brilliant"),
    GREAT("!", "Great"),
    BEST("", "Best"),
    EXCELLENT("", "Excellent"),
    GOOD("", "Good"),
    INACCURACY("?!", "Inaccuracy"),
    MISTAKE("?", "Mistake"),
    BLUNDER("??", "Blunder")
}

/** Result of one reviewed half-move. Evaluations are in centipawns from White's point of view. */
data class MoveRecord(
    val ply: Int,
    val moveNumber: Int,
    val color: PieceColor,
    val san: String,
    val uci: String,
    val evalBeforeCp: Int,
    val evalAfterCp: Int,
    val bestUci: String?,
    val winPercentLoss: Double,
    val accuracy: Double,
    val classification: MoveClassification
)
