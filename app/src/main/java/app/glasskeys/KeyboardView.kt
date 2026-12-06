package app.glasskeys

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

interface KeyboardListener {
    fun onText(text: String)
    fun onBackspace()
    fun onEnter()
    fun onInputDone()
    fun onLanguagePicker()
    fun onLanguageChanged(ru: Boolean)
}

private enum class ShiftState { OFF, ONCE, LOCK }

/** Lightweight keyboard: one custom View, everything drawn on a Canvas. */
class KeyboardView(context: Context) : View(context) {

    var listener: KeyboardListener? = null

    private var ru = true
    private var layer = 0 // 0 letters, 1 symbols 1/2, 2 symbols 2/2
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L

    private var rows: List<Row> = emptyList()
    private var scale = 1f

    private val handler = Handler(Looper.getMainLooper())
    private val pointerKeys = HashMap<Int, Key>()
    private val pressedKeys = HashSet<Key>()
    private val pendingLong = HashMap<Int, Runnable>()
    private val repeaters = HashMap<Int, Runnable>()
    private val longFired = HashSet<Int>()

    private val font: Typeface = try {
        resources.getFont(R.font.inter)
    } catch (_: Throwable) {
        Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(40, 255, 255, 255)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = font
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        alpha = 150
        textAlign = Paint.Align.RIGHT
        typeface = font
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val path = Path()
    private val oval = RectF()

    init {
        rebuild()
    }

    // ---- public state setters -------------------------------------------------

    fun setRussian(value: Boolean) {
        if (ru == value) return
        ru = value
        rebuild()
    }

    /** true = symbols page 1 (number fields), false = letters. */
    fun setSymbols(value: Boolean) {
        val next = if (value) 1 else 0
        if (layer == next) return
        layer = next
        rebuild()
    }

    /** Called by the service: true if the next letter should be capitalised. */
    fun setAutoShift(on: Boolean) {
        if (shift == ShiftState.LOCK) return
        val next = if (on) ShiftState.ONCE else ShiftState.OFF
        if (next != shift) {
            shift = next
            invalidate()
        }
    }

    // ---- layout ---------------------------------------------------------------

    private fun rebuild() {
        clearTouchState()
        rows = Layouts.build(ru, layer)
        layoutKeys()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (Layouts.REF_H * w / Layouts.REF_W).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    private fun layoutKeys() {
        if (width == 0) return
        scale = width / Layouts.REF_W
        val s = scale
        for (row in rows) {
            var total = 0f
            row.keys.forEachIndexed { i, k ->
                total += k.w
                if (i > 0) total += k.gapBefore ?: row.gap
            }
            var x = (Layouts.REF_W - total) / 2f
            row.keys.forEachIndexed { i, k ->
                if (i > 0) x += k.gapBefore ?: row.gap
                k.rect.set(x * s, row.top * s, (x + k.w) * s, (row.top + row.h) * s)
                x += k.w
            }
        }
        strokePaint.strokeWidth = 2f * s
        iconPaint.strokeWidth = 4.6f * s
    }

    // ---- drawing --------------------------------------------------------------

    private fun display(label: String): String =
        if (shift != ShiftState.OFF && layer == 0) label.uppercase() else label

    override fun onDraw(c: Canvas) {
        val s = scale
        val radius = 22f * s
        for (row in rows) for (k in row.keys) {
            val pressed = pressedKeys.contains(k)
            val isFn = k.type != KeyType.CHAR && k.type != KeyType.SPACE

            if (k.type == KeyType.ENTER) {
                keyPaint.color = Color.argb(if (pressed) 235 else 190, 92, 128, 170)
            } else {
                var a = if (isFn) 38 else 54
                if (k.type == KeyType.SPACE) a = 44
                if (k.type == KeyType.SHIFT && shift != ShiftState.OFF) a = 130
                if (pressed) a += 60
                keyPaint.color = Color.argb(a, 255, 255, 255)
            }
            c.drawRoundRect(k.rect, radius, radius, keyPaint)
            c.drawRoundRect(k.rect, radius, radius, strokePaint)

            val cx = k.rect.centerX()
            val cy = k.rect.centerY()
            when (k.type) {
                KeyType.CHAR -> {
                    drawLabel(c, display(k.label), cx, cy, 58f * s, 255)
                    if (k.alt != null && k.label != "," && k.label != ".") {
                        hintPaint.textSize = 28f * s
                        c.drawText(display(k.alt), k.rect.right - 12f * s, k.rect.top + 34f * s, hintPaint)
                    }
                }
                KeyType.MODE, KeyType.PAGE -> drawLabel(c, k.label, cx, cy, 46f * s, 255)
                KeyType.SPACE -> drawLabel(c, k.label, cx, cy, 38f * s, 140)
                KeyType.SHIFT -> drawShift(c, cx, cy)
                KeyType.BACKSPACE -> drawBackspace(c, cx, cy)
                KeyType.LANG -> drawGlobe(c, cx, cy)
                KeyType.ENTER -> drawEnter(c, cx, cy)
            }
        }
    }

    private fun drawLabel(c: Canvas, text: String, cx: Float, cy: Float, size: Float, alpha: Int) {
        textPaint.textSize = size
        textPaint.alpha = alpha
        val fm = textPaint.fontMetrics
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawShift(c: Canvas, cx: Float, cy: Float) {
        val u = 22f * scale
        path.reset()
        path.moveTo(cx, cy - u)
        path.lineTo(cx + u, cy)
        path.lineTo(cx + u * 0.45f, cy)
        path.lineTo(cx + u * 0.45f, cy + u * 0.8f)
        path.lineTo(cx - u * 0.45f, cy + u * 0.8f)
        path.lineTo(cx - u * 0.45f, cy)
        path.lineTo(cx - u, cy)
        path.close()
        iconPaint.style = if (shift == ShiftState.OFF) Paint.Style.STROKE else Paint.Style.FILL_AND_STROKE
        c.drawPath(path, iconPaint)
        if (shift == ShiftState.LOCK) {
            iconPaint.style = Paint.Style.STROKE
            c.drawLine(cx - u * 0.45f, cy + u * 1.25f, cx + u * 0.45f, cy + u * 1.25f, iconPaint)
        }
        iconPaint.style = Paint.Style.STROKE
    }

    private fun drawBackspace(c: Canvas, cx: Float, cy: Float) {
        val u = 26f * scale
        path.reset()
        path.moveTo(cx - u, cy)
        path.lineTo(cx - u * 0.4f, cy - u * 0.7f)
        path.lineTo(cx + u, cy - u * 0.7f)
        path.lineTo(cx + u, cy + u * 0.7f)
        path.lineTo(cx - u * 0.4f, cy + u * 0.7f)
        path.close()
        c.drawPath(path, iconPaint)
        val x = cx + u * 0.25f
        val d = u * 0.28f
        c.drawLine(x - d, cy - d, x + d, cy + d, iconPaint)
        c.drawLine(x - d, cy + d, x + d, cy - d, iconPaint)
    }

    private fun drawGlobe(c: Canvas, cx: Float, cy: Float) {
        val r = 22f * scale
        c.drawCircle(cx, cy, r, iconPaint)
        oval.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
        c.drawOval(oval, iconPaint)
        c.drawLine(cx - r, cy, cx + r, cy, iconPaint)
    }

    private fun drawEnter(c: Canvas, cx: Float, cy: Float) {
        val u = 24f * scale
        path.reset()
        path.moveTo(cx + u, cy - u * 0.6f)
        path.lineTo(cx + u, cy + u * 0.2f)
        path.lineTo(cx - u, cy + u * 0.2f)
        path.moveTo(cx - u + u * 0.55f, cy - u * 0.35f)
        path.lineTo(cx - u, cy + u * 0.2f)
        path.lineTo(cx - u + u * 0.55f, cy + u * 0.75f)
        c.drawPath(path, iconPaint)
    }

    // ---- touch ----------------------------------------------------------------

    private fun keyAt(x: Float, y: Float): Key? {
        val gx = 9f * scale
        val gy = 17f * scale
        for (row in rows) for (k in row.keys) {
            val r = k.rect
            if (x >= r.left - gx && x <= r.right + gx && y >= r.top - gy && y <= r.bottom + gy) return k
        }
        return null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val k = keyAt(e.getX(i), e.getY(i))
                if (k != null) press(e.getPointerId(i), k)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val k = pointerKeys[id] ?: continue
                    if (keyAt(e.getX(i), e.getY(i)) !== k) release(id, cancelled = true)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                release(e.getPointerId(e.actionIndex), cancelled = false)
            MotionEvent.ACTION_CANCEL -> clearTouchState()
        }
        return true
    }

    private fun press(id: Int, k: Key) {
        pointerKeys[id] = k
        pressedKeys.add(k)
        longFired.remove(id)
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when (k.type) {
            KeyType.CHAR -> {
                val alt = k.alt
                if (alt == null) emit(k.label) else scheduleLong(id, 380) { emit(alt) }
            }
            KeyType.SPACE -> emit(" ", applyShift = false)
            KeyType.BACKSPACE -> {
                backspace()
                startRepeat(id)
            }
            KeyType.LANG -> scheduleLong(id, 500) { listener?.onLanguagePicker() }
            else -> Unit
        }
        invalidate()
    }

    private fun release(id: Int, cancelled: Boolean) {
        val k = pointerKeys.remove(id) ?: return
        pressedKeys.remove(k)
        cancelPending(id)
        val fired = longFired.remove(id)
        if (!cancelled && !fired) {
            when (k.type) {
                KeyType.CHAR -> if (k.alt != null) emit(k.label)
                KeyType.SHIFT -> tapShift()
                KeyType.MODE -> {
                    layer = if (layer == 0) 1 else 0
                    rebuild()
                }
                KeyType.PAGE -> {
                    layer = if (layer == 1) 2 else 1
                    rebuild()
                }
                KeyType.LANG -> {
                    ru = !ru
                    layer = 0
                    listener?.onLanguageChanged(ru)
                    rebuild()
                }
                KeyType.ENTER -> {
                    listener?.onEnter()
                    listener?.onInputDone()
                }
                else -> Unit
            }
        }
        invalidate()
    }

    private fun emit(text: String, applyShift: Boolean = true) {
        val caps = applyShift && shift != ShiftState.OFF && layer == 0
        listener?.onText(if (caps) text.uppercase() else text)
        if (shift == ShiftState.ONCE && text.firstOrNull()?.isLetter() == true) shift = ShiftState.OFF
        listener?.onInputDone()
        invalidate()
    }

    private fun backspace() {
        listener?.onBackspace()
        listener?.onInputDone()
    }

    private fun tapShift() {
        val now = SystemClock.uptimeMillis()
        shift = when {
            shift == ShiftState.LOCK -> ShiftState.OFF
            now - lastShiftTap < 350 -> ShiftState.LOCK
            shift == ShiftState.ONCE -> ShiftState.OFF
            else -> ShiftState.ONCE
        }
        lastShiftTap = now
    }

    private fun scheduleLong(id: Int, delay: Long, action: () -> Unit) {
        val r = Runnable {
            pendingLong.remove(id)
            longFired.add(id)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            action()
            invalidate()
        }
        pendingLong[id] = r
        handler.postDelayed(r, delay)
    }

    private fun startRepeat(id: Int) {
        val r = object : Runnable {
            override fun run() {
                backspace()
                handler.postDelayed(this, 45)
            }
        }
        repeaters[id] = r
        handler.postDelayed(r, 380)
    }

    private fun cancelPending(id: Int) {
        pendingLong.remove(id)?.let { handler.removeCallbacks(it) }
        repeaters.remove(id)?.let { handler.removeCallbacks(it) }
    }

    private fun clearTouchState() {
        pendingLong.values.forEach { handler.removeCallbacks(it) }
        repeaters.values.forEach { handler.removeCallbacks(it) }
        pendingLong.clear()
        repeaters.clear()
        pointerKeys.clear()
        pressedKeys.clear()
        longFired.clear()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        clearTouchState()
        super.onDetachedFromWindow()
    }
}
