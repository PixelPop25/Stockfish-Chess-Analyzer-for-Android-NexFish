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
        "4k3/pppppppp/8/8/8/8/PPPPPPPP/4K3 w - - 0 1"),

    // ---- Chaos / "I Want Checkmate" style army imbalances ----
    FOUR_QUEENS_VS_PAWNS("4 Queens vs Pawns", "White has four queens; Black has only pawns + king", "Chaos Armies", "Checkmate",
        "4k3/pppppppp/8/8/8/8/8/1QQKQQ2 w - - 0 1"),
    PAWNS_VS_FOUR_QUEENS("Pawns vs 4 Queens", "White pawns swarm Black's four queens", "Chaos Armies", "Checkmate",
        "1qqkqq2/8/8/8/8/8/PPPPPPPP/4K3 w - - 0 1"),
    EIGHT_KNIGHTS("Eight Knights", "Each side has eight knights", "Chaos Armies", "Checkmate",
        "nnnnknnn/pppppppp/8/8/8/8/PPPPPPPP/NNNNKNNN w - - 0 1"),
    EIGHT_BISHOPS("Eight Bishops", "Each side has eight bishops", "Chaos Armies", "Checkmate",
        "bbbbkbbb/pppppppp/8/8/8/8/PPPPPPPP/BBBBKBBB w - - 0 1"),
    EIGHT_ROOKS("Eight Rooks", "Each side has eight rooks", "Chaos Armies", "Checkmate",
        "rrrrkrrr/pppppppp/8/8/8/8/PPPPPPPP/RRRRKRRR w - - 0 1"),
    QUEENS_ONLY("Queens Only", "Kings, pawns and queens", "Chaos Armies", "Checkmate",
        "3qk3/pppppppp/8/8/8/8/PPPPPPPP/3QK3 w - - 0 1"),
    TRIPLE_QUEEN("Triple Queen", "Three queens each side", "Chaos Armies", "Checkmate",
        "2qqkqq1/pppppppp/8/8/8/8/PPPPPPPP/2QQKQQ1 w - - 0 1"),
    KNIGHT_HORDE("Knight Horde", "White: king + 16 knights vs Black army", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/NNNNNNNN/NNNNNNNN/4K3 w kq - 0 1"),
    BISHOP_HORDE("Bishop Horde", "White: king + 16 bishops vs Black army", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/BBBBBBBB/BBBBBBBB/4K3 w kq - 0 1"),
    ROOK_HORDE("Rook Horde", "White: king + 8 rooks vs Black army", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/RRRRRRRR/4K3 w kq - 0 1"),
    QUEEN_HORDE("Queen Horde", "White: king + 8 queens vs Black army", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/QQQQQQQQ/4K3 w kq - 0 1"),
    TWO_KINGS("Two Kings", "Each side has an extra king (mate either)", "Chaos Armies", "Checkmate either king",
        "rnbkkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBKKBNR w - - 0 1"),
    UPSIDE_DOWN("Upside Down", "Armies start on opposite ranks", "Chaos Armies", "Checkmate",
        "RNBQKBNR/PPPPPPPP/8/8/8/8/pppppppp/rnbqkbnr w KQkq - 0 1"),
    MIRROR_SYMMETRY("Mirror Symmetry", "Mirrored starting armies", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w - - 0 1"),
    ONLY_PAWNS_WHITE("Only Pawns (White)", "White has only pawns and king", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/4K3 w kq - 0 1"),
    ONLY_PAWNS_BLACK("Only Pawns (Black)", "Black has only pawns and king", "Chaos Armies", "Checkmate",
        "4k3/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQ - 0 1"),
    CHARGE_OF_THE_LIGHT("Charge of the Light", "White knights + pawns vs full Black", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/1N2N3/PPPPPPPP/4K3 w kq - 0 1"),
    HEAVY_ARTILLERY("Heavy Artillery", "White: 2 queens + 2 rooks only", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/8/RQRQK3 w kq - 0 1"),
    MINOR_SWARM("Minor Swarm", "White: 4 bishops + 4 knights", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/8/8/BNBNBNBN/4K3 w kq - 0 1"),
    PAWN_WALL("Pawn Wall", "Double pawn rank for White", "Chaos Armies", "Checkmate",
        "rnbqkbnr/pppppppp/8/8/PPPPPPPP/PPPPPPPP/8/4K3 w kq - 0 1"),
    BACK_RANK_BATTLE("Back Rank Battle", "Only back-rank pieces, no pawns", "Chaos Armies", "Checkmate",
        "rnbqkbnr/8/8/8/8/8/8/RNBQKBNR w KQkq - 0 1"),
    CENTER_SKIRMISH("Center Skirmish", "Pieces already developed to the center", "Chaos Armies", "Checkmate",
        "r3k2r/pppppppp/1bnq1bnb/8/8/1BNQ1BNB/PPPPPPPP/R3K2R w KQkq - 0 1"),
    ENDGAME_MELEE("Endgame Melee", "Mixed endgame material both sides", "Chaos Armies", "Checkmate",
        "4k3/4n3/3ppp2/8/8/3PPP2/4N3/4K3 w - - 0 1"),
    QUEEN_VS_TWO_ROOKS("Queen vs Two Rooks", "Classic imbalance start", "Chaos Armies", "Checkmate",
        "4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1"),
    THREE_KNIGHTS_VS_TWO_BISHOPS("3N vs 2B", "Knight army vs bishop pair", "Chaos Armies", "Checkmate",
        "4k3/8/8/2b1b3/8/2N1N1N1/8/4K3 w - - 0 1"),


    // ---- House Rules (custom movement / capture — built-in engine only; Stockfish stays on FIDE) ----
    BISHOPS_VS_KNIGHTS(
        "Bishops vs Knights", "White bishops-only army vs Black knights-only army", "House Rules", "Checkmate",
        "1n1nkn1n/pppppppp/8/8/8/8/PPPPPPPP/1B1BK1B1 w - - 0 1", standardRules = false),
    QUEENS_VS_ROOKS_KNIGHTS(
            "5 Queens vs Rooks+Knights", "Five queens and pawns vs four knights, two castling rooks, and a king",
            "House Rules", "Checkmate",
            "rnn1knnr/pppppppp/8/8/8/8/PPPPP3/QQQQQ2K w kq - 0 1", standardRules = false),
    SNIPER_BISHOPS(
        "Sniper Bishops", "Bishops capture without moving (fire along diagonals)", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    CAPTURE_TRANSFORM(
        "Capture Transform", "Capturing a piece turns you into it (not king)", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    PAWN_CAPTURE_TRANSFORM(
        "Pawn Capture Transform", "Pawn captures become the taken piece (not king)", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    FIVE_MOVE_LIFE(
        "Five-Move Life", "Non-king pieces vanish after their 5th move", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    CHECKERS_PAWNS(
        "Checkers Pawns", "Pawns move/capture diagonally like draughts", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    ALWAYS_DOUBLE_PAWN(
        "Always Double Step", "Pawns may always move two squares forward", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    ROTATED_SLIDERS(
        "Rotated Pieces", "Rooks↔bishops, bishops↔knights, knights↔rooks; no castling", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    LONG_KNIGHTS(
        "Long Knights", "Knights leap 2× farther (4,2) / (2,4)", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    FLEX_PAWNS(
        "Flex Pawns", "Pawns move back/sideways; promote early", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    IDLE_VANISH(
        "Idle Vanish", "Unused non-restricted pieces vanish after 5 plies idle", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    NO_REPEAT_PIECE(
        "No Repeat Piece", "Can't move same non-king piece twice in a row; pawns go sideways", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    FORCE_CAPTURE(
        "Force Capture", "Captures mandatory like checkers", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false),
    DOUBLE_MOVE(
        "Double Move", "Two moves per turn (king still FIDE-safe)", "House Rules", "Checkmate",
        STANDARD_FEN, standardRules = false);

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
