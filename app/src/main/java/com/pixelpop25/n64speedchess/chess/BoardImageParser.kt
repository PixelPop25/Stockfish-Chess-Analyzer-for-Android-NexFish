package com.pixelpop25.n64speedchess.chess

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight offline board screenshot → FEN heuristic.
 * Works best on clean digital screenshots (high contrast, full board visible).
 * Samples an 8×8 grid inside the detected square region and classifies
 * empty / white / black occupancy. Piece *types* default to pawns for
 * occupied squares when type cannot be inferred — user can correct via FEN edit.
 *
 * For typed FEN strings embedded in a screenshot, [extractFenFromText] is preferred.
 */
object BoardImageParser {

    private val FEN_REGEX = Regex(
        """[rnbqkpRNBQKP1-8]+(?:/[rnbqkpRNBQKP1-8]+){7}\s+[wb]\s+(?:K?Q?k?q?|-)\s+(?:[a-h][36]|-)\s+\d+\s+\d+"""
    )
    private val FEN_BOARD_ONLY = Regex("""[rnbqkpRNBQKP1-8]+(?:/[rnbqkpRNBQKP1-8]+){7}""")

    fun extractFenFromText(text: String): String? {
        FEN_REGEX.find(text)?.value?.let { return it }
        val board = FEN_BOARD_ONLY.find(text)?.value ?: return null
        return "$board w - - 0 1"
    }

    /**
     * Heuristic occupancy map. Returns a FEN with piece types guessed as:
     *  - very light pieces → white pawn (or king on back rank center heuristic)
     *  - very dark pieces → black pawn
     * User should refine via the text field; this gets the structure on the board.
     */
    fun bitmapToFen(bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        // Assume board is the largest centered square
        val side = min(w, h)
        val left = (w - side) / 2
        val top = (h - side) / 2
        val cell = side / 8f

        val grid = Array(8) { Array(8) { '1' } } // empty digit, refined later

        for (r in 0..7) {
            for (c in 0..7) {
                val cx = (left + (c + 0.5f) * cell).toInt().coerceIn(0, w - 1)
                val cy = (top + (r + 0.5f) * cell).toInt().coerceIn(0, h - 1)
                // sample a small window
                var sum = 0L
                var n = 0
                val rad = max(1, (cell * 0.2f).toInt())
                for (dy in -rad..rad) for (dx in -rad..rad) {
                    val x = (cx + dx).coerceIn(0, w - 1)
                    val y = (cy + dy).coerceIn(0, h - 1)
                    val p = bitmap.getPixel(x, y)
                    val lum = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
                    sum += lum
                    n++
                }
                val avg = if (n == 0) 128 else (sum / n).toInt()
                // Square base color alternates — compare to expected empty luminance
                val isLightSq = (r + c) % 2 == 0
                val expectedEmpty = if (isLightSq) 200 else 110
                val delta = avg - expectedEmpty
                grid[r][c] = when {
                    avg > 210 && abs(delta) > 25 -> 'P' // white-ish piece
                    avg < 70 && abs(delta) > 20 -> 'p'  // black-ish piece
                    avg > expectedEmpty + 40 -> 'P'
                    avg < expectedEmpty - 40 -> 'p'
                    else -> '1'
                }
            }
        }

        // Promote back-rank guesses: center files → king/queen heuristic is weak;
        // leave as pawns — user refines. Build FEN ranks.
        val ranks = grid.map { row ->
            val sb = StringBuilder()
            var empty = 0
            for (ch in row) {
                if (ch == '1') {
                    empty++
                } else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(ch)
                }
            }
            if (empty > 0) sb.append(empty)
            sb.toString()
        }
        return ranks.joinToString("/") + " w - - 0 1"
    }
}
