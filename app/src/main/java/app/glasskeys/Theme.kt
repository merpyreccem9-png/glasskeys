package app.glasskeys

import androidx.compose.ui.graphics.Color

class Palette(
    val panel0: Color, val panel1: Color, val panel2: Color, val panel3: Color,
    val keyTop: Color, val keyBottom: Color,
    val fnTop: Color, val fnBottom: Color,
    val rimTop: Color, val rimMid: Color, val rimBottom: Color,
    val text: Color, val hint: Color,
    val accentTop: Color, val accentBottom: Color,
    val shiftOnFill: Color, val shiftOnIcon: Color,
    val popup: Color, val shadow: Color,
)

private val Accent1 = Color(0xFF6C9CD2)
private val Accent2 = Color(0xFF3F6C9F)

fun palette(theme: Theme): Palette = when (theme) {
    Theme.GLASS -> {
        val tint = Color(0xFF141A26)
        Palette(
            tint.copy(alpha = 0f), tint.copy(alpha = .30f), tint.copy(alpha = .52f), tint.copy(alpha = .66f),
            Color.White.copy(.24f), Color.White.copy(.11f),
            Color.White.copy(.15f), Color.White.copy(.07f),
            Color.White.copy(.55f), Color.White.copy(.08f), Color.White.copy(.24f),
            Color.White.copy(.97f), Color.White.copy(.55f),
            Accent1.copy(.95f), Accent2.copy(.95f),
            Color.White.copy(.92f), Color(0xFF111418),
            Color(0xFF7C8496).copy(.97f), Color.Transparent,
        )
    }
    Theme.BLACK_GLASS -> {
        val tint = Color(0xFF000000)
        Palette(
            tint.copy(alpha = 0f), tint.copy(alpha = .50f), tint.copy(alpha = .78f), tint.copy(alpha = .88f),
            Color.White.copy(.15f), Color.White.copy(.06f),
            Color.White.copy(.09f), Color.White.copy(.03f),
            Color.White.copy(.38f), Color.White.copy(.05f), Color.White.copy(.16f),
            Color.White.copy(.95f), Color.White.copy(.50f),
            Accent1.copy(.90f), Accent2.copy(.90f),
            Color.White.copy(.90f), Color(0xFF0A0A0A),
            Color(0xFF4A4C52).copy(.97f), Color.Transparent,
        )
    }
    Theme.BLACK -> {
        val tint = Color(0xFF000000)
        Palette(
            tint.copy(alpha = 0f), tint.copy(alpha = .60f), tint, tint,
            Color(0xFF232326), Color(0xFF1B1B1E),
            Color(0xFF161618), Color(0xFF121214),
            Color.White.copy(.10f), Color.White.copy(.03f), Color.White.copy(.06f),
            Color.White, Color.White.copy(.50f),
            Color(0xFF3E6A99), Color(0xFF2F5580),
            Color.White.copy(.92f), Color(0xFF0A0A0A),
            Color(0xFF4C4C50), Color.Black.copy(.55f),
        )
    }
    Theme.GRAY -> {
        val tint = Color(0xFF1D1D20)
        Palette(
            tint.copy(alpha = 0f), tint.copy(alpha = .60f), tint, tint,
            Color(0xFF454549), Color(0xFF3B3B3F),
            Color(0xFF2F2F33), Color(0xFF29292D),
            Color.White.copy(.12f), Color.White.copy(.03f), Color.White.copy(.06f),
            Color.White, Color.White.copy(.50f),
            Color(0xFF4A78A8), Color(0xFF3A6290),
            Color.White.copy(.92f), Color(0xFF0A0A0A),
            Color(0xFF626268), Color.Black.copy(.40f),
        )
    }
}
