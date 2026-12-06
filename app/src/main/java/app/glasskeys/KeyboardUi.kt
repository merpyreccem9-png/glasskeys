@file:OptIn(ExperimentalTextApi::class)

package app.glasskeys

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Height of the soft "airbrush" fade above the keys. */
const val FADE_DP = 44

private val Smooth = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

@Composable
fun rememberKbFont(font: FontChoice, weight: Int): FontFamily {
    val ctx = LocalContext.current
    return remember(font, weight) {
        FontFamily(
            Font(
                font.asset,
                ctx.assets,
                FontWeight(weight),
                FontStyle.Normal,
                FontVariation.Settings(FontVariation.weight(weight)),
            ),
        )
    }
}

class KeyStyle(
    val pal: Palette,
    val family: FontFamily,
    val weight: Int,
    val s: Float,
    density: Density,
) {
    val radius = 22f * s
    val stroke = 1.8f * s
    val letterSp: TextUnit = with(density) { (58f * s).toSp() }
    val modeSp: TextUnit = with(density) { (44f * s).toSp() }
    val spaceSp: TextUnit = with(density) { (36f * s).toSp() }
    val hintSp: TextUnit = with(density) { (26f * s).toSp() }
    val iconDp: Dp = with(density) { (58f * s).toDp() }
    val hintTop: Dp = with(density) { (8f * s).toDp() }
    val hintEnd: Dp = with(density) { (12f * s).toDp() }
}

@Composable
fun KeyboardRoot(
    st: KbState,
    settings: KbSettings,
    controller: KeyboardController,
    modifier: Modifier = Modifier,
) {
    val pal = remember(settings.theme) { palette(settings.theme) }
    val family = rememberKbFont(settings.font, settings.weight)
    val fade = FADE_DP.dp
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthPx = constraints.maxWidth
        val s = widthPx / Layouts.REF_W
        val cache = remember(widthPx) { LayoutCache(s) }
        val ks = remember(pal, family, settings.weight, s, density.density) {
            KeyStyle(pal, family, settings.weight, s, density)
        }
        val fadePx = with(density) { fade.toPx() }
        // Same bottom padding as the Samsung keyboard (31 px of a 1080 px screen).
        val navPad = with(density) { (31f * s).toDp() }

        SideEffect {
            controller.scale = s
            controller.rows = { cache.get(st.ru, st.layer) }
        }

        Column(Modifier.fillMaxWidth().drawBehind { drawPanel(pal, fadePx) }) {
            Spacer(Modifier.height(fade))
            KeysArea(st, cache, controller, ks)
            Spacer(Modifier.height(navPad))
        }
    }
}

private fun DrawScope.drawPanel(pal: Palette, fadePx: Float) {
    val f = (fadePx / size.height).coerceIn(0.02f, 0.9f)
    drawRect(
        Brush.verticalGradient(
            colorStops = arrayOf(
                0f to pal.panel0,
                f * 0.45f to pal.panel1,
                f to pal.panel2,
                1f to pal.panel3,
            ),
        ),
    )
}

@Composable
private fun KeysArea(st: KbState, cache: LayoutCache, controller: KeyboardController, ks: KeyStyle) {
    val density = LocalDensity.current
    val heightDp = with(density) { (Layouts.REF_H * ks.s).toDp() }

    DisposableEffect(controller) { onDispose { controller.cancelAll() } }

    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp)
            .pointerInput(controller) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (c in event.changes) {
                            val id = c.id.value
                            when {
                                c.pressed && !c.previousPressed -> controller.down(id, c.position.x, c.position.y)
                                c.pressed && c.previousPressed -> controller.move(id, c.position.x, c.position.y)
                                !c.pressed && c.previousPressed -> controller.up(id)
                            }
                            c.consume()
                        }
                    }
                }
            },
    ) {
        val current = cache.get(st.ru, st.layer)
        // Number row and bottom row stay put while the middle rows animate.
        for (k in current.first().keys) KeyCap(k, st, ks)
        for (k in current.last().keys) KeyCap(k, st, ks)

        AnimatedContent(
            targetState = st.ru to st.layer,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (fadeIn(tween(240, delayMillis = 40, easing = Smooth)) +
                    scaleIn(initialScale = 0.93f, animationSpec = tween(300, easing = Smooth)))
                    .togetherWith(
                        fadeOut(tween(110)) + scaleOut(targetScale = 0.97f, animationSpec = tween(140)),
                    )
            },
            label = "layout",
        ) { target ->
            Box(Modifier.fillMaxSize()) {
                val rows = cache.get(target.first, target.second)
                for (i in 1..3) for (k in rows[i].keys) KeyCap(k, st, ks)
            }
        }

        val pk = controller.popup
        if (pk != null) KeyPopup(pk, st, ks)
    }
}

/** iPhone-style magnified preview shown above the pressed key. */
@Composable
private fun KeyPopup(k: Key, st: KbState, ks: KeyStyle) {
    val density = LocalDensity.current
    val s = ks.s
    val anim = remember(k) { Animatable(0.80f) }
    LaunchedEffect(k) { anim.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 900f)) }

    val r = k.rect
    val bw = r.width() + 52f * s
    val bh = 118f * s
    val gap = 8f * s
    val left = (r.centerX() - bw / 2f).coerceIn(6f * s, Layouts.REF_W * s - bw - 6f * s)
    val top = r.top - bh - gap
    val totalH = bh + gap + r.height()
    val up = st.shift != ShiftState.OFF && st.layer == 0
    val label = if (up) k.label.uppercase() else k.label
    val fill = ks.pal.popup
    val keyLeft = r.left - left

    Box(
        Modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .size(with(density) { bw.toDp() }, with(density) { totalH.toDp() })
            .graphicsLayer {
                scaleX = anim.value
                scaleY = anim.value
                alpha = ((anim.value - 0.80f) / 0.12f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .drawBehind {
                val big = CornerRadius(ks.radius * 1.3f)
                drawRoundRect(fill, Offset.Zero, Size(size.width, bh), big)
                drawRoundRect(fill, Offset(keyLeft, size.height - r.height()), Size(r.width(), r.height()), CornerRadius(ks.radius))
                drawRect(
                    fill,
                    Offset(keyLeft, bh - big.x),
                    Size(r.width(), size.height - r.height() - bh + big.x + ks.radius),
                )
            },
    ) {
        Box(
            Modifier.fillMaxWidth().height(with(density) { bh.toDp() }),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style = TextStyle(
                    color = Color.White,
                    fontSize = with(density) { (82f * s).toSp() },
                    fontFamily = ks.family,
                    fontWeight = FontWeight(ks.weight),
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeyCap(k: Key, st: KbState, ks: KeyStyle) {
    val density = LocalDensity.current
    val p by animateFloatAsState(
        targetValue = if (k.pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "press",
    )
    val r = k.rect
    val shiftOn = k.type == KeyType.SHIFT && st.shift != ShiftState.OFF
    val accent = k.type == KeyType.ENTER && st.action != ActionKind.RETURN
    val fn = k.type != KeyType.CHAR && k.type != KeyType.SPACE
    val content = if (shiftOn) ks.pal.shiftOnIcon else ks.pal.text

    Box(
        modifier = Modifier
            .offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
            .size(with(density) { r.width().toDp() }, with(density) { r.height().toDp() })
            .graphicsLayer {
                val sc = 1f - (if (k.type == KeyType.CHAR) 0.02f else 0.05f) * p
                scaleX = sc
                scaleY = sc
            }
            .drawBehind { drawKey(ks, p, fn, shiftOn, accent) },
        contentAlignment = Alignment.Center,
    ) {
        when (k.type) {
            KeyType.CHAR -> {
                val up = st.shift != ShiftState.OFF && st.layer == 0
                KeyText(if (up) k.label.uppercase() else k.label, ks.letterSp, ks, content)
                val alt = k.alt
                if (alt != null && k.label != "," && k.label != ".") {
                    Box(Modifier.align(Alignment.TopEnd).padding(top = ks.hintTop, end = ks.hintEnd)) {
                        KeyText(if (up) alt.uppercase() else alt, ks.hintSp, ks, ks.pal.hint)
                    }
                }
            }
            KeyType.MODE, KeyType.PAGE -> KeyText(k.label, ks.modeSp, ks, content)
            KeyType.SPACE -> KeyText(k.label, ks.spaceSp, ks, ks.pal.hint)
            KeyType.SHIFT -> Canvas(Modifier.size(ks.iconDp)) {
                drawIco(if (st.shift == ShiftState.LOCK) Ico.SHIFT_LOCK else Ico.SHIFT, content, filled = st.shift != ShiftState.OFF)
            }
            KeyType.BACKSPACE -> Canvas(Modifier.size(ks.iconDp)) { drawIco(Ico.BACKSPACE, content) }
            KeyType.LANG -> Canvas(Modifier.size(ks.iconDp)) { drawIco(Ico.GLOBE, content) }
            KeyType.ENTER -> {
                val ico = when (st.action) {
                    ActionKind.RETURN -> Ico.RETURN
                    ActionKind.SEND -> Ico.SEND
                    ActionKind.SEARCH -> Ico.SEARCH
                    ActionKind.GO, ActionKind.NEXT -> Ico.GO
                    ActionKind.DONE -> Ico.DONE
                }
                Canvas(Modifier.size(ks.iconDp)) { drawIco(ico, content) }
            }
        }
    }
}

@Composable
private fun KeyText(text: String, size: TextUnit, ks: KeyStyle, color: Color) {
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontFamily = ks.family,
            fontWeight = FontWeight(ks.weight),
        ),
        maxLines = 1,
    )
}

private fun DrawScope.drawKey(ks: KeyStyle, p: Float, fn: Boolean, shiftOn: Boolean, accent: Boolean) {
    val pal = ks.pal
    val corner = CornerRadius(ks.radius)
    val fill: Brush = when {
        shiftOn -> SolidColor(pal.shiftOnFill)
        accent -> Brush.verticalGradient(listOf(pal.accentTop, pal.accentBottom))
        fn -> Brush.verticalGradient(listOf(pal.fnTop, pal.fnBottom))
        else -> Brush.verticalGradient(listOf(pal.keyTop, pal.keyBottom))
    }
    if (pal.shadow.alpha > 0f) {
        drawRoundRect(pal.shadow, topLeft = Offset(0f, 3f * ks.s), size = size, cornerRadius = corner)
    }
    drawRoundRect(fill, cornerRadius = corner)
    if (p > 0.01f) drawRoundRect(Color.White.copy(alpha = 0.17f * p), cornerRadius = corner)
    val sw = ks.stroke
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(pal.rimTop, pal.rimMid, pal.rimBottom)),
        topLeft = Offset(sw / 2f, sw / 2f),
        size = Size(size.width - sw, size.height - sw),
        cornerRadius = CornerRadius(ks.radius - sw / 2f),
        style = Stroke(sw),
    )
}
