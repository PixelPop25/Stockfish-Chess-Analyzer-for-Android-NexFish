package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
            .background(Brush.verticalGradient(listOf(colors.card.copy(alpha = 0.92f), colors.card.copy(alpha = 0.78f))))
            .border(1.2.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun MomentumBar(scoreCp: Int, mateIn: Int?, modifier: Modifier = Modifier) {
    val colors = LocalNexusColors.current
    val whiteWinChance = when {
        mateIn != null -> if (mateIn > 0) 0.98f else 0.02f
        else -> (0.5 + 0.5 * tanh(scoreCp / 400.0)).toFloat().coerceIn(0.04f, 0.96f)
    }
    val animatedRatio by animateFloatAsState(whiteWinChance, tween(450), label = "momentum")
    val evalLabel = if (mateIn != null) "M${kotlin.math.abs(mateIn)}" else String.format("%+.1f", scoreCp / 100.0)
    Row(
        modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, colors.border, RoundedCornerShape(10.dp))
    ) {
        Box(Modifier.weight(animatedRatio.coerceAtLeast(0.04f)).fillMaxHeight().background(Color(0xFFF0E6D2)), contentAlignment = Alignment.CenterStart) {
            if (animatedRatio >= 0.35f) Text(evalLabel, color = Color(0xFF2C2416), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Box(Modifier.weight((1f - animatedRatio).coerceAtLeast(0.04f)).fillMaxHeight().background(Color(0xFF3D3228)), contentAlignment = Alignment.CenterEnd) {
            if (animatedRatio < 0.35f) Text(evalLabel, color = Color(0xFFF5F0E8), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
        }
    }
}

@Composable
fun InsightBanner(text: String, isMate: Boolean, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    val colors = LocalNexusColors.current
    val infinite = rememberInfiniteTransition(label = "insight")
    val alpha by infinite.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "insightAlpha")
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (isMate) colors.danger.copy(alpha = 0.2f) else colors.accent.copy(alpha = 0.15f))
            .border(1.dp, if (isMate) colors.danger.copy(alpha = alpha) else colors.accent.copy(alpha = alpha), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, color = if (isMate) colors.danger else colors.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
    }
}

/**
 * Interactive, coordinate-labelled chessboard. Palette parameters are exposed so board themes can
 * be selected by settings without changing chess-state code. Uses the scalable Staunton vector
 * renderer instead of the old inconsistent low-resolution bitmap set.
 */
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
    modifier: Modifier = Modifier,
    lightSquare: Color = BoardLightSquare,
    darkSquare: Color = BoardDarkSquare,
    checkHighlight: Color = Color(0xFFE74747)
) {
    val colors = LocalNexusColors.current
    @Suppress("UNUSED_VARIABLE") val trigger = boardVersion
    val kingInCheck = if (controller.isInCheck) controller.findKing(controller.activeColor) else null
    fun mapRow(r: Int) = if (flipped) 7 - r else r
    fun mapCol(c: Int) = if (flipped) 7 - c else c
    val files = if (!flipped) listOf("a", "b", "c", "d", "e", "f", "g", "h") else listOf("h", "g", "f", "e", "d", "c", "b", "a")
    val ranks = if (!flipped) listOf("8", "7", "6", "5", "4", "3", "2", "1") else listOf("1", "2", "3", "4", "5", "6", "7", "8")

    Column(modifier = modifier) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Box {
                    Column(
                        Modifier.fillMaxWidth().aspectRatio(1f).shadow(10.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp)).border(2.dp, colors.accentSoft.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    ) {
                        for (displayR in 0..7) {
                            Row(Modifier.weight(1f)) {
                                for (displayC in 0..7) {
                                    val r = mapRow(displayR)
                                    val c = mapCol(displayC)
                                    val square = r to c
                                    val isLight = (r + c) % 2 == 0
                                    val isSelected = selectedSquare == square
                                    val isTarget = square in legalTargets
                                    val isLastMove = lastMoveFrom == square || lastMoveTo == square
                                    val isCheck = kingInCheck == square
                                    val piece = controller.board[r][c]
                                    val isCapture = isTarget && piece != null
                                    val isArrow = arrowTo == square || arrowFrom == square
                                    val isPremove = premoveFrom == square || premoveTo == square
                                    val squareColor = when {
                                        isSelected -> BoardSelected
                                        isPremove -> Color(0x88EF4444)
                                        isArrow -> colors.accent.copy(alpha = 0.42f)
                                        isLastMove -> BoardLastMove
                                        isLight -> lightSquare
                                        else -> darkSquare
                                    }
                                    Box(
                                        Modifier.weight(1f).fillMaxHeight().background(squareColor)
                                            .clickable(enabled = !controller.isGameOver) { onSquareClick(r, c) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        // A translucent red wash and inset ring keep the checked king
                                        // obvious without erasing the board's square/last-move colors.
                                        if (isCheck) {
                                            Box(Modifier.fillMaxSize().background(checkHighlight.copy(alpha = 0.62f)))
                                            Box(Modifier.fillMaxSize().padding(2.dp).border(2.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(3.dp)))
                                        }
                                        if (isTarget && piece == null) {
                                            Box(Modifier.size(13.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)))
                                        }
                                        if (isCapture) {
                                            Box(Modifier.fillMaxSize().padding(2.dp).border(3.dp, Color(0xB8E74747), CircleShape))
                                        }
                                        if (piece != null) StauntonPieceView(piece, Modifier.fillMaxSize(0.93f))
                                        if (displayC == 0) Text(
                                            ranks[displayR], fontSize = 9.sp,
                                            color = if (isLight) Color(0xFF493629) else Color(0xFFFFF0D8),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.TopStart).padding(2.dp)
                                        )
                                        if (displayR == 7) Text(
                                            files[displayC], fontSize = 9.sp,
                                            color = if (isLight) Color(0xFF493629) else Color(0xFFFFF0D8),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (branchMode) Box(Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)))
                }
            }
        }
    }
}
