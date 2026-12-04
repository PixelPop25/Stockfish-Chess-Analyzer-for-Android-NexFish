package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.random.Random

class ChessBoardController(
    var variant: GameVariant = GameVariant.STANDARD
) {
    val board: Array<Array<ChessPiece?>> = Array(8) { arrayOfNulls(8) }
    var activeColor: PieceColor = PieceColor.WHITE
    var fullMoveNumber: Int = 1
    var halfMoveClock: Int = 0

    var whiteCanCastleKingside = true
    var whiteCanCastleQueenside = true
    var blackCanCastleKingside = true
    var blackCanCastleQueenside = true

    var whiteChecksGiven = 0
    var blackChecksGiven = 0

    var isCheckmate: Boolean = false
    var isStalemate: Boolean = false
    var isInCheck: Boolean = false
    var gameOverReason: String? = null

    private data class Snapshot(
        val fen: String,
        val whiteCastleK: Boolean,
        val whiteCastleQ: Boolean,
        val blackCastleK: Boolean,
        val blackCastleQ: Boolean,
        val whiteChecks: Int,
        val blackChecks: Int,
        val halfMove: Int,
        val fullMove: Int,
        val uci: String,
        val san: String
    )
    private val history = mutableListOf<Snapshot>()
    val moveHistoryUci: List<String> get() = history.map { it.uci }
    val moveHistorySan: List<String> get() = history.map { it.san }

    init {
        resetBoard(variant)
    }

    fun resetBoard(selectedVariant: GameVariant = variant, customFen: String? = selectedVariant.customFen) {
        variant = selectedVariant
        for (r in 0..7) for (c in 0..7) board[r][c] = null
        activeColor = PieceColor.WHITE
        fullMoveNumber = 1
        halfMoveClock = 0
        whiteCanCastleKingside = true
        whiteCanCastleQueenside = true
        blackCanCastleKingside = true
        blackCanCastleQueenside = true
        whiteChecksGiven = 0
        blackChecksGiven = 0
        isCheckmate = false
        isStalemate = false
        isInCheck = false
        gameOverReason = null
        history.clear()

        if (customFen != null) {
            loadFen(customFen)
            return
        }

        when (variant) {
            GameVariant.CHESS_960 -> setupChess960()
            GameVariant.NO_KNIGHTS -> {
                setupStandard()
                board[0][1] = null; board[0][6] = null
                board[7][1] = null; board[7][6] = null
            }
            GameVariant.HORDE -> setupHorde()
            GameVariant.PAWN_ARMY -> setupPawnArmy()
            else -> setupStandard()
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
        // Black: King on e8, Rooks on a8/h8, 8 Pawns on rank 7
        board[0][0] = ChessPiece(PieceType.ROOK, PieceColor.BLACK)
        board[0][4] = ChessPiece(PieceType.KING, PieceColor.BLACK)
        board[0][7] = ChessPiece(PieceType.ROOK, PieceColor.BLACK)
        for (c in 0..7) {
            board[1][c] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
            // White: Double-rank Phalanx of 15 Pawns + King on e1
            board[6][c] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
            board[7][c] = if (c == 4) ChessPiece(PieceType.KING, PieceColor.WHITE)
            else ChessPiece(PieceType.PAWN, PieceColor.WHITE)
        }
        whiteCanCastleKingside = false
        whiteCanCastleQueenside = false
    }

    fun isSquareAttacked(r: Int, c: Int, byColor: PieceColor): Boolean {
        val pawnDir = if (byColor == PieceColor.WHITE) 1 else -1
        for (dc in listOf(-1, 1)) {
            val pr = r + pawnDir
            val pc = c + dc
            if (pr in 0..7 && pc in 0..7) {
                val p = board[pr][pc]
                if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
            }
        }
        val knightJumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in knightJumps) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }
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

    private fun countPieces(color: PieceColor): Int {
        var count = 0
        for (r in 0..7) for (c in 0..7) {
            if (board[r][c]?.color == color) count++
        }
        return count
    }

    private fun updateCheckStatus() {
        val kingPos = findKing(activeColor)
        isInCheck = if (variant != GameVariant.ANTICHESS && kingPos != null) {
            isSquareAttacked(kingPos.first, kingPos.second, opposite(activeColor))
        } else {
            false
        }

        // Variant-specific instant win conditions
        if (variant == GameVariant.HORDE && countPieces(PieceColor.WHITE) == 0) {
            isCheckmate = true
            gameOverReason = "Black wins — Horde eliminated!"
            return
        }
        if (variant == GameVariant.ATOMIC) {
            if (findKing(PieceColor.WHITE) == null) {
                isCheckmate = true
                gameOverReason = "Black wins by Atomic King explosion!"
                return
            }
            if (findKing(PieceColor.BLACK) == null) {
                isCheckmate = true
                gameOverReason = "White wins by Atomic King explosion!"
                return
            }
        }
        if (variant == GameVariant.THREE_CHECK) {
            if (whiteChecksGiven >= 3) {
                isCheckmate = true
                gameOverReason = "White wins by Three-Check (3/3)!"
                return
            }
            if (blackChecksGiven >= 3) {
                isCheckmate = true
                gameOverReason = "Black wins by Three-Check (3/3)!"
                return
            }
        }
        if (variant == GameVariant.KING_OF_THE_HILL) {
            val hillSquares = setOf(3 to 3, 3 to 4, 4 to 3, 4 to 4)
            if (findKing(PieceColor.WHITE) in hillSquares) {
                isCheckmate = true
                gameOverReason = "White wins — King of the Hill!"
                return
            }
            if (findKing(PieceColor.BLACK) in hillSquares) {
                isCheckmate = true
                gameOverReason = "Black wins — King of the Hill!"
                return
            }
        }
        if (variant == GameVariant.ANTICHESS) {
            if (countPieces(PieceColor.WHITE) == 0) {
                isCheckmate = true
                gameOverReason = "White wins Antichess (all pieces lost)!"
                return
            }
            if (countPieces(PieceColor.BLACK) == 0) {
                isCheckmate = true
                gameOverReason = "Black wins Antichess (all pieces lost)!"
                return
            }
        }

        val hasLegal = hasAnyLegalMove()
        if (!hasLegal) {
            if (variant == GameVariant.ANTICHESS) {
                isCheckmate = true
                gameOverReason = if (activeColor == PieceColor.WHITE)
                    "White wins Antichess by stalemate!" else "Black wins Antichess by stalemate!"
            } else if (isInCheck) {
                isCheckmate = true
                gameOverReason = if (activeColor == PieceColor.WHITE)
                    "Black wins by checkmate" else "White wins by checkmate"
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

    private fun opposite(c: PieceColor) = if (c == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE

    fun getLegalTargets(fromR: Int, fromC: Int): List<Pair<Int, Int>> {
        if (isCheckmate || isStalemate) return emptyList()
        val piece = board[fromR][fromC] ?: return emptyList()
        if (piece.color != activeColor) return emptyList()

        val candidates = generatePseudoLegal(fromR, fromC, piece).toMutableList()

        if (variant != GameVariant.ANTICHESS && piece.type == PieceType.KING && fromC == 4 && (fromR == 7 || fromR == 0)) {
            candidates.addAll(generateCastlingTargets(fromR, piece.color))
        }

        if (variant == GameVariant.MANDATORY_CAPTURE || variant == GameVariant.ANTICHESS) {
            if (anyCaptureAvailable(activeColor)) {
                return candidates.filter { (tr, tc) ->
                    board[tr][tc] != null && isMoveLegal(fromR, fromC, tr, tc)
                }
            }
        }

        return candidates.filter { (tr, tc) -> isMoveLegal(fromR, fromC, tr, tc) }
    }

    private fun isMoveLegal(fromR: Int, fromC: Int, toR: Int, toC: Int): Boolean {
        if (variant == GameVariant.ANTICHESS) return true
        val moving = board[fromR][fromC] ?: return false
        val captured = board[toR][toC]

        if (variant == GameVariant.ATOMIC && captured != null) {
            // Cannot blow up your own King in Atomic
            val ownKing = findKing(moving.color)
            if (ownKing != null && abs(ownKing.first - toR) <= 1 && abs(ownKing.second - toC) <= 1) {
                return false
            }
            val enemyKing = findKing(opposite(moving.color))
            if (enemyKing != null && abs(enemyKing.first - toR) <= 1 && abs(enemyKing.second - toC) <= 1) {
                return true
            }
        }

        board[toR][toC] = moving
        board[fromR][fromC] = null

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
                if (targets.any { (tr, tc) -> board[tr][tc] != null && isMoveLegal(r, c, tr, tc) }) return true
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

    fun makeMove(fromR: Int, fromC: Int, toR: Int, toC: Int, promotion: PieceType = PieceType.QUEEN): String? {
        if (isCheckmate || isStalemate) return null
        val legal = getLegalTargets(fromR, fromC)
        if ((toR to toC) !in legal) return null

        val movingPiece = board[fromR][fromC] ?: return null
        val captured = board[toR][toC]
        val isCapture = captured != null
        val isPawnMove = movingPiece.type == PieceType.PAWN

        val san = generateSan(fromR, fromC, toR, toC, movingPiece, isCapture, promotion)
        val uci = buildUci(fromR, fromC, toR, toC, movingPiece, promotion)
        history.add(
            Snapshot(
                fen = toFen(),
                whiteCastleK = whiteCanCastleKingside,
                whiteCastleQ = whiteCanCastleQueenside,
                blackCastleK = blackCanCastleKingside,
                blackCastleQ = blackCanCastleQueenside,
                whiteChecks = whiteChecksGiven,
                blackChecks = blackChecksGiven,
                halfMove = halfMoveClock,
                fullMove = fullMoveNumber,
                uci = uci,
                san = san
            )
        )

        if (movingPiece.type == PieceType.KING && abs(toC - fromC) == 2) {
            if (toC == 6) {
                board[fromR][5] = board[fromR][7]
                board[fromR][7] = null
            } else if (toC == 2) {
                board[fromR][3] = board[fromR][0]
                board[fromR][0] = null
            }
        }

        val finalPiece = if (movingPiece.type == PieceType.PAWN && (toR == 0 || toR == 7)) {
            ChessPiece(promotion, movingPiece.color)
        } else {
            movingPiece
        }

        board[toR][toC] = finalPiece
        board[fromR][fromC] = null

        // Atomic explosion on capture
        if (variant == GameVariant.ATOMIC && isCapture) {
            board[toR][toC] = null
            for (dr in -1..1) for (dc in -1..1) {
                val er = toR + dr
                val ec = toC + dc
                if (er in 0..7 && ec in 0..7) {
                    val victim = board[er][ec]
                    if (victim != null && victim.type != PieceType.PAWN) {
                        board[er][ec] = null
                    }
                }
            }
        }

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
        if (captured?.type == PieceType.ROOK) {
            if (toR == 7 && toC == 0) whiteCanCastleQueenside = false
            if (toR == 7 && toC == 7) whiteCanCastleKingside = false
            if (toR == 0 && toC == 0) blackCanCastleQueenside = false
            if (toR == 0 && toC == 7) blackCanCastleKingside = false
        }

        if (isCapture || isPawnMove) halfMoveClock = 0 else halfMoveClock++
        if (activeColor == PieceColor.BLACK) fullMoveNumber++

        val moverColor = activeColor
        activeColor = opposite(activeColor)

        val defenderKing = findKing(activeColor)
        if (defenderKing != null && isSquareAttacked(defenderKing.first, defenderKing.second, moverColor)) {
            if (moverColor == PieceColor.WHITE) whiteChecksGiven++ else blackChecksGiven++
        }

        updateCheckStatus()
        return uci
    }

    fun undoMove(): Boolean {
        if (history.isEmpty()) return false
        val snap = history.removeAt(history.lastIndex)
        loadFen(snap.fen)
        whiteCanCastleKingside = snap.whiteCastleK
        whiteCanCastleQueenside = snap.whiteCastleQ
        blackCanCastleKingside = snap.blackCastleK
        blackCanCastleQueenside = snap.blackCastleQ
        whiteChecksGiven = snap.whiteChecks
        blackChecksGiven = snap.blackChecks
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
        return sb.toString()
    }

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

    fun getPseudoLegalTargets(fromR: Int, fromC: Int): List<Pair<Int, Int>> = getLegalTargets(fromR, fromC)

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
