package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.pixelpop25.n64speedchess.R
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.*
import com.pixelpop25.n64speedchess.ui.theme.*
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
                .weight(animatedRatio.coerceAtLeast(0.04f))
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
                .weight((1f - animatedRatio).coerceAtLeast(0.04f))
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

/** Alexandria-style piece: white gets dark outline via stacked text for contrast on light squares. */
@Composable
private fun PieceGlyph(piece: ChessPiece, fontSize: androidx.compose.ui.unit.TextUnit = 30.sp) {
    val symbol = piece.unicodeSymbol()
    if (piece.color == PieceColor.WHITE) {
        // Dark outline layers + bright fill
        Box(contentAlignment = Alignment.Center) {
            val outlineStyle = TextStyle(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1208),
                shadow = Shadow(Color(0xFF1A1208), Offset(0f, 0f), 4f)
            )
            Text(symbol, style = outlineStyle)
            Text(
                symbol,
                style = TextStyle(
                    fontSize = fontSize,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFFFF8F0)
                )
            )
        }
    } else {
        Text(
            symbol,
            style = TextStyle(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14100C),
                shadow = Shadow(Color(0x66000000), Offset(1f, 1f), 2f)
            )
        )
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
    branchMode: Boolean = false,
    premoveFrom: Pair<Int, Int>? = null,
    premoveTo: Pair<Int, Int>? = null,
    arrowFrom: Pair<Int, Int>? = null,
    arrowTo: Pair<Int, Int>? = null,
    onSquareClick: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNexusColors.current
    @Suppress("UNUSED_VARIABLE")
    val trigger = boardVersion
    val kingInCheck = if (controller.isInCheck) controller.findKing(controller.activeColor) else null

    fun mapRow(r: Int) = if (flipped) 7 - r else r
    fun mapCol(c: Int) = if (flipped) 7 - c else c

    // Files left→right as displayed; ranks bottom→top as displayed
    val files = if (!flipped) listOf("a", "b", "c", "d", "e", "f", "g", "h")
    else listOf("h", "g", "f", "e", "d", "c", "b", "a")
    val ranks = if (!flipped) listOf("8", "7", "6", "5", "4", "3", "2", "1")
    else listOf("1", "2", "3", "4", "5", "6", "7", "8")

    Column(modifier = modifier) {
        Row(Modifier.fillMaxWidth()) {
            // Rank labels column
            Column(
                modifier = Modifier
                    .width(14.dp)
                    .aspectRatio(1f / 8f)
                    .padding(vertical = 0.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // placeholder aligned with board rows via weight below
            }
            Column(modifier = Modifier.weight(1f)) {
                Box {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .shadow(10.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .border(2.dp, colors.accentSoft.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    ) {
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
                                    val isPremove = premoveFrom == (r to c) || premoveTo == (r to c)

                                    val bgColor = when {
                                        isCheckSquare -> Color(0xFFDC2626).copy(alpha = 0.85f)
                                        isPremove -> Color(0x88EF4444)
                                        isSelected -> BoardSelected
                                        isArrowEnd || isArrowStart -> colors.accent.copy(alpha = 0.4f)
                                        isLastFrom || isLastTo -> BoardLastMove
                                        isLight -> BoardLightSquare
                                        else -> BoardDarkSquare
                                    }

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
                                        if (isTarget && piece == null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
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
                                            Image(painter = painterResource(id = pieceDrawable(piece)), contentDescription = null, modifier = Modifier.fillMaxSize(0.94f))
                                        }
                                        // Coordinate labels on rim squares
                                        if (displayC == 0) {
                                            Text(
                                                ranks[displayR],
                                                fontSize = 9.sp,
                                                color = if (isLight) Color(0xFF5C4033) else Color(0xFFE8D0A9),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                                            )
                                        }
                                        if (displayR == 7) {
                                            Text(
                                                files[displayC],
                                                fontSize = 9.sp,
                                                color = if (isLight) Color(0xFF5C4033) else Color(0xFFE8D0A9),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                                            )
                                        }
                                        if (controller.isCheckmate && piece?.type == PieceType.KING &&
                                            piece.color == controller.activeColor
                                        ) {
                                            Text(
                                                "✝",
                                                fontSize = 12.sp,
                                                color = BoardCheckGlow,
                                                modifier = Modifier.align(Alignment.TopEnd).padding(1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Branch mode frosted veil
                    if (branchMode) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                        )
                    }
                }
            }
        }
    }
}


private fun pieceDrawable(piece: ChessPiece): Int {
    val white = piece.color == PieceColor.WHITE
    return when (piece.type) {
        PieceType.KING -> if (white) R.drawable.piece_wk else R.drawable.piece_bk
        PieceType.QUEEN -> if (white) R.drawable.piece_wq else R.drawable.piece_bq
        PieceType.ROOK -> if (white) R.drawable.piece_wr else R.drawable.piece_br
        PieceType.BISHOP -> if (white) R.drawable.piece_wb else R.drawable.piece_bb
        PieceType.KNIGHT -> if (white) R.drawable.piece_wn else R.drawable.piece_bn
        PieceType.PAWN -> if (white) R.drawable.piece_wp else R.drawable.piece_bp
    }
}

