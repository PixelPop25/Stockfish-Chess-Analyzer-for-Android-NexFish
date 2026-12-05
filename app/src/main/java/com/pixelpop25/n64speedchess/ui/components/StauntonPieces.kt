package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.pixelpop25.n64speedchess.chess.ChessPiece
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.chess.PieceType

/**
 * Solid filled Staunton-style pieces drawn with Canvas paths.
 * White pieces: bright fill + dark outline (readable on light squares).
 * Black pieces: dark fill + soft highlight stroke.
 * Unicode glyphs are intentionally NOT used for board pieces.
 */
@Composable
fun StauntonPieceView(piece: ChessPiece, modifier: Modifier = Modifier) {
    val fill = if (piece.color == PieceColor.WHITE) Color(0xFFFFF8F0) else Color(0xFF1A1520)
    val stroke = if (piece.color == PieceColor.WHITE) Color(0xFF1A1208) else Color(0xFF0A0810)
    val accent = if (piece.color == PieceColor.WHITE) Color(0xFF2A2218) else Color(0xFF3A3545)

    Canvas(modifier = modifier.fillMaxSize()) {
        val s = size.minDimension
        val pad = s * 0.08f
        translate(pad, pad) {
            scale((s - 2 * pad) / 100f, pivot = Offset.Zero) {
                when (piece.type) {
                    PieceType.PAWN -> drawPawn(fill, stroke)
                    PieceType.KNIGHT -> drawKnight(fill, stroke, accent)
                    PieceType.BISHOP -> drawBishop(fill, stroke, accent)
                    PieceType.ROOK -> drawRook(fill, stroke, accent)
                    PieceType.QUEEN -> drawQueen(fill, stroke, accent)
                    PieceType.KING -> drawKing(fill, stroke, accent)
                }
            }
        }
    }
}

private fun DrawScope.drawPawn(fill: Color, stroke: Color) {
    val path = Path().apply {
        // Base
        moveTo(22f, 88f)
        lineTo(78f, 88f)
        quadraticBezierTo(82f, 78f, 72f, 72f)
        // Stem
        lineTo(62f, 58f)
        // Collar
        quadraticBezierTo(70f, 52f, 62f, 46f)
        // Head
        cubicTo(72f, 40f, 72f, 22f, 50f, 18f)
        cubicTo(28f, 22f, 28f, 40f, 38f, 46f)
        quadraticBezierTo(30f, 52f, 38f, 58f)
        lineTo(28f, 72f)
        quadraticBezierTo(18f, 78f, 22f, 88f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawRook(fill: Color, stroke: Color, accent: Color) {
    val path = Path().apply {
        // Battlements
        moveTo(20f, 18f)
        lineTo(32f, 18f); lineTo(32f, 28f)
        lineTo(42f, 28f); lineTo(42f, 18f)
        lineTo(58f, 18f); lineTo(58f, 28f)
        lineTo(68f, 28f); lineTo(68f, 18f)
        lineTo(80f, 18f)
        lineTo(80f, 38f)
        lineTo(72f, 38f)
        // Body
        lineTo(72f, 68f)
        lineTo(78f, 68f)
        lineTo(82f, 88f)
        lineTo(18f, 88f)
        lineTo(22f, 68f)
        lineTo(28f, 68f)
        lineTo(28f, 38f)
        lineTo(20f, 38f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Horizontal grooves
    drawLine(accent, Offset(30f, 48f), Offset(70f, 48f), strokeWidth = 2f)
    drawLine(accent, Offset(30f, 58f), Offset(70f, 58f), strokeWidth = 2f)
}

private fun DrawScope.drawKnight(fill: Color, stroke: Color, accent: Color) {
    val path = Path().apply {
        moveTo(22f, 88f)
        lineTo(78f, 88f)
        quadraticBezierTo(80f, 78f, 72f, 72f)
        lineTo(68f, 58f)
        // Neck / head silhouette (facing left)
        cubicTo(78f, 48f, 82f, 32f, 70f, 22f)
        cubicTo(64f, 14f, 52f, 12f, 42f, 18f)
        lineTo(38f, 10f)
        lineTo(48f, 16f)
        cubicTo(36f, 14f, 24f, 24f, 26f, 38f)
        cubicTo(20f, 44f, 22f, 54f, 30f, 58f)
        lineTo(28f, 72f)
        quadraticBezierTo(18f, 78f, 22f, 88f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Eye
    drawCircle(accent, radius = 2.8f, center = Offset(42f, 30f))
}

private fun DrawScope.drawBishop(fill: Color, stroke: Color, accent: Color) {
    val path = Path().apply {
        moveTo(24f, 88f)
        lineTo(76f, 88f)
        quadraticBezierTo(80f, 78f, 70f, 72f)
        lineTo(60f, 58f)
        // Mitre body
        cubicTo(72f, 48f, 70f, 30f, 50f, 18f)
        cubicTo(30f, 30f, 28f, 48f, 40f, 58f)
        lineTo(30f, 72f)
        quadraticBezierTo(20f, 78f, 24f, 88f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Mitre slit
    drawLine(accent, Offset(50f, 24f), Offset(50f, 48f), strokeWidth = 2.5f)
    // Ball on top
    drawCircle(fill, radius = 5f, center = Offset(50f, 14f))
    drawCircle(stroke, radius = 5f, center = Offset(50f, 14f), style = Stroke(2.5f))
}

private fun DrawScope.drawQueen(fill: Color, stroke: Color, accent: Color) {
    val path = Path().apply {
        moveTo(20f, 88f)
        lineTo(80f, 88f)
        quadraticBezierTo(84f, 78f, 74f, 70f)
        lineTo(68f, 55f)
        // Crown points
        lineTo(78f, 28f)
        lineTo(64f, 42f)
        lineTo(58f, 20f)
        lineTo(50f, 40f)
        lineTo(42f, 20f)
        lineTo(36f, 42f)
        lineTo(22f, 28f)
        lineTo(32f, 55f)
        lineTo(26f, 70f)
        quadraticBezierTo(16f, 78f, 20f, 88f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Coronet ring
    drawLine(accent, Offset(34f, 52f), Offset(66f, 52f), strokeWidth = 2.2f)
    // Top jewels
    listOf(22f to 26f, 42f to 18f, 58f to 18f, 78f to 26f, 50f to 38f).forEach { (x, y) ->
        drawCircle(fill, radius = 3.2f, center = Offset(x, y))
        drawCircle(stroke, radius = 3.2f, center = Offset(x, y), style = Stroke(1.8f))
    }
}

private fun DrawScope.drawKing(fill: Color, stroke: Color, accent: Color) {
    val path = Path().apply {
        moveTo(22f, 88f)
        lineTo(78f, 88f)
        quadraticBezierTo(82f, 78f, 72f, 70f)
        lineTo(64f, 55f)
        // Crown body
        cubicTo(74f, 48f, 74f, 34f, 62f, 28f)
        lineTo(58f, 28f)
        lineTo(58f, 22f)
        lineTo(54f, 22f)
        lineTo(54f, 16f)
        lineTo(46f, 16f)
        lineTo(46f, 22f)
        lineTo(42f, 22f)
        lineTo(42f, 28f)
        lineTo(38f, 28f)
        cubicTo(26f, 34f, 26f, 48f, 36f, 55f)
        lineTo(28f, 70f)
        quadraticBezierTo(18f, 78f, 22f, 88f)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Cross
    drawLine(accent, Offset(50f, 10f), Offset(50f, 28f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    drawLine(accent, Offset(42f, 16f), Offset(58f, 16f), strokeWidth = 3.5f, cap = StrokeCap.Round)
    // Band
    drawLine(accent, Offset(36f, 48f), Offset(64f, 48f), strokeWidth = 2.4f)
}
