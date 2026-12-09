package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.random.Random

/** One chess move. Coordinates are board indices (row 0 = rank 8). */
class Move(
    val fr: Int,
    val fc: Int,
    val tr: Int,
    val tc: Int,
    val promo: PieceType? = null,
    val flags: Int = 0
) {
    val isCapture: Boolean get() = flags and CAPTURE != 0
    val isEnPassant: Boolean get() = flags and EN_PASSANT != 0
    val isCastle: Boolean get() = flags and CASTLE != 0
    val isDoublePush: Boolean get() = flags and DOUBLE_PUSH != 0
    val isSniperCapture: Boolean get() = flags and SNIPER_CAPTURE != 0
    val isCheckersJump: Boolean get() = flags and CHECKERS_JUMP != 0

    fun uci(): String {
        val sb = StringBuilder(5)
        sb.append('a' + fc).append('1' + (7 - fr)).append('a' + tc).append('1' + (7 - tr))
        if (promo != null) sb.append(promo.symbol.lowercaseChar())
        return sb.toString()
    }

    fun sameAs(o: Move): Boolean =
        fr == o.fr && fc == o.fc && tr == o.tr && tc == o.tc && promo == o.promo &&
            (flags and (SNIPER_CAPTURE or CHECKERS_JUMP)) == (o.flags and (SNIPER_CAPTURE or CHECKERS_JUMP))

    override fun toString(): String = uci()

    companion object {
        const val CAPTURE = 1
        const val EN_PASSANT = 2
        const val CASTLE = 4
        const val DOUBLE_PUSH = 8
        const val SNIPER_CAPTURE = 16
        const val CHECKERS_JUMP = 32
    }
}

/** Why / how a game ended. */
class GameResult(val kind: Kind, val winner: PieceColor?, val reason: String) {
    enum class Kind { CHECKMATE, STALEMATE, DRAW, VARIANT_WIN }
}

/** Facts about the move just played, used for sounds / haptics. */
class MoveInfo(
    val move: Move,
    val uci: String,
    val san: String,
    val mover: PieceColor,
    val capture: Boolean,
    val givesCheck: Boolean,
    val gameOver: Boolean
)

/** Board-only undo record (restores the squares a move touched). */
class BoardUndo {
    private val sq = IntArray(64)
    private val old = arrayOfNulls<ChessPiece>(64)
    private val oldIds = IntArray(64)
    private val oldMoveCounts = IntArray(64)
    private val oldIdlePlies = IntArray(64)
    private var n = 0

    fun save(
        board: Array<Array<ChessPiece?>>,
        ids: Array<IntArray>,
        moveCounts: Array<IntArray>,
        idlePlies: Array<IntArray>,
        r: Int,
        c: Int
    ) {
        val idx = r * 8 + c
        for (i in 0 until n) if (sq[i] == idx) return
        sq[n] = idx
        old[n] = board[r][c]
        oldIds[n] = ids[r][c]
        oldMoveCounts[n] = moveCounts[r][c]
        oldIdlePlies[n] = idlePlies[r][c]
        n++
    }

    fun restore(
        board: Array<Array<ChessPiece?>>,
        ids: Array<IntArray>,
        moveCounts: Array<IntArray>,
        idlePlies: Array<IntArray>
    ) {
        for (i in n - 1 downTo 0) {
            val r = sq[i] / 8
            val c = sq[i] % 8
            board[r][c] = old[i]
            ids[r][c] = oldIds[i]
            moveCounts[r][c] = oldMoveCounts[i]
            idlePlies[r][c] = oldIdlePlies[i]
        }
    }
}

/** Everything needed to take back one move, including the non-board state. */
class FullUndo internal constructor(
    internal val board: BoardUndo,
    internal val wK: Boolean, internal val wQ: Boolean, internal val bK: Boolean, internal val bQ: Boolean,
    internal val epRow: Int, internal val epCol: Int,
    internal val half: Int, internal val full: Int,
    internal val active: PieceColor,
    internal val wChecks: Int, internal val bChecks: Int,
    internal val lastMovedWhiteId: Int, internal val lastMovedBlackId: Int,
    internal val movesRemainingInTurn: Int
)

/**
 * Full rules engine for standard chess plus the variants in [GameVariant].
 *
 * Standard rules: legal-move generation (king safety), castling, en passant, promotion with choice,
 * check / checkmate / stalemate, fifty-move rule, threefold repetition, insufficient material.
 * Variants: Atomic, Nuclear Bishops, Anti-Chess, Three-Check, King of the Hill, Racing Kings, Horde,
 * Bloodlust (forced capture). Armies/positions for the remaining modes come from [GameVariant.startFen].
 */
class ChessBoardController(
    variant: GameVariant = GameVariant.STANDARD,
    autoInit: Boolean = true
) {
    var variant: GameVariant = variant
        private set

    /** board[row][col]; row 0 is rank 8, col 0 is file a. */
    val board: Array<Array<ChessPiece?>> = Array(8) { arrayOfNulls<ChessPiece>(8) }
    private val pieceIds = Array(8) { IntArray(8) }
    private val pieceMoveCounts = Array(8) { IntArray(8) }
    private val idlePlies = Array(8) { IntArray(8) }
    private val lastMovedPieceIds = IntArray(2)
    private var nextPieceId = 1
    var activeColor: PieceColor = PieceColor.WHITE
        private set
    var movesRemainingInTurn: Int = 1
        private set
    val isAtTurnStart: Boolean
        get() = variant != GameVariant.DOUBLE_MOVE || movesRemainingInTurn == 2
    var fullMoveNumber: Int = 1
        private set
    var halfMoveClock: Int = 0
        private set

    var whiteCanCastleKingside = false
        private set
    var whiteCanCastleQueenside = false
        private set
    var blackCanCastleKingside = false
        private set
    var blackCanCastleQueenside = false
        private set

    /** En-passant target square (the square a double-pushed pawn passed over); -1 when none. */
    var epRow: Int = -1
        private set
    var epCol: Int = -1
        private set

    var whiteChecks: Int = 0
        private set
    var blackChecks: Int = 0
        private set

    var result: GameResult? = null
        private set
    var isInCheck: Boolean = false
        private set
    var lastMoveInfo: MoveInfo? = null
        private set

    val isGameOver: Boolean get() = result != null
    val isCheckmate: Boolean get() = result?.kind == GameResult.Kind.CHECKMATE
    val isStalemate: Boolean get() = result?.kind == GameResult.Kind.STALEMATE
    val isDraw: Boolean get() = result?.kind == GameResult.Kind.DRAW || isStalemate
    val gameOverReason: String? get() = result?.reason
    val winner: PieceColor? get() = result?.winner

    private class HistEntry(
        val move: Move,
        val uci: String,
        val san: String,
        val fenBefore: String,
        val undo: FullUndo
    )

    private val history = ArrayList<HistEntry>()
    private val keys = ArrayList<String>()
    var startFen: String = STANDARD_FEN
        private set

    val moveHistoryUci: List<String> get() = history.map { it.uci }
    val moveHistorySan: List<String> get() = history.map { it.san }
    val plyCount: Int get() = history.size

    /** FEN before every move, followed by the current FEN (size = plies + 1). */
    fun positionFens(): List<String> = history.map { it.fenBefore } + toFen()

    init {
        if (autoInit) resetBoard(variant)
    }

    // ------------------------------------------------------------------ setup

    fun resetBoard(selectedVariant: GameVariant = variant) {
        variant = selectedVariant
        val fen = if (variant == GameVariant.CHESS_960) random960Fen() else variant.startFen
        loadFen(fen)
    }

    private fun random960Fen(): String {
        val rank = arrayOfNulls<Char>(8)
        rank[listOf(1, 3, 5, 7).random()] = 'b'
        rank[listOf(0, 2, 4, 6).random()] = 'b'
        val free = (0..7).filter { rank[it] == null }.toMutableList()
        rank[free.removeAt(Random.nextInt(free.size))] = 'q'
        rank[free.removeAt(Random.nextInt(free.size))] = 'n'
        rank[free.removeAt(Random.nextInt(free.size))] = 'n'
        free.sort()
        rank[free[0]] = 'r'
        rank[free[1]] = 'k'
        rank[free[2]] = 'r'
        val black = rank.joinToString("") { it.toString() }
        return "$black/pppppppp/8/8/8/8/PPPPPPPP/${black.uppercase()} w - - 0 1"
    }

    /** Returns false (and leaves the board untouched) if [fen] is not a usable position. */
    fun tryLoadFen(fen: String): Boolean {
        val parts = fen.trim().split(Regex("\\s+"))
        val rows = parts[0].split("/")
        if (rows.size != 8) return false
        val tmp = Array(8) { arrayOfNulls<ChessPiece>(8) }
        val tmpIds = Array(8) { IntArray(8) }
        var id = 1
        for (r in 0..7) {
            var c = 0
            for (ch in rows[r]) {
                if (ch.isDigit()) {
                    c += ch.digitToInt()
                } else {
                    val type = PieceType.fromSymbol(ch) ?: return false
                    if (c > 7) return false
                    tmp[r][c++] = ChessPiece.of(type, if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK)
                    tmpIds[r][c - 1] = id++
                }
                if (c > 8) return false
            }
            if (c != 8) return false
        }
        for (r in 0..7) for (c in 0..7) {
            board[r][c] = tmp[r][c]
            pieceIds[r][c] = tmpIds[r][c]
            pieceMoveCounts[r][c] = 0
            idlePlies[r][c] = 0
        }
        nextPieceId = id
        lastMovedPieceIds.fill(0)

        activeColor = if (parts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        movesRemainingInTurn = if (variant == GameVariant.DOUBLE_MOVE) 2 else 1
        val castling = parts.getOrNull(2) ?: "-"
        whiteCanCastleKingside = 'K' in castling
        whiteCanCastleQueenside = 'Q' in castling
        blackCanCastleKingside = 'k' in castling
        blackCanCastleQueenside = 'q' in castling
        normalizeCastlingRights()

        epRow = -1
        epCol = -1
        val ep = parts.getOrNull(3) ?: "-"
        if (ep.length == 2 && ep[0] in 'a'..'h' && ep[1] in '1'..'8') {
            epCol = ep[0] - 'a'
            epRow = 8 - (ep[1] - '0')
        }
        halfMoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        fullMoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1
        whiteChecks = 0
        blackChecks = 0
        history.clear()
        keys.clear()
        lastMoveInfo = null
        startFen = toFen()
        keys.add(positionKey())
        refreshStatus()
        return true
    }

    fun loadFen(fen: String) {
        if (!tryLoadFen(fen)) tryLoadFen(variant.startFen)
    }

    /** Independent copy for background search (no history, safe to mutate off the UI thread). */
    fun copyForSearch(): ChessBoardController {
        val c = ChessBoardController(variant, autoInit = false)
        for (r in 0..7) for (col in 0..7) c.board[r][col] = board[r][col]
        c.activeColor = activeColor
        c.fullMoveNumber = fullMoveNumber
        c.halfMoveClock = halfMoveClock
        c.whiteCanCastleKingside = whiteCanCastleKingside
        c.whiteCanCastleQueenside = whiteCanCastleQueenside
        c.blackCanCastleKingside = blackCanCastleKingside
        c.blackCanCastleQueenside = blackCanCastleQueenside
        c.epRow = epRow
        c.epCol = epCol
        c.whiteChecks = whiteChecks
        c.blackChecks = blackChecks
        c.startFen = startFen
        for (r in 0..7) for (col in 0..7) {
            c.pieceIds[r][col] = pieceIds[r][col]
            c.pieceMoveCounts[r][col] = pieceMoveCounts[r][col]
            c.idlePlies[r][col] = idlePlies[r][col]
        }
        c.lastMovedPieceIds[0] = lastMovedPieceIds[0]
        c.lastMovedPieceIds[1] = lastMovedPieceIds[1]
        c.nextPieceId = nextPieceId
        c.movesRemainingInTurn = movesRemainingInTurn
        return c
    }

    private fun normalizeCastlingRights() {
        whiteCanCastleKingside = whiteCanCastleKingside && isPiece(7, 4, PieceType.KING, PieceColor.WHITE) &&
            isPiece(7, 7, PieceType.ROOK, PieceColor.WHITE)
        whiteCanCastleQueenside = whiteCanCastleQueenside && isPiece(7, 4, PieceType.KING, PieceColor.WHITE) &&
            isPiece(7, 0, PieceType.ROOK, PieceColor.WHITE)
        blackCanCastleKingside = blackCanCastleKingside && isPiece(0, 4, PieceType.KING, PieceColor.BLACK) &&
            isPiece(0, 7, PieceType.ROOK, PieceColor.BLACK)
        blackCanCastleQueenside = blackCanCastleQueenside && isPiece(0, 4, PieceType.KING, PieceColor.BLACK) &&
            isPiece(0, 0, PieceType.ROOK, PieceColor.BLACK)
        if (variant == GameVariant.ANTICHESS) {
            whiteCanCastleKingside = false; whiteCanCastleQueenside = false
            blackCanCastleKingside = false; blackCanCastleQueenside = false
        }
    }

    private fun isPiece(r: Int, c: Int, t: PieceType, col: PieceColor): Boolean {
        val p = board[r][c]
        return p != null && p.type == t && p.color == col
    }

    // ------------------------------------------------------------------ attacks & check

    fun isSquareAttacked(r: Int, c: Int, by: PieceColor): Boolean {
        fun rayAttacks(fromR: Int, fromC: Int, from: Int, to: Int): Boolean {
            for (i in from until to) {
                var nr = fromR + DIR_DR[i]
                var nc = fromC + DIR_DC[i]
                while (nr in 0..7 && nc in 0..7) {
                    if (nr == r && nc == c) return true
                    if (board[nr][nc] != null) break
                    nr += DIR_DR[i]
                    nc += DIR_DC[i]
                }
            }
            return false
        }

        for (fromR in 0..7) for (fromC in 0..7) {
            val piece = board[fromR][fromC] ?: continue
            if (piece.color != by) continue
            val dr = r - fromR
            val dc = c - fromC
            when (piece.type) {
                PieceType.PAWN -> when (variant) {
                    GameVariant.FLEX_PAWNS ->
                        if ((abs(dr) <= 1 && abs(dc) <= 1) && (dr != 0 || dc != 0)) return true
                    GameVariant.CHECKERS_PAWNS -> {
                        val dir = if (by == PieceColor.WHITE) -1 else 1
                        val landingR = fromR + 2 * dir
                        val landingC = fromC + 2 * dc
                        if (dr == dir && abs(dc) == 1 && landingR in 0..7 && landingC in 0..7 &&
                            board[landingR][landingC] == null
                        ) {
                            return true
                        }
                    }
                    else -> {
                        val dir = if (by == PieceColor.WHITE) -1 else 1
                        if (dr == dir && abs(dc) == 1) return true
                    }
                }
                PieceType.KNIGHT -> {
                    if (variant == GameVariant.ROTATED_SLIDERS) {
                        if (rayAttacks(fromR, fromC, 0, 4)) return true
                    } else {
                        val scale = if (variant == GameVariant.LONG_KNIGHTS) 2 else 1
                        if ((0 until 8).any { dr == KN_DR[it] * scale && dc == KN_DC[it] * scale }) return true
                    }
                }
                PieceType.BISHOP -> {
                    if (variant == GameVariant.ROTATED_SLIDERS) {
                        if ((0 until 8).any { dr == KN_DR[it] && dc == KN_DC[it] }) return true
                    } else if (rayAttacks(fromR, fromC, 4, 8)) return true
                }
                PieceType.ROOK -> {
                    if (variant == GameVariant.ROTATED_SLIDERS) {
                        if (rayAttacks(fromR, fromC, 4, 8)) return true
                    } else if (rayAttacks(fromR, fromC, 0, 4)) return true
                }
                PieceType.QUEEN -> if (rayAttacks(fromR, fromC, 0, 8)) return true
                PieceType.KING -> if (maxOf(abs(dr), abs(dc)) == 1) return true
            }
        }
        return false
    }

    fun findKing(color: PieceColor): Sq? {
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c]
            if (p != null && p.type == PieceType.KING && p.color == color) return r to c
        }
        return null
    }

    fun pieceMoveCountAt(r: Int, c: Int): Int = pieceMoveCounts[r][c]

    fun pieceIdlePliesAt(r: Int, c: Int): Int = idlePlies[r][c]

    private fun kingsAdjacent(): Boolean {
        val a = findKing(PieceColor.WHITE) ?: return false
        val b = findKing(PieceColor.BLACK) ?: return false
        return abs(a.first - b.first) <= 1 && abs(a.second - b.second) <= 1
    }

    /** Variant-aware "is this side's king in check". */
    fun inCheck(color: PieceColor): Boolean {
        if (variant == GameVariant.ANTICHESS) return false
        val k = findKing(color) ?: return false
        if (variant == GameVariant.ATOMIC) {
            if (findKing(color.opposite) == null || kingsAdjacent()) return false
        }
        return isSquareAttacked(k.first, k.second, color.opposite)
    }

    // ------------------------------------------------------------------ move generation

    private fun addPawnMove(out: MutableList<Move>, fr: Int, fc: Int, tr: Int, tc: Int, flags: Int, color: PieceColor) {
        val promoRow = if (color == PieceColor.WHITE) 0 else 7
        if (tr == promoRow) {
            out.add(Move(fr, fc, tr, tc, PieceType.QUEEN, flags))
            out.add(Move(fr, fc, tr, tc, PieceType.ROOK, flags))
            out.add(Move(fr, fc, tr, tc, PieceType.BISHOP, flags))
            out.add(Move(fr, fc, tr, tc, PieceType.KNIGHT, flags))
            if (variant == GameVariant.ANTICHESS) out.add(Move(fr, fc, tr, tc, PieceType.KING, flags))
        } else {
            out.add(Move(fr, fc, tr, tc, null, flags))
        }
    }

    private fun addFlexPawnMove(
        out: MutableList<Move>,
        fr: Int,
        fc: Int,
        tr: Int,
        tc: Int,
        flags: Int,
        color: PieceColor
    ) {
        val penultimate = if (color == PieceColor.WHITE) 1 else 6
        val last = if (color == PieceColor.WHITE) 0 else 7
        when (tr) {
            penultimate -> {
                out.add(Move(fr, fc, tr, tc, PieceType.BISHOP, flags))
                out.add(Move(fr, fc, tr, tc, PieceType.KNIGHT, flags))
            }
            last -> {
                out.add(Move(fr, fc, tr, tc, PieceType.QUEEN, flags))
                out.add(Move(fr, fc, tr, tc, PieceType.ROOK, flags))
            }
            else -> out.add(Move(fr, fc, tr, tc, null, flags))
        }
    }

    /** Pseudo-legal moves for the piece on (r,c), ignoring whose turn it is and king safety. */
    private fun pseudoMovesFrom(r: Int, c: Int, out: MutableList<Move>) {
        val piece = board[r][c] ?: return
        val color = piece.color
        if (variant == GameVariant.FLEX_PAWNS && piece.type == PieceType.PAWN) {
            for (dr in -1..1) for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val nr = r + dr
                val nc = c + dc
                if (nr !in 0..7 || nc !in 0..7) continue
                val target = board[nr][nc]
                if (target == null) addFlexPawnMove(out, r, c, nr, nc, 0, color)
                else if (target.color != color && (target.type != PieceType.KING || variant == GameVariant.ANTICHESS)) {
                    addFlexPawnMove(out, r, c, nr, nc, Move.CAPTURE, color)
                }
            }
            val dir = if (color == PieceColor.WHITE) -1 else 1
            val startRow = if (color == PieceColor.WHITE) 6 else 1
            val one = r + dir
            val two = r + 2 * dir
            if (r == startRow && two in 0..7 && board[one][c] == null && board[two][c] == null) {
                addFlexPawnMove(out, r, c, two, c, Move.DOUBLE_PUSH, color)
            }
            return
        }
        when (piece.type) {
            PieceType.PAWN -> {
                val dir = if (color == PieceColor.WHITE) -1 else 1
                val startRow = if (color == PieceColor.WHITE) 6 else 1
                val nr = r + dir
                if (nr !in 0..7) return
                if (board[nr][c] == null) {
                    addPawnMove(out, r, c, nr, c, 0, color)
                    val dr2 = r + 2 * dir
                    if (dr2 in 0..7 && board[dr2][c] == null) {
                        if (r == startRow) out.add(Move(r, c, dr2, c, null, Move.DOUBLE_PUSH))
                        else if (variant == GameVariant.ALWAYS_DOUBLE_PAWN) out.add(Move(r, c, dr2, c, null, Move.DOUBLE_PUSH))
                        else if (variant == GameVariant.HORDE && color == PieceColor.WHITE && r == 7) {
                            out.add(Move(r, c, dr2, c, null, 0))
                        }
                    }
                }
                for (dc in intArrayOf(-1, 1)) {
                    val nc = c + dc
                    if (nc !in 0..7) continue
                    val t = board[nr][nc]
                    if (t != null) {
                        if (t.color != color && (t.type != PieceType.KING || variant == GameVariant.ANTICHESS)) {
                            addPawnMove(out, r, c, nr, nc, Move.CAPTURE, color)
                        }
                    } else if (color == activeColor && nr == epRow && nc == epCol) {
                        val victim = board[r][nc]
                        if (victim != null && victim.type == PieceType.PAWN && victim.color != color) {
                            out.add(Move(r, c, nr, nc, null, Move.CAPTURE or Move.EN_PASSANT))
                        }
                    }
                }
                // House rules: checkers / flex / sideways pawns
                if (variant == GameVariant.CHECKERS_PAWNS) {
                    out.removeAll { it.fr == r && it.fc == c }
                    val fdir = if (color == PieceColor.WHITE) -1 else 1
                    for (dc in intArrayOf(-1, 1)) {
                        val nr = r + fdir; val nc = c + dc
                        if (nr !in 0..7 || nc !in 0..7) continue
                        if (board[nr][nc] == null) addPawnMove(out, r, c, nr, nc, 0, color)
                        else if (board[nr][nc]!!.color != color &&
                            (board[nr][nc]!!.type != PieceType.KING || variant == GameVariant.ANTICHESS)
                        ) {
                            val jr = nr + fdir; val jc = nc + dc
                            if (jr in 0..7 && jc in 0..7 && board[jr][jc] == null)
                                addPawnMove(out, r, c, jr, jc, Move.CAPTURE or Move.CHECKERS_JUMP, color)
                        }
                    }
                }
                if (variant == GameVariant.NO_REPEAT_PIECE) {
                    for (dc in intArrayOf(-1, 1)) {
                        val nc = c + dc
                        if (nc in 0..7 && board[r][nc] == null) out.add(Move(r, c, r, nc))
                    }
                }
            }

            PieceType.KNIGHT -> {
                if (variant == GameVariant.ROTATED_SLIDERS) {
                    // Knights move like rooks
                    slide(r, c, color, 0, 4, out)
                } else {
                    val scale = if (variant == GameVariant.LONG_KNIGHTS) 2 else 1
                    for (i in 0 until 8) {
                        val nr = r + KN_DR[i] * scale
                        val nc = c + KN_DC[i] * scale
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val t = board[nr][nc]
                        if (t == null) out.add(Move(r, c, nr, nc))
                        else if (t.color != color && (t.type != PieceType.KING || variant == GameVariant.ANTICHESS))
                            out.add(Move(r, c, nr, nc, null, Move.CAPTURE))
                    }
                }
            }
            PieceType.KING -> {
                for (dr in -1..1) for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = r + dr
                    val nc = c + dc
                    if (nr !in 0..7 || nc !in 0..7) continue
                    val t = board[nr][nc]
                    if (t == null) out.add(Move(r, c, nr, nc))
                    else if (t.color != color && (t.type != PieceType.KING || variant == GameVariant.ANTICHESS)) {
                        out.add(Move(r, c, nr, nc, null, Move.CAPTURE)) // in Atomic a king can never capture
                    }
                }
                addCastling(r, c, color, out)
            }
            PieceType.BISHOP -> {
                if (variant == GameVariant.ROTATED_SLIDERS) {
                    // Bishops move like knights
                    for (i in 0 until 8) {
                        val nr = r + KN_DR[i]; val nc = c + KN_DC[i]
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val t = board[nr][nc]
                        if (t == null) out.add(Move(r, c, nr, nc))
                        else if (t.color != color && (t.type != PieceType.KING || variant == GameVariant.ANTICHESS))
                            out.add(Move(r, c, nr, nc, null, Move.CAPTURE))
                    }
                } else if (variant == GameVariant.SNIPER_BISHOPS) {
                    slide(r, c, color, 4, 8, out, allowCaptures = false)
                    for (i in 4 until 8) {
                        var nr = r + DIR_DR[i]
                        var nc = c + DIR_DC[i]
                        while (nr in 0..7 && nc in 0..7 && board[nr][nc] == null) {
                            nr += DIR_DR[i]
                            nc += DIR_DC[i]
                        }
                        if (nr in 0..7 && nc in 0..7) {
                            val target = board[nr][nc]
                            if (target != null && target.color != color &&
                                (target.type != PieceType.KING || variant == GameVariant.ANTICHESS)
                            ) {
                                out.add(Move(r, c, nr, nc, null, Move.CAPTURE or Move.SNIPER_CAPTURE))
                            }
                        }
                    }
                } else slide(r, c, color, 4, 8, out)
            }
            PieceType.ROOK -> {
                if (variant == GameVariant.ROTATED_SLIDERS) {
                    // Rooks move like bishops
                    slide(r, c, color, 4, 8, out)
                } else slide(r, c, color, 0, 4, out)
            }
            PieceType.QUEEN -> slide(r, c, color, 0, 8, out)
        }
    }

    private fun slide(
        r: Int,
        c: Int,
        color: PieceColor,
        from: Int,
        to: Int,
        out: MutableList<Move>,
        allowCaptures: Boolean = true
    ) {
        for (i in from until to) {
            val dr = DIR_DR[i]
            val dc = DIR_DC[i]
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val t = board[nr][nc]
                if (t == null) {
                    out.add(Move(r, c, nr, nc))
                } else {
                    if (allowCaptures && t.color != color &&
                        (t.type != PieceType.KING || variant == GameVariant.ANTICHESS)
                    ) {
                        out.add(Move(r, c, nr, nc, null, Move.CAPTURE))
                    }
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    private fun addCastling(r: Int, c: Int, color: PieceColor, out: MutableList<Move>) {
        if (variant == GameVariant.ANTICHESS || variant == GameVariant.ROTATED_SLIDERS || c != 4) return
        val row = if (color == PieceColor.WHITE) 7 else 0
        if (r != row) return
        val canK = if (color == PieceColor.WHITE) whiteCanCastleKingside else blackCanCastleKingside
        val canQ = if (color == PieceColor.WHITE) whiteCanCastleQueenside else blackCanCastleQueenside
        if (!canK && !canQ) return
        val enemy = color.opposite
        if (isSquareAttacked(row, 4, enemy)) return
        if (canK && board[row][5] == null && board[row][6] == null &&
            !isSquareAttacked(row, 5, enemy) && !isSquareAttacked(row, 6, enemy)
        ) out.add(Move(row, 4, row, 6, null, Move.CASTLE))
        if (canQ && board[row][1] == null && board[row][2] == null && board[row][3] == null &&
            !isSquareAttacked(row, 3, enemy) && !isSquareAttacked(row, 2, enemy)
        ) out.add(Move(row, 4, row, 2, null, Move.CASTLE))
    }

    private fun pseudoMoves(color: PieceColor): ArrayList<Move> {
        val out = ArrayList<Move>(48)
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c]
            if (p != null && p.color == color &&
                (variant != GameVariant.NO_REPEAT_PIECE || p.type == PieceType.KING ||
                    pieceIds[r][c] != lastMovedPieceIds[color.ordinal])
            ) {
                pseudoMovesFrom(r, c, out)
            }
        }
        return out
    }

    /** Pseudo-legal destination squares for a piece (used to validate pre-moves). */
    fun pseudoTargets(r: Int, c: Int): List<Sq> {
        val piece = board[r][c]
        if (variant == GameVariant.NO_REPEAT_PIECE && piece?.type != PieceType.KING &&
            pieceIds[r][c] == lastMovedPieceIds[activeColor.ordinal]
        ) return emptyList()
        val out = ArrayList<Move>()
        pseudoMovesFrom(r, c, out)
        return out.map { it.tr to it.tc }.distinct()
    }

    private fun saveSquare(u: BoardUndo, r: Int, c: Int) =
        u.save(board, pieceIds, pieceMoveCounts, idlePlies, r, c)

    private fun clearSquare(r: Int, c: Int) {
        board[r][c] = null
        pieceIds[r][c] = 0
        pieceMoveCounts[r][c] = 0
        idlePlies[r][c] = 0
    }

    /** Applies the board changes of [m] (movement, special captures, castling, promotion, explosions). */
    private fun applyRaw(m: Move, u: BoardUndo) {
        val piece = board[m.fr][m.fc] ?: return
        saveSquare(u, m.fr, m.fc)
        saveSquare(u, m.tr, m.tc)
        val jumpedR = (m.fr + m.tr) / 2
        val jumpedC = (m.fc + m.tc) / 2
        val capturedType = when {
            m.isCheckersJump -> board[jumpedR][jumpedC]?.type
            m.isEnPassant -> PieceType.PAWN
            else -> board[m.tr][m.tc]?.type
        }
        val capture = m.isCapture || board[m.tr][m.tc] != null

        if (m.isSniperCapture) {
            clearSquare(m.tr, m.tc)
        } else {
            val movingId = pieceIds[m.fr][m.fc]
            val movingCount = pieceMoveCounts[m.fr][m.fc]
            val movingIdle = idlePlies[m.fr][m.fc]
            clearSquare(m.fr, m.fc)

            if (m.isCheckersJump) {
                saveSquare(u, jumpedR, jumpedC)
                clearSquare(jumpedR, jumpedC)
            }
            if (m.isEnPassant) {
                saveSquare(u, m.fr, m.tc)
                clearSquare(m.fr, m.tc)
            }
            if (m.isCastle) {
                val rookFrom = if (m.tc == 6) 7 else 0
                val rookTo = if (m.tc == 6) 5 else 3
                saveSquare(u, m.fr, rookFrom)
                saveSquare(u, m.fr, rookTo)
                board[m.fr][rookTo] = board[m.fr][rookFrom]
                pieceIds[m.fr][rookTo] = pieceIds[m.fr][rookFrom]
                pieceMoveCounts[m.fr][rookTo] = pieceMoveCounts[m.fr][rookFrom]
                idlePlies[m.fr][rookTo] = idlePlies[m.fr][rookFrom]
                clearSquare(m.fr, rookFrom)
            }

            var landed = if (m.promo != null) ChessPiece.of(m.promo, piece.color) else piece
            if (capture && capturedType != null && capturedType != PieceType.KING) {
                if (variant == GameVariant.CAPTURE_TRANSFORM) {
                    landed = ChessPiece.of(capturedType, piece.color)
                } else if (variant == GameVariant.PAWN_CAPTURE_TRANSFORM && piece.type == PieceType.PAWN) {
                    landed = ChessPiece.of(capturedType, piece.color)
                }
            }
            board[m.tr][m.tc] = landed
            pieceIds[m.tr][m.tc] = movingId
            pieceMoveCounts[m.tr][m.tc] = movingCount
            idlePlies[m.tr][m.tc] = movingIdle
        }
        if (capture) {
            if (variant == GameVariant.ATOMIC) explode(m.tr, m.tc, u, false)
            else if (variant == GameVariant.NUCLEAR_BISHOPS && piece.type == PieceType.BISHOP) {
                explode(m.tr, m.tc, u, true)
            }
        }
    }

    private fun explode(r: Int, c: Int, u: BoardUndo, includePawns: Boolean) {
        for (dr in -1..1) for (dc in -1..1) {
            val nr = r + dr
            val nc = c + dc
            if (nr !in 0..7 || nc !in 0..7) continue
            val p = board[nr][nc] ?: continue
            if (dr != 0 || dc != 0) {
                if (!includePawns && p.type == PieceType.PAWN) continue
            }
            saveSquare(u, nr, nc)
            clearSquare(nr, nc)
        }
    }

    /** After the move is on the board: is the mover's position acceptable under this variant's rules? */
    private fun isSafeAfterMove(color: PieceColor): Boolean {
        val own = findKing(color)
        val enemyKing = findKing(color.opposite)
        return when (variant) {
            GameVariant.ANTICHESS -> true
            GameVariant.ATOMIC, GameVariant.NUCLEAR_BISHOPS -> {
                if (own == null) false // blew up our own king
                else if (enemyKing == null) true // blew up theirs: always legal, wins
                else if (variant == GameVariant.ATOMIC && abs(own.first - enemyKing.first) <= 1 &&
                    abs(own.second - enemyKing.second) <= 1
                ) true
                else !isSquareAttacked(own.first, own.second, color.opposite)
            }
            GameVariant.RACING_KINGS -> {
                own != null && enemyKing != null &&
                    !isSquareAttacked(own.first, own.second, color.opposite) &&
                    !isSquareAttacked(enemyKing.first, enemyKing.second, color)
            }
            GameVariant.HORDE -> if (color == PieceColor.WHITE && own == null) {
                true
            } else {
                own != null && !isSquareAttacked(own.first, own.second, color.opposite)
            }
            else -> own != null && !isSquareAttacked(own.first, own.second, color.opposite)
        }
    }

    /** All legal moves for [color], regardless of game-over state. */
    fun generateLegal(color: PieceColor = activeColor): ArrayList<Move> {
        val originalActive = activeColor
        val originalRemaining = movesRemainingInTurn
        if (color != activeColor) {
            activeColor = color
            if (variant == GameVariant.DOUBLE_MOVE) movesRemainingInTurn = 2
        }
        val pseudo = pseudoMoves(color)
        val legal = ArrayList<Move>(pseudo.size)
        for (m in pseudo) {
            val undo = doMove(m)
            val ok = isSafeAfterMove(color)
            undoDo(undo)
            if (ok) legal.add(m)
        }
        activeColor = originalActive
        movesRemainingInTurn = originalRemaining
        if (variant == GameVariant.ANTICHESS || variant == GameVariant.MANDATORY_CAPTURE || variant == GameVariant.FORCE_CAPTURE) {
            if (legal.any { it.isCapture }) legal.removeAll { !it.isCapture }
        }
        return legal
    }

    fun legalMoves(): List<Move> = if (isGameOver) emptyList() else generateLegal(activeColor)

    fun getLegalTargets(fromR: Int, fromC: Int): List<Sq> {
        if (isGameOver) return emptyList()
        val p = board[fromR][fromC] ?: return emptyList()
        if (p.color != activeColor) return emptyList()
        return generateLegal(activeColor)
            .filter { it.fr == fromR && it.fc == fromC }
            .map { it.tr to it.tc }
            .distinct()
    }

    /** True when the move leads to a pawn promotion (the UI should ask which piece). */
    fun isPromotionMove(fromR: Int, fromC: Int, toR: Int, toC: Int): Boolean {
        if (isGameOver) return false
        return generateLegal(activeColor).any { it.fr == fromR && it.fc == fromC && it.tr == toR && it.tc == toC && it.promo != null }
    }

    fun promotionChoices(fromR: Int, fromC: Int, toR: Int, toC: Int): List<PieceType> =
        generateLegal(activeColor)
            .filter { it.fr == fromR && it.fc == fromC && it.tr == toR && it.tc == toC && it.promo != null }
            .mapNotNull { it.promo }

    // ------------------------------------------------------------------ search-level make/undo (no history)

    /** Applies [m] (assumed legal) with full state updates but no history, SAN or status. */
    fun doMove(m: Move): FullUndo {
        val bu = BoardUndo()
        val undo = FullUndo(
            bu,
            whiteCanCastleKingside, whiteCanCastleQueenside, blackCanCastleKingside, blackCanCastleQueenside,
            epRow, epCol, halfMoveClock, fullMoveNumber, activeColor, whiteChecks, blackChecks,
            lastMovedPieceIds[0], lastMovedPieceIds[1], movesRemainingInTurn
        )
        val mover = activeColor
        val moving = board[m.fr][m.fc]
        val movingId = pieceIds[m.fr][m.fc]
        val rookFrom = if (m.isCastle && m.tc == 6) 7 else 0
        val rookId = if (m.isCastle) pieceIds[m.fr][rookFrom] else 0
        applyRaw(m, bu)
        if (variant == GameVariant.NO_REPEAT_PIECE && !m.isSniperCapture) {
            lastMovedPieceIds[mover.ordinal] = movingId
        }
        when (variant) {
            GameVariant.FIVE_MOVE_LIFE -> {
                if (moving?.type != PieceType.KING && !m.isSniperCapture &&
                    pieceIds[m.tr][m.tc] == movingId
                ) {
                    pieceMoveCounts[m.tr][m.tc]++
                    if (pieceMoveCounts[m.tr][m.tc] >= 5) clearSquare(m.tr, m.tc)
                }
                if (m.isCastle && rookId != 0) {
                    val rookTo = if (m.tc == 6) 5 else 3
                    if (board[m.fr][rookTo] != null) {
                        pieceMoveCounts[m.fr][rookTo]++
                        if (pieceMoveCounts[m.fr][rookTo] >= 5) clearSquare(m.fr, rookTo)
                    }
                }
            }
            GameVariant.IDLE_VANISH -> {
                for (r in 0..7) for (c in 0..7) {
                    val p = board[r][c] ?: continue
                    if (p.type == PieceType.KING) continue
                    saveSquare(bu, r, c)
                    val moved = pieceIds[r][c] == movingId ||
                        (m.isCastle && pieceIds[r][c] == rookId)
                    idlePlies[r][c] = if (moved) 0 else idlePlies[r][c] + 1
                    if (idlePlies[r][c] >= 5) clearSquare(r, c)
                }
            }
            else -> {}
        }
        normalizeCastlingRights()
        if (m.isDoublePush) {
            epRow = (m.fr + m.tr) / 2
            epCol = m.fc
        } else {
            epRow = -1
            epCol = -1
        }
        if (m.isCapture || moving?.type == PieceType.PAWN) halfMoveClock = 0 else halfMoveClock++
        if (variant == GameVariant.DOUBLE_MOVE) {
            movesRemainingInTurn--
            if (movesRemainingInTurn == 0) {
                movesRemainingInTurn = 2
                activeColor = mover.opposite
                if (mover == PieceColor.BLACK) fullMoveNumber++
            }
        } else {
            activeColor = mover.opposite
            if (mover == PieceColor.BLACK) fullMoveNumber++
        }
        if (variant == GameVariant.THREE_CHECK && inCheck(mover.opposite)) {
            if (mover == PieceColor.WHITE) whiteChecks++ else blackChecks++
        }
        return undo
    }

    fun undoDo(u: FullUndo) {
        u.board.restore(board, pieceIds, pieceMoveCounts, idlePlies)
        whiteCanCastleKingside = u.wK; whiteCanCastleQueenside = u.wQ
        blackCanCastleKingside = u.bK; blackCanCastleQueenside = u.bQ
        epRow = u.epRow; epCol = u.epCol
        halfMoveClock = u.half; fullMoveNumber = u.full
        activeColor = u.active
        whiteChecks = u.wChecks; blackChecks = u.bChecks
        lastMovedPieceIds[0] = u.lastMovedWhiteId
        lastMovedPieceIds[1] = u.lastMovedBlackId
        movesRemainingInTurn = u.movesRemainingInTurn
    }

    // ------------------------------------------------------------------ playing moves

    private fun findLegal(fromR: Int, fromC: Int, toR: Int, toC: Int, promotion: PieceType?, legal: List<Move>): Move? {
        val cands = legal.filter { it.fr == fromR && it.fc == fromC && it.tr == toR && it.tc == toC }
        if (cands.isEmpty()) return null
        if (cands.size == 1) return cands[0]
        // Promotion: pick the requested piece, defaulting to a queen
        return cands.firstOrNull { it.promo == promotion }
            ?: cands.firstOrNull { it.promo == PieceType.QUEEN }
            ?: cands[0]
    }

    /** Plays a legal move by coordinates. Returns its UCI string, or null if illegal. */
    fun makeMove(fromR: Int, fromC: Int, toR: Int, toC: Int, promotion: PieceType = PieceType.QUEEN): String? {
        if (isGameOver) return null
        if (fromR !in 0..7 || fromC !in 0..7 || toR !in 0..7 || toC !in 0..7) return null
        val legal = generateLegal(activeColor)
        val m = findLegal(fromR, fromC, toR, toC, promotion, legal) ?: return null
        return commit(m, legal)
    }

    fun makeMove(m: Move): Boolean {
        if (isGameOver) return false
        val legal = generateLegal(activeColor)
        val found = legal.firstOrNull { it.sameAs(m) } ?: return false
        commit(found, legal)
        return true
    }

    private fun commit(m: Move, legal: List<Move>): String {
        val san0 = sanFor(m, legal)
        val fenBefore = toFen()
        val mover = activeColor
        val capture = m.isCapture
        val undo = doMove(m)
        keys.add(positionKey())
        refreshStatus()
        val givesCheck = inCheck(mover.opposite)
        val suffix = when {
            isCheckmate -> "#"
            givesCheck -> "+"
            else -> ""
        }
        val san = san0 + suffix
        val uci = m.uci()
        history.add(HistEntry(m, uci, san, fenBefore, undo))
        lastMoveInfo = MoveInfo(m, uci, san, mover, capture, givesCheck, isGameOver)
        return uci
    }

    fun undoMove(): Boolean {
        if (history.isEmpty()) return false
        val e = history.removeAt(history.lastIndex)
        undoDo(e.undo)
        if (keys.size > 1) keys.removeAt(keys.lastIndex)
        lastMoveInfo = null
        refreshStatus()
        return true
    }

    fun canUndo(): Boolean = history.isNotEmpty()

    // ------------------------------------------------------------------ UCI / SAN helpers

    fun findLegalMove(uci: String): Move? {
        if (uci.length < 4) return null
        val fc = uci[0] - 'a'
        val fr = 8 - (uci[1] - '0')
        val tc = uci[2] - 'a'
        val tr = 8 - (uci[3] - '0')
        if (fr !in 0..7 || fc !in 0..7 || tr !in 0..7 || tc !in 0..7) return null
        val promo = if (uci.length >= 5) PieceType.fromSymbol(uci[4]) else null
        val legal = generateLegal(activeColor)
        return findLegal(fr, fc, tr, tc, promo, legal)
    }

    /** True if [uci] is a legal move in the *current* position. */
    fun isLegalUci(uci: String): Boolean = !isGameOver && findLegalMove(uci) != null

    fun applyUciMove(uci: String): Boolean {
        if (isGameOver) return false
        val m = findLegalMove(uci) ?: return false
        return makeMove(m)
    }

    private fun sanFor(m: Move, legal: List<Move>): String {
        if (m.isCastle) return if (m.tc == 6) "O-O" else "O-O-O"
        val piece = board[m.fr][m.fc] ?: return m.uci()
        val sb = StringBuilder()
        if (piece.type != PieceType.PAWN) {
            sb.append(piece.type.symbol)
            val others = legal.filter {
                it !== m && it.tr == m.tr && it.tc == m.tc && board[it.fr][it.fc]?.type == piece.type
            }
            if (others.isNotEmpty()) {
                val sameFile = others.any { it.fc == m.fc }
                val sameRank = others.any { it.fr == m.fr }
                if (!sameFile) sb.append('a' + m.fc)
                else if (!sameRank) sb.append('1' + (7 - m.fr))
                else sb.append('a' + m.fc).append('1' + (7 - m.fr))
            }
        } else if (m.isCapture) {
            sb.append('a' + m.fc)
        }
        if (m.isCapture) sb.append('x')
        sb.append('a' + m.tc).append('1' + (7 - m.tr))
        if (m.promo != null && m.promo != PieceType.PAWN) sb.append('=').append(m.promo.symbol)
        return sb.toString()
    }

    private val sanRegex = Regex("^([KQRBN])?([a-h])?([1-8])?([a-h][1-8])(?:=?([QRBNKPqrbnkp]))?$")

    /** Finds the legal move a SAN token (any common spelling) refers to; null if none / ambiguous. */
    fun findMoveBySan(san: String): Move? {
        var s = san.trim().replace("+", "").replace("#", "").replace("!", "").replace("?", "")
        if (s.isEmpty()) return null
        val legal = generateLegal(activeColor)
        when (s) {
            "O-O", "0-0", "o-o" -> return legal.firstOrNull { it.isCastle && it.tc == 6 }
            "O-O-O", "0-0-0", "o-o-o" -> return legal.firstOrNull { it.isCastle && it.tc == 2 }
        }
        s = s.replace("x", "").replace(":", "").replace("-", "").replace("e.p.", "")
        val mt = sanRegex.matchEntire(s) ?: return null
        val type = mt.groupValues[1].takeIf { it.isNotEmpty() }?.let { PieceType.fromSymbol(it[0]) } ?: PieceType.PAWN
        val hintFile = mt.groupValues[2].takeIf { it.isNotEmpty() }?.let { it[0] - 'a' }
        val hintRank = mt.groupValues[3].takeIf { it.isNotEmpty() }?.let { 8 - (it[0] - '0') }
        val dest = mt.groupValues[4]
        val tc = dest[0] - 'a'
        val tr = 8 - (dest[1] - '0')
        val promo = mt.groupValues[5].takeIf { it.isNotEmpty() }?.let { PieceType.fromSymbol(it[0]) }

        var cands = legal.filter {
            it.tr == tr && it.tc == tc && board[it.fr][it.fc]?.type == type &&
                (hintFile == null || it.fc == hintFile) && (hintRank == null || it.fr == hintRank)
        }
        if (cands.any { it.promo != null }) {
            val want = promo ?: if (variant == GameVariant.FLEX_PAWNS) PieceType.PAWN else PieceType.QUEEN
            cands = cands.filter { it.promo == want }
        }
        return if (cands.size == 1) cands[0] else null
    }

    fun applySanMove(san: String): Boolean {
        val m = findMoveBySan(san) ?: return false
        return makeMove(m)
    }

    // ------------------------------------------------------------------ status

    private fun refreshStatus() {
        isInCheck = inCheck(activeColor)
        val legal = generateLegal(activeColor)
        result = computeResult(legal, isInCheck)
    }

    /** Game result for the current position given its [legal] moves (used by the search; no side effects). */
    fun terminalResult(legal: List<Move>): GameResult? = computeResult(legal, inCheck(activeColor))

    private fun countPieces(color: PieceColor): Int {
        var n = 0
        for (r in 0..7) for (c in 0..7) if (board[r][c]?.color == color) n++
        return n
    }

    private fun computeResult(legal: List<Move>, inChk: Boolean): GameResult? {
        val wk = findKing(PieceColor.WHITE)
        val bk = findKing(PieceColor.BLACK)
        val noMoves = legal.isEmpty()
        val justMoved = activeColor.opposite

        when (variant) {
            GameVariant.ATOMIC, GameVariant.NUCLEAR_BISHOPS -> {
                if (wk == null && bk != null) return win(PieceColor.BLACK, "White's king was blown up")
                if (bk == null && wk != null) return win(PieceColor.WHITE, "Black's king was blown up")
            }
            GameVariant.KING_OF_THE_HILL -> {
                for (col in listOf(justMoved, activeColor)) {
                    val k = if (col == PieceColor.WHITE) wk else bk
                    if (k != null && k.first in 3..4 && k.second in 3..4) {
                        return win(col, "${colName(col)} king reached the hill")
                    }
                }
            }
            GameVariant.THREE_CHECK -> {
                if (whiteChecks >= 3) return win(PieceColor.WHITE, "White gave three checks")
                if (blackChecks >= 3) return win(PieceColor.BLACK, "Black gave three checks")
            }
            GameVariant.RACING_KINGS -> {
                val wRace = wk != null && wk.first == 0
                val bRace = bk != null && bk.first == 0
                if (activeColor == PieceColor.WHITE) { // Black just moved: the race round is complete
                    if (bRace && wRace) return GameResult(GameResult.Kind.DRAW, null, "Draw: both kings reached the 8th rank")
                    if (bRace) return win(PieceColor.BLACK, "Black king reached the 8th rank")
                    if (wRace) return win(PieceColor.WHITE, "White king reached the 8th rank")
                } else if (wRace) { // White arrived first; Black gets one move to catch up
                    val canEqualize = legal.any { it.tr == 0 && board[it.fr][it.fc]?.type == PieceType.KING }
                    if (!canEqualize) return win(PieceColor.WHITE, "White king reached the 8th rank")
                }
            }
            GameVariant.HORDE -> {
                if (countPieces(PieceColor.WHITE) == 0) return win(PieceColor.BLACK, "Black captured the whole horde")
                if (bk == null) return win(PieceColor.WHITE, "Black has no king")
                if (noMoves) {
                    return if (activeColor == PieceColor.WHITE) {
                        win(PieceColor.BLACK, "Black wins: the horde has no legal moves")
                    } else {
                        win(PieceColor.WHITE, "White wins: Black has no legal moves")
                    }
                }
            }
            GameVariant.ANTICHESS -> {
                if (countPieces(activeColor) == 0) return win(activeColor, "${colName(activeColor)} lost every piece")
                if (noMoves) return win(activeColor, "${colName(activeColor)} is stalemated, which wins in Anti-Chess")
                return drawRules()
            }
            else -> {}
        }

        if (variant != GameVariant.ANTICHESS && variant != GameVariant.HORDE) {
            if (wk == null && bk != null) return win(PieceColor.BLACK, "White has no king")
            if (bk == null && wk != null) return win(PieceColor.WHITE, "Black has no king")
        }

        if (noMoves) {
            return if (inChk) {
                win(justMoved, "${colName(justMoved)} wins by checkmate", GameResult.Kind.CHECKMATE)
            } else {
                GameResult(GameResult.Kind.STALEMATE, null, "Draw by stalemate")
            }
        }
        return drawRules()
    }

    private fun drawRules(): GameResult? {
        if (halfMoveClock >= 100) return GameResult(GameResult.Kind.DRAW, null, "Draw by the fifty-move rule")
        if (keys.size >= 5) {
            val cur = keys[keys.size - 1]
            var n = 0
            for (k in keys) if (k == cur) n++
            if (n >= 3) return GameResult(GameResult.Kind.DRAW, null, "Draw by threefold repetition")
        }
        if (variant.standardRules && insufficientMaterial()) {
            return GameResult(GameResult.Kind.DRAW, null, "Draw: insufficient material")
        }
        return null
    }

    private fun win(color: PieceColor, reason: String, kind: GameResult.Kind = GameResult.Kind.VARIANT_WIN) =
        GameResult(kind, color, reason)

    private fun colName(c: PieceColor) = if (c == PieceColor.WHITE) "White" else "Black"

    fun insufficientMaterial(): Boolean {
        var minors = 0
        val bishopSquareColors = HashSet<Int>()
        var bishopCount = 0
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            when (p.type) {
                PieceType.KING -> {}
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KNIGHT -> minors++
                PieceType.BISHOP -> {
                    minors++
                    bishopCount++
                    bishopSquareColors.add((r + c) % 2)
                }
            }
        }
        if (minors <= 1) return true
        return minors == bishopCount && bishopSquareColors.size == 1
    }

    // ------------------------------------------------------------------ FEN

    private fun epField(): String {
        if (epRow < 0) return "-"
        val dir = if (activeColor == PieceColor.WHITE) -1 else 1
        val capRow = epRow - dir
        if (capRow !in 0..7) return "-"
        for (dc in intArrayOf(-1, 1)) {
            val nc = epCol + dc
            if (nc in 0..7) {
                val p = board[capRow][nc]
                if (p != null && p.type == PieceType.PAWN && p.color == activeColor) {
                    return "${'a' + epCol}${8 - epRow}"
                }
            }
        }
        return "-"
    }

    private fun boardPart(): String {
        val sb = StringBuilder(72)
        for (r in 0..7) {
            var empty = 0
            for (c in 0..7) {
                val p = board[r][c]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(p.fenChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (r < 7) sb.append('/')
        }
        return sb.toString()
    }

    private fun castlingField(): String {
        val s = StringBuilder()
        if (whiteCanCastleKingside) s.append('K')
        if (whiteCanCastleQueenside) s.append('Q')
        if (blackCanCastleKingside) s.append('k')
        if (blackCanCastleQueenside) s.append('q')
        return if (s.isEmpty()) "-" else s.toString()
    }

    fun toFen(): String =
        "${boardPart()} ${if (activeColor == PieceColor.WHITE) 'w' else 'b'} ${castlingField()} ${epField()} $halfMoveClock $fullMoveNumber"

    private fun squareForPieceId(id: Int): Int {
        if (id == 0) return -1
        for (r in 0..7) for (c in 0..7) if (pieceIds[r][c] == id) return r * 8 + c
        return -1
    }

    /** Position identity (no move clocks): the cache / repetition key. */
    fun positionKey(): String {
        val base = "${boardPart()} ${if (activeColor == PieceColor.WHITE) 'w' else 'b'} ${castlingField()} ${epField()}"
        val state = when (variant) {
            GameVariant.THREE_CHECK -> "checks:$whiteChecks,$blackChecks"
            GameVariant.FIVE_MOVE_LIFE -> buildString {
                for (r in 0..7) for (c in 0..7) {
                    if (board[r][c] != null) append(pieceMoveCounts[r][c])
                }
            }
            GameVariant.IDLE_VANISH -> buildString {
                for (r in 0..7) for (c in 0..7) {
                    if (board[r][c] != null) append(idlePlies[r][c])
                }
            }
            GameVariant.NO_REPEAT_PIECE ->
                "last:${squareForPieceId(lastMovedPieceIds[0])},${squareForPieceId(lastMovedPieceIds[1])}"
            GameVariant.DOUBLE_MOVE -> "remaining:$movesRemainingInTurn"
            else -> ""
        }
        return if (state.isEmpty()) base else "$base $state"
    }

    companion object {
        private val KN_DR = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
        private val KN_DC = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
        // 0..3 orthogonal (rook), 4..7 diagonal (bishop)
        private val DIR_DR = intArrayOf(-1, 1, 0, 0, -1, -1, 1, 1)
        private val DIR_DC = intArrayOf(0, 0, -1, 1, -1, 1, -1, 1)

        /** Position key of an arbitrary FEN string (board, turn, castling, en passant). */
        fun keyOfFen(fen: String): String = fen.trim().split(Regex("\\s+")).take(4).joinToString(" ")
    }
}
