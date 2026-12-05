package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.pixelpop25.n64speedchess.chess.ChessPiece
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.chess.PieceType

/**
 * Solid filled Staunton-style pieces drawn with Canvas paths.
 * White = bright fill + dark stroke. Black = dark fill + lighter edge.
 * Unicode glyphs are reserved for move-classification badges only.
 */
@Composable
fun SolidPiece(piece: ChessPiece, modifier: Modifier = Modifier) {
    val fill = if (piece.color == PieceColor.WHITE) Color(0xFFFFFFF0) else Color(0xFF1A1410)
    val stroke = if (piece.color == PieceColor.WHITE) Color(0xFF1A1208) else Color(0xFF6B5B4B)
    Canvas(modifier = modifier.fillMaxSize()) {
        val s = size.minDimension
        val strokeW = (s * 0.045f).coerceAtLeast(1.5f)
        when (piece.type) {
            PieceType.PAWN -> drawPawn(fill, stroke, strokeW)
            PieceType.KNIGHT -> drawKnight(fill, stroke, strokeW)
            PieceType.BISHOP -> drawBishop(fill, stroke, strokeW)
            PieceType.ROOK -> drawRook(fill, stroke, strokeW)
            PieceType.QUEEN -> drawQueen(fill, stroke, strokeW)
            PieceType.KING -> drawKing(fill, stroke, strokeW)
        }
    }
}

private fun DrawScope.drawPawn(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val cx = w / 2f
    // base
    val base = Path().apply {
        moveTo(w * 0.28f, h * 0.82f)
        lineTo(w * 0.72f, h * 0.82f)
        quadraticBezierTo(w * 0.78f, h * 0.72f, w * 0.65f, h * 0.68f)
        lineTo(w * 0.35f, h * 0.68f)
        quadraticBezierTo(w * 0.22f, h * 0.72f, w * 0.28f, h * 0.82f)
        close()
    }
    // body
    val body = Path().apply {
        moveTo(w * 0.38f, h * 0.68f)
        quadraticBezierTo(w * 0.32f, h * 0.50f, w * 0.40f, h * 0.40f)
        lineTo(w * 0.60f, h * 0.40f)
        quadraticBezierTo(w * 0.68f, h * 0.50f, w * 0.62f, h * 0.68f)
        close()
    }
    drawPath(base, fill); drawPath(base, stroke, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(body, fill); drawPath(body, stroke, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(fill, radius = h * 0.12f, center = Offset(cx, h * 0.30f))
    drawCircle(stroke, radius = h * 0.12f, center = Offset(cx, h * 0.30f), style = Stroke(sw))
}

private fun DrawScope.drawRook(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val path = Path().apply {
        // battlements
        moveTo(w * 0.22f, h * 0.22f)
        lineTo(w * 0.22f, h * 0.34f)
        lineTo(w * 0.32f, h * 0.34f)
        lineTo(w * 0.32f, h * 0.22f)
        lineTo(w * 0.42f, h * 0.22f)
        lineTo(w * 0.42f, h * 0.34f)
        lineTo(w * 0.58f, h * 0.34f)
        lineTo(w * 0.58f, h * 0.22f)
        lineTo(w * 0.68f, h * 0.22f)
        lineTo(w * 0.68f, h * 0.34f)
        lineTo(w * 0.78f, h * 0.34f)
        lineTo(w * 0.78f, h * 0.22f)
        lineTo(w * 0.88f, h * 0.22f)
        lineTo(w * 0.88f, h * 0.40f)
        lineTo(w * 0.78f, h * 0.48f)
        lineTo(w * 0.78f, h * 0.70f)
        lineTo(w * 0.85f, h * 0.78f)
        lineTo(w * 0.85f, h * 0.86f)
        lineTo(w * 0.15f, h * 0.86f)
        lineTo(w * 0.15f, h * 0.78f)
        lineTo(w * 0.22f, h * 0.70f)
        lineTo(w * 0.22f, h * 0.48f)
        lineTo(w * 0.12f, h * 0.40f)
        lineTo(w * 0.12f, h * 0.22f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawKnight(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val path = Path().apply {
        moveTo(w * 0.70f, h * 0.82f)
        lineTo(w * 0.28f, h * 0.82f)
        quadraticBezierTo(w * 0.22f, h * 0.70f, w * 0.28f, h * 0.58f)
        quadraticBezierTo(w * 0.18f, h * 0.48f, w * 0.22f, h * 0.36f)
        quadraticBezierTo(w * 0.20f, h * 0.22f, w * 0.35f, h * 0.18f)
        quadraticBezierTo(w * 0.42f, h * 0.12f, w * 0.48f, h * 0.18f)
        quadraticBezierTo(w * 0.55f, h * 0.14f, w * 0.62f, h * 0.22f)
        quadraticBezierTo(w * 0.72f, h * 0.28f, w * 0.70f, h * 0.40f)
        quadraticBezierTo(w * 0.78f, h * 0.48f, w * 0.72f, h * 0.58f)
        quadraticBezierTo(w * 0.78f, h * 0.68f, w * 0.70f, h * 0.82f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // eye
    drawCircle(stroke, radius = h * 0.03f, center = Offset(w * 0.48f, h * 0.30f))
}

private fun DrawScope.drawBishop(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val cx = w / 2f
    // mitre / body
    val body = Path().apply {
        moveTo(cx, h * 0.16f)
        quadraticBezierTo(w * 0.62f, h * 0.28f, w * 0.60f, h * 0.48f)
        quadraticBezierTo(w * 0.68f, h * 0.62f, w * 0.62f, h * 0.72f)
        lineTo(w * 0.38f, h * 0.72f)
        quadraticBezierTo(w * 0.32f, h * 0.62f, w * 0.40f, h * 0.48f)
        quadraticBezierTo(w * 0.38f, h * 0.28f, cx, h * 0.16f)
        close()
    }
    val base = Path().apply {
        moveTo(w * 0.28f, h * 0.82f)
        lineTo(w * 0.72f, h * 0.82f)
        quadraticBezierTo(w * 0.75f, h * 0.74f, w * 0.65f, h * 0.72f)
        lineTo(w * 0.35f, h * 0.72f)
        quadraticBezierTo(w * 0.25f, h * 0.74f, w * 0.28f, h * 0.82f)
        close()
    }
    drawPath(base, fill); drawPath(base, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawPath(body, fill); drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    // slit
    drawLine(stroke, Offset(cx, h * 0.28f), Offset(cx + w * 0.06f, h * 0.42f), strokeWidth = sw)
    drawCircle(fill, radius = h * 0.05f, center = Offset(cx, h * 0.14f))
    drawCircle(stroke, radius = h * 0.05f, center = Offset(cx, h * 0.14f), style = Stroke(sw))
}

private fun DrawScope.drawQueen(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val crown = Path().apply {
        moveTo(w * 0.18f, h * 0.38f)
        lineTo(w * 0.18f, h * 0.22f)
        lineTo(w * 0.30f, h * 0.32f)
        lineTo(w * 0.38f, h * 0.16f)
        lineTo(w * 0.50f, h * 0.30f)
        lineTo(w * 0.62f, h * 0.16f)
        lineTo(w * 0.70f, h * 0.32f)
        lineTo(w * 0.82f, h * 0.22f)
        lineTo(w * 0.82f, h * 0.38f)
        close()
    }
    val body = Path().apply {
        moveTo(w * 0.28f, h * 0.40f)
        lineTo(w * 0.72f, h * 0.40f)
        quadraticBezierTo(w * 0.78f, h * 0.58f, w * 0.68f, h * 0.70f)
        lineTo(w * 0.32f, h * 0.70f)
        quadraticBezierTo(w * 0.22f, h * 0.58f, w * 0.28f, h * 0.40f)
        close()
    }
    val base = Path().apply {
        moveTo(w * 0.22f, h * 0.84f)
        lineTo(w * 0.78f, h * 0.84f)
        quadraticBezierTo(w * 0.82f, h * 0.74f, w * 0.70f, h * 0.72f)
        lineTo(w * 0.30f, h * 0.72f)
        quadraticBezierTo(w * 0.18f, h * 0.74f, w * 0.22f, h * 0.84f)
        close()
    }
    drawPath(base, fill); drawPath(base, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawPath(body, fill); drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawPath(crown, fill); drawPath(crown, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    // tip jewels
    for (x in listOf(0.18f, 0.38f, 0.50f, 0.62f, 0.82f)) {
        drawCircle(fill, radius = h * 0.035f, center = Offset(w * x, h * 0.16f))
        drawCircle(stroke, radius = h * 0.035f, center = Offset(w * x, h * 0.16f), style = Stroke(sw * 0.8f))
    }
}

private fun DrawScope.drawKing(fill: Color, stroke: Color, sw: Float) {
    val w = size.width; val h = size.height
    val cx = w / 2f
    // cross
    drawRect(fill, topLeft = Offset(cx - w * 0.04f, h * 0.08f), size = Size(w * 0.08f, h * 0.18f))
    drawRect(stroke, topLeft = Offset(cx - w * 0.04f, h * 0.08f), size = Size(w * 0.08f, h * 0.18f), style = Stroke(sw * 0.8f))
    drawRect(fill, topLeft = Offset(cx - w * 0.10f, h * 0.12f), size = Size(w * 0.20f, h * 0.06f))
    drawRect(stroke, topLeft = Offset(cx - w * 0.10f, h * 0.12f), size = Size(w * 0.20f, h * 0.06f), style = Stroke(sw * 0.8f))
    val body = Path().apply {
        moveTo(w * 0.28f, h * 0.32f)
        lineTo(w * 0.72f, h * 0.32f)
        quadraticBezierTo(w * 0.80f, h * 0.50f, w * 0.68f, h * 0.68f)
        lineTo(w * 0.32f, h * 0.68f)
        quadraticBezierTo(w * 0.20f, h * 0.50f, w * 0.28f, h * 0.32f)
        close()
    }
    val base = Path().apply {
        moveTo(w * 0.20f, h * 0.86f)
        lineTo(w * 0.80f, h * 0.86f)
        quadraticBezierTo(w * 0.84f, h * 0.74f, w * 0.70f, h * 0.70f)
        lineTo(w * 0.30f, h * 0.70f)
        quadraticBezierTo(w * 0.16f, h * 0.74f, w * 0.20f, h * 0.86f)
        close()
    }
    drawPath(base, fill); drawPath(base, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawPath(body, fill); drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))
}
