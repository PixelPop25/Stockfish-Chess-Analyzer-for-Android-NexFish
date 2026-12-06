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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixelpop25.n64speedchess.chess.MoveClassification
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.review.Accuracy
import com.pixelpop25.n64speedchess.review.GameReviewResult
import com.pixelpop25.n64speedchess.ui.theme.BestGreen
import com.pixelpop25.n64speedchess.ui.theme.BlunderRed
import com.pixelpop25.n64speedchess.ui.theme.BrilliantCyan
import com.pixelpop25.n64speedchess.ui.theme.ExcellentGreen
import com.pixelpop25.n64speedchess.ui.theme.GoodGrey
import com.pixelpop25.n64speedchess.ui.theme.GreatBlue
import com.pixelpop25.n64speedchess.ui.theme.InaccuracyYellow
import com.pixelpop25.n64speedchess.ui.theme.LocalNexusColors
import com.pixelpop25.n64speedchess.ui.theme.MistakeOrange
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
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
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val colors = LocalNexusColors.current
    Text(text, color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = modifier)
}

/** Fixed-height evaluation bar: White on the left, Black on the right. */
@Composable
fun MomentumBar(whiteWin: Float, label: String, modifier: Modifier = Modifier) {
    val colors = LocalNexusColors.current
    val ratio by animateFloatAsState(
        targetValue = whiteWin.coerceIn(0.03f, 0.97f),
        animationSpec = tween(durationMillis = 450),
        label = "momentum"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
    ) {
        Box(
            Modifier.weight(ratio).fillMaxHeight().background(Color(0xFFF0E6D2)),
            contentAlignment = Alignment.CenterStart
        ) {
            if (ratio >= 0.35f) {
                Text(label, color = Color(0xFF2C2416), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Box(
            Modifier.weight(1f - ratio).fillMaxHeight().background(Color(0xFF3D3228)),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (ratio < 0.35f) {
                Text(label, color = Color(0xFFF5F0E8), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 10.dp))
            }
        }
    }
}

fun classColor(c: MoveClassification): Color = when (c) {
    MoveClassification.BRILLIANT -> BrilliantCyan
    MoveClassification.GREAT -> GreatBlue
    MoveClassification.BEST -> BestGreen
    MoveClassification.EXCELLENT -> ExcellentGreen
    MoveClassification.GOOD -> GoodGrey
    MoveClassification.INACCURACY -> InaccuracyYellow
    MoveClassification.MISTAKE -> MistakeOrange
    MoveClassification.BLUNDER -> BlunderRed
}

/** Round move-quality badge drawn on a canvas (!!, !, star, tick, dot, ?!, ?, ??). */
@Composable
fun ClassBadge(cls: MoveClassification, size: Dp = 20.dp) {
    val fg = Color.White
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(classColor(cls)),
        contentAlignment = Alignment.Center
    ) {
        when (cls) {
            MoveClassification.BEST -> Canvas(Modifier.size(size)) {
                val s = this.size.width
                val c = Offset(s / 2f, s * 0.53f)
                val path = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) s * 0.31f else s * 0.13f
                    val a = Math.toRadians((-90.0 + i * 36.0))
                    val x = c.x + (r * cos(a)).toFloat()
                    val y = c.y + (r * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, fg)
            }
            MoveClassification.EXCELLENT -> Canvas(Modifier.size(size)) {
                val s = this.size.width
                val path = Path().apply {
                    moveTo(s * 0.27f, s * 0.52f); lineTo(s * 0.43f, s * 0.68f); lineTo(s * 0.74f, s * 0.32f)
                }
                drawPath(path, fg, style = Stroke(width = s * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            MoveClassification.GOOD -> Canvas(Modifier.size(size)) {
                drawCircle(fg, radius = this.size.width * 0.14f, center = Offset(this.size.width / 2f, this.size.height / 2f))
            }
            else -> Text(
                cls.badge, color = fg, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
                fontSize = (size.value * (if (cls.badge.length > 1) 0.46f else 0.58f)).sp
            )
        }
    }
}

/** Evaluation over the whole game (White's winning chance), tap to jump to a move. */
@Composable
fun EvalGraph(
    values: List<Int>,
    currentPly: Int,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit = {}
) {
    val colors = LocalNexusColors.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .pointerInput(values.size) {
                detectTapGestures { off ->
                    if (values.size > 1) {
                        val i = (off.x / size.width * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)
                        onPick(i)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFF2A241F))
        if (values.size < 2) return@Canvas
        fun y(cp: Int): Float = h - (Accuracy.winPercent(cp).toFloat() / 100f) * h
        fun x(i: Int): Float = i.toFloat() / (values.size - 1) * w
        val area = Path().apply {
            moveTo(0f, h)
            for (i in values.indices) lineTo(x(i), y(values[i]))
            lineTo(w, h)
            close()
        }
        drawPath(area, Color(0xFFEDE3CF))
        drawLine(Color(0x88000000), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.5f)
        val cx = x(currentPly.coerceIn(0, values.size - 1))
        drawLine(colors.accent, Offset(cx, 0f), Offset(cx, h), strokeWidth = 3f)
    }
}

@Composable
private fun AccuracyRow(label: String, value: Double, acpl: Int, big: Boolean, you: Boolean) {
    val colors = LocalNexusColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (you) "$label  ·  you" else label,
                color = if (big) colors.textPrimary else colors.textSecondary,
                fontSize = if (big) 15.sp else 13.sp,
                fontWeight = if (big) FontWeight.Bold else FontWeight.Medium
            )
            Text("avg. loss $acpl cp", color = colors.textSecondary, fontSize = 11.sp)
        }
        Text(
            String.format(java.util.Locale.US, "%.1f%%", value),
            color = if (big) colors.accent else colors.textSecondary,
            fontSize = if (big) 28.sp else 20.sp,
            fontWeight = FontWeight.Black
        )
    }
}

/** Accuracy of both players; [focus] is shown large (the player you want to look at). */
@Composable
fun AccuracyPanel(result: GameReviewResult, focus: PieceColor, youColor: PieceColor?) {
    val colors = LocalNexusColors.current
    val other = focus.opposite
    fun name(c: PieceColor) = if (c == PieceColor.WHITE) "White" else "Black"
    AccuracyRow(name(focus), result.accuracy(focus), result.acpl(focus), true, youColor == focus)
    AccuracyRow(name(other), result.accuracy(other), result.acpl(other), false, youColor == other)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        for (c in listOf(
            MoveClassification.BRILLIANT, MoveClassification.GREAT, MoveClassification.BEST,
            MoveClassification.INACCURACY, MoveClassification.MISTAKE, MoveClassification.BLUNDER
        )) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClassBadge(c, 18.dp)
                Spacer(Modifier.width(4.dp))
                Text("${result.count(focus, c)}", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
