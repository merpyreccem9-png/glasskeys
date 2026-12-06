package app.glasskeys

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private val Bg = Color(0xFF0E1014)
private val Card = Color(0xFF171A21)
private val Sel = Color(0xFF2E4A6B)
private val Unsel = Color(0xFF1F232C)
private val Muted = Color(0xFF9AA3AE)

class SetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF6C9CD2),
                    background = Bg,
                    surface = Card,
                    onBackground = Color.White,
                    onSurface = Color.White,
                ),
            ) {
                SettingsScreen()
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf(SettingsStore.load(ctx)) }
    fun update(n: KbSettings) {
        s = n
        SettingsStore.save(ctx, n)
    }

    val st = remember { KbState() }
    val scope = rememberCoroutineScope()
    val controller = remember { KeyboardController(ctx, st, null, scope) { s } }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    // Re-check "enabled / selected" every time the screen comes back.
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val enabled = tick >= 0 && imm.enabledInputMethodList.any { it.packageName == ctx.packageName }
    val selected = tick >= 0 &&
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: "")
            .startsWith(ctx.packageName)

    Column(
        Modifier
            .fillMaxWidth()
            .background(Bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("GlassKeys", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)

        // Live preview over a colourful backdrop so the glass is visible.
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(listOf(Color(0xFF4B2C7A), Color(0xFF1E5A8A), Color(0xFF8A3E6B))),
                ),
        ) {
            Column {
                Spacer(Modifier.height(90.dp))
                KeyboardRoot(st, s, controller)
            }
        }

        Section("Подключение") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
                    Text(if (enabled) "Включена ✓" else "1. Включить")
                }
                Button(onClick = { imm.showInputMethodPicker() }) {
                    Text(if (selected) "Выбрана ✓" else "2. Выбрать")
                }
            }
        }

        Section("Тема") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in Theme.entries) {
                    Pill(s.theme == t, { update(s.copy(theme = t)) }) { Label(t.title) }
                }
            }
        }

        Section("Шрифт") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in FontChoice.entries) {
                    Pill(s.font == f, { update(s.copy(font = f)) }) {
                        val fam = rememberKbFont(f, s.weight)
                        Column {
                            BasicText("Aa Яя 123", style = TextStyle(color = Color.White, fontSize = 20.sp, fontFamily = fam, fontWeight = FontWeight(s.weight)))
                            Label(f.title, small = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((w, name) in listOf(400 to "Обычный", 500 to "Средний", 600 to "Полужирный", 700 to "Жирный")) {
                    Pill(s.weight == w, { update(s.copy(weight = w)) }) { Label(name) }
                }
            }
        }

        Section("Поведение") {
            SwitchRow("Звук нажатий", "Не звучит, если телефон на беззвучном", s.sound) { update(s.copy(sound = it)) }
            if (s.sound) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in SoundPack.entries) {
                        Pill(s.soundPack == p, { update(s.copy(soundPack = p)) }) { Label(p.title) }
                    }
                }
                Slider(value = s.volume, onValueChange = { update(s.copy(volume = it)) }, valueRange = 0.1f..1f)
            }
            SwitchRow("Вибрация", null, s.haptic) { update(s.copy(haptic = it)) }
            SwitchRow("Заглавная в начале предложения", "По умолчанию выключено: пишет с маленькой", s.autoCaps) { update(s.copy(autoCaps = it)) }
            SwitchRow("Размытие фона (экспериментально)", "На некоторых телефонах даёт резкий край сверху", s.blur) { update(s.copy(blur = it)) }
        }

        Section("Проверка") {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                placeholder = { Text("Нажми и пиши настоящей клавиатурой") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Стрелка вниз справа от клавиатуры это системная кнопка Samsung. Её можно отключить: Настройки → Дисплей → Панель навигации.",
                color = Muted,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        content()
    }
}

@Composable
private fun Pill(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Sel else Unsel)
            .border(1.dp, if (selected) Color(0xFF6C9CD2) else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) { content() }
}

@Composable
private fun Label(text: String, small: Boolean = false) {
    Text(text, fontSize = if (small) 11.sp else 14.sp, color = if (small) Muted else Color.White)
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = Color.White)
            if (sub != null) Text(sub, fontSize = 12.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
