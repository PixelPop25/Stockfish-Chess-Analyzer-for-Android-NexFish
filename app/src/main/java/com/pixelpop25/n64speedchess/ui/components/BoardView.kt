package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.Sq
import com.pixelpop25.n64speedchess.game.BoardArrow
import com.pixelpop25.n64speedchess.ui.theme.BoardCheckRed
import com.pixelpop25.n64speedchess.ui.theme.BoardDarkSquare
import com.pixelpop25.n64speedchess.ui.theme.BoardLastMove
import com.pixelpop25.n64speedchess.ui.theme.BoardLegalDot
import com.pixelpop25.n64speedchess.ui.theme.BoardLightSquare
import com.pixelpop25.n64speedchess.ui.theme.BoardPremoveTint
import com.pixelpop25.n64speedchess.ui.theme.BoardSelected
import com.pixelpop25.n64speedchess.ui.theme.LocalNexusColors
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The chessboard. Layers, bottom to top: squares + highlights, piece bitmaps, arrows,
 * classification glyph, branch tint, touch, overlay.
 */
@Composable
fun ChessBoardView(
    controller: ChessBoardController,
    version: Int,
    flipped: Boolean,
    selected: Sq?,
    targets: List<Sq>,
    lastFrom: Sq?,
    lastTo: Sq?,
    premove: Pair<Sq, Sq>?,
    arrows: List<BoardArrow>,
    interactive: Boolean,
    onTap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Soft veil when exploring a what-if branch. */
    branchTint: Boolean = false,
    /** Classification glyph (e.g. !! ??) drawn on [glyphSq]. */
    glyphSq: Sq? = null,
    glyph: String? = null,
    glyphColor: Color? = null,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    val colors = LocalNexusColors.current
    val tap = rememberUpdatedState(onTap)
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .border(2.dp, colors.accentSoft.copy(alpha = 0.5f), shape)
            .pointerInput(interactive, flipped) {
                if (interactive) {
                    detectTapGestures { off ->
                        val s = size.width / 8f
                        val dc = (off.x / s).toInt().coerceIn(0, 7)
                        val dr = (off.y / s).toInt().coerceIn(0, 7)
                        tap.value(if (flipped) 7 - dr else dr, if (flipped) 7 - dc else dc)
                    }
                }
            }
    ) {
        // ---- squares, highlights, legal-move markers
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val redraw = version
            val s = size.width / 8f
            fun topLeft(r: Int, c: Int) = Offset((if (flipped) 7 - c else c) * s, (if (flipped) 7 - r else r) * s)
            fun fill(sq: Sq, color: Color) = drawRect(color, topLeft(sq.first, sq.second), Size(s, s))

            for (r in 0..7) for (c in 0..7) {
                fill(r to c, if ((r + c) % 2 == 0) colors.boardLight else colors.boardDark)
            }
            if (lastFrom != null) fill(lastFrom, BoardLastMove)
            if (lastTo != null) fill(lastTo, BoardLastMove)
            if (selected != null) fill(selected, BoardSelected)
            if (premove != null) {
                fill(premove.first, BoardPremoveTint)
                fill(premove.second, BoardPremoveTint)
            }
            if (controller.isInCheck) {
                controller.findKing(controller.activeColor)?.let { fill(it, BoardCheckRed) }
            }
            for (t in targets) {
                val tl = topLeft(t.first, t.second)
                val center = Offset(tl.x + s / 2, tl.y + s / 2)
                if (controller.board[t.first][t.second] == null) {
                    drawCircle(BoardLegalDot, radius = s * 0.16f, center = center)
                } else {
                    drawCircle(BoardLegalDot, radius = s * 0.47f, center = center, style = Stroke(width = s * 0.09f))
                }
            }
        }

        // ---- piece artwork + coordinates
        Column(Modifier.fillMaxSize()) {
            for (dr in 0..7) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (dc in 0..7) {
                        val r = if (flipped) 7 - dr else dr
                        val c = if (flipped) 7 - dc else dc
                        val piece = controller.board[r][c]
                        val light = (r + c) % 2 == 0
                        val label = if (light) Color(0xFF8A6A4A) else Color(0xFFF1DDBA)
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (piece != null) {
                                Image(
                                    painter = painterResource(PieceImages.res(piece)),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize().padding(1.dp)
                                )
                            }
                            if (dc == 0) {
                                Text(
                                    "${8 - r}", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = label,
                                    modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp)
                                )
                            }
                            if (dr == 7) {
                                Text(
                                    "${'a' + c}", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = label,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- arrows
        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                for (a in arrows) drawBoardArrow(a, flipped)
            }
        }

        // ---- move-classification glyph on destination square
        if (glyphSq != null && !glyph.isNullOrBlank()) {
            val gColor = glyphColor ?: when (glyph) {
                "!!" -> Color(0xFF1DB954)
                "!" -> Color(0xFF4CAF50)
                "?!" -> Color(0xFFFFC107)
                "?" -> Color(0xFFFF9800)
                "??" -> Color(0xFFE53935)
                else -> Color(0xFF1BADA6)
            }
            val col = if (flipped) 7 - glyphSq.second else glyphSq.second
            val row = if (flipped) 7 - glyphSq.first else glyphSq.first
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val cell = maxWidth / 8
                Box(
                    modifier = Modifier
                        .offset(
                            x = cell * col + cell * 0.55f,
                            y = cell * row + cell * 0.02f
                        )
                        .size(cell * 0.42f)
                        .clip(CircleShape)
                        .background(gColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = glyph.take(2),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // ---- branch "what-if" veil
        if (branchTint) {
            Box(Modifier.fillMaxSize().background(Color(0x55E8F4FF)))
        }

        overlay()
    }
}

private fun DrawScope.drawBoardArrow(a: BoardArrow, flipped: Boolean) {
    val s = size.width / 8f
    fun center(sq: Sq) = Offset(
        ((if (flipped) 7 - sq.second else sq.second) + 0.5f) * s,
        ((if (flipped) 7 - sq.first else sq.first) + 0.5f) * s
    )
    val p0 = center(a.from)
    val p1 = center(a.to)
    val pts: List<Offset> = if (a.knight) {
        val dr = a.to.first - a.from.first
        val corner = if (abs(dr) == 2) center(a.to.first to a.from.second) else center(a.from.first to a.to.second)
        listOf(p0, corner, p1)
    } else listOf(p0, p1)

    val color = Color(a.argb)
    val prev = pts[pts.size - 2]
    val tip = pts.last()
    var dx = tip.x - prev.x
    var dy = tip.y - prev.y
    val len = sqrt(dx * dx + dy * dy)
    if (len < 1f) return
    dx /= len; dy /= len
    val headLen = s * 0.40f
    val headHalf = s * 0.20f
    val base = Offset(tip.x - dx * headLen, tip.y - dy * headLen)
    val width = s * 0.15f

    for (i in 0 until pts.size - 1) {
        val from = pts[i]
        val to = if (i == pts.size - 2) Offset(base.x + dx * headLen * 0.2f, base.y + dy * headLen * 0.2f) else pts[i + 1]
        drawLine(color, from, to, strokeWidth = width, cap = StrokeCap.Round)
    }
    val nx = -dy
    val ny = dx
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(base.x + nx * headHalf, base.y + ny * headHalf)
        lineTo(base.x - nx * headHalf, base.y - ny * headHalf)
        close()
    }
    drawPath(head, color)
}
