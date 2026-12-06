package app.glasskeys

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ShiftState { OFF, ONCE, LOCK }

enum class ActionKind { RETURN, SEND, SEARCH, GO, NEXT, DONE }

enum class Theme(val title: String) {
    GLASS("Стекло"),
    BLACK_GLASS("Чёрное стекло"),
    BLACK("Чёрная"),
    GRAY("Серая"),
}

enum class SoundPack(val title: String) {
    IOS("Тик (как на iPhone)"),
    SOFT("Мягкий"),
    MECH("Механический"),
}

enum class FontChoice(val title: String, val asset: String) {
    INTER("Inter (как на iPhone)", "fonts/inter.ttf"),
    MANROPE("Manrope", "fonts/manrope.ttf"),
    ONEST("Onest", "fonts/onest.ttf"),
    MONTSERRAT("Montserrat", "fonts/montserrat.ttf"),
    RUBIK("Rubik", "fonts/rubik.ttf"),
    NUNITO("Nunito", "fonts/nunito.ttf"),
}

data class KbSettings(
    val theme: Theme = Theme.GLASS,
    val font: FontChoice = FontChoice.INTER,
    val weight: Int = 500,
    val sound: Boolean = true,
    val volume: Float = 0.6f,
    val soundPack: SoundPack = SoundPack.IOS,
    val haptic: Boolean = true,
    val autoCaps: Boolean = false,
    val blur: Boolean = false,
)

object SettingsStore {
    const val PREFS = "glasskeys"

    fun load(ctx: Context): KbSettings {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = KbSettings()
        return KbSettings(
            theme = runCatching { Theme.valueOf(p.getString("theme", "") ?: "") }.getOrDefault(d.theme),
            font = runCatching { FontChoice.valueOf(p.getString("font", "") ?: "") }.getOrDefault(d.font),
            weight = p.getInt("weight", d.weight),
            sound = p.getBoolean("sound", d.sound),
            volume = p.getFloat("volume", d.volume),
            soundPack = runCatching { SoundPack.valueOf(p.getString("soundPack", "") ?: "") }.getOrDefault(d.soundPack),
            haptic = p.getBoolean("haptic", d.haptic),
            autoCaps = p.getBoolean("autoCaps", d.autoCaps),
            blur = p.getBoolean("blur", d.blur),
        )
    }

    fun save(ctx: Context, s: KbSettings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("theme", s.theme.name)
            .putString("font", s.font.name)
            .putInt("weight", s.weight)
            .putBoolean("sound", s.sound)
            .putFloat("volume", s.volume)
            .putString("soundPack", s.soundPack.name)
            .putBoolean("haptic", s.haptic)
            .putBoolean("autoCaps", s.autoCaps)
            .putBoolean("blur", s.blur)
            .apply()
    }
}

/** Observable keyboard state shared between the service/controller and the Compose UI. */
class KbState {
    var ru by mutableStateOf(true)
    var layer by mutableStateOf(0) // 0 letters, 1 symbols 1/2, 2 symbols 2/2
    var shift by mutableStateOf(ShiftState.OFF)
    var action by mutableStateOf(ActionKind.RETURN)

    fun setAutoShift(on: Boolean) {
        if (shift == ShiftState.LOCK) return
        shift = if (on) ShiftState.ONCE else ShiftState.OFF
    }
}
