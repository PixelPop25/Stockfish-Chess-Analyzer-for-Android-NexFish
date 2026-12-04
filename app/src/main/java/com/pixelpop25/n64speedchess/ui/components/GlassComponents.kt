package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.ui.theme.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    pulse: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalNexusColors.current
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val borderColor = if (pulse) colors.accent.copy(alpha = pulseAlpha) else colors.border

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.card.copy(alpha = 0.92f),
                        colors.card.copy(alpha = 0.78f)
                    )
                )
            )
            .border(1.2.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun MomentumBar(
    scoreCp: Int,
    mateIn: Int?,
    modifier: Modifier = Modifier
) {
    val colors = LocalNexusColors.current
    val whiteWinChance = when {
        mateIn != null -> if (mateIn > 0) 0.98f else 0.02f
        else -> (0.5 + 0.5 * tanh(scoreCp / 400.0)).toFloat().coerceIn(0.04f, 0.96f)
    }
    val animatedRatio by animateFloatAsState(
        targetValue = whiteWinChance,
        animationSpec = tween(durationMillis = 450),
        label = "momentum"
    )

    val evalLabel = when {
        mateIn != null -> "M${kotlin.math.abs(mateIn)}"
        else -> String.format("%+.1f", scoreCp / 100.0)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
    ) {
        Box(
            modifier = Modifier
                .weight(animatedRatio)
                .fillMaxHeight()
                .background(Color(0xFFF0E6D2)),
            contentAlignment = Alignment.CenterStart
        ) {
            if (animatedRatio >= 0.35f) {
                Text(
                    text = evalLabel,
                    color = Color(0xFF2C2416),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f - animatedRatio)
                .fillMaxHeight()
                .background(Color(0xFF3D3228)),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (animatedRatio < 0.35f) {
                Text(
                    text = evalLabel,
                    color = Color(0xFFF5F0E8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }
    }
}

@Composable
fun InsightBanner(
    text: String,
    isMate: Boolean,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    val colors = LocalNexusColors.current
    val infinite = rememberInfiniteTransition(label = "insight")
    val alpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "insightAlpha"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isMate) colors.danger.copy(alpha = 0.2f) else colors.accent.copy(alpha = 0.15f))
            .border(1.dp, if (isMate) colors.danger.copy(alpha = alpha) else colors.accent.copy(alpha = alpha), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = if (isMate) colors.danger else colors.accent,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun AlexandriaPieceGlyph(
    piece: ChessPiece,
    modifier: Modifier = Modifier
) {
    // High-contrast Alexandria Staunton rendering: crisp outline + bright ivory/ebony core
    val solid = piece.solidGlyph()
    val outline = piece.unicodeSymbol()
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (piece.color == PieceColor.WHITE) {
            // Subtle drop shadow + dark outline around solid bright ivory piece
            Text(
                text = solid,
                fontSize = 33.sp,
                color = AlexandriaWhiteStroke.copy(alpha = 0.45f),
                modifier = Modifier.offset(x = 1.dp, y = 1.5.dp)
            )
            Text(
                text = solid,
                fontSize = 32.sp,
                color = AlexandriaWhiteFill
            )
            Text(
                text = outline,
                fontSize = 32.sp,
                color = AlexandriaWhiteStroke
            )
        } else {
            Text(
                text = solid,
                fontSize = 33.sp,
                color = AlexandriaBlackStroke.copy(alpha = 0.35f),
                modifier = Modifier.offset(x = 0.5.dp, y = 1.dp)
            )
            Text(
                text = solid,
                fontSize = 32.sp,
                color = AlexandriaBlackFill
            )
            Text(
                text = outline,
                fontSize = 32.sp,
                color = AlexandriaBlackStroke.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun ChessBoardView(
    controller: ChessBoardController,
    selectedSquare: Pair<Int, Int>?,
    legalTargets: List<Pair<Int, Int>>,
    boardVersion: Int,
    lastMoveFrom: Pair<Int, Int>? = null,
    lastMoveTo: Pair<Int, Int>? = null,
    flipped: Boolean = false,
    isBranching: Boolean = false,
    arrowFrom: Pair<Int, Int>? = null,
    arrowTo: Pair<Int, Int>? = null,
    extraArrows: List<Pair<Pair<Int, Int>, Pair<Int, Int>>> = emptyList(),
    onSquareClick: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNexusColors.current
    @Suppress("UNUSED_VARIABLE")
    val trigger = boardVersion
    val kingInCheck = if (controller.isInCheck) controller.findKing(controller.activeColor) else null

    fun mapRow(r: Int) = if (flipped) 7 - r else r
    fun mapCol(c: Int) = if (flipped) 7 - c else c

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(10.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (isBranching) 2.5.dp else 2.dp,
                color = if (isBranching) Color.White else colors.accentSoft.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (displayR in 0..7) {
                Row(modifier = Modifier.weight(1f)) {
                    for (displayC in 0..7) {
                        val r = mapRow(displayR)
                        val c = mapCol(displayC)
                        val isLight = (r + c) % 2 == 0
                        val isSelected = selectedSquare == (r to c)
                        val isTarget = (r to c) in legalTargets
                        val isLastFrom = lastMoveFrom == (r to c)
                        val isLastTo = lastMoveTo == (r to c)
                        val isCheckSquare = kingInCheck == (r to c)
                        val piece = controller.board[r][c]
                        val isCaptureTarget = isTarget && piece != null
                        val isArrowEnd = arrowTo == (r to c)
                        val isArrowStart = arrowFrom == (r to c)

                        val bgColor = when {
                            isCheckSquare -> BoardCheckGlow
                            isSelected -> BoardSelected
                            isArrowEnd || isArrowStart -> colors.accent.copy(alpha = 0.35f)
                            isLastFrom || isLastTo -> BoardLastMove
                            isLight -> BoardLightSquare
                            else -> BoardDarkSquare
                        }

                        val coordColor = if (isLight) BoardDarkSquare else BoardLightSquare

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(bgColor)
                                .clickable(enabled = !controller.isCheckmate && !controller.isStalemate) {
                                    onSquareClick(r, c)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            // Rank label on left edge
                            if (displayC == 0) {
                                Text(
                                    text = "${8 - r}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = coordColor,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 2.dp, top = 1.dp)
                                )
                            }
                            // File label on bottom edge
                            if (displayR == 7) {
                                Text(
                                    text = "${'a' + c}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = coordColor,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 2.dp, bottom = 1.dp)
                                )
                            }

                            if (isTarget && piece == null) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(BoardLegalDot)
                                )
                            }
                            if (isCaptureTarget) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(3.dp, BoardCapture, RoundedCornerShape(2.dp))
                                )
                            }
                            if (piece != null) {
                                AlexandriaPieceGlyph(piece = piece)
                            }
                            if (controller.isCheckmate && piece?.type == PieceType.KING &&
                                piece.color == controller.activeColor
                            ) {
                                Text(
                                    text = "✝",
                                    fontSize = 14.sp,
                                    color = BoardCheckGlow,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Translucent white veil when exploring variations in Branch mode
        if (isBranching) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.24f))
            )
        }

        // Multi-arrow overlay for Eval 5-move preview & hints
        val allArrows = buildList {
            if (arrowFrom != null && arrowTo != null) add(arrowFrom to arrowTo)
            addAll(extraArrows)
        }
        if (allArrows.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellW = size.width / 8f
                val cellH = size.height / 8f
                allArrows.forEachIndexed { idx, (fromSq, toSq) ->
                    val dispFromR = if (flipped) 7 - fromSq.first else fromSq.first
                    val dispFromC = if (flipped) 7 - fromSq.second else fromSq.second
                    val dispToR = if (flipped) 7 - toSq.first else toSq.first
                    val dispToC = if (flipped) 7 - toSq.second else toSq.second

                    val start = Offset((dispFromC + 0.5f) * cellW, (dispFromR + 0.5f) * cellH)
                    val end = Offset((dispToC + 0.5f) * cellW, (dispToR + 0.5f) * cellH)
                    val alpha = (0.85f - idx * 0.12f).coerceIn(0.35f, 0.85f)
                    val arrowColor = if (idx % 2 == 0) Color(0xFF2E7D32).copy(alpha = alpha)
                    else Color(0xFF1565C0).copy(alpha = alpha)

                    drawLine(
                        color = arrowColor,
                        start = start,
                        end = end,
                        strokeWidth = cellW * 0.14f,
                        cap = StrokeCap.Round
                    )

                    val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                    val headLen = cellW * 0.32f
                    val spread = Math.toRadians(28.0)
                    val p1 = Offset(
                        (end.x - headLen * cos(angle - spread)).toFloat(),
                        (end.y - headLen * sin(angle - spread)).toFloat()
                    )
                    val p2 = Offset(
                        (end.x - headLen * cos(angle + spread)).toFloat(),
                        (end.y - headLen * sin(angle + spread)).toFloat()
                    )
                    val head = Path().apply {
                        moveTo(end.x, end.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        close()
                    }
                    drawPath(head, color = arrowColor)
                }
            }
        }
    }
}
