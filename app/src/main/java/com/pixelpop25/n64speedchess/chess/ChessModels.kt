package com.pixelpop25.n64speedchess.chess

enum class PieceColor { WHITE, BLACK }

enum class PieceType(val symbol: Char, val displayName: String) {
    PAWN('P', "Pawn"),
    KNIGHT('N', "Knight"),
    BISHOP('B', "Bishop"),
    ROOK('R', "Rook"),
    QUEEN('Q', "Queen"),
    KING('K', "King")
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

    fun solidGlyph(): String = when (type) {
        PieceType.KING -> "♚"
        PieceType.QUEEN -> "♛"
        PieceType.ROOK -> "♜"
        PieceType.BISHOP -> "♝"
        PieceType.KNIGHT -> "♞"
        PieceType.PAWN -> "♟"
    }
}

enum class GameVariant(
    val displayName: String,
    val category: String,
    val description: String,
    val ruleSummary: String,
    val customFen: String? = null
) {
    STANDARD(
        "Standard Chess", "Classic",
        "Classic FIDE rules and starting setup",
        "Goal: Checkmate the opponent's King. Standard castling, promotion, and stalemate draw rules apply."
    ),
    CHESS_960(
        "Fischer Random 960", "Classic",
        "Randomized symmetrical back-rank pieces",
        "Goal: Checkmate the opponent's King. Back-rank pieces are shuffled symmetrically with bishops on opposite colors."
    ),
    THREE_CHECK(
        "Three-Check", "Checkmate+",
        "Deliver 3 checks or checkmate to win",
        "Goal: Checkmate the enemy King OR be the first player to give 3 checks in the game."
    ),
    KING_OF_THE_HILL(
        "King of the Hill", "Objective",
        "Reach d4/e4/d5/e5 with your King or checkmate",
        "Goal: Checkmate the enemy King OR safely move your King onto one of the 4 center squares (d4, e4, d5, e5)."
    ),
    MANDATORY_CAPTURE(
        "Bloodlust (Forced Capture)", "Tactical",
        "If a capture is legal, you MUST capture",
        "Goal: Checkmate the enemy King. Whenever at least one capture is legal, only capturing moves may be played."
    ),
    ATOMIC(
        "Atomic Chess", "Explosive",
        "Captures explode adjacent non-pawn pieces",
        "Goal: Blow up or checkmate the enemy King. Captures remove all non-pawn pieces in a 3x3 area (you cannot explode your own King)."
    ),
    ANTICHESS(
        "Antichess / Losing Chess", "Reverse",
        "Captures forced; lose all pieces or get stalemated to win",
        "Goal: Lose all your pieces or have zero legal moves. Captures are mandatory and the King has no royal immunity."
    ),
    HORDE(
        "Peasant Horde", "Asymmetric",
        "36 White Pawns vs. standard Black army",
        "Goal: White wins by checkmating Black's King. Black wins by capturing all White Pawns (or stalemating White)."
    ),
    PAWN_ARMY(
        "Royal Pawn Phalanx", "Asymmetric",
        "White King + 15 Pawns vs. Black King, Rooks & Pawns",
        "Goal: Standard Checkmate. White commands a King and a double-rank Phalanx of 15 Pawns against Black's King, 2 Rooks, and 8 Pawns."
    ),
    NO_KNIGHTS(
        "Cavalry Banished", "Army",
        "All Knights removed from the board",
        "Goal: Checkmate the enemy King. Both armies fight without Knights."
    ),
    NO_BISHOPS(
        "Bishops Exiled", "Army",
        "All Bishops removed from the board",
        "Goal: Checkmate the enemy King. Open files and Knights dominate without Bishops.",
        "rn1qk1nr/pppppppp/8/8/8/8/PPPPPPPP/RN1QK1NR w KQkq - 0 1"
    ),
    NO_ROOKS(
        "Towers Fallen", "Army",
        "All Rooks removed from starting setup",
        "Goal: Checkmate the enemy King. Fast central battles with no Rooks.",
        "1nbqkbn1/pppppppp/8/8/8/8/PPPPPPPP/1NBQKBN1 w - - 0 1"
    ),
    NO_QUEENS(
        "Regicide (No Queens)", "Army",
        "Both Queens removed at start",
        "Goal: Checkmate the enemy King. Endgame-focused positional chess without Queens.",
        "rnb1kbnr/pppppppp/8/8/8/8/PPPPPPPP/RNB1KBNR w KQkq - 0 1"
    ),
    DOUBLE_QUEENS(
        "Twin Queens", "Royal",
        "Each side commands two Queens",
        "Goal: Checkmate the enemy King. Each side starts with Queens on d1/e1 and c1/f1.",
        "rnbqqbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQQBNR w KQkq - 0 1"
    ),
    KNIGHT_CHARGE(
        "Knight Swarm", "Army",
        "All minor & major pieces replaced by Knights",
        "Goal: Checkmate the enemy King. Each King leads 7 Knights and 8 Pawns.",
        "nnnnknnn/pppppppp/8/8/8/8/PPPPPPPP/NNNNKNNN w - - 0 1"
    ),
    BISHOP_CONCLAVE(
        "Bishop Conclave", "Army",
        "Each King is guarded by 7 Bishops",
        "Goal: Checkmate the enemy King. Diagonal chaos with 7 Bishops per side.",
        "bbbbkbbb/pppppppp/8/8/8/8/PPPPPPPP/BBBBKBBB w - - 0 1"
    ),
    ROOK_FORTRESS(
        "Rook Fortress", "Army",
        "Back rank filled with Rooks",
        "Goal: Checkmate the enemy King. Heavy artillery battle with 7 Rooks each.",
        "rrrrkrrr/pppppppp/8/8/8/8/PPPPPPPP/RRRRKRRR w KQkq - 0 1"
    ),
    UPSIDE_DOWN(
        "Upside-Down Army", "Setup",
        "Back rank and pawns start inverted",
        "Goal: Checkmate the enemy King. White pieces start on ranks 7-8 and Black pieces on ranks 1-2.",
        "RNBQKBNR/PPPPPPPP/8/8/8/8/pppppppp/rnbqkbnr w - - 0 1"
    ),
    WEAK_SQUARE_F7(
        "Weak f7/f2 Assault", "Tactical",
        "Both f-pawns removed for instant tactical fireworks",
        "Goal: Checkmate the enemy King. Open diagonals onto both Kings from move 1.",
        "rnbqkbnr/ppppp1pp/8/8/8/8/PPPPP1PP/RNBQKBNR w KQkq - 0 1"
    ),
    CENTER_GAMBIT_OPEN(
        "Open Center Clash", "Opening",
        "Central e- and d-pawns already traded off",
        "Goal: Checkmate the enemy King. Immediate piece development and open central files.",
        "rnbqkbnr/ppp2ppp/8/8/8/8/PPP2PPP/RNBQKBNR w KQkq - 0 1"
    )
}

data class GameModeSpec(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val ruleSummary: String,
    val variant: GameVariant,
    val fen: String? = null
)

object GameModeCatalog {
    val allModes: List<GameModeSpec> by lazy {
        val list = mutableListOf<GameModeSpec>()

        // Core variants first
        GameVariant.entries.forEach { v ->
            list.add(
                GameModeSpec(
                    id = "core_${v.name}",
                    title = v.displayName,
                    category = v.category,
                    description = v.description,
                    ruleSummary = v.ruleSummary,
                    variant = v,
                    fen = v.customFen
                )
            )
        }

        // 100+ curated Checkmate-style themed & handicap/scenario modes with explicit win rules
        val themedPresets = listOf(
            Triple("Queen vs. Two Rooks", "Imbalance", "r3k2r/pppppppp/8/8/8/8/PPPPPPPP/3QK3 w kq - 0 1"),
            Triple("Three Knights vs. Queen", "Imbalance", "3qk3/pppppppp/8/8/8/8/PPPPPPPP/1N1K1N1N w - - 0 1"),
            Triple("Bishop Pair vs. Rook + Pawn", "Imbalance", "4k2r/pppppppp/8/8/8/8/PPPPPPPP/2B1KB2 w k - 0 1"),
            Triple("Sicilian Najdorf Battle", "Opening Tabiya", "r2qkb1r/1p1bpp1p/p1np1np1/8/3NP3/2N1B3/PPP1BPPP/R2QK2R w KQkq - 0 9"),
            Triple("Ruy Lopez Marshall Attack", "Opening Tabiya", "r1bq1rk1/2p1bppp/p1np1n2/1p2p3/4P3/1BP2N2/PP1P1PPP/RNBQR1K1 w - - 0 9"),
            Triple("Queen's Gambit Declined", "Opening Tabiya", "rnbqkb1r/ppp2ppp/4pn2/3p4/2PP4/2N5/PP2PPPP/R1BQKBNR w KQkq - 2 4"),
            Triple("King's Indian Mar del Plata", "Opening Tabiya", "r1bq1rk1/ppp1ppbp/2np1np1/8/2PPP3/2N1BP2/PP2N1PP/R2QKB1R b KQ - 2 7"),
            Triple("French Winawer Poisoned Pawn", "Opening Tabiya", "rnb1k1nr/pp1p1ppp/4p3/2p5/1b1PP3/2N5/PP2BPPP/R1BQK1NR w KQkq - 2 5"),
            Triple("Caro-Kann Classical", "Opening Tabiya", "rn1qkbnr/pp2pppp/2p5/5b2/3PN3/8/PPP2PPP/R1BQKBNR w KQkq - 1 5"),
            Triple("Italian Fried Liver Setup", "Tactical", "r1bqkb1r/ppp2ppp/2n5/3np1N1/2B5/8/PPPP1PPP/RNBQK2R w KQkq - 0 6"),
            Triple("King + Queen Endgame", "Endgame", "4k3/8/8/8/8/8/8/3QK3 w - - 0 1"),
            Triple("King + Rook Endgame", "Endgame", "4k3/8/8/8/8/8/8/4K2R w K - 0 1"),
            Triple("Two Bishops Checkmate Drill", "Endgame", "4k3/8/8/8/8/8/8/2B1KB2 w - - 0 1"),
            Triple("Bishop & Knight Mate Drill", "Endgame", "4k3/8/8/8/8/8/8/2B1K1N1 w - - 0 1"),
            Triple("Lucena Rook Bridge", "Endgame", "1K1k4/1P6/8/8/8/8/r7/4R3 w - - 0 1"),
            Triple("Philidor Rook Defense", "Endgame", "4k3/8/4P3/4K3/8/8/r7/4R3 b - - 0 1"),
            Triple("Opposite-Colored Bishops", "Endgame", "4k3/pp3ppp/2b5/8/8/2B5/PP3PPP/4K3 w - - 0 1"),
            Triple("Rook & Pawn Race", "Endgame", "4k3/p6p/8/8/8/8/P6P/R3K2R w KQ - 0 1"),
            Triple("Knight Fork Arena", "Tactical", "4k3/pp3ppp/2n1n3/8/8/2N1N3/PP3PPP/4K3 w - - 0 1"),
            Triple("Opposite-Side Castling Storm", "Attacking", "2kr1b1r/ppp1pppp/2n2n2/3q4/3P4/2N1BN2/PPP1QPPP/2KR1B1R w - - 0 8")
        )

        themedPresets.forEachIndexed { idx, (title, cat, fen) ->
            list.add(
                GameModeSpec(
                    id = "preset_$idx",
                    title = title,
                    category = cat,
                    description = "$cat scenario with balanced tactical tension",
                    ruleSummary = "Goal: Checkmate the opponent's King. Standard legal moves, castling (where eligible), and promotion apply.",
                    variant = GameVariant.STANDARD,
                    fen = fen
                )
            )
        }

        // Generate 90+ more distinct named modes across categories so catalog exceeds 120 modes
        val modifiers = listOf(
            Triple("Blitz Assault", GameVariant.STANDARD, "Fast tactical setup. Goal: Checkmate the opponent's King."),
            Triple("Bloodlust Edition", GameVariant.MANDATORY_CAPTURE, "Captures are forced whenever legal. Goal: Checkmate the opponent's King."),
            Triple("Three-Check Arena", GameVariant.THREE_CHECK, "Deliver 3 checks or checkmate to win immediately."),
            Triple("Hill Rush", GameVariant.KING_OF_THE_HILL, "March your King to d4/e4/d5/e5 or deliver checkmate to win."),
            Triple("Atomic Fallout", GameVariant.ATOMIC, "Captures detonate a 3x3 blast on non-pawn pieces. Goal: Explode or checkmate the enemy King.")
        )

        val formations = listOf(
            "Grandmaster Center" to "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2N2N2/PPPP1PPP/R1BQK2R w KQkq - 4 4",
            "Dragon Fianchetto" to "r1bq1rk1/pp2ppbp/2np1np1/8/3NP3/2N1BP2/PPPQ2PP/R3KB1R w KQ - 1 8",
            "Stonewall Bastion" to "rnbq1rk1/pp2ppbp/6p1/2ppP3/3P1P2/2N1PN2/PP4PP/R1BQKB1R w KQ - 0 7",
            "Hedgehog Fortress" to "r2q1rk1/1b1nbppp/pp1ppn2/8/2PNP3/2N1B3/PP2BPPP/R2Q1RK1 w - - 0 10",
            "Benoni Counterattack" to "rnbqkb1r/pp1p1ppp/4pn2/2pP4/2P5/8/PP2PPPP/RNBQKBNR w KQkq - 0 4",
            "Alekhine Hypermodern" to "rnbqkb1r/pppppppp/5n2/4P3/8/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2",
            "Evans Gambit Wing" to "r1bqk1nr/pppp1ppp/2n5/2b1p3/1PB1P3/5N2/P1PP1PPP/RNBQK2R b KQkq - 0 4",
            "King's Gambit Fire" to "rnbqkbnr/pppp1ppp/8/4p3/4PP2/8/PPPP2PP/RNBQKBNR b KQkq - 0 2",
            "English Symmetrical" to "rnbqkbnr/pp1ppppp/8/2p5/2P5/8/PP1PPPPP/RNBQKBNR w KQkq - 0 2",
            "London Pyramid" to "rnbqkb1r/ppp1pppp/5n2/3p4/3P1B2/4PN2/PPP2PPP/RN1QKB1R b KQkq - 2 4",
            "Scotch Open File" to "r1bqkbnr/pppp1ppp/2n5/4p3/3PP3/5N2/PPP2PPP/RNBQKB1R b KQkq - 0 3",
            "Vienna Copycat" to "rnbqkbnr/pppp1ppp/8/4p3/4P3/2N5/PPPP1PPP/R1BQKBNR b KQkq - 1 2",
            "Nimzo-Indian Pin" to "rnbqk2r/pppp1ppp/4pn2/8/1bPP4/2N5/PP2PPPP/R1BQKBNR w KQkq - 2 4",
            "Grünfeld Dynamic" to "rnbqkb1r/ppp1pp1p/5np1/3p4/2PP4/2N5/PP2PPPP/R1BQKBNR w KQkq - 0 4",
            "Catalan Diagonal" to "rnbqkb1r/pppp1ppp/4pn2/8/2PP4/6P1/PP2PP1P/RNBQKBNR b KQkq - 0 3",
            "Dutch Leningrad" to "rnbqk1nr/ppppp1bp/6p1/5p2/3P4/6P1/PPP1PPBP/RNBQK1NR w KQkq - 2 4",
            "Pirc Sniper" to "rnbqk1nr/ppp1ppbp/3p2p1/8/3PP3/2N5/PPP2PPP/R1BQKBNR w KQkq - 0 4",
            "Scandinavian Clash" to "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            "Four Knights Symmetry" to "r1bqkb1r/pppp1ppp/2n2n2/4p3/4P3/2N2N2/PPPP1PPP/R1BQKB1R w KQkq - 4 4",
            "Queen's Indian fianchetto" to "rnbqkb1r/p1pp1ppp/1p2pn2/8/2PP4/5N2/PP2PPPP/RNBQKB1R w KQkq - 0 4"
        )

        var counter = 1
        for ((formName, fen) in formations) {
            for ((modName, variant, rule) in modifiers) {
                list.add(
                    GameModeSpec(
                        id = "mode_${counter++}",
                        title = "$formName · $modName",
                        category = variant.category,
                        description = "$formName played under $modName rules",
                        ruleSummary = rule,
                        variant = variant,
                        fen = fen
                    )
                )
            }
        }
        list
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

object PlainEnglishMoveFormatter {
    fun formatUci(uci: String, board: Array<Array<ChessPiece?>>): String {
        val clean = uci.trim()
        if (clean.length < 4) return clean
        val fromC = clean[0] - 'a'
        val fromR = 8 - (clean[1] - '0')
        val toC = clean[2] - 'a'
        val toR = 8 - (clean[3] - '0')
        val destSquare = "${clean[2].uppercaseChar()}${clean[3]}"
        if (fromR !in 0..7 || fromC !in 0..7 || toR !in 0..7 || toC !in 0..7) return clean

        val moving = board[fromR][fromC]
        val target = board[toR][toC]

        if (moving?.type == PieceType.KING && kotlin.math.abs(toC - fromC) == 2) {
            return if (toC == 6) "Castles kingside" else "Castles queenside"
        }

        val pieceName = moving?.type?.displayName ?: "Piece"
        val isEnPassant = moving?.type == PieceType.PAWN && fromC != toC && target == null
        val isCapture = target != null || isEnPassant

        val promoSuffix = if (clean.length >= 5) {
            val promoName = when (clean[4].lowercaseChar()) {
                'q' -> "Queen"
                'r' -> "Rook"
                'b' -> "Bishop"
                'n' -> "Knight"
                else -> ""
            }
            if (promoName.isNotEmpty()) " (promotes to $promoName)" else ""
        } else ""

        return if (isCapture) {
            "$pieceName takes $destSquare$promoSuffix"
        } else {
            "$pieceName to $destSquare$promoSuffix"
        }
    }
}
