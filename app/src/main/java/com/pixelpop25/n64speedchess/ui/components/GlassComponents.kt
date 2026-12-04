package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.animation.core.animateFloatAsState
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
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalNexusColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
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
fun ChessBoardView(
    controller: ChessBoardController,
    selectedSquare: Pair<Int, Int>?,
    legalTargets: List<Pair<Int, Int>>,
    boardVersion: Int,
    lastMoveFrom: Pair<Int, Int>? = null,
    lastMoveTo: Pair<Int, Int>? = null,
    onSquareClick: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNexusColors.current
    val trigger = boardVersion // force recomposition
    val kingInCheck = if (controller.isInCheck) controller.findKing(controller.activeColor) else null

    Column(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(8.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .border(2.dp, colors.accentSoft.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
    ) {
        for (r in 0..7) {
            Row(modifier = Modifier.weight(1f)) {
                for (c in 0..7) {
                    val isLight = (r + c) % 2 == 0
                    val isSelected = selectedSquare == (r to c)
                    val isTarget = (r to c) in legalTargets
                    val isLastFrom = lastMoveFrom == (r to c)
                    val isLastTo = lastMoveTo == (r to c)
                    val isCheckSquare = kingInCheck == (r to c)
                    val piece = controller.board[r][c]
                    val isCaptureTarget = isTarget && piece != null

                    val bgColor = when {
                        isCheckSquare -> BoardCheckGlow
                        isSelected -> BoardSelected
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
                        // Legal move indicators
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
                            // Slightly larger, high-contrast unicode pieces (matches reference style)
                            Text(
                                text = piece.unicodeSymbol(),
                                fontSize = 32.sp,
                                color = if (piece.color == PieceColor.WHITE) Color(0xFFFFF8F0) else Color(0xFF1A1410),
                                // Add a soft text shadow for depth
                                modifier = Modifier
                            )
                        }

                        // Checkmate "fallen king" visual cue
                        if (controller.isCheckmate && piece?.type == PieceType.KING && piece.color == controller.activeColor) {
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
}
