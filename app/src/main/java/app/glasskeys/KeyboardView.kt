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
import android.util.TypedValue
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
    private var symbols = false
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L

    private var rows: List<List<Key>> = emptyList()
    private var unitsWide = 11f

    private val handler = Handler(Looper.getMainLooper())
    private val pointerKeys = HashMap<Int, Key>()
    private val pressedKeys = HashSet<Key>()
    private val pendingLong = HashMap<Int, Runnable>()
    private val repeaters = HashMap<Int, Runnable>()
    private val longFired = HashSet<Int>()

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.argb(40, 255, 255, 255)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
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

    fun setSymbols(value: Boolean) {
        if (symbols == value) return
        symbols = value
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

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun rebuild() {
        clearTouchState()
        val (r, w) = Layouts.build(ru, symbols)
        rows = r
        unitsWide = w
        layoutKeys()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = dp(10f + 4 * ROW_H + 3 * GAP_Y + 14f).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    private fun layoutKeys() {
        if (width == 0) return
        val padX = dp(5f)
        val gapX = dp(6f)
        val gapY = dp(GAP_Y)
        val rowH = dp(ROW_H)
        val slot = (width - 2 * padX + gapX) / unitsWide
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            var x = padX + (unitsWide - total) * slot / 2f
            val y = dp(10f) + r * (rowH + gapY)
            for (k in row) {
                val w = k.weight * slot
                k.rect.set(x, y, x + w - gapX, y + rowH)
                x += w
            }
        }
    }

    // ---- drawing --------------------------------------------------------------

    private fun display(label: String): String =
        if (shift != ShiftState.OFF && !symbols) label.uppercase() else label

    override fun onDraw(c: Canvas) {
        val radius = dp(11f)
        for (row in rows) for (k in row) {
            val pressed = pressedKeys.contains(k)
            val isFn = k.type != KeyType.CHAR && k.type != KeyType.SPACE

            if (k.type == KeyType.ENTER) {
                keyPaint.color = Color.argb(if (pressed) 235 else 190, 92, 128, 170)
            } else {
                var a = if (isFn) 38 else 54
                if (k.type == KeyType.SPACE) a = 40
                if (k.type == KeyType.SHIFT && shift != ShiftState.OFF) a = 130
                if (pressed) a += 60
                keyPaint.color = Color.argb(a, 255, 255, 255)
            }
            c.drawRoundRect(k.rect, radius, radius, keyPaint)
            c.drawRoundRect(k.rect, radius, radius, strokePaint)

            val cx = k.rect.centerX()
            val cy = k.rect.centerY()
            when (k.type) {
                KeyType.CHAR -> drawLabel(c, display(k.label), cx, cy, 22f, 255)
                KeyType.MODE -> drawLabel(c, k.label, cx, cy, 15f, 255)
                KeyType.SPACE -> drawLabel(c, k.label, cx, cy, 13f, 140)
                KeyType.SHIFT -> drawShift(c, cx, cy)
                KeyType.BACKSPACE -> drawBackspace(c, cx, cy)
                KeyType.LANG -> drawGlobe(c, cx, cy)
                KeyType.ENTER -> drawEnter(c, cx, cy)
            }
        }
    }

    private fun drawLabel(c: Canvas, text: String, cx: Float, cy: Float, size: Float, alpha: Int) {
        textPaint.textSize = sp(size)
        textPaint.alpha = alpha
        val fm = textPaint.fontMetrics
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawShift(c: Canvas, cx: Float, cy: Float) {
        val s = dp(8.5f)
        path.reset()
        path.moveTo(cx, cy - s)
        path.lineTo(cx + s, cy)
        path.lineTo(cx + s * 0.45f, cy)
        path.lineTo(cx + s * 0.45f, cy + s * 0.8f)
        path.lineTo(cx - s * 0.45f, cy + s * 0.8f)
        path.lineTo(cx - s * 0.45f, cy)
        path.lineTo(cx - s, cy)
        path.close()
        iconPaint.style = if (shift == ShiftState.OFF) Paint.Style.STROKE else Paint.Style.FILL_AND_STROKE
        c.drawPath(path, iconPaint)
        if (shift == ShiftState.LOCK) {
            iconPaint.style = Paint.Style.STROKE
            c.drawLine(cx - s * 0.45f, cy + s * 1.2f, cx + s * 0.45f, cy + s * 1.2f, iconPaint)
        }
        iconPaint.style = Paint.Style.STROKE
    }

    private fun drawBackspace(c: Canvas, cx: Float, cy: Float) {
        val s = dp(10f)
        path.reset()
        path.moveTo(cx - s, cy)
        path.lineTo(cx - s * 0.4f, cy - s * 0.7f)
        path.lineTo(cx + s, cy - s * 0.7f)
        path.lineTo(cx + s, cy + s * 0.7f)
        path.lineTo(cx - s * 0.4f, cy + s * 0.7f)
        path.close()
        c.drawPath(path, iconPaint)
        val x = cx + s * 0.25f
        val d = s * 0.28f
        c.drawLine(x - d, cy - d, x + d, cy + d, iconPaint)
        c.drawLine(x - d, cy + d, x + d, cy - d, iconPaint)
    }

    private fun drawGlobe(c: Canvas, cx: Float, cy: Float) {
        val r = dp(8.5f)
        c.drawCircle(cx, cy, r, iconPaint)
        oval.set(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r)
        c.drawOval(oval, iconPaint)
        c.drawLine(cx - r, cy, cx + r, cy, iconPaint)
    }

    private fun drawEnter(c: Canvas, cx: Float, cy: Float) {
        val s = dp(9f)
        path.reset()
        path.moveTo(cx + s, cy - s * 0.6f)
        path.lineTo(cx + s, cy + s * 0.2f)
        path.lineTo(cx - s, cy + s * 0.2f)
        path.moveTo(cx - s + s * 0.55f, cy - s * 0.35f)
        path.lineTo(cx - s, cy + s * 0.2f)
        path.lineTo(cx - s + s * 0.55f, cy + s * 0.75f)
        c.drawPath(path, iconPaint)
    }

    // ---- touch ----------------------------------------------------------------

    private fun keyAt(x: Float, y: Float): Key? {
        val gx = dp(3f)
        val gy = dp(4.5f)
        for (row in rows) for (k in row) {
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
                    symbols = !symbols
                    rebuild()
                }
                KeyType.LANG -> {
                    ru = !ru
                    symbols = false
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
        val out = if (applyShift && shift != ShiftState.OFF && !symbols) text.uppercase() else text
        listener?.onText(out)
        if (shift == ShiftState.ONCE) shift = ShiftState.OFF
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

    companion object {
        private const val ROW_H = 47f
        private const val GAP_Y = 9f
    }
}
