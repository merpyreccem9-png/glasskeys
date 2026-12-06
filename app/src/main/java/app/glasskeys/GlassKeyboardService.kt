package app.glasskeys

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color as AColor
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class GlassKeyboardService :
    InputMethodService(),
    KeyboardHost,
    LifecycleOwner,
    SavedStateRegistryOwner {

    private val registry = LifecycleRegistry(this)
    private val ssc = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry

    private val state = KbState()
    private var settings by mutableStateOf(KbSettings())
    private lateinit var prefs: SharedPreferences
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        settings = SettingsStore.load(this)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var controller: KeyboardController

    override fun onCreate() {
        super.onCreate()
        ssc.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        registry.currentState = Lifecycle.State.RESUMED
        prefs = getSharedPreferences(SettingsStore.PREFS, Context.MODE_PRIVATE)
        settings = SettingsStore.load(this)
        state.ru = prefs.getBoolean("ru", true)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        controller = KeyboardController(this, state, this, scope) { settings }
    }

    override fun onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        controller.release()
        scope.cancel()
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        configureWindow()
        val decor = window.window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        val cv = ComposeView(this)
        cv.setContent { KeyboardRoot(state, settings, controller) }
        controller.view = cv
        return cv
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    /** The soft fade above the keys must not push the app up: let the app extend under it. */
    override fun onComputeInsets(outInsets: InputMethodService.Insets) {
        super.onComputeInsets(outInsets)
        val fade = (FADE_DP * resources.displayMetrics.density).toInt()
        outInsets.contentTopInsets += fade
        outInsets.visibleTopInsets += fade
    }

    private fun configureWindow() {
        val w = window?.window ?: return
        WindowCompat.setDecorFitsSystemWindows(w, false)
        w.navigationBarColor = AColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        w.setBackgroundDrawable(ColorDrawable(AColor.TRANSPARENT))
    }

    override fun onWindowShown() {
        super.onWindowShown()
        configureWindow()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                window?.window?.setBackgroundBlurRadius(if (settings.blur) 90 else 0)
            } catch (_: Throwable) {
                // Optional: not every device allows blur behind the keyboard.
            }
        }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        controller.cancelAll()
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION

        state.layer = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) 1 else 0

        val latinOnly = cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
            )
        state.ru = if (latinOnly) false else prefs.getBoolean("ru", true)

        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        state.action = if (noEnterAction) {
            ActionKind.RETURN
        } else {
            when (action) {
                EditorInfo.IME_ACTION_SEND -> ActionKind.SEND
                EditorInfo.IME_ACTION_SEARCH -> ActionKind.SEARCH
                EditorInfo.IME_ACTION_GO -> ActionKind.GO
                EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_PREVIOUS -> ActionKind.NEXT
                EditorInfo.IME_ACTION_DONE -> ActionKind.DONE
                else -> ActionKind.RETURN
            }
        }

        // Lowercase by default; capital letters only if the user turns auto-caps on.
        if (state.shift != ShiftState.LOCK) state.shift = ShiftState.OFF
        updateAutoShift()
    }

    // ---- KeyboardHost -------------------------------------------------------------

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    override fun onBackspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    override fun onEnter() {
        val info = currentInputEditorInfo
        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val hasAction = action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        if (!noEnterAction && hasAction) {
            currentInputConnection?.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    override fun onInputDone() {
        updateAutoShift()
    }

    override fun onLanguagePicker() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    override fun onLanguageChanged(ru: Boolean) {
        prefs.edit().putBoolean("ru", ru).apply()
    }

    private fun updateAutoShift() {
        if (!settings.autoCaps) return
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return
        val isText = (info.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT
        val caps = if (isText) ic.getCursorCapsMode(info.inputType) else 0
        state.setAutoShift(caps != 0)
    }
}
