package com.pixelpop25.n64speedchess.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.pixelpop25.n64speedchess.R
import com.pixelpop25.n64speedchess.chess.ChessPiece
import com.pixelpop25.n64speedchess.chess.PieceColor
import com.pixelpop25.n64speedchess.chess.PieceType

/**
 * Pieces are real artwork (PNG bitmaps in res/drawable-nodpi, the open "cburnett" Staunton set:
 * solid white pieces with a crisp dark outline), not font glyphs or hand-made vector paths.
 */
object PieceImages {
    fun res(type: PieceType, color: PieceColor): Int = if (color == PieceColor.WHITE) {
        when (type) {
            PieceType.KING -> R.drawable.piece_wk
            PieceType.QUEEN -> R.drawable.piece_wq
            PieceType.ROOK -> R.drawable.piece_wr
            PieceType.BISHOP -> R.drawable.piece_wb
            PieceType.KNIGHT -> R.drawable.piece_wn
            PieceType.PAWN -> R.drawable.piece_wp
        }
    } else {
        when (type) {
            PieceType.KING -> R.drawable.piece_bk
            PieceType.QUEEN -> R.drawable.piece_bq
            PieceType.ROOK -> R.drawable.piece_br
            PieceType.BISHOP -> R.drawable.piece_bb
            PieceType.KNIGHT -> R.drawable.piece_bn
            PieceType.PAWN -> R.drawable.piece_bp
        }
    }

    fun res(p: ChessPiece): Int = res(p.type, p.color)

    /** FEN letter (upper = white) to image, or null for anything else. */
    fun resForFen(ch: Char): Int? {
        val t = PieceType.fromSymbol(ch) ?: return null
        return res(t, if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK)
    }
}

@Composable
fun PieceImage(type: PieceType, color: PieceColor, modifier: Modifier = Modifier) {
    Image(painter = painterResource(PieceImages.res(type, color)), contentDescription = null, modifier = modifier)
}
