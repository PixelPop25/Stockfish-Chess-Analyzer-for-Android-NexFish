package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xD9162238), Color(0xB30D1526))
                )
            )
            .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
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
            .height(26.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
    ) {
        Box(
            modifier = Modifier
                .weight(animatedRatio)
                .fillMaxHeight()
                .background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.CenterStart
        ) {
            if (animatedRatio >= 0.35f) {
                Text(
                    text = evalLabel,
                    color = MidnightBg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f - animatedRatio)
                .fillMaxHeight()
                .background(Color(0xFF0B1120)),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (animatedRatio < 0.35f) {
                Text(
                    text = evalLabel,
                    color = CyanGlow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

@Composable
fun ChessBoardView(
    controller: ChessBoardController,
    selectedSquare: Pair<Int, Int>?,
    legalTargets: List<Pair<Int, Int>>,
    boardVersion: Int,
    onSquareClick: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val trigger = boardVersion
    Column(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .border(1.5.dp, ElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
    ) {
        for (r in 0..7) {
            Row(modifier = Modifier.weight(1f)) {
                for (c in 0..7) {
                    val isLight = (r + c) % 2 == 0
                    val isSelected = selectedSquare == (r to c)
                    val isTarget = (r to c) in legalTargets
                    val piece = controller.board[r][c]

                    val bgColor = when {
                        isSelected -> CyanGlow.copy(alpha = 0.55f)
                        isLight -> BoardLightSquare
                        else -> BoardDarkSquare
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(bgColor)
                            .clickable { onSquareClick(r, c) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (piece != null) {
                            Text(
                                text = piece.unicodeSymbol(),
                                fontSize = 28.sp,
                                color = if (piece.color == PieceColor.WHITE) Color.White else Color(0xFF090D16)
                            )
                        }
                        if (isTarget) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(CyanGlow.copy(alpha = 0.8f))
                            )
                        }
                    }
                }
            }
        }
    }
}
