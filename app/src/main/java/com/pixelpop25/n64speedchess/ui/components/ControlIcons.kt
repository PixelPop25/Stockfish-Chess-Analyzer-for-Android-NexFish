package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact vector icons for the control bar (no emoji). */
object ControlIcons {

    @Composable
    fun Undo(color: Color, size: Dp = 20.dp) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            val stroke = Stroke(width = s * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            // curved arrow left
            val path = Path().apply {
                moveTo(s * 0.72f, s * 0.28f)
                quadraticBezierTo(s * 0.15f, s * 0.15f, s * 0.22f, s * 0.55f)
            }
            drawPath(path, color, style = stroke)
            // arrow head
            drawLine(color, Offset(s * 0.22f, s * 0.55f), Offset(s * 0.22f, s * 0.32f), strokeWidth = s * 0.12f, cap = StrokeCap.Round)
            drawLine(color, Offset(s * 0.22f, s * 0.55f), Offset(s * 0.42f, s * 0.55f), strokeWidth = s * 0.12f, cap = StrokeCap.Round)
        }
    }

    @Composable
    fun Branch(color: Color, size: Dp = 20.dp) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            val w = s * 0.12f
            drawLine(color, Offset(s * 0.5f, s * 0.15f), Offset(s * 0.5f, s * 0.55f), strokeWidth = w, cap = StrokeCap.Round)
            drawLine(color, Offset(s * 0.5f, s * 0.45f), Offset(s * 0.78f, s * 0.78f), strokeWidth = w, cap = StrokeCap.Round)
            drawLine(color, Offset(s * 0.5f, s * 0.45f), Offset(s * 0.22f, s * 0.78f), strokeWidth = w, cap = StrokeCap.Round)
            drawCircle(color, radius = s * 0.08f, center = Offset(s * 0.5f, s * 0.15f))
            drawCircle(color, radius = s * 0.08f, center = Offset(s * 0.78f, s * 0.78f))
            drawCircle(color, radius = s * 0.08f, center = Offset(s * 0.22f, s * 0.78f))
        }
    }

    @Composable
    fun Engine(color: Color, size: Dp = 20.dp) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            // gear-like hex
            drawCircle(color, radius = s * 0.28f, center = Offset(s * 0.5f, s * 0.5f), style = Stroke(s * 0.1f))
            drawCircle(color, radius = s * 0.1f, center = Offset(s * 0.5f, s * 0.5f))
            for (i in 0 until 6) {
                val a = Math.toRadians(i * 60.0)
                val x = s * 0.5f + kotlin.math.cos(a).toFloat() * s * 0.4f
                val y = s * 0.5f + kotlin.math.sin(a).toFloat() * s * 0.4f
                drawCircle(color, radius = s * 0.07f, center = Offset(x, y))
            }
        }
    }

    @Composable
    fun Eval(color: Color, size: Dp = 20.dp) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            // rising bars
            drawRect(color, topLeft = Offset(s * 0.15f, s * 0.55f), size = Size(s * 0.15f, s * 0.3f))
            drawRect(color, topLeft = Offset(s * 0.38f, s * 0.4f), size = Size(s * 0.15f, s * 0.45f))
            drawRect(color, topLeft = Offset(s * 0.61f, s * 0.22f), size = Size(s * 0.15f, s * 0.63f))
        }
    }

    @Composable
    fun Flip(color: Color, size: Dp = 20.dp) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            val stroke = Stroke(width = s * 0.12f, cap = StrokeCap.Round)
            // two curved arrows
            val p1 = Path().apply {
                moveTo(s * 0.25f, s * 0.35f)
                quadraticBezierTo(s * 0.5f, s * 0.05f, s * 0.75f, s * 0.35f)
            }
            val p2 = Path().apply {
                moveTo(s * 0.75f, s * 0.65f)
                quadraticBezierTo(s * 0.5f, s * 0.95f, s * 0.25f, s * 0.65f)
            }
            drawPath(p1, color, style = stroke)
            drawPath(p2, color, style = stroke)
            drawLine(color, Offset(s * 0.75f, s * 0.35f), Offset(s * 0.68f, s * 0.22f), strokeWidth = s * 0.12f, cap = StrokeCap.Round)
            drawLine(color, Offset(s * 0.25f, s * 0.65f), Offset(s * 0.32f, s * 0.78f), strokeWidth = s * 0.12f, cap = StrokeCap.Round)
        }
    }
}
