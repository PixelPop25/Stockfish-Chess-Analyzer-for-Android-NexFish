package com.pixelpop25.n64speedchess.chess

/**
 * Plain-English move descriptions.
 *
 * Every function validates the UCI move against the position it is given. A move that is not legal
 * there (for example a late reply for a position the board has already left) yields `null`, so a stale
 * engine answer can never be shown as "Piece takes b4".
 */
object MoveLanguage {

    fun squareName(r: Int, c: Int): String = "${'a' + c}${8 - r}"

    fun parseSquares(uci: String): Pair<Sq, Sq>? {
        if (uci.length < 4) return null
        val fc = uci[0] - 'a'
        val fr = 8 - (uci[1] - '0')
        val tc = uci[2] - 'a'
        val tr = 8 - (uci[3] - '0')
        if (fr !in 0..7 || fc !in 0..7 || tr !in 0..7 || tc !in 0..7) return null
        return (fr to fc) to (tr to tc)
    }

    private fun pieceName(t: PieceType) = when (t) {
        PieceType.KING -> "King"
        PieceType.QUEEN -> "Queen"
        PieceType.ROOK -> "Rook"
        PieceType.BISHOP -> "Bishop"
        PieceType.KNIGHT -> "Knight"
        PieceType.PAWN -> "Pawn"
    }

    /** "Knight to f3", "Pawn takes d5", "Castles kingside + check"... or null if [uci] is illegal here. */
    fun describe(controller: ChessBoardController, uci: String): String? {
        val m = controller.findLegalMove(uci) ?: return null
        // findLegalMove ignores the promotion letter if it does not match; make sure it does.
        if (uci.length >= 5 && m.promo?.symbol?.lowercaseChar() != uci[4].lowercaseChar()) return null
        val mover = controller.board[m.fr][m.fc] ?: return null
        val dest = squareName(m.tr, m.tc)

        val base = when {
            m.isCastle -> if (m.tc > m.fc) "Castles kingside" else "Castles queenside"
            m.isSniperCapture -> "${pieceName(mover.type)} snipes $dest without moving"
            m.isCapture && m.isEnPassant -> "Pawn takes $dest en passant"
            m.isCapture -> "${pieceName(mover.type)} takes $dest"
            else -> "${pieceName(mover.type)} to $dest"
        }
        val promo = m.promo?.let { " and promotes to ${pieceName(it)}" } ?: ""

        val probe = controller.copyForSearch()
        probe.doMove(m)
        val opp = probe.activeColor
        val suffix = when {
            probe.variant == GameVariant.ANTICHESS -> ""
            probe.inCheck(opp) && probe.generateLegal(opp).isEmpty() -> " — checkmate"
            probe.inCheck(opp) -> " — check"
            else -> ""
        }
        return base + promo + suffix
    }

    /** First legal-move SAN for [uci] in this position (e.g. "Nf3"), or null when illegal. */
    fun toSan(controller: ChessBoardController, uci: String): String? {
        if (controller.findLegalMove(uci) == null) return null
        val probe = controller.copyForSearch()
        if (!probe.applyUciMove(uci)) return null
        return probe.moveHistorySan.lastOrNull()
    }

    /**
     * Converts a UCI line into SAN, stopping at the first move that is not legal. Used for the
     * 10-move preview captions and PV text. Returns as many valid plies as it could.
     */
    fun sanLine(controller: ChessBoardController, ucis: List<String>, maxPlies: Int = 10): List<String> {
        val probe = controller.copyForSearch()
        val out = ArrayList<String>()
        for (u in ucis.take(maxPlies)) {
            if (!probe.applyUciMove(u)) break
            out.add(probe.moveHistorySan.last())
        }
        return out
    }

    /** Move-number-prefixed text such as "12. Nf3 Nc6 13. d4". */
    fun numberedLine(controller: ChessBoardController, ucis: List<String>, maxPlies: Int = 10): String {
        val probe = controller.copyForSearch()
        val sb = StringBuilder()
        for (uci in ucis.take(maxPlies)) {
            val color = probe.activeColor
            val number = probe.fullMoveNumber
            if (!probe.applyUciMove(uci)) break
            if (color == PieceColor.WHITE) sb.append(number).append(". ")
            else sb.append(number).append("... ")
            sb.append(probe.moveHistorySan.last()).append(' ')
        }
        return sb.toString().trim()
    }
}
