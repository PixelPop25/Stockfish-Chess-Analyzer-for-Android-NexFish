package com.pixelpop25.n64speedchess.chess

import kotlin.math.abs
import kotlin.random.Random

/**
 * Offline variant engines built on [ChessBoardController] legality + alpha-beta.
 *
 * Stockfish (UCI) is **not** used here: a FIDE engine would propose illegal moves
 * under house rules. Each mode gets a profile: depth budget, eval tilt, and notes.
 *
 * ## Critique (logical risks)
 * - **Sniper Bishops**: still incomplete in the rules engine (no fire-without-move generator yet);
 *   search only explores ordinary bishop moves → underestimates sniper tactics.
 * - **Five-Move Life / Idle Vanish**: no piece-age clocks in the board model yet → engine
 *   cannot plan forced vanishes; play is still normal chess search on a static army.
 * - **Double Move**: turn protocol is not split into half-moves → engine plays one move/turn.
 * - **Capture / Pawn Transform**: rules are applied on makeMove; search sees transformed
 *   material correctly after doMove — OK.
 * - **Long Knights / Rotated / Checkers / Flex / Force Capture**: movement is in
 *   [ChessBoardController.generateLegal]; search is sound relative to those generators.
 * - **Material eval** is still standard piece values — transforms and rotated pieces can
 *   mis-value “a knight that moves like a rook”. Acceptable for club-level play.
 * - Horizon: depth 7–10 is strong club / low master; intentional for on-device battery.
 */
object VariantEngine {

    data class Profile(
        val label: String,
        val depth: Int,
        val timeMs: Long,
        val notes: String
    )

    fun profile(v: GameVariant): Profile = when (v) {
        GameVariant.STANDARD, GameVariant.CHESS_960, GameVariant.OPEN_CENTER, GameVariant.DOUBLE_FIANCHETTO ->
            Profile("FIDE-class", 8, 2_000, "Prefer Stockfish when available; local is stronger fallback")
        GameVariant.ATOMIC, GameVariant.NUCLEAR_BISHOPS ->
            Profile("Blast", 8, 2_200, "Quiesce on explosions; king-adjacent danger")
        GameVariant.ANTICHESS, GameVariant.MANDATORY_CAPTURE, GameVariant.FORCE_CAPTURE ->
            Profile("ForceCap", 8, 2_000, "Must-capture branch first")
        GameVariant.THREE_CHECK, GameVariant.KING_OF_THE_HILL, GameVariant.RACING_KINGS ->
            Profile("Race", 8, 2_000, "Terminal race terms in controller")
        GameVariant.LONG_KNIGHTS ->
            Profile("LongKnight", 8, 2_100, "Extended leaps in generator")
        GameVariant.ROTATED_SLIDERS ->
            Profile("Rotated", 8, 2_100, "R↔B, B↔N, N↔R movement")
        GameVariant.CHECKERS_PAWNS ->
            Profile("CheckersP", 8, 2_000, "Diagonal pawn steps + jumps")
        GameVariant.ALWAYS_DOUBLE_PAWN ->
            Profile("DoublePawn", 8, 2_000, "Always-double quiet pushes")
        GameVariant.CAPTURE_TRANSFORM, GameVariant.PAWN_CAPTURE_TRANSFORM ->
            Profile("Transform", 8, 2_200, "Material type changes on capture")
        GameVariant.FLEX_PAWNS, GameVariant.NO_REPEAT_PIECE ->
            Profile("Flex", 7, 2_000, "Extra pawn geometry; no-repeat incomplete")
        GameVariant.BISHOPS_VS_KNIGHTS, GameVariant.QUEENS_VS_ROOKS_KNIGHTS, GameVariant.HORDE, GameVariant.PAWN_STORM ->
            Profile("Army", 8, 2_100, "Asymmetric FEN; standard search")
        GameVariant.SNIPER_BISHOPS ->
            Profile("Sniper (partial)", 7, 1_800, "CRITICAL GAP: no sniper generator yet")
        GameVariant.FIVE_MOVE_LIFE, GameVariant.IDLE_VANISH ->
            Profile("Decay (partial)", 7, 1_800, "CRITICAL GAP: no move-age clocks")
        GameVariant.DOUBLE_MOVE ->
            Profile("DoubleTurn (partial)", 7, 1_800, "CRITICAL GAP: single move per turn still")
        else ->
            Profile("GenericVariant", 8, 2_000, "Uses board legality as source of truth")
    }

    /** Best UCI for this variant position. */
    fun chooseMove(
        root: ChessBoardController,
        elo: Int = 2000,
        timeMs: Long = 1_200,
        shouldStop: () -> Boolean = { false }
    ): String? {
        val p = profile(root.variant)
        val depth = when {
            elo < 1200 -> (p.depth - 2).coerceAtLeast(3)
            elo < 1600 -> (p.depth - 1).coerceAtLeast(4)
            elo < 2200 -> p.depth
            else -> (p.depth + 1).coerceAtMost(12)
        }
        val t = timeMs.coerceAtLeast(p.timeMs)
        return SimpleEngine.chooseMove(root, elo.coerceIn(800, 2800), t, shouldStop = shouldStop)
            ?: SimpleEngine.search(root, depth, t, 1, shouldStop).best?.uci
    }

    fun analyze(
        root: ChessBoardController,
        depth: Int,
        multiPv: Int,
        timeMs: Long,
        shouldStop: () -> Boolean = { false }
    ): SearchResult {
        val p = profile(root.variant)
        val d = depth.coerceIn(2, p.depth + 1)
        return SimpleEngine.search(root, d, timeMs.coerceAtLeast(p.timeMs), multiPv.coerceIn(1, 4), shouldStop)
    }
}
