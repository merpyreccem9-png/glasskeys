package app.glasskeys

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

interface KeyboardHost {
    fun onText(text: String)
    fun onBackspace()
    fun onEnter()
    fun onInputDone()
    fun onLanguagePicker()
    fun onLanguageChanged(ru: Boolean)
}

/** Touch/typing logic. Pure Kotlin: the Compose UI only reads KbState and Key.pressed. */
class KeyboardController(
    ctx: Context,
    private val st: KbState,
    private val host: KeyboardHost?,
    private val scope: CoroutineScope,
    private val settings: () -> KbSettings,
) {
    var view: View? = null
    var rows: () -> List<Row> = { emptyList() }
    var scale = 1f

    /** Key whose magnified preview bubble is currently shown (iPhone-style). */
    var popup by mutableStateOf<Key?>(null)

    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sounds = KeySounds(ctx)
    private val pointerKeys = HashMap<Long, Key>()
    private val jobs = HashMap<Long, Job>()
    private val longFired = HashSet<Long>()
    private var lastShiftTap = 0L

    fun release() {
        cancelAll()
        sounds.release()
    }

    // ---- pointer events ---------------------------------------------------------

    fun down(id: Long, x: Float, y: Float) {
        val k = keyAt(x, y) ?: return
        press(id, k)
    }

    fun move(id: Long, x: Float, y: Float) {
        val k = pointerKeys[id] ?: return
        if (keyAt(x, y) !== k) release(id, cancelled = true)
    }

    fun up(id: Long) = release(id, cancelled = false)

    fun cancelAll() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        pointerKeys.values.forEach { it.pressed = false }
        pointerKeys.clear()
        longFired.clear()
        popup = null
    }

    private fun keyAt(x: Float, y: Float): Key? {
        val gx = 9f * scale
        val gy = 17f * scale
        for (row in rows()) for (k in row.keys) {
            val r = k.rect
            if (x >= r.left - gx && x <= r.right + gx && y >= r.top - gy && y <= r.bottom + gy) return k
        }
        return null
    }

    // ---- press / release ----------------------------------------------------------

    private fun press(id: Long, k: Key) {
        pointerKeys[id] = k
        k.pressed = true
        longFired.remove(id)
        feedback(k)
        if (k.type == KeyType.CHAR) popup = k
        when (k.type) {
            KeyType.CHAR -> {
                val alt = k.alt
                if (alt == null) emit(k.label) else startLong(id, 380) { emit(alt) }
            }
            KeyType.SPACE -> emit(" ", applyShift = false)
            KeyType.BACKSPACE -> {
                backspace()
                jobs[id] = scope.launch {
                    delay(380)
                    while (true) {
                        backspace()
                        delay(45)
                    }
                }
            }
            KeyType.LANG -> startLong(id, 500) { host?.onLanguagePicker() }
            else -> Unit
        }
    }

    private fun release(id: Long, cancelled: Boolean) {
        val k = pointerKeys.remove(id) ?: return
        k.pressed = false
        if (popup === k) popup = null
        jobs.remove(id)?.cancel()
        val fired = longFired.remove(id)
        if (cancelled || fired) return
        when (k.type) {
            KeyType.CHAR -> if (k.alt != null) emit(k.label)
            KeyType.SHIFT -> tapShift()
            KeyType.MODE -> st.layer = if (st.layer == 0) 1 else 0
            KeyType.PAGE -> st.layer = if (st.layer == 1) 2 else 1
            KeyType.LANG -> {
                st.ru = !st.ru
                st.layer = 0
                host?.onLanguageChanged(st.ru)
            }
            KeyType.ENTER -> {
                host?.onEnter()
                host?.onInputDone()
            }
            else -> Unit
        }
    }

    private fun startLong(id: Long, ms: Long, action: () -> Unit) {
        jobs[id] = scope.launch {
            delay(ms)
            jobs.remove(id)
            longFired.add(id)
            popup = null
            view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            action()
        }
    }

    // ---- typing ---------------------------------------------------------------------

    private fun emit(text: String, applyShift: Boolean = true) {
        val caps = applyShift && st.shift != ShiftState.OFF && st.layer == 0
        host?.onText(if (caps) text.uppercase() else text)
        if (st.shift == ShiftState.ONCE && text.firstOrNull()?.isLetter() == true) st.shift = ShiftState.OFF
        host?.onInputDone()
    }

    private fun backspace() {
        host?.onBackspace()
        host?.onInputDone()
    }

    private fun tapShift() {
        val now = SystemClock.uptimeMillis()
        st.shift = when {
            st.shift == ShiftState.LOCK -> ShiftState.OFF
            now - lastShiftTap < 350 -> ShiftState.LOCK
            st.shift == ShiftState.ONCE -> ShiftState.OFF
            else -> ShiftState.ONCE
        }
        lastShiftTap = now
    }

    // ---- sound + haptics -------------------------------------------------------------

    private fun feedback(k: Key) {
        val s = settings()
        // Sound only when the phone is not in silent/vibrate mode.
        if (s.sound && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            val kind = when (k.type) {
                KeyType.SPACE -> ClickKind.SPACE
                KeyType.BACKSPACE -> ClickKind.DELETE
                else -> ClickKind.TAP
            }
            sounds.play(s.soundPack, kind, s.volume)
        }
        if (s.haptic) view?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
