package com.pixelpop25.n64speedchess.chess

import kotlin.random.Random

class ChessBoardController(
    var variant: GameVariant = GameVariant.STANDARD
) {
    val board: Array<Array<ChessPiece?>> = Array(8) { arrayOfNulls(8) }
    var activeColor: PieceColor = PieceColor.WHITE
    var fullMoveNumber: Int = 1

    init {
        resetBoard(variant)
    }

    fun resetBoard(selectedVariant: GameVariant = variant) {
        variant = selectedVariant
        for (r in 0..7) for (c in 0..7) board[r][c] = null
        activeColor = PieceColor.WHITE
        fullMoveNumber = 1

        when (variant) {
            GameVariant.STANDARD -> setupStandard()
            GameVariant.CHESS_960 -> setupChess960()
            GameVariant.NO_KNIGHTS -> {
                setupStandard()
                board[0][1] = null; board[0][6] = null
                board[7][1] = null; board[7][6] = null
            }
            GameVariant.MANDATORY_CAPTURE -> setupStandard()
            GameVariant.HORDE -> setupHorde()
        }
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
    }

    fun getPseudoLegalTargets(fromR: Int, fromC: Int): List<Pair<Int, Int>> {
        val piece = board[fromR][fromC] ?: return emptyList()
        if (piece.color != activeColor) return emptyList()

        val rawTargets = generatePieceTargets(fromR, fromC, piece)

        if (variant == GameVariant.MANDATORY_CAPTURE) {
            val anyCaptureExists = anyCaptureAvailable(activeColor)
            if (anyCaptureExists) {
                return rawTargets.filter { (tr, tc) -> board[tr][tc] != null }
            }
        }
        return rawTargets
    }

    private fun anyCaptureAvailable(color: PieceColor): Boolean {
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board[r][c]
                if (p != null && p.color == color) {
                    val targets = generatePieceTargets(r, c, p)
                    if (targets.any { (tr, tc) -> board[tr][tc]?.color != null && board[tr][tc]?.color != color }) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun generatePieceTargets(r: Int, c: Int, piece: ChessPiece): List<Pair<Int, Int>> {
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

    fun makeMove(fromR: Int, fromC: Int, toR: Int, toC: Int): String? {
        val legal = getPseudoLegalTargets(fromR, fromC)
        if ((toR to toC) !in legal) return null

        val movingPiece = board[fromR][fromC] ?: return null
        board[toR][toC] = if (movingPiece.type == PieceType.PAWN && (toR == 0 || toR == 7)) {
            ChessPiece(PieceType.QUEEN, movingPiece.color)
        } else {
            movingPiece
        }
        board[fromR][fromC] = null

        val uci = "${'a' + fromC}${8 - fromR}${'a' + toC}${8 - toR}"
        if (activeColor == PieceColor.BLACK) fullMoveNumber++
        activeColor = if (activeColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
        return uci
    }

    fun applyUciMove(uci: String): Boolean {
        if (uci.length < 4) return false
        val fromC = uci[0] - 'a'
        val fromR = 8 - (uci[1] - '0')
        val toC = uci[2] - 'a'
        val toR = 8 - (uci[3] - '0')
        if (fromR !in 0..7 || fromC !in 0..7 || toR !in 0..7 || toC !in 0..7) return false
        val moving = board[fromR][fromC] ?: return false
        board[toR][toC] = moving
        board[fromR][fromC] = null
        if (activeColor == PieceColor.BLACK) fullMoveNumber++
        activeColor = if (activeColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
        return true
    }

    fun applySanMove(san: String): Boolean {
        val clean = san.replace("+", "").replace("#", "").trim()
        if (clean == "O-O" || clean == "0-0") {
            val row = if (activeColor == PieceColor.WHITE) 7 else 0
            if (board[row][4]?.type == PieceType.KING) {
                board[row][6] = board[row][4]
                board[row][4] = null
                board[row][5] = board[row][7]
                board[row][7] = null
                if (activeColor == PieceColor.BLACK) fullMoveNumber++
                activeColor = if (activeColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
                return true
            }
            return false
        }
        if (clean == "O-O-O" || clean == "0-0-0") {
            val row = if (activeColor == PieceColor.WHITE) 7 else 0
            if (board[row][4]?.type == PieceType.KING) {
                board[row][2] = board[row][4]
                board[row][4] = null
                board[row][3] = board[row][0]
                board[row][0] = null
                if (activeColor == PieceColor.BLACK) fullMoveNumber++
                activeColor = if (activeColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
                return true
            }
            return false
        }

        val promoMatch = Regex("=([QRNB])$").find(clean)
        val promoType = promoMatch?.groupValues?.get(1)?.let { sym ->
            PieceType.entries.find { it.symbol.toString() == sym }
        }
        val withoutPromo = promoMatch?.let { clean.substring(0, it.range.first) } ?: clean

        val sqMatch = Regex("([a-h])([1-8])$").find(withoutPromo) ?: return false
        val toC = sqMatch.groupValues[1][0] - 'a'
        // groupValues returns String; digitToInt() is a Char extension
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
                    if (matchesHint && (toR to toC) in generatePieceTargets(r, c, p)) {
                        val movedPiece = if (promoType != null) ChessPiece(promoType, p.color) else p
                        board[toR][toC] = movedPiece
                        board[r][c] = null
                        if (activeColor == PieceColor.BLACK) fullMoveNumber++
                        activeColor = if (activeColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
                        return true
                    }
                }
            }
        }
        return false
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
        sb.append(" $turnChar - - 0 $fullMoveNumber")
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
        fullMoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1
    }

    fun copyState(): String = toFen()
}
