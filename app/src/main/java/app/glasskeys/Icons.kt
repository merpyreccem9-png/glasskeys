package app.glasskeys

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

enum class Ico { BACKSPACE, SHIFT, SHIFT_LOCK, GLOBE, RETURN, SEND, SEARCH, GO, DONE }

private fun poly(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) {
        lineTo(p[i], p[i + 1])
        i += 2
    }
    close()
}

private fun line(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) {
        lineTo(p[i], p[i + 1])
        i += 2
    }
}

/** Thin rounded line icons drawn in a 24x24 box (SF Symbols-like). */
fun DrawScope.drawIco(ico: Ico, color: Color, filled: Boolean = false) {
    val u = size.minDimension / 24f
    fun st(r: Float = 0f) = Stroke(
        width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round,
        pathEffect = if (r > 0f) PathEffect.cornerPathEffect(r) else null,
    )
    withTransform({ scale(u, u, pivot = Offset.Zero) }) {
        when (ico) {
            Ico.BACKSPACE -> {
                drawPath(poly(9.2f, 5.6f, 20.2f, 5.6f, 20.2f, 18.4f, 9.2f, 18.4f, 3.0f, 12.0f), color, style = st(2.3f))
                drawPath(line(12.1f, 9.6f, 17.0f, 14.4f), color, style = st())
                drawPath(line(12.1f, 14.4f, 17.0f, 9.6f), color, style = st())
            }
            Ico.SHIFT, Ico.SHIFT_LOCK -> {
                val p = poly(12f, 4.0f, 20.3f, 12.6f, 15.5f, 12.6f, 15.5f, 19.0f, 8.5f, 19.0f, 8.5f, 12.6f, 3.7f, 12.6f)
                if (filled) drawPath(p, color, style = Fill)
                drawPath(p, color, style = st(1.4f))
                if (ico == Ico.SHIFT_LOCK) drawPath(line(8.5f, 21.7f, 15.5f, 21.7f), color, style = st())
            }
            Ico.GLOBE -> {
                drawCircle(color, radius = 8.6f, center = Offset(12f, 12f), style = st())
                drawOval(color, topLeft = Offset(8.4f, 3.4f), size = Size(7.2f, 17.2f), style = st())
                drawPath(line(3.4f, 12f, 20.6f, 12f), color, style = st())
                drawPath(Path().apply { moveTo(4.9f, 7.6f); quadraticBezierTo(12f, 10.2f, 19.1f, 7.6f) }, color, style = st())
                drawPath(Path().apply { moveTo(4.9f, 16.4f); quadraticBezierTo(12f, 13.8f, 19.1f, 16.4f) }, color, style = st())
            }
            Ico.RETURN -> {
                drawPath(line(19.6f, 6.0f, 19.6f, 12.6f, 5.2f, 12.6f), color, style = st(1.8f))
                drawPath(line(9.7f, 8.2f, 5.2f, 12.6f, 9.7f, 17.0f), color, style = st())
            }
            Ico.SEND -> {
                drawPath(poly(3.6f, 11.2f, 20.4f, 3.6f, 13.8f, 20.4f, 11.0f, 13.0f), color, style = st(1.3f))
                drawPath(line(11.0f, 13.0f, 20.4f, 3.6f), color, style = st())
            }
            Ico.SEARCH -> {
                drawCircle(color, radius = 6.2f, center = Offset(10.5f, 10.5f), style = st())
                drawPath(line(15.2f, 15.2f, 20.2f, 20.2f), color, style = st())
            }
            Ico.GO -> {
                drawPath(line(4.5f, 12f, 19.5f, 12f), color, style = st())
                drawPath(line(13.5f, 6f, 19.5f, 12f, 13.5f, 18f), color, style = st(1.2f))
            }
            Ico.DONE -> {
                drawPath(line(4.6f, 12.8f, 9.8f, 18.0f, 19.4f, 6.8f), color, style = st(1.2f))
            }
        }
    }
}
