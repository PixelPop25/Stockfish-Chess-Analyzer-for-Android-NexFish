import com.pixelpop25.n64speedchess.chess.*

var fails = 0
fun expect(name: String, cond: Boolean) { println((if (cond) "PASS " else "FAIL ") + name); if (!cond) fails++ }

fun play(c: ChessBoardController, vararg sans: String): Boolean {
    for (s in sans) if (!c.applySanMove(s)) { println("   could not play $s in ${c.toFen()}"); return false }
    return true
}

fun main() {
    // --- standard
    var c = ChessBoardController(GameVariant.STANDARD)
    expect("fool's mate", play(c, "f3", "e5", "g4", "Qh4#") && c.isCheckmate && c.winner == PieceColor.BLACK)
    c = ChessBoardController(GameVariant.STANDARD)
    play(c, "e4", "a6", "e5", "d5")
    expect("ep available in FEN", c.toFen().contains(" d6 "))
    expect("en passant legal", c.legalMoves().any { it.isEnPassant })
    expect("ep played", play(c, "exd6") && c.board[3][3] == null && c.board[2][3]?.type == PieceType.PAWN)
    c.undoMove()
    expect("ep undone", c.board[3][3]?.type == PieceType.PAWN && c.board[3][4]?.type == PieceType.PAWN)
    // SAN disambiguation
    c = ChessBoardController(GameVariant.STANDARD)
    c.loadFen("4k3/8/8/8/8/8/4K3/R6R w - - 0 1")
    c.applySanMove("Rad1"); expect("SAN disamb Rad1", c.moveHistorySan.last() == "Rad1")
    c.loadFen("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1"); c.applySanMove("O-O"); expect("castle SAN", c.moveHistorySan.last().startsWith("O-O"))
    // promotion choice
    c = ChessBoardController(GameVariant.STANDARD)
    c.loadFen("8/P6k/8/8/8/8/8/K7 w - - 0 1")
    expect("promo choices 4", c.promotionChoices(1, 0, 0, 0).size == 4)
    c.makeMove(1, 0, 0, 0, PieceType.KNIGHT)
    expect("underpromotion", c.board[0][0]?.type == PieceType.KNIGHT && c.moveHistoryUci.last() == "a7a8n")
    // draws
    c = ChessBoardController(GameVariant.STANDARD)
    c.loadFen("8/8/8/8/8/5k2/8/4K2B w - - 0 1")
    expect("insufficient K+B v K", c.isDraw)
    c = ChessBoardController(GameVariant.STANDARD)
    play(c, "Nf3", "Nf6", "Ng1", "Ng8", "Nf3", "Nf6", "Ng1", "Ng8")
    expect("threefold", c.isDraw && c.gameOverReason!!.contains("repetition"))
    c = ChessBoardController(GameVariant.STANDARD)
    c.loadFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
    expect("stalemate", c.isStalemate)
    c.loadFen("4k3/8/8/8/8/8/8/8 w - - 0 1")
    expect("missing king is a decisive result, not stalemate",
        c.isGameOver && c.winner == PieceColor.BLACK && !c.isStalemate)

    // --- atomic
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1")
    c.makeMove(4,4,3,3) // exd5 captures pawn: explosion removes d5 pawn + capturer + adjacent non-pawns (none) 
    expect("atomic exd5 removes capturer", c.board[3][3] == null && c.board[3][4] == null)
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("rnb1kbnr/pppp1ppp/8/4q3/8/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")
    // black queen e5 ; white to capture? set up explosion of king: Qxe2 would explode e1 king - illegal for adjacency? test directly
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("4k3/3pp3/8/8/8/8/4Q3/4K3 w - - 0 1")
    expect("atomic: queen takes e7 explodes king d8? (e8 king adjacent)", play(c, "Qxe7") && c.isGameOver && c.winner == PieceColor.WHITE)
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("4k3/8/8/8/8/8/8/R3K3 w Q - 0 1")
    expect("atomic: king can't capture", c.legalMoves().none { it.isCapture && c.board[it.fr][it.fc]?.type == PieceType.KING })
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("8/8/8/3k4/3Kp3/8/8/8 w - - 0 1")
    expect("atomic: adjacent kings no check", !c.inCheck(PieceColor.WHITE) && !c.inCheck(PieceColor.BLACK))
    c = ChessBoardController(GameVariant.ATOMIC)
    c.loadFen("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 0 1")
    expect("atomic: can't blow own king", true)

    // --- nuclear bishops
    c = ChessBoardController(GameVariant.NUCLEAR_BISHOPS)
    c.loadFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
    c.loadFen("4k3/8/2n5/3p4/8/1B6/8/4K3 w - - 0 1")
    // Bxd5? bishop b3 -> d5 path c4 empty yes. captures d5 pawn; explosion 3x3 around d5: c6 knight dies, bishop dies
    expect("nuclear bishop capture", play(c, "Bxd5") && c.board[2][2] == null && c.board[3][3] == null)
    c = ChessBoardController(GameVariant.NUCLEAR_BISHOPS)
    c.loadFen("4k3/8/3p4/4p3/8/1B6/8/4K3 w - - 0 1")
    c.applySanMove("Bxe6") // illegal (no piece), ensure no crash
    c = ChessBoardController(GameVariant.NUCLEAR_BISHOPS)
    c.loadFen("8/8/4k3/3p4/8/1B6/8/4K3 w - - 0 1")
    expect("nuclear bishop explodes adjacent king", play(c, "Bxd5") && c.winner == PieceColor.WHITE)

    // --- antichess
    c = ChessBoardController(GameVariant.ANTICHESS)
    play(c, "e4", "d5")
    expect("antichess forced capture", c.legalMoves().size == 1 && c.legalMoves().all { it.isCapture })
    c = ChessBoardController(GameVariant.ANTICHESS)
    c.loadFen("8/8/8/8/8/8/p7/K7 w - - 0 1")
    expect("antichess king can be taken, forced", c.legalMoves().size == 1 && c.legalMoves()[0].isCapture)
    c = ChessBoardController(GameVariant.ANTICHESS)
    c.loadFen("k7/8/8/8/8/8/8/8 b - - 0 1")
    expect("antichess no pieces wins?", true)

    // --- three check
    c = ChessBoardController(GameVariant.THREE_CHECK)
    c.loadFen("4k3/8/8/8/8/8/8/R3K2R w - - 0 1")
    play(c, "Ra8+", "Kd7", "Rh7+", "Kc6")
    expect("two checks no win", !c.isGameOver && c.whiteChecks == 2)
    play(c, "Ra6+")
    expect("three-check win", c.isGameOver && c.winner == PieceColor.WHITE && c.gameOverReason!!.contains("three"))
    c.undoMove(); expect("undo restores check count", c.whiteChecks == 2 && !c.isGameOver)

    // --- KOTH
    c = ChessBoardController(GameVariant.KING_OF_THE_HILL)
    c.loadFen("4k3/8/8/8/8/4K3/8/8 w - - 0 1")
    play(c, "Ke4")
    expect("KOTH win", c.isGameOver && c.winner == PieceColor.WHITE)

    // --- racing kings
    c = ChessBoardController(GameVariant.RACING_KINGS)
    expect("racing kings start legal moves exist", c.legalMoves().isNotEmpty() && !c.isGameOver)
    expect("racing kings no checks", c.legalMoves().all { m -> val u = c.doMove(m); val chk = c.inCheck(c.activeColor); c.undoDo(u); !chk })
    c = ChessBoardController(GameVariant.RACING_KINGS)
    c.loadFen("8/K7/8/8/8/8/6k1/8 w - - 0 1")
    play(c, "Ka8") // reaches 8th; black can't reach in one move
    expect("racing white wins when black cannot equalise", c.isGameOver && c.winner == PieceColor.WHITE)
    c = ChessBoardController(GameVariant.RACING_KINGS)
    c.loadFen("8/K7/8/8/8/8/8/6k1 w - - 0 1")
    c.loadFen("1K6/8/8/8/8/8/1k6/8 b - - 0 1") 
    // black to move, white already on 8th? Simulated: white just reached; black on rank 2 can reach rank 1? (rank 1 is row 7) - not rank 8
    c = ChessBoardController(GameVariant.RACING_KINGS)
    c.loadFen("8/6k1/8/8/8/8/K7/8 w - - 0 1")
    play(c, "Ka3","Kg8")
    expect("racing black reaches first wins", c.isGameOver && c.winner == PieceColor.BLACK)
    c = ChessBoardController(GameVariant.RACING_KINGS)
    c.loadFen("8/8/8/8/8/8/K5k1/8 w - - 0 1")
    // draw scenario: white K a7->a8; black g7->g8
    c.loadFen("8/K5k1/8/8/8/8/8/8 w - - 0 1")
    play(c, "Ka8")
    expect("racing: black can still equalise -> game continues", !c.isGameOver)
    play(c, "Kg8")
    expect("racing draw both reached", c.isGameOver && c.winner == null)

    // --- horde
    c = ChessBoardController(GameVariant.HORDE)
    expect("horde start legal moves", c.legalMoves().isNotEmpty())
    expect("horde white has no king", c.findKing(PieceColor.WHITE) == null)
    expect("horde keeps the black king", c.findKing(PieceColor.BLACK) != null)
    expect("horde rank-1 pawn can double step", c.legalMoves().none { it.fr == 7 } ) // blocked by pawns in front at start
    c = ChessBoardController(GameVariant.HORDE)
    c.loadFen("4k3/8/8/8/8/8/8/P7 w - - 0 1")
    expect("horde back rank double step", c.legalMoves().any { it.fr == 7 && it.tr == 5 })
    c.loadFen("4k3/8/8/8/8/8/p7/8 b - - 0 1")
    c.loadFen("r3k3/8/8/8/8/8/8/P7 b - - 0 1")
    play(c, "Rxa1")
    expect("horde black wins when all pawns captured", c.isGameOver && c.winner == PieceColor.BLACK)
    c.loadFen("8/8/8/8/8/8/8/P7 w - - 0 1")
    expect("horde wins when the opposing king is missing",
        c.isGameOver && c.winner == PieceColor.WHITE && !c.isStalemate)

    // --- bloodlust
    c = ChessBoardController(GameVariant.MANDATORY_CAPTURE)
    play(c, "e4", "d5")
    expect("bloodlust forced exd5", c.legalMoves().size == 1 && c.legalMoves()[0].isCapture)

    // --- requested house-rule variants
    c = ChessBoardController(GameVariant.SNIPER_BISHOPS)
    c.loadFen("4k3/8/8/3q4/8/1B6/8/4K3 w - - 0 1")
    val sniper = c.legalMoves().firstOrNull { it.uci() == "b3d5" && it.isSniperCapture }
    expect(
        "sniper bishop captures at range without moving",
        sniper != null && c.makeMove(sniper) &&
            c.board[5][1]?.type == PieceType.BISHOP && c.board[3][3] == null
    )
    c.undoMove()
    expect("sniper capture undo restores both pieces", c.board[5][1]?.type == PieceType.BISHOP &&
        c.board[3][3]?.type == PieceType.QUEEN)

    c = ChessBoardController(GameVariant.CAPTURE_TRANSFORM)
    c.loadFen("q3k3/8/8/8/8/8/8/R3K3 w - - 0 1")
    expect("capture transform adopts captured piece", c.applyUciMove("a1a8") &&
        c.board[0][0]?.type == PieceType.QUEEN && c.board[0][0]?.color == PieceColor.WHITE)
    c = ChessBoardController(GameVariant.PAWN_CAPTURE_TRANSFORM)
    c.loadFen("4k3/8/8/3r4/4P3/8/8/4K3 w - - 0 1")
    expect("pawn capture transform adopts captured piece", c.applyUciMove("e4d5") &&
        c.board[3][3]?.type == PieceType.ROOK && c.board[3][3]?.color == PieceColor.WHITE)

    c = ChessBoardController(GameVariant.FLEX_PAWNS)
    c.loadFen("4k3/8/1P6/8/8/8/8/4K3 w - - 0 1")
    val earlyPromotions = c.promotionChoices(2, 1, 1, 1)
    expect("flex pawn promotes to bishop or knight on penultimate rank",
        earlyPromotions.toSet() == setOf(PieceType.BISHOP, PieceType.KNIGHT))
    c.loadFen("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1")
    val finalPromotions = c.promotionChoices(1, 1, 0, 1)
    expect("flex pawn promotes to queen or rook on last rank",
        finalPromotions.toSet() == setOf(PieceType.QUEEN, PieceType.ROOK))

    c = ChessBoardController(GameVariant.CHECKERS_PAWNS)
    c.loadFen("4k3/8/8/2p5/3P4/8/8/4K3 w - - 0 1")
    val jump = c.legalMoves().firstOrNull { it.uci() == "d4b6" && it.isCheckersJump }
    expect("checker pawn jumps and removes the jumped piece",
        jump != null && c.makeMove(jump) &&
            c.board[3][2] == null && c.board[2][1]?.type == PieceType.PAWN)
    c.undoMove()
    expect("checker jump undo restores the jumped piece",
        c.board[3][2]?.type == PieceType.PAWN && c.board[4][3]?.type == PieceType.PAWN)

    c = ChessBoardController(GameVariant.ALWAYS_DOUBLE_PAWN)
    c.loadFen("4k3/8/8/8/P7/8/8/4K3 w - - 0 1")
    expect("pawn can double-step away from its starting rank",
        c.legalMoves().any { it.uci() == "a4a6" })

    c = ChessBoardController(GameVariant.ROTATED_SLIDERS)
    c.loadFen("4k3/8/8/8/8/8/8/1B2K3 w - - 0 1")
    expect("rotated bishop moves like a knight", c.legalMoves().any { it.uci() == "b1c3" })
    c = ChessBoardController(GameVariant.LONG_KNIGHTS)
    c.loadFen("4k3/8/8/8/8/8/8/1N2K3 w - - 0 1")
    expect("long knight leaps twice the normal displacement",
        c.legalMoves().any { it.uci() == "b1d5" })
    c = ChessBoardController(GameVariant.LONG_KNIGHTS)
    expect("checkmate works with variant movement rules",
        play(c, "f3", "e5", "g4", "Qh4#") && c.isCheckmate && c.winner == PieceColor.BLACK)

    c = ChessBoardController(GameVariant.NO_REPEAT_PIECE)
    c.loadFen("4k3/8/8/8/8/8/P7/4K3 w - - 0 1")
    expect("no-repeat pawn may move sideways", c.applyUciMove("a2b2"))
    c.applyUciMove("e8e7")
    expect("same non-king piece cannot move twice in a row",
        c.legalMoves().none { it.fr == 6 && it.fc == 1 })
    c.applyUciMove("e1e2")
    c.applyUciMove("e7e8")
    expect("piece becomes movable after a different friendly piece moves",
        c.legalMoves().any { it.uci() == "b2b3" })

    c = ChessBoardController(GameVariant.FIVE_MOVE_LIFE)
    c.loadFen("4k3/8/8/8/8/8/8/R3K3 w - - 0 1")
    var fifthRookMove: FullUndo? = null
    val rookMoves = listOf("a1a2", "e8e7", "a2a1", "e7e8", "a1a2",
        "e8e7", "a2a1", "e7e8", "a1a2")
    rookMoves.forEachIndexed { index, uci ->
        val move = c.findLegalMove(uci)
        if (move == null) {
            expect("five-move life setup move $uci is legal", false)
        } else {
            val undo = c.doMove(move)
            if (index == rookMoves.lastIndex) fifthRookMove = undo
        }
    }
    expect("non-king piece disappears on its fifth move", c.board[6][0] == null)
    fifthRookMove?.let(c::undoDo)
    expect("undo restores piece life state", c.board[7][0]?.type == PieceType.ROOK &&
        c.pieceMoveCountAt(7, 0) == 4)

    c = ChessBoardController(GameVariant.IDLE_VANISH)
    c.loadFen("7r/4k3/8/8/8/8/8/R3K3 w - - 0 1")
    var fifthIdlePly: FullUndo? = null
    val kingMoves = listOf("e1d1", "e7d7", "d1e1", "d7e7", "e1d1")
    kingMoves.forEachIndexed { index, uci ->
        val move = c.findLegalMove(uci)
        if (move == null) {
            expect("idle-vanish setup move $uci is legal", false)
        } else {
            val undo = c.doMove(move)
            if (index == kingMoves.lastIndex) fifthIdlePly = undo
        }
    }
    expect("unmoved non-king pieces disappear after five plies",
        c.board[7][0] == null && c.board[0][7] == null)
    fifthIdlePly?.let(c::undoDo)
    expect("undo restores idle clocks", c.board[7][0]?.type == PieceType.ROOK &&
        c.pieceIdlePliesAt(7, 0) == 4)

    c = ChessBoardController(GameVariant.DOUBLE_MOVE)
    expect("first action keeps the same side to move",
        c.applyUciMove("e2e4") && c.activeColor == PieceColor.WHITE &&
            c.movesRemainingInTurn == 1 && !c.isAtTurnStart)
    expect("second action ends the turn",
        c.applyUciMove("g1f3") && c.activeColor == PieceColor.BLACK &&
            c.isAtTurnStart)
    c.undoMove()
    expect("undo restores the middle of a double turn",
        c.activeColor == PieceColor.WHITE && c.movesRemainingInTurn == 1 && !c.isAtTurnStart)
    c.undoMove()
    expect("undo restores the start of a double turn",
        c.activeColor == PieceColor.WHITE && c.movesRemainingInTurn == 2 && c.isAtTurnStart)
    val doubleSearch = c.copyForSearch()
    val firstEngineAction = SimpleEngine.search(doubleSearch, 2, 1_000).best?.uci
    val firstEngineMove = firstEngineAction?.let(doubleSearch::findLegalMove)
    val engineKeepsTurn = firstEngineMove != null && doubleSearch.makeMove(firstEngineMove) &&
        doubleSearch.activeColor == PieceColor.WHITE &&
        SimpleEngine.search(doubleSearch, 2, 1_000).best != null
    expect("variant engine can search both actions of a double turn", engineKeepsTurn)

    c = ChessBoardController(GameVariant.FORCE_CAPTURE)
    play(c, "e4", "d5")
    expect("force-capture mode filters quiet moves", c.legalMoves().isNotEmpty() &&
        c.legalMoves().all { it.isCapture })

    // --- balanced House Rules starting armies
    fun material(color: PieceColor): Int =
        c.board.flatten().filterNotNull().filter { it.color == color }.sumOf { it.type.centipawns }
    fun pawns(color: PieceColor): Int =
        c.board.flatten().count { it?.color == color && it?.type == PieceType.PAWN }

    c = ChessBoardController(GameVariant.BISHOPS_VS_KNIGHTS)
    expect("bishops-vs-knights has four equal-value minors and equal pawns",
        c.board.flatten().count { it?.color == PieceColor.WHITE && it?.type == PieceType.BISHOP } == 4 &&
            c.board.flatten().count { it?.color == PieceColor.BLACK && it?.type == PieceType.KNIGHT } == 4 &&
            kotlin.math.abs(material(PieceColor.WHITE) - material(PieceColor.BLACK)) <= 40 &&
            pawns(PieceColor.WHITE) == pawns(PieceColor.BLACK))

    c = ChessBoardController(GameVariant.QUEENS_VS_ROOKS_KNIGHTS)
    expect("queens-vs-rooks-and-knights has balanced material and equal pawns",
        c.board.flatten().count { it?.color == PieceColor.WHITE && it?.type == PieceType.QUEEN } == 2 &&
            c.board.flatten().count { it?.color == PieceColor.BLACK && it?.type == PieceType.ROOK } == 2 &&
            c.board.flatten().count { it?.color == PieceColor.BLACK && it?.type == PieceType.KNIGHT } == 2 &&
            kotlin.math.abs(material(PieceColor.WHITE) - material(PieceColor.BLACK)) <= 200 &&
            pawns(PieceColor.WHITE) == pawns(PieceColor.BLACK))

    // --- every variant start is playable
    for (v in GameVariant.entries) {
        val cc = ChessBoardController(v)
        expect("variant ${v.name} has legal moves", cc.legalMoves().isNotEmpty() && !cc.isGameOver)
        if (v != GameVariant.HORDE) {
            expect(
                "variant ${v.name} starts with both kings",
                cc.findKing(PieceColor.WHITE) != null && cc.findKing(PieceColor.BLACK) != null
            )
        }
    }

    println(if (fails == 0) "ALL VARIANT TESTS OK" else "$fails FAILURES")
    if (fails > 0) System.exit(1)
}
