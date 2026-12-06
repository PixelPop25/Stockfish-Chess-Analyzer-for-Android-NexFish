package com.pixelpop25.n64speedchess.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** ARGB pixels (Android Bitmap.getPixels layout), row-major. */
class Raster(val w: Int, val h: Int, val px: IntArray) {
    init { require(px.size >= w * h) }
    fun r(i: Int) = (px[i] shr 16) and 0xFF
    fun g(i: Int) = (px[i] shr 8) and 0xFF
    fun b(i: Int) = px[i] and 0xFF
    fun luma(i: Int): Int = (r(i) * 77 + g(i) * 151 + b(i) * 28) shr 8
}

/** Shape descriptor of one piece silhouette (colour independent). */
class PieceFeatures(
    val aspect: Float,        // bbox width / height
    val heightFrac: Float,    // bbox height / cell height
    val asym: Float,          // left/right asymmetry 0..1 (knights are high, rooks/pawns ~0)
    val grid: ByteArray       // GRID*GRID coverage 0..255 of the bbox-normalised silhouette
) {
    /** Height relative to the tallest piece of the same set / board (theme-independent size cue). */
    var relHeight: Float = 1f
}

class PieceTemplate(val type: Char, val f: PieceFeatures)

class TemplateSet(val templates: List<PieceTemplate>) {
    fun toBytes(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf('P'.code.toByte(), 'T'.code.toByte(), 'P'.code.toByte(), '1'.code.toByte()))
        val n = templates.size
        out.write(n shr 8); out.write(n and 0xFF)
        for (t in templates) {
            out.write(t.type.code)
            out.write((t.f.aspect * 100f).toInt().coerceIn(0, 255))
            out.write((t.f.relHeight * 100f).toInt().coerceIn(0, 255))
            out.write((t.f.asym * 100f).toInt().coerceIn(0, 255))
            out.write(t.f.grid)
        }
        return out.toByteArray()
    }

    companion object {
        fun fromBytes(b: ByteArray): TemplateSet {
            require(b.size > 6 && b[0] == 'P'.code.toByte() && b[3] == '1'.code.toByte()) { "bad template file" }
            val n = ((b[4].toInt() and 0xFF) shl 8) or (b[5].toInt() and 0xFF)
            var p = 6
            val list = ArrayList<PieceTemplate>(n)
            val g = BoardImageParser.GRID * BoardImageParser.GRID
            repeat(n) {
                val type = (b[p].toInt() and 0xFF).toChar()
                val asp = (b[p + 1].toInt() and 0xFF) / 100f
                val rel = (b[p + 2].toInt() and 0xFF) / 100f
                val asy = (b[p + 3].toInt() and 0xFF) / 100f
                val grid = b.copyOfRange(p + 4, p + 4 + g)
                p += 4 + g
                list.add(PieceTemplate(type, PieceFeatures(asp, rel, asy, grid).also { it.relHeight = rel }))
            }
            return TemplateSet(list)
        }
    }
}

class BoardParseResult(
    /** True when a chessboard-like pattern was found (otherwise the whole image was assumed to be the board). */
    val boardFound: Boolean,
    /** x, y, size of the detected board in image pixels. */
    val rect: IntArray,
    /** cells[row][col] with row 0 = top of the image; ' ' = empty, otherwise FEN letter (upper = white). */
    val cells: Array<CharArray>,
    /** 0..1 average certainty over occupied squares. */
    val confidence: Float
) {
    /** FEN board field for the image as seen (row 0 = top of image = rank 8 unless the board is flipped). */
    fun boardFen(blackAtBottom: Boolean = false): String {
        val sb = StringBuilder()
        for (r in 0..7) {
            var empty = 0
            for (c in 0..7) {
                val ch = if (blackAtBottom) cells[7 - r][7 - c] else cells[r][c]
                if (ch == ' ') empty++ else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(ch)
                }
            }
            if (empty > 0) sb.append(empty)
            if (r < 7) sb.append('/')
        }
        return sb.toString()
    }
}

/**
 * Offline board recognition: finds the 8x8 checkerboard in a screenshot/photo, then classifies every
 * square by comparing the piece SILHOUETTE with reference shapes. It is best-effort (themes vary), so the
 * UI always lets the person correct the result before using it.
 */
object BoardImageParser {
    const val GRID = 16
    private const val MASK_THRESHOLD = 54          // sum of |dR|+|dG|+|dB| against the square colour
    private const val W_ASPECT = 0.9f
    private const val W_REL = 1.1f
    private const val W_ASYM = 1.2f

    // ---------------------------------------------------------------- board detection

    private class Luma(val w: Int, val h: Int, val v: IntArray)

    private fun downscale(img: Raster, maxSide: Int): Pair<Luma, Int> {
        val f = max(1, (max(img.w, img.h) + maxSide - 1) / maxSide)
        val w = img.w / f
        val h = img.h / f
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            for (dy in 0 until f) for (dx in 0 until f) s += img.luma((y * f + dy) * img.w + (x * f + dx))
            out[y * w + x] = s / (f * f)
        }
        return Luma(w, h, out) to f
    }

    /** Integral image for O(1) rectangle sums. */
    private class Integral(val w: Int, val h: Int, src: IntArray) {
        val s = LongArray((w + 1) * (h + 1))
        init {
            for (y in 0 until h) {
                var row = 0L
                for (x in 0 until w) {
                    row += src[y * w + x]
                    s[(y + 1) * (w + 1) + (x + 1)] = s[y * (w + 1) + (x + 1)] + row
                }
            }
        }
        fun mean(x0: Int, y0: Int, x1: Int, y1: Int): Double {
            val xa = x0.coerceIn(0, w); val xb = x1.coerceIn(0, w)
            val ya = y0.coerceIn(0, h); val yb = y1.coerceIn(0, h)
            val area = (xb - xa) * (yb - ya)
            if (area <= 0) return 0.0
            val t = s[yb * (w + 1) + xb] - s[ya * (w + 1) + xb] - s[yb * (w + 1) + xa] + s[ya * (w + 1) + xa]
            return t.toDouble() / area
        }
    }

    /** How strongly the square at (x,y,size) looks like a chessboard (0 = not at all). */
    private fun checkerScore(ii: Integral, x: Int, y: Int, size: Int): Double {
        val cell = size / 8.0
        if (cell < 6) return 0.0
        val inset = cell * 0.06
        val patch = max(1.0, cell * 0.17)
        var sumA = 0.0; var nA = 0
        var sumB = 0.0; var nB = 0
        val vals = DoubleArray(64)
        for (r in 0..7) for (c in 0..7) {
            val cx0 = x + c * cell
            val cy0 = y + r * cell
            val x0 = cx0 + inset
            val x1 = cx0 + cell - inset - patch
            val y0 = cy0 + inset
            val y1 = cy0 + cell - inset - patch
            val m = (patchMean(ii, x0, y0, patch) + patchMean(ii, x1, y0, patch) +
                patchMean(ii, x0, y1, patch) + patchMean(ii, x1, y1, patch)) / 4.0
            vals[r * 8 + c] = m
            if ((r + c) % 2 == 0) { sumA += m; nA++ } else { sumB += m; nB++ }
        }
        val a = sumA / nA
        val b = sumB / nB
        val contrast = abs(a - b)
        if (contrast < 10.0) return 0.0
        val mid = (a + b) / 2.0
        val lightIsEven = a > b
        var ok = 0
        var varA = 0.0; var varB = 0.0
        for (r in 0..7) for (c in 0..7) {
            val v = vals[r * 8 + c]
            val even = (r + c) % 2 == 0
            val expectHigh = if (lightIsEven) even else !even
            if ((v > mid) == expectHigh) ok++
            if (even) varA += (v - a) * (v - a) else varB += (v - b) * (v - b)
        }
        val sd = sqrt((varA + varB) / 64.0)
        val consistency = ok / 64.0
        if (consistency < 0.80) return 0.0
        return contrast / (1.0 + 2.0 * sd) * consistency * consistency * consistency
    }

    private fun patchMean(ii: Integral, x: Double, y: Double, p: Double): Double =
        ii.mean(x.toInt(), y.toInt(), (x + p).toInt().coerceAtLeast(x.toInt() + 1), (y + p).toInt().coerceAtLeast(y.toInt() + 1))

    /** Luma jumps across the 7 interior vertical grid lines (peaks when x/size are exactly right). */
    private fun vLines(lum: IntArray, w: Int, h: Int, x: Int, y: Int, size: Int): Double {
        var total = 0L
        val yEnd = min(y + size, h)
        for (k in 1..7) {
            val gx = x + (k * size + 4) / 8
            if (gx < 1 || gx >= w) return 0.0
            for (t in y until yEnd) total += abs(lum[t * w + gx] - lum[t * w + gx - 1])
        }
        return total.toDouble() / size
    }

    private fun hLines(lum: IntArray, w: Int, h: Int, x: Int, y: Int, size: Int): Double {
        var total = 0L
        val xEnd = min(x + size, w)
        for (k in 1..7) {
            val gy = y + (k * size + 4) / 8
            if (gy < 1 || gy >= h) return 0.0
            for (t in x until xEnd) total += abs(lum[gy * w + t] - lum[(gy - 1) * w + t])
        }
        return total.toDouble() / size
    }

    private class Cand(val score: Double, val x: Int, val y: Int, val s: Int)

    /** Returns (x, y, size) in image pixels, or null if no checkerboard-like square was found. */
    fun detectBoard(img: Raster): IntArray? {
        val (small, f) = downscale(img, 420)
        val ii = Integral(small.w, small.h, small.v)
        val minSide = min(small.w, small.h)
        val step = max(2, minSide / 90)
        val cands = ArrayList<Cand>()
        var best = 0.0
        var s = (minSide * 0.35).toInt()
        while (s <= minSide) {
            var y = 0
            while (y + s <= small.h) {
                var x = 0
                while (x + s <= small.w) {
                    val sc = checkerScore(ii, x, y, s)
                    if (sc > 0.0) {
                        cands.add(Cand(sc, x, y, s))
                        if (sc > best) best = sc
                    }
                    x += step
                }
                y += step
            }
            s += step
        }
        if (cands.isEmpty() || best < 1.5) return null

        // greedy non-maximum suppression -> a handful of distinct coarse candidates
        cands.sortByDescending { it.score }
        val picked = ArrayList<Cand>()
        for (c in cands) {
            if (c.score < best * 0.35 || picked.size >= 6) break
            if (picked.none { abs(it.x - c.x) <= step * 3 && abs(it.y - c.y) <= step * 3 && abs(it.s - c.s) <= step * 3 }) picked.add(c)
        }

        val lum = IntArray(img.w * img.h) { img.luma(it) }
        val full = Integral(img.w, img.h, lum)
        var bestRect: IntArray? = null
        var bestTotal = -1.0
        for (c in picked) {
            val r = refine(lum, img.w, img.h, c.x * f, c.y * f, c.s * f, max(6, 2 * step * f)) ?: continue
            if (checkerScore(full, r[0], r[1], r[2]) <= 0.0) continue
            val total = r[3].toDouble()
            if (total > bestTotal) { bestTotal = total; bestRect = intArrayOf(r[0], r[1], r[2]) }
        }
        return bestRect
    }

    /** Exhaustive local search around (cx,cy,cs) for the grid position/size with the sharpest square edges. */
    private fun refine(lum: IntArray, w: Int, h: Int, cx: Int, cy: Int, cs: Int, radius: Int): IntArray? {
        var fx = cx; var fy = cy; var fs = cs
        var bestTotal = -1.0
        for (ds in -radius..radius) {
            val sz = cs + ds
            if (sz < 64 || sz > min(w, h)) continue
            var bv = -1.0; var bxv = cx
            for (dx in -radius..radius) {
                val xx = cx + dx
                if (xx < 0 || xx + sz > w) continue
                val v = vLines(lum, w, h, xx, cy.coerceIn(0, h - 1), sz)
                if (v > bv) { bv = v; bxv = xx }
            }
            var bh = -1.0; var byh = cy
            for (dy in -radius..radius) {
                val yy = cy + dy
                if (yy < 0 || yy + sz > h) continue
                val v = hLines(lum, w, h, bxv.coerceIn(0, w - 1), yy, sz)
                if (v > bh) { bh = v; byh = yy }
            }
            if (bv < 0 || bh < 0) continue
            val total = bv + bh
            if (total > bestTotal) { bestTotal = total; fx = bxv; fy = byh; fs = sz }
        }
        if (bestTotal < 0) return null
        return intArrayOf(fx, fy, fs, bestTotal.toInt())
    }

    // ---------------------------------------------------------------- cell analysis

    /** Result of analysing one square. */
    class CellShape(val features: PieceFeatures, val white: Boolean)

    /**
     * Extracts the piece in the cell [x0,x0+cw) x [y0,y0+ch) of [img], or null if the square is empty.
     * The square's own colour is estimated from its corners, so highlights / themes do not matter.
     */
    fun analyseCell(img: Raster, x0: Int, y0: Int, cw: Int, ch: Int): CellShape? {
        if (cw < 8 || ch < 8) return null
        // --- square colour from four corner patches (median per channel)
        val pw = max(2, (cw * 0.16f).toInt())
        val ph = max(2, (ch * 0.16f).toInt())
        val inX = max(1, (cw * 0.05f).toInt())
        val inY = max(1, (ch * 0.05f).toInt())
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        val corners = arrayOf(
            intArrayOf(x0 + inX, y0 + inY), intArrayOf(x0 + cw - inX - pw, y0 + inY),
            intArrayOf(x0 + inX, y0 + ch - inY - ph), intArrayOf(x0 + cw - inX - pw, y0 + ch - inY - ph)
        )
        for (cn in corners) for (yy in cn[1] until cn[1] + ph) for (xx in cn[0] until cn[0] + pw) {
            if (xx !in 0 until img.w || yy !in 0 until img.h) continue
            val i = yy * img.w + xx
            rs.add(img.r(i)); gs.add(img.g(i)); bs.add(img.b(i))
        }
        if (rs.isEmpty()) return null
        rs.sort(); gs.sort(); bs.sort()
        val br = rs[rs.size / 2]; val bg = gs[gs.size / 2]; val bb = bs[bs.size / 2]

        // --- foreground mask (differs from the square colour)
        val mask = BooleanArray(cw * ch)
        val ring = max(2, (min(cw, ch) * 0.035f).toInt())
        for (yy in 0 until ch) for (xx in 0 until cw) {
            if (xx < ring || yy < ring || xx >= cw - ring || yy >= ch - ring) continue
            val ix = x0 + xx; val iy = y0 + yy
            if (ix !in 0 until img.w || iy !in 0 until img.h) continue
            val i = iy * img.w + ix
            val d = abs(img.r(i) - br) + abs(img.g(i) - bg) + abs(img.b(i) - bb)
            mask[yy * cw + xx] = d > MASK_THRESHOLD
        }

        // --- background = non-mask pixels connected to the cell border; the rest is the filled silhouette
        val bgReach = BooleanArray(cw * ch)
        val stack = IntArray(cw * ch)
        var sp = 0
        fun push(i: Int) { if (!mask[i] && !bgReach[i]) { bgReach[i] = true; stack[sp++] = i } }
        for (xx in 0 until cw) { push(xx); push((ch - 1) * cw + xx) }
        for (yy in 0 until ch) { push(yy * cw); push(yy * cw + cw - 1) }
        while (sp > 0) {
            val i = stack[--sp]
            val x = i % cw; val y = i / cw
            if (x > 0) push(i - 1)
            if (x < cw - 1) push(i + 1)
            if (y > 0) push(i - cw)
            if (y < ch - 1) push(i + cw)
        }
        val fg = BooleanArray(cw * ch) { !bgReach[it] }

        // --- largest 8-connected component = the piece (drops coordinate letters, stray dots)
        val label = IntArray(cw * ch)
        var bestLabel = 0; var bestArea = 0; var next = 0
        var bMinX = 0; var bMaxX = 0; var bMinY = 0; var bMaxY = 0
        for (start in 0 until cw * ch) {
            if (!fg[start] || label[start] != 0) continue
            next++
            var area = 0
            var minX = cw; var maxX = 0; var minY = ch; var maxY = 0
            sp = 0; stack[sp++] = start; label[start] = next
            while (sp > 0) {
                val i = stack[--sp]
                area++
                val x = i % cw; val y = i / cw
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= cw || ny >= ch) continue
                    val ni = ny * cw + nx
                    if (fg[ni] && label[ni] == 0) { label[ni] = next; stack[sp++] = ni }
                }
            }
            if (area > bestArea) { bestArea = area; bestLabel = next; bMinX = minX; bMaxX = maxX; bMinY = minY; bMaxY = maxY }
        }
        if (bestLabel == 0) return null
        val bw = bMaxX - bMinX + 1
        val bh = bMaxY - bMinY + 1
        val cellArea = cw * ch
        if (bestArea < cellArea * 0.11f || bh < ch * 0.45f || bw < cw * 0.28f) return null

        // --- piece colour: median luma of the component's pixels
        val lumas = IntArray(bestArea)
        var k = 0
        for (yy in bMinY..bMaxY) for (xx in bMinX..bMaxX) {
            if (label[yy * cw + xx] != bestLabel) continue
            val ix = x0 + xx; val iy = y0 + yy
            if (ix !in 0 until img.w || iy !in 0 until img.h) continue
            lumas[k++] = img.luma(iy * img.w + ix)
        }
        java.util.Arrays.sort(lumas, 0, k)
        val pLuma = if (k > 0) lumas[(k * 65) / 100] else 0
        val white = pLuma >= 135

        // --- bbox-normalised GRIDxGRID coverage
        val grid = ByteArray(GRID * GRID)
        for (gy in 0 until GRID) for (gx in 0 until GRID) {
            val sx0 = bMinX + gx * bw / GRID
            val sx1 = max(sx0 + 1, bMinX + (gx + 1) * bw / GRID)
            val sy0 = bMinY + gy * bh / GRID
            val sy1 = max(sy0 + 1, bMinY + (gy + 1) * bh / GRID)
            var on = 0; var tot = 0
            for (yy in sy0 until min(sy1, bMaxY + 1)) for (xx in sx0 until min(sx1, bMaxX + 1)) {
                tot++
                if (label[yy * cw + xx] == bestLabel) on++
            }
            grid[gy * GRID + gx] = if (tot == 0) 0 else ((on * 255) / tot).toByte()
        }
        var asymSum = 0L
        for (gy in 0 until GRID) for (gx in 0 until GRID / 2) {
            asymSum += abs((grid[gy * GRID + gx].toInt() and 0xFF) - (grid[gy * GRID + (GRID - 1 - gx)].toInt() and 0xFF))
        }
        val asym = asymSum.toFloat() / (GRID * (GRID / 2) * 255f)
        val f = PieceFeatures(bw.toFloat() / bh.toFloat(), bh.toFloat() / ch, asym, grid)
        return CellShape(f, white)
    }

    fun distance(a: PieceFeatures, b: PieceFeatures): Float {
        var s = 0L
        for (i in a.grid.indices) s += abs((a.grid[i].toInt() and 0xFF) - (b.grid[i].toInt() and 0xFF))
        val g = s.toFloat() / (a.grid.size * 255f)
        return g + W_ASPECT * abs(a.aspect - b.aspect) + W_REL * abs(a.relHeight - b.relHeight) +
            W_ASYM * abs(a.asym - b.asym)
    }

    /** Picks the best piece type letter ('K','Q','R','B','N','P') and a 0..1 certainty. */
    fun classify(f: PieceFeatures, templates: TemplateSet): Pair<Char, Float> {
        val bestPerType = HashMap<Char, Float>()
        for (t in templates.templates) {
            val d = distance(f, t.f)
            val old = bestPerType[t.type]
            if (old == null || d < old) bestPerType[t.type] = d
        }
        val sorted = bestPerType.entries.sortedBy { it.value }
        val first = sorted[0]
        val second = sorted.getOrNull(1)?.value ?: (first.value + 0.5f)
        val certainty = ((second - first.value) / 0.25f).coerceIn(0f, 1f)
        return first.key to certainty
    }

    // ---------------------------------------------------------------- full parse

    fun parse(img: Raster, templates: TemplateSet): BoardParseResult {
        val found = detectBoard(img)
        val rect = found ?: run {
            val s = min(img.w, img.h)
            intArrayOf((img.w - s) / 2, (img.h - s) / 2, s)
        }
        val cells = Array(8) { CharArray(8) { ' ' } }
        val size = rect[2]
        val shapes = arrayOfNulls<CellShape>(64)
        var maxH = 0f
        for (r in 0..7) for (c in 0..7) {
            val x0 = rect[0] + c * size / 8
            val x1 = rect[0] + (c + 1) * size / 8
            val y0 = rect[1] + r * size / 8
            val y1 = rect[1] + (r + 1) * size / 8
            val sh = analyseCell(img, x0, y0, x1 - x0, y1 - y0) ?: continue
            shapes[r * 8 + c] = sh
            if (sh.features.heightFrac > maxH) maxH = sh.features.heightFrac
        }
        var certaintySum = 0f
        var n = 0
        for (i in 0 until 64) {
            val sh = shapes[i] ?: continue
            sh.features.relHeight = if (maxH > 0f) (sh.features.heightFrac / maxH).coerceAtMost(1f) else 1f
            val (type, cert) = classify(sh.features, templates)
            cells[i / 8][i % 8] = if (sh.white) type else type.lowercaseChar()
            certaintySum += cert
            n++
        }
        return BoardParseResult(found != null, rect, cells, if (n > 0) certaintySum / n else 0f)
    }

    /** Builds templates for the 6 piece types from one cell-sized image of each (used offline to make the template file). */
    fun templateFor(type: Char, img: Raster): PieceTemplate? {
        val shape = analyseCell(img, 0, 0, img.w, img.h) ?: return null
        return PieceTemplate(type.uppercaseChar(), shape.features)
    }
}
