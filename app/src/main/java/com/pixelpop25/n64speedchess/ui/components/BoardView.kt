package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pixelpop25.n64speedchess.chess.ChessBoardController
import com.pixelpop25.n64speedchess.chess.ChessPiece
import com.pixelpop25.n64speedchess.chess.Sq
import com.pixelpop25.n64speedchess.game.BoardArrow
import com.pixelpop25.n64speedchess.ui.theme.BoardCheckRed
import com.pixelpop25.n64speedchess.ui.theme.BoardLastMove
import com.pixelpop25.n64speedchess.ui.theme.BoardLegalDot
import com.pixelpop25.n64speedchess.ui.theme.BoardSelected
import com.pixelpop25.n64speedchess.ui.theme.BoardPremoveTint
import com.pixelpop25.n64speedchess.ui.theme.LocalBoardTheme
import com.pixelpop25.n64speedchess.ui.theme.LocalNexusColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Chessboard with sliding piece animation on the last move.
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
    branchTint: Boolean = false,
    glyphSq: Sq? = null,
    glyph: String? = null,
    glyphColor: Color? = null,
    /** Duration of the sliding piece animation in ms. */
    moveAnimMs: Int = 180,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    val colors = LocalNexusColors.current
    val boardTheme = LocalBoardTheme.current
    val tap = rememberUpdatedState(onTap)
    val shape = RoundedCornerShape(10.dp)

    // Animate the moving piece from lastFrom → lastTo
    val progress = remember { Animatable(1f) }
    var animPiece by remember { mutableStateOf<ChessPiece?>(null) }
    var animFrom by remember { mutableStateOf<Sq?>(null) }
    var animTo by remember { mutableStateOf<Sq?>(null) }

    // Drag state (Lichess-style piece dragging)
    var dragPiece by remember { mutableStateOf<ChessPiece?>(null) }
    var dragFrom by remember { mutableStateOf<Sq?>(null) }
    var dragTargets by remember { mutableStateOf<List<Sq>>(emptyList()) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragGrabPoint by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    // Animate each move once; always clear the overlay if a newer move or reset cancels it.
    var lastAnimatedKey by remember { mutableStateOf<Pair<Sq, Sq>?>(null) }
    LaunchedEffect(lastFrom, lastTo, moveAnimMs) {
        val from = lastFrom
        val to = lastTo
        if (from == null || to == null) {
            lastAnimatedKey = null
            progress.snapTo(1f)
            animPiece = null
            animFrom = null
            animTo = null
            return@LaunchedEffect
        }

        val key = from to to
        if (key == lastAnimatedKey) return@LaunchedEffect
        lastAnimatedKey = key
        if (moveAnimMs <= 0) {
            progress.snapTo(1f)
            animPiece = null
            animFrom = null
            animTo = null
            return@LaunchedEffect
        }
        animPiece = controller.board[to.first][to.second]
        animFrom = from
        animTo = to
        progress.snapTo(0f)
        try {
            progress.animateTo(1f, animationSpec = tween(moveAnimMs.coerceAtLeast(1), easing = LinearEasing))
        } finally {
            if (lastAnimatedKey == key) {
                animPiece = null
                animFrom = null
                animTo = null
            }
        }
    }

    val animating = animPiece != null && animFrom != null && animTo != null && progress.value < 0.999f
    val dragging = dragPiece != null && dragFrom != null

    fun screenToBoard(x: Float, y: Float, cell: Float): Sq {
        val dc = (x / cell).toInt().coerceIn(0, 7)
        val dr = (y / cell).toInt().coerceIn(0, 7)
        return (if (flipped) 7 - dr else dr) to (if (flipped) 7 - dc else dc)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .border(2.dp, colors.accentSoft.copy(alpha = 0.5f), shape)
            .pointerInput(interactive, flipped, version) {
                if (!interactive) return@pointerInput
                val cell = size.width / 8f
                // Primary: tap-to-move (always works)
                detectTapGestures { off ->
                    val sq = screenToBoard(off.x, off.y, cell)
                    tap.value(sq.first, sq.second)
                }
            }
            .pointerInput(interactive, flipped, version) {
                if (!interactive) return@pointerInput
                val cell = size.width / 8f
                var legalDrops: List<Sq> = emptyList()
                detectDragGesturesAfterLongPress(
                    onDragStart = { off ->
                        val sq = screenToBoard(off.x, off.y, cell)
                        val piece = controller.board[sq.first][sq.second]
                        if (piece != null && piece.color == controller.activeColor) {
                            legalDrops = controller.generateLegal(controller.activeColor)
                                .filter { it.fr == sq.first && it.fc == sq.second }
                                .map { it.tr to it.tc }
                            if (legalDrops.isNotEmpty()) {
                                dragFrom = sq
                                dragPiece = piece
                                dragTargets = legalDrops
                                dragOffset = off
                                dragGrabPoint = Offset(
                                    ((off.x % cell) / cell).coerceIn(0f, 1f),
                                    ((off.y % cell) / cell).coerceIn(0f, 1f)
                                )
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        if (dragPiece != null) {
                            change.consume()
                            dragOffset = change.position
                        }
                    },
                    onDragEnd = {
                        val from = dragFrom
                        val to = screenToBoard(dragOffset.x, dragOffset.y, cell)
                        if (from != null &&
                            dragOffset.x in 0f..size.width.toFloat() &&
                            dragOffset.y in 0f..size.height.toFloat() &&
                            to in legalDrops
                        ) {
                            tap.value(from.first, from.second)
                            tap.value(to.first, to.second)
                        }
                        dragPiece = null
                        dragFrom = null
                        dragTargets = emptyList()
                    },
                    onDragCancel = {
                        dragPiece = null
                        dragFrom = null
                        dragTargets = emptyList()
                    }
                )
            }
    ) {
        // squares + highlights
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val redraw = version
            val s = size.width / 8f
            fun topLeft(r: Int, c: Int) = Offset((if (flipped) 7 - c else c) * s, (if (flipped) 7 - r else r) * s)
            fun fill(sq: Sq, color: Color) = drawRect(color, topLeft(sq.first, sq.second), Size(s, s))

            for (r in 0..7) for (c in 0..7) {
                fill(r to c, if ((r + c) % 2 == 0) boardTheme.light else boardTheme.dark)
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
            for (t in (targets + dragTargets).distinct()) {
                val tl = topLeft(t.first, t.second)
                val center = Offset(tl.x + s / 2, tl.y + s / 2)
                if (controller.board[t.first][t.second] == null) {
                    drawCircle(BoardLegalDot, radius = s * 0.16f, center = center)
                } else {
                    drawCircle(BoardLegalDot, radius = s * 0.47f, center = center, style = Stroke(width = s * 0.09f))
                }
            }
        }

        // static pieces (hide destination while sliding)
        Column(Modifier.fillMaxSize()) {
            for (dr in 0..7) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (dc in 0..7) {
                        val r = if (flipped) 7 - dr else dr
                        val c = if (flipped) 7 - dc else dc
                        val piece = controller.board[r][c]
                        val light = (r + c) % 2 == 0
                        val label = if (light) Color(0xFF8A6A4A) else Color(0xFFF1DDBA)
                        val hideDest = animating && animTo != null && r == animTo!!.first && c == animTo!!.second
                        val hideDrag = dragging && dragFrom != null && r == dragFrom!!.first && c == dragFrom!!.second
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (piece != null && !hideDest && !hideDrag) {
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

        // sliding piece overlay
        if (animating && animPiece != null && animFrom != null && animTo != null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val cell = maxWidth / 8
                val density = LocalDensity.current
                val fromCol = if (flipped) 7 - animFrom!!.second else animFrom!!.second
                val fromRow = if (flipped) 7 - animFrom!!.first else animFrom!!.first
                val toCol = if (flipped) 7 - animTo!!.second else animTo!!.second
                val toRow = if (flipped) 7 - animTo!!.first else animTo!!.first
                val t = progress.value
                val x = cell * (fromCol + (toCol - fromCol) * t)
                val y = cell * (fromRow + (toRow - fromRow) * t)
                Image(
                    painter = painterResource(PieceImages.res(animPiece!!)),
                    contentDescription = null,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                with(density) { x.toPx() }.roundToInt(),
                                with(density) { y.toPx() }.roundToInt()
                            )
                        }
                        .size(cell)
                        .padding(1.dp)
                )
            }
        }

        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                for (a in arrows) drawBoardArrow(a, flipped)
            }
        }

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
                        .offset(x = cell * col + cell * 0.55f, y = cell * row + cell * 0.02f)
                        .size(cell * 0.42f)
                        .clip(CircleShape)
                        .background(gColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(glyph.take(2), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // Floating piece while dragging (Lichess-style)
        if (dragging && dragPiece != null) {
            BoxWithConstraints(Modifier.fillMaxSize().zIndex(10f)) {
                val cellDp = maxWidth / 8
                val density = LocalDensity.current
                val cellPx = with(density) { cellDp.toPx() }
                Image(
                    painter = painterResource(PieceImages.res(dragPiece!!)),
                    contentDescription = null,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (dragOffset.x - dragGrabPoint.x * cellPx).roundToInt(),
                                (dragOffset.y - dragGrabPoint.y * cellPx).roundToInt()
                            )
                        }
                        .size(cellDp)
                        .padding(1.dp)
                )
            }
        }

        if (branchTint) {
            Box(Modifier.fillMaxSize().background(Color(0x55E8F4FF)))
        }

        overlay()
    }
}

private fun DrawScope.drawBoardArrow(a: BoardArrow, flipped: Boolean) {
    val s = size.width / 8f
    fun center(r: Int, c: Int): Offset {
        val dc = if (flipped) 7 - c else c
        val dr = if (flipped) 7 - r else r
        return Offset((dc + 0.5f) * s, (dr + 0.5f) * s)
    }
    val color = Color(a.argb)
    val pts = listOf(center(a.from.first, a.from.second), center(a.to.first, a.to.second))
    if (pts.size < 2) return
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
