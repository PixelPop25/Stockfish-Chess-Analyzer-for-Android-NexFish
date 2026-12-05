package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.random.Random

/**
 * Full legal-move chess controller.
 * - Pseudo-legal generation filtered so the moving side's king is never left in check.
 * - Detects check, checkmate, stalemate.
 * - Supports undo via history stack.
 * - Basic castling + promotion (queen default). En-passant not yet fully tracked for simplicity
 *   but king-safety filtering is strict.
 */
class ChessBoardController(
    var variant: GameVariant = GameVariant.STANDARD
) {
    val board: Array<Array<ChessPiece?>> = Array(8) { arrayOfNulls(8) }
    var activeColor: PieceColor = PieceColor.WHITE
    var fullMoveNumber: Int = 1
    var halfMoveClock: Int = 0

    // Castling rights (simplified: true if still available)
    var whiteCanCastleKingside = true
    var whiteCanCastleQueenside = true
    var blackCanCastleKingside = true
    var blackCanCastleQueenside = true

    // Game state
    var isCheckmate: Boolean = false
    var isStalemate: Boolean = false
    var isInCheck: Boolean = false
    var gameOverReason: String? = null

    // History for undo
    private data class Snapshot(
        val fen: String,
        val whiteCastleK: Boolean,
        val whiteCastleQ: Boolean,
        val blackCastleK: Boolean,
        val blackCastleQ: Boolean,
        val halfMove: Int,
        val fullMove: Int,
        val uci: String,
        val san: String
    )
    private val history = mutableListOf<Snapshot>()
    val moveHistoryUci: List<String> get() = history.map { it.uci }
    val moveHistorySan: List<String> get() = history.map { it.san }

    private val _moveRecords = mutableListOf<MoveRecord>()
    val moveRecords: List<MoveRecord> get() = _moveRecords.toList()

    init {
        resetBoard(variant)
    }

    fun resetBoard(selectedVariant: GameVariant = variant) {
        variant = selectedVariant
        for (r in 0..7) for (c in 0..7) board[r][c] = null
        activeColor = PieceColor.WHITE
        fullMoveNumber = 1
        halfMoveClock = 0
        whiteCanCastleKingside = true
        whiteCanCastleQueenside = true
        blackCanCastleKingside = true
        blackCanCastleQueenside = true
        isCheckmate = false
        isStalemate = false
        isInCheck = false
        gameOverReason = null
        history.clear()
        _moveRecords.clear()

        when (variant) {
            GameVariant.STANDARD, GameVariant.MANDATORY_CAPTURE, GameVariant.ATOMIC, GameVariant.NUCLEAR_BISHOPS,
            GameVariant.THREE_CHECK, GameVariant.KING_OF_THE_HILL, GameVariant.ANTICHESS,
            GameVariant.NO_CASTLING, GameVariant.BLITZ_START, GameVariant.FIANCHETTO_BOTH -> setupStandard()
            GameVariant.CHESS_960, GameVariant.CHESS_960_2, GameVariant.CHESS_960_3 -> setupChess960()
            GameVariant.NO_KNIGHTS, GameVariant.KNIGHT_ODDS -> {
                setupStandard()
                board[7][1] = null
                if (variant == GameVariant.NO_KNIGHTS) {
                    board[0][1] = null; board[0][6] = null; board[7][6] = null
                }
            }
            GameVariant.HORDE -> setupHorde()
            GameVariant.PAWN_ARMY -> setupPawnArmy()
            GameVariant.QUEEN_ODDS -> { setupStandard(); board[7][3] = null }
            GameVariant.ROOK_ODDS -> { setupStandard(); board[7][0] = null; whiteCanCastleQueenside = false }
            GameVariant.UPSIDE_DOWN -> setupUpsideDown()
            GameVariant.HALF_BOARD -> setupHalfBoard()
            GameVariant.ONLY_KNIGHTS_BISHOPS -> setupMinorsOnly()
            GameVariant.ENDGAME_KPK -> setupEndgameKPK()
            GameVariant.ENDGAME_KRK -> setupEndgameKRK()
            GameVariant.ENDGAME_KQK -> setupEndgameKQK()
            GameVariant.ENDGAME_KBNK -> setupEndgameKBNK()
            GameVariant.BISHOPS_ONLY -> setupBishopsOnly()
            GameVariant.KNIGHTS_ONLY -> setupKnightsOnly()
            GameVariant.ROOKS_ONLY -> setupRooksOnly()
            GameVariant.QUEENS_DUEL -> setupQueensDuel()
            GameVariant.PAWN_ENDGAME -> setupPawnEndgame()
            GameVariant.RACING_KINGS -> setupRacingKings()
        }
        if (variant == GameVariant.NO_CASTLING) {
            whiteCanCastleKingside = false; whiteCanCastleQueenside = false
            blackCanCastleKingside = false; blackCanCastleQueenside = false
        }
        updateCheckStatus()
    }

    private fun setupStandard() {
        val backRank = listOf(
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
        )
        for (c in 0..7) {
            board[0][c] = ChessPiece(backRank[c], PieceColor.BLACK)
            board[1][c] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
            board[6][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
            board[7][c] = ChessPiece(backRank[c], PieceColor.WHITE)
        }
    }

    private fun setupChess960() {
        val rank = arrayOfNulls<PieceType>(8)
        val lightSquares = listOf(1, 3, 5, 7)
        val darkSquares = listOf(0, 2, 4, 6)
        rank[lightSquares.random()] = PieceType.BISHOP
        rank[darkSquares.random()] = PieceType.BISHOP

        val empty1 = (0..7).filter { rank[it] == null }.toMutableList()
        rank[empty1.removeAt(Random.nextInt(empty1.size))] = PieceType.QUEEN
        rank[empty1.removeAt(Random.nextInt(empty1.size))] = PieceType.KNIGHT
        rank[empty1.removeAt(Random.nextInt(empty1.size))] = PieceType.KNIGHT

        empty1.sort()
        rank[empty1[0]] = PieceType.ROOK
        rank[empty1[1]] = PieceType.KING
        rank[empty1[2]] = PieceType.ROOK

        for (c in 0..7) {
            board[0][c] = ChessPiece(rank[c]!!, PieceColor.BLACK)
            board[1][c] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
            board[6][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
            board[7][c] = ChessPiece(rank[c]!!, PieceColor.WHITE)
        }
        // 960 castling is more complex; disable for now
        whiteCanCastleKingside = false
        whiteCanCastleQueenside = false
        blackCanCastleKingside = false
        blackCanCastleQueenside = false
    }

    private fun setupHorde() {
        val backRank = listOf(
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
        )
        for (c in 0..7) {
            board[0][c] = ChessPiece(backRank[c], PieceColor.BLACK)
            board[1][c] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
        }
        for (r in 4..7) {
            for (c in 0..7) {
                board[r][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
            }
        }
        for (c in listOf(1, 2, 5, 6)) {
            board[3][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
        }
        whiteCanCastleKingside = false
        whiteCanCastleQueenside = false
    }

    private fun setupPawnArmy() {
        // Black: full army. White: king + two rook-pawns rows — both kings present.
        setupStandard()
        // Strip white minors/queen/rooks; keep king + pawns, add extra pawn row
        for (c in 0..7) {
            if (c != 4) board[7][c] = null
            board[5][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
        }
        whiteCanCastleKingside = false
        whiteCanCastleQueenside = false
    }

    private fun setupUpsideDown() {
        setupStandard()
        // Swap pawn rows
        for (c in 0..7) {
            val w = board[6][c]; val b = board[1][c]
            board[6][c] = b; board[1][c] = w
        }
    }

    private fun setupHalfBoard() {
        setupStandard()
        for (r in 0..7) for (c in 4..7) board[r][c] = null
    }

    private fun setupMinorsOnly() {
        setupStandard()
        for (c in listOf(0, 3, 7)) { board[0][c] = null; board[7][c] = null }
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun clearAll() { for (r in 0..7) for (c in 0..7) board[r][c] = null }

    private fun setupEndgameKPK() {
        clearAll()
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        board[4][4] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupEndgameKRK() {
        clearAll()
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[7][0] = ChessPiece(PieceType.ROOK, PieceColor.WHITE)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupEndgameKQK() {
        clearAll()
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[7][3] = ChessPiece(PieceType.QUEEN, PieceColor.WHITE)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupEndgameKBNK() {
        clearAll()
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[7][2] = ChessPiece(PieceType.BISHOP, PieceColor.WHITE)
        board[7][1] = ChessPiece(PieceType.KNIGHT, PieceColor.WHITE)
        board[0][6] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupBishopsOnly() {
        setupStandard()
        for (c in listOf(0, 1, 3, 6, 7)) { board[0][c] = null; board[7][c] = null }
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupKnightsOnly() {
        setupStandard()
        for (c in listOf(0, 2, 3, 5, 7)) { board[0][c] = null; board[7][c] = null }
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupRooksOnly() {
        setupStandard()
        for (c in listOf(1, 2, 3, 5, 6)) { board[0][c] = null; board[7][c] = null }
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupQueensDuel() {
        setupStandard()
        board[7][1] = ChessPiece(PieceType.QUEEN, PieceColor.WHITE)
        board[7][6] = ChessPiece(PieceType.QUEEN, PieceColor.WHITE)
        board[0][1] = ChessPiece(PieceType.QUEEN, PieceColor.BLACK)
        board[0][6] = ChessPiece(PieceType.QUEEN, PieceColor.BLACK)
    }

    private fun setupPawnEndgame() {
        setupStandard()
        for (c in 0..7) { board[0][c] = null; board[7][c] = null }
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    private fun setupRacingKings() {
        clearAll()
        board[7][4] = ChessPiece(PieceType.KING, PieceColor.WHITE)
        board[7][3] = ChessPiece(PieceType.QUEEN, PieceColor.WHITE)
        board[7][2] = ChessPiece(PieceType.ROOK, PieceColor.WHITE)
        board[7][5] = ChessPiece(PieceType.ROOK, PieceColor.WHITE)
        board[7][1] = ChessPiece(PieceType.KNIGHT, PieceColor.WHITE)
        board[7][6] = ChessPiece(PieceType.KNIGHT, PieceColor.WHITE)
        board[7][0] = ChessPiece(PieceType.BISHOP, PieceColor.WHITE)
        board[7][7] = ChessPiece(PieceType.BISHOP, PieceColor.WHITE)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        board[0][3] = ChessPiece(PieceType.QUEEN, PieceColor.BLACK)
        board[0][2] = ChessPiece(PieceType.ROOK, PieceColor.BLACK)
        board[0][5] = ChessPiece(PieceType.ROOK, PieceColor.BLACK)
        board[0][1] = ChessPiece(PieceType.KNIGHT, PieceColor.BLACK)
        board[0][6] = ChessPiece(PieceType.KNIGHT, PieceColor.BLACK)
        board[0][0] = ChessPiece(PieceType.BISHOP, PieceColor.BLACK)
        board[0][7] = ChessPiece(PieceType.BISHOP, PieceColor.BLACK)
        whiteCanCastleKingside = false; whiteCanCastleQueenside = false
        blackCanCastleKingside = false; blackCanCastleQueenside = false
    }

    // ---------- Attack & Check ----------

    fun isSquareAttacked(r: Int, c: Int, byColor: PieceColor): Boolean {
        // Pawns
        val pawnDir = if (byColor == PieceColor.WHITE) 1 else -1
        for (dc in listOf(-1, 1)) {
            val pr = r + pawnDir
            val pc = c + dc
            if (pr in 0..7 && pc in 0..7) {
                val p = board[pr][pc]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
            }
        }
        // Knights
        val knightJumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in knightJumps) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }
        // King
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }
        // Sliding pieces
        val rookDirs = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        val bishopDirs = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        for ((dr, dc) in rookDirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }
        for ((dr, dc) in bishopDirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }
        return false
    }

    fun findKing(color: PieceColor): Pair<Int, Int>? {
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c]
            if (p != null && p.color == color && p.type == PieceType.KING) return r to c
        }
        return null
    }

    private fun updateCheckStatus() {
        // Atomic / Nuclear: missing king = instant loss for that side
        val whiteKing = findKing(PieceColor.WHITE)
        val blackKing = findKing(PieceColor.BLACK)
        if (variant == GameVariant.ATOMIC || variant == GameVariant.NUCLEAR_BISHOPS) {
            when {
                whiteKing == null && blackKing == null -> {
                    isCheckmate = true; isStalemate = false
                    gameOverReason = "Both kings exploded — draw"
                    isInCheck = false
                    return
                }
                whiteKing == null -> {
                    isCheckmate = true; isStalemate = false
                    gameOverReason = "White king exploded — Black wins"
                    isInCheck = false
                    return
                }
                blackKing == null -> {
                    isCheckmate = true; isStalemate = false
                    gameOverReason = "Black king exploded — White wins"
                    isInCheck = false
                    return
                }
            }
        }

        // Antichess: win by having zero pieces, or by being stalemated (no legal moves)
        if (variant == GameVariant.ANTICHESS) {
            val whiteCount = countPieces(PieceColor.WHITE)
            val blackCount = countPieces(PieceColor.BLACK)
            if (whiteCount == 0) {
                isCheckmate = true; isStalemate = false; isInCheck = false
                gameOverReason = "White lost all pieces — White wins (Antichess)"
                return
            }
            if (blackCount == 0) {
                isCheckmate = true; isStalemate = false; isInCheck = false
                gameOverReason = "Black lost all pieces — Black wins (Antichess)"
                return
            }
            isInCheck = false // checks do not matter in antichess
            val hasLegal = hasAnyLegalMove()
            if (!hasLegal) {
                // Side to move cannot move → that side WINS in antichess
                isCheckmate = true; isStalemate = false
                gameOverReason = if (activeColor == PieceColor.WHITE)
                    "White has no moves — White wins (Antichess)"
                else
                    "Black has no moves — Black wins (Antichess)"
            } else {
                isCheckmate = false; isStalemate = false; gameOverReason = null
            }
            return
        }

        // King of the Hill
        if (variant == GameVariant.KING_OF_THE_HILL) {
            val centers = setOf(3 to 3, 3 to 4, 4 to 3, 4 to 4)
            if (whiteKing != null && (whiteKing.first to whiteKing.second) in centers) {
                isCheckmate = true; gameOverReason = "White king reached the hill"
                isInCheck = false; return
            }
            if (blackKing != null && (blackKing.first to blackKing.second) in centers) {
                isCheckmate = true; gameOverReason = "Black king reached the hill"
                isInCheck = false; return
            }
        }

        val kingPos = findKing(activeColor)
        isInCheck = if (kingPos != null) {
            isSquareAttacked(kingPos.first, kingPos.second, opposite(activeColor))
        } else {
            false
        }

        val hasLegal = hasAnyLegalMove()
        if (!hasLegal) {
            if (isInCheck) {
                isCheckmate = true
                gameOverReason = if (activeColor == PieceColor.WHITE) "Black wins by checkmate" else "White wins by checkmate"
            } else {
                isStalemate = true
                gameOverReason = "Draw by stalemate"
            }
        } else {
            isCheckmate = false
            isStalemate = false
            gameOverReason = null
        }
    }

    private fun countPieces(color: PieceColor): Int {
        var n = 0
        for (r in 0..7) for (c in 0..7) {
            if (board[r][c]?.color == color) n++
        }
        return n
    }

    /**
     * Atomic Chess explosion: destroy capturer on (tr,tc) and all adjacent non-pawn pieces.
     * Captured square is the epicenter (already occupied by capturer before blast).
     */
    private fun applyAtomicExplosion(tr: Int, tc: Int, moverColor: PieceColor) {
        // Remove capturer (sits on capture square)
        board[tr][tc] = null
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = tr + dr
            val nc = tc + dc
            if (nr !in 0..7 || nc !in 0..7) continue
            val p = board[nr][nc] ?: continue
            // Pawns immune to blast (Lichess-style), kings & others die
            if (p.type != PieceType.PAWN) {
                board[nr][nc] = null
            }
        }
    }

    /** Nuclear Bishops: 3×3 blast including epicenter; everything dies (including pawns). */
    private fun applyNuclearBishopExplosion(tr: Int, tc: Int) {
        for (dr in -1..1) for (dc in -1..1) {
            val nr = tr + dr
            val nc = tc + dc
            if (nr in 0..7 && nc in 0..7) {
                board[nr][nc] = null
            }
        }
    }

    private fun opposite(c: PieceColor) = if (c == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE

    // ---------- Legal moves ----------

    fun getLegalTargets(fromR: Int, fromC: Int): List<Pair<Int, Int>> {
        if (isCheckmate || isStalemate) return emptyList()
        val piece = board[fromR][fromC] ?: return emptyList()
        if (piece.color != activeColor) return emptyList()

        val candidates = generatePseudoLegal(fromR, fromC, piece).toMutableList()

        // Castling
        if (piece.type == PieceType.KING && fromC == 4 && (fromR == 7 || fromR == 0)) {
            candidates.addAll(generateCastlingTargets(fromR, piece.color))
        }

        // Mandatory capture filter (Bloodlust + Antichess)
        if (variant == GameVariant.MANDATORY_CAPTURE || variant == GameVariant.ANTICHESS) {
            val anyCapture = anyCaptureAvailable(activeColor)
            if (anyCapture) {
                return candidates.filter { (tr, tc) ->
                    board[tr][tc] != null && isMoveLegal(fromR, fromC, tr, tc)
                }
            }
        }

        // Atomic / Nuclear: still filter self-check (king adjacent to own explosion is handled post-move)
        return candidates.filter { (tr, tc) -> isMoveLegal(fromR, fromC, tr, tc) }
    }

    private fun isMoveLegal(fromR: Int, fromC: Int, toR: Int, toC: Int): Boolean {
        val moving = board[fromR][fromC] ?: return false
        // Antichess: checks are irrelevant
        if (variant == GameVariant.ANTICHESS) return true

        val captured = board[toR][toC]

        board[toR][toC] = moving
        board[fromR][fromC] = null

        // Atomic suicide filter: after simulated capture+blast, own king must survive
        if ((variant == GameVariant.ATOMIC || variant == GameVariant.NUCLEAR_BISHOPS) && captured != null) {
            // simulate blast on temp board state
            val backup = Array(8) { r -> Array(8) { c -> board[r][c] } }
            if (variant == GameVariant.ATOMIC) {
                board[toR][toC] = null
                for (dr in -1..1) for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = toR + dr; val nc = toC + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val p = board[nr][nc]
                        if (p != null && p.type != PieceType.PAWN) board[nr][nc] = null
                    }
                }
            } else if (variant == GameVariant.NUCLEAR_BISHOPS && moving.type == PieceType.BISHOP) {
                for (dr in -1..1) for (dc in -1..1) {
                    val nr = toR + dr; val nc = toC + dc
                    if (nr in 0..7 && nc in 0..7) board[nr][nc] = null
                }
            }
            val ownKingAlive = findKing(moving.color) != null
            // restore
            for (r in 0..7) for (c in 0..7) board[r][c] = backup[r][c]
            board[fromR][fromC] = moving
            board[toR][toC] = captured
            if (!ownKingAlive) return false
            // fall through to normal check test on non-blast state
            board[toR][toC] = moving
            board[fromR][fromC] = null
        }

        val kingPos = findKing(moving.color)
        val safe = kingPos == null || !isSquareAttacked(kingPos.first, kingPos.second, opposite(moving.color))

        board[fromR][fromC] = moving
        board[toR][toC] = captured

        return safe
    }

    private fun hasAnyLegalMove(): Boolean {
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c]
            if (p != null && p.color == activeColor) {
                if (getLegalTargets(r, c).isNotEmpty()) return true
            }
        }
        return false
    }

    private fun anyCaptureAvailable(color: PieceColor): Boolean {
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c]
            if (p != null && p.color == color) {
                val targets = generatePseudoLegal(r, c, p)
                if (targets.any { (tr, tc) -> board[tr][tc] != null }) return true
            }
        }
        return false
    }

    private fun generatePseudoLegal(r: Int, c: Int, piece: ChessPiece): List<Pair<Int, Int>> {
        val targets = mutableListOf<Pair<Int, Int>>()
        fun inBounds(nr: Int, nc: Int) = nr in 0..7 && nc in 0..7
        fun canLand(nr: Int, nc: Int) = inBounds(nr, nc) && board[nr][nc]?.color != piece.color

        when (piece.type) {
            PieceType.PAWN -> {
                val dir = if (piece.color == PieceColor.WHITE) -1 else 1
                val startRow = if (piece.color == PieceColor.WHITE) 6 else 1
                if (inBounds(r + dir, c) && board[r + dir][c] == null) {
                    targets.add(r + dir to c)
                    if (r == startRow && board[r + 2 * dir][c] == null) {
                        targets.add(r + 2 * dir to c)
                    }
                }
                for (dc in listOf(-1, 1)) {
                    if (inBounds(r + dir, c + dc) && board[r + dir][c + dc]?.color != null &&
                        board[r + dir][c + dc]?.color != piece.color
                    ) {
                        targets.add(r + dir to c + dc)
                    }
                }
            }
            PieceType.KNIGHT -> {
                val jumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for ((dr, dc) in jumps) if (canLand(r + dr, c + dc)) targets.add(r + dr to c + dc)
            }
            PieceType.KING -> {
                for (dr in -1..1) for (dc in -1..1) {
                    if ((dr != 0 || dc != 0) && canLand(r + dr, c + dc)) targets.add(r + dr to c + dc)
                }
            }
            PieceType.ROOK -> slide(r, c, piece.color, listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1), targets)
            PieceType.BISHOP -> slide(r, c, piece.color, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1), targets)
            PieceType.QUEEN -> slide(
                r, c, piece.color,
                listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, -1 to 1, 1 to -1, 1 to 1),
                targets
            )
        }
        return targets
    }

    private fun generateCastlingTargets(row: Int, color: PieceColor): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        val enemy = opposite(color)
        val canK = if (color == PieceColor.WHITE) whiteCanCastleKingside else blackCanCastleKingside
        val canQ = if (color == PieceColor.WHITE) whiteCanCastleQueenside else blackCanCastleQueenside

        // Kingside
        if (canK && board[row][5] == null && board[row][6] == null &&
            board[row][7]?.type == PieceType.ROOK && board[row][7]?.color == color
        ) {
            if (!isSquareAttacked(row, 4, enemy) &&
                !isSquareAttacked(row, 5, enemy) &&
                !isSquareAttacked(row, 6, enemy)
            ) {
                result.add(row to 6)
            }
        }
        // Queenside
        if (canQ && board[row][1] == null && board[row][2] == null && board[row][3] == null &&
            board[row][0]?.type == PieceType.ROOK && board[row][0]?.color == color
        ) {
            if (!isSquareAttacked(row, 4, enemy) &&
                !isSquareAttacked(row, 3, enemy) &&
                !isSquareAttacked(row, 2, enemy)
            ) {
                result.add(row to 2)
            }
        }
        return result
    }

    private fun slide(
        r: Int, c: Int, color: PieceColor,
        dirs: List<Pair<Int, Int>>, out: MutableList<Pair<Int, Int>>
    ) {
        for ((dr, dc) in dirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val occupant = board[nr][nc]
                if (occupant == null) {
                    out.add(nr to nc)
                } else {
                    if (occupant.color != color) out.add(nr to nc)
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    // ---------- Make / Undo moves ----------

    fun makeMove(fromR: Int, fromC: Int, toR: Int, toC: Int, promotion: PieceType = PieceType.QUEEN): String? {
        if (isCheckmate || isStalemate) return null
        val legal = getLegalTargets(fromR, fromC)
        if ((toR to toC) !in legal) return null

        val movingPiece = board[fromR][fromC] ?: return null
        val captured = board[toR][toC]
        val isCapture = captured != null
        val isPawnMove = movingPiece.type == PieceType.PAWN

        // Save snapshot for undo
        val san = generateSan(fromR, fromC, toR, toC, movingPiece, isCapture, promotion)
        val uci = buildUci(fromR, fromC, toR, toC, movingPiece, promotion)
        history.add(
            Snapshot(
                fen = toFen(),
                whiteCastleK = whiteCanCastleKingside,
                whiteCastleQ = whiteCanCastleQueenside,
                blackCastleK = blackCanCastleKingside,
                blackCastleQ = blackCanCastleQueenside,
                halfMove = halfMoveClock,
                fullMove = fullMoveNumber,
                uci = uci,
                san = san
            )
        )

        // Handle castling rook move
        if (movingPiece.type == PieceType.KING && abs(toC - fromC) == 2) {
            if (toC == 6) { // kingside
                board[fromR][5] = board[fromR][7]
                board[fromR][7] = null
            } else if (toC == 2) { // queenside
                board[fromR][3] = board[fromR][0]
                board[fromR][0] = null
            }
        }

        // Promotion
        val finalPiece = if (movingPiece.type == PieceType.PAWN && (toR == 0 || toR == 7)) {
            ChessPiece(promotion, movingPiece.color)
        } else {
            movingPiece
        }

        board[toR][toC] = finalPiece
        board[fromR][fromC] = null

        // ---- Variant explosions ----
        val didCapture = captured != null
        if (didCapture && variant == GameVariant.ATOMIC) {
            applyAtomicExplosion(toR, toC, moverColor = movingPiece.color)
        } else if (didCapture && variant == GameVariant.NUCLEAR_BISHOPS && movingPiece.type == PieceType.BISHOP) {
            applyNuclearBishopExplosion(toR, toC)
        }

        // Update castling rights
        if (movingPiece.type == PieceType.KING) {
            if (movingPiece.color == PieceColor.WHITE) {
                whiteCanCastleKingside = false
                whiteCanCastleQueenside = false
            } else {
                blackCanCastleKingside = false
                blackCanCastleQueenside = false
            }
        }
        if (movingPiece.type == PieceType.ROOK) {
            if (fromR == 7 && fromC == 0) whiteCanCastleQueenside = false
            if (fromR == 7 && fromC == 7) whiteCanCastleKingside = false
            if (fromR == 0 && fromC == 0) blackCanCastleQueenside = false
            if (fromR == 0 && fromC == 7) blackCanCastleKingside = false
        }
        // Rook captured
        if (captured?.type == PieceType.ROOK) {
            if (toR == 7 && toC == 0) whiteCanCastleQueenside = false
            if (toR == 7 && toC == 7) whiteCanCastleKingside = false
            if (toR == 0 && toC == 0) blackCanCastleQueenside = false
            if (toR == 0 && toC == 7) blackCanCastleKingside = false
        }

        // Clocks
        if (isCapture || isPawnMove) halfMoveClock = 0 else halfMoveClock++
        val mover = activeColor
        val moveNumber = fullMoveNumber
        if (activeColor == PieceColor.BLACK) fullMoveNumber++

        activeColor = opposite(activeColor)
        updateCheckStatus()

        _moveRecords.add(
            MoveRecord(
                ply = _moveRecords.size + 1,
                moveNumber = moveNumber,
                color = mover,
                san = san,
                uci = uci,
                fenAfter = toFen(),
                evalCp = 0,
                classification = MoveClassification.BEST
            )
        )
        return uci
    }

    fun undoMove(): Boolean {
        if (history.isEmpty()) return false
        val snap = history.removeAt(history.lastIndex)
        if (_moveRecords.isNotEmpty()) _moveRecords.removeAt(_moveRecords.lastIndex)
        loadFen(snap.fen)
        whiteCanCastleKingside = snap.whiteCastleK
        whiteCanCastleQueenside = snap.whiteCastleQ
        blackCanCastleKingside = snap.blackCastleK
        blackCanCastleQueenside = snap.blackCastleQ
        halfMoveClock = snap.halfMove
        fullMoveNumber = snap.fullMove
        isCheckmate = false
        isStalemate = false
        gameOverReason = null
        updateCheckStatus()
        return true
    }

    fun canUndo(): Boolean = history.isNotEmpty()

    private fun buildUci(fromR: Int, fromC: Int, toR: Int, toC: Int, piece: ChessPiece, promo: PieceType): String {
        val base = "${'a' + fromC}${8 - fromR}${'a' + toC}${8 - toR}"
        return if (piece.type == PieceType.PAWN && (toR == 0 || toR == 7)) {
            base + promo.symbol.lowercaseChar()
        } else base
    }

    private fun generateSan(
        fromR: Int, fromC: Int, toR: Int, toC: Int,
        piece: ChessPiece, isCapture: Boolean, promo: PieceType
    ): String {
        if (piece.type == PieceType.KING && abs(toC - fromC) == 2) {
            return if (toC == 6) "O-O" else "O-O-O"
        }
        val sb = StringBuilder()
        if (piece.type != PieceType.PAWN) sb.append(piece.type.symbol)
        if (isCapture) {
            if (piece.type == PieceType.PAWN) sb.append('a' + fromC)
            sb.append('x')
        }
        sb.append('a' + toC)
        sb.append(8 - toR)
        if (piece.type == PieceType.PAWN && (toR == 0 || toR == 7)) {
            sb.append('=').append(promo.symbol)
        }
        // Check / mate suffix added after the move is applied by caller if desired
        return sb.toString()
    }

    // ---------- FEN / load ----------

    fun toFen(): String {
        val sb = StringBuilder()
        for (r in 0..7) {
            var emptyCount = 0
            for (c in 0..7) {
                val p = board[r][c]
                if (p == null) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    val ch = p.type.symbol
                    sb.append(if (p.color == PieceColor.WHITE) ch.uppercaseChar() else ch.lowercaseChar())
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (r < 7) sb.append('/')
        }
        val turnChar = if (activeColor == PieceColor.WHITE) 'w' else 'b'
        val castling = buildString {
            if (whiteCanCastleKingside) append('K')
            if (whiteCanCastleQueenside) append('Q')
            if (blackCanCastleKingside) append('k')
            if (blackCanCastleQueenside) append('q')
            if (isEmpty()) append('-')
        }
        sb.append(" $turnChar $castling - $halfMoveClock $fullMoveNumber")
        return sb.toString()
    }

    fun loadFen(fen: String) {
        val parts = fen.split(" ")
        val rows = parts[0].split("/")
        for (r in 0..7) {
            var c = 0
            for (ch in rows.getOrElse(r) { "8" }) {
                if (ch.isDigit()) {
                    repeat(ch.digitToInt()) {
                        if (c < 8) board[r][c++] = null
                    }
                } else {
                    val color = if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
                    val type = when (ch.uppercaseChar()) {
                        'P' -> PieceType.PAWN
                        'N' -> PieceType.KNIGHT
                        'B' -> PieceType.BISHOP
                        'R' -> PieceType.ROOK
                        'Q' -> PieceType.QUEEN
                        else -> PieceType.KING
                    }
                    if (c < 8) board[r][c++] = ChessPiece(type, color)
                }
            }
        }
        activeColor = if (parts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        val castling = parts.getOrNull(2) ?: "-"
        whiteCanCastleKingside = 'K' in castling
        whiteCanCastleQueenside = 'Q' in castling
        blackCanCastleKingside = 'k' in castling
        blackCanCastleQueenside = 'q' in castling
        halfMoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        fullMoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1
        isCheckmate = false
        isStalemate = false
        gameOverReason = null
        updateCheckStatus()
    }

    fun copyState(): String = toFen()

    // Backward-compatible aliases used by older UI code
    fun getPseudoLegalTargets(fromR: Int, fromC: Int): List<Pair<Int, Int>> = getLegalTargets(fromR, fromC)


    /** Update the most recent move with engine-based classification. */
    fun classifyLastMove(
        evalCpBefore: Int,
        evalCpAfter: Int,
        bestUciBefore: String?
    ) {
        if (_moveRecords.isEmpty()) return
        val last = _moveRecords.last()
        val (cls, cpl) = MoveClassifier.classify(
            playedUci = last.uci,
            bestUciBefore = bestUciBefore,
            evalCpBefore = evalCpBefore,
            evalCpAfter = evalCpAfter,
            mover = last.color
        )
        _moveRecords[_moveRecords.lastIndex] = last.copy(
            classification = cls,
            evalCp = cpl
        )
    }

    fun lastMoveClassification(): MoveClassification? = _moveRecords.lastOrNull()?.classification

    fun applyUciMove(uci: String): Boolean {
        if (uci.length < 4) return false
        val fromC = uci[0] - 'a'
        val fromR = 8 - (uci[1] - '0')
        val toC = uci[2] - 'a'
        val toR = 8 - (uci[3] - '0')
        if (fromR !in 0..7 || fromC !in 0..7 || toR !in 0..7 || toC !in 0..7) return false
        val promo = if (uci.length >= 5) {
            when (uci[4].lowercaseChar()) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> PieceType.QUEEN
            }
        } else PieceType.QUEEN
        return makeMove(fromR, fromC, toR, toC, promo) != null
    }

    fun applySanMove(san: String): Boolean {
        val clean = san.replace("+", "").replace("#", "").trim()
        if (clean == "O-O" || clean == "0-0") {
            val row = if (activeColor == PieceColor.WHITE) 7 else 0
            return makeMove(row, 4, row, 6) != null
        }
        if (clean == "O-O-O" || clean == "0-0-0") {
            val row = if (activeColor == PieceColor.WHITE) 7 else 0
            return makeMove(row, 4, row, 2) != null
        }

        val promoMatch = Regex("=([QRNB])$").find(clean)
        val promoType = promoMatch?.groupValues?.get(1)?.let { sym ->
            PieceType.entries.find { it.symbol.toString() == sym }
        } ?: PieceType.QUEEN
        val withoutPromo = promoMatch?.let { clean.substring(0, it.range.first) } ?: clean

        val sqMatch = Regex("([a-h])([1-8])$").find(withoutPromo) ?: return false
        val toC = sqMatch.groupValues[1][0] - 'a'
        val toR = 8 - sqMatch.groupValues[2][0].digitToInt()
        val prefix = withoutPromo.substring(0, sqMatch.range.first).replace("x", "")

        val pieceType = when {
            prefix.isEmpty() || prefix.first().isLowerCase() -> PieceType.PAWN
            else -> PieceType.entries.find { it.symbol == prefix.first() } ?: PieceType.PAWN
        }
        val hint = if (pieceType == PieceType.PAWN) {
            prefix.filter { it in 'a'..'h' || it in '1'..'8' }
        } else {
            prefix.drop(1)
        }

        for (r in 0..7) {
            for (c in 0..7) {
                val p = board[r][c]
                if (p != null && p.color == activeColor && p.type == pieceType) {
                    val fileChar = ('a' + c).toString()
                    val rankChar = (8 - r).toString()
                    val matchesHint = hint.all { h -> h.toString() == fileChar || h.toString() == rankChar }
                    if (matchesHint && (toR to toC) in getLegalTargets(r, c)) {
                        return makeMove(r, c, toR, toC, promoType) != null
                    }
                }
            }
        }
        return false
    }
}
