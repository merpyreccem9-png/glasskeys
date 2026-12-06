package app.glasskeys

import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class KeyType { CHAR, SHIFT, BACKSPACE, MODE, PAGE, LANG, SPACE, ENTER }

/** w and gapBefore are in reference pixels of a 1080-px-wide screen (scaled at draw time). */
class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val w: Float,
    val alt: String? = null,
    val gapBefore: Float? = null,
) {
    val rect = RectF()
    var pressed by mutableStateOf(false)
}

class Row(val keys: List<Key>, val top: Float, val h: Float, val gap: Float)

/**
 * Geometry measured from the Samsung keyboard on a Galaxy A34 (1080 px wide):
 * number row 96 px, other rows 116 px, vertical gap 34 px, total height 750 px.
 */
object Layouts {
    const val REF_W = 1080f
    const val REF_H = 750f

    private const val Y_DIGITS = 23f
    private const val Y_R2 = 153f
    private const val Y_R3 = 303f
    private const val Y_R4 = 453f
    private const val Y_R5 = 603f
    private const val H_DIGITS = 96f
    private const val H_ROW = 116f

    // Long press: е -> ё, ь -> ъ
    private val ruAlt = mapOf('е' to "ё", 'ь' to "ъ")

    private fun chars(s: String, w: Float, alts: Map<Char, String> = emptyMap()): List<Key> =
        s.map { Key(it.toString(), KeyType.CHAR, w, alts[it]) }

    private fun symbolsRow4(page: String, s: String): Row {
        val keys = ArrayList<Key>()
        keys += Key(page, KeyType.PAGE, 124f)
        s.forEachIndexed { i, ch ->
            keys += Key(ch.toString(), KeyType.CHAR, 81f, gapBefore = if (i == 0) 36f else null)
        }
        keys += Key("back", KeyType.BACKSPACE, 124f, gapBefore = 36f)
        return Row(keys, Y_R4, H_ROW, 24.7f)
    }

    /** layer: 0 = letters, 1 = symbols page 1, 2 = symbols page 2 */
    fun build(ru: Boolean, layer: Int): List<Row> {
        val rows = ArrayList<Row>()
        rows += Row(chars("1234567890", 87f), Y_DIGITS, H_DIGITS, 18f)

        when (layer) {
            1 -> {
                rows += Row(chars("+×÷=/_<>[]", 87f), Y_R2, H_ROW, 18f)
                rows += Row(chars("!@#₽%^&*()", 87f), Y_R3, H_ROW, 18f)
                rows += symbolsRow4("1/2", "-'\":;,?")
            }
            2 -> {
                rows += Row(chars("`~\\|{}€£¥\$", 87f), Y_R2, H_ROW, 18f)
                rows += Row(chars("°•○●□■♤♡◇♧", 87f), Y_R3, H_ROW, 18f)
                rows += symbolsRow4("2/2", "☆▪¤«»¡¿")
            }
            else -> if (ru) {
                rows += Row(chars("йцукенгшщзх", 81f, ruAlt), Y_R2, H_ROW, 14.3f)
                rows += Row(chars("фывапролджэ", 81f), Y_R3, H_ROW, 14.3f)
                rows += Row(
                    listOf(Key("shift", KeyType.SHIFT, 85f)) +
                        chars("ячсмитьбю", 81f, ruAlt) +
                        Key("back", KeyType.BACKSPACE, 85f),
                    Y_R4, H_ROW, 13.5f,
                )
            } else {
                rows += Row(chars("qwertyuiop", 87f), Y_R2, H_ROW, 18f)
                rows += Row(chars("asdfghjkl", 87f), Y_R3, H_ROW, 18f)
                rows += Row(
                    listOf(Key("shift", KeyType.SHIFT, 139.5f)) +
                        chars("zxcvbnm", 87f) +
                        Key("back", KeyType.BACKSPACE, 139.5f),
                    Y_R4, H_ROW, 18f,
                )
            }
        }

        val modeLabel = if (layer != 0) (if (ru) "АБВ" else "ABC") else "!#1"
        rows += Row(
            listOf(
                Key(modeLabel, KeyType.MODE, 128f),
                Key("lang", KeyType.LANG, 89f),
                Key(",", KeyType.CHAR, 89f, alt = "!"),
                Key(if (ru) "Русский" else "English", KeyType.SPACE, 415f),
                Key(".", KeyType.CHAR, 86f, alt = "?"),
                Key("enter", KeyType.ENTER, 141f),
            ),
            Y_R5, H_ROW, 17f,
        )
        return rows
    }
}

/** Fills Key.rect (in px) for a 1080-reference layout scaled by s. */
fun layoutRows(rows: List<Row>, s: Float) {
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
}

/** Layouts are built once per width so touch handling and drawing share the same Key objects. */
class LayoutCache(private val scale: Float) {
    private val map = HashMap<Int, List<Row>>()
    fun get(ru: Boolean, layer: Int): List<Row> =
        map.getOrPut(layer * 2 + if (ru) 1 else 0) {
            Layouts.build(ru, layer).also { layoutRows(it, scale) }
        }
}
