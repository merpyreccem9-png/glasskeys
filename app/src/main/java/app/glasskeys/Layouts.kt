package app.glasskeys

import android.graphics.RectF

enum class KeyType { CHAR, SHIFT, BACKSPACE, MODE, LANG, SPACE, ENTER }

class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val alt: String? = null,
) {
    val rect = RectF()
}

object Layouts {
    // Long press: е -> ё, ь -> ъ
    private val ruAlt = mapOf('е' to "ё", 'ь' to "ъ")

    private fun chars(s: String, alts: Map<Char, String> = emptyMap()): List<Key> =
        s.map { Key(it.toString(), alt = alts[it]) }

    /** Returns the rows and the total width (in key units) of the widest row. */
    fun build(ru: Boolean, symbols: Boolean): Pair<List<List<Key>>, Float> {
        val width: Float
        val top: List<List<Key>>
        if (symbols) {
            width = 10f
            top = listOf(
                chars("1234567890"),
                chars("-/:;()₸&@\""),
                chars("#+='\$€?!") + Key("⌫", KeyType.BACKSPACE, 2f),
            )
        } else if (ru) {
            width = 11f
            top = listOf(
                chars("йцукенгшщзх", ruAlt),
                chars("фывапролджэ"),
                listOf(Key("⇧", KeyType.SHIFT, 1f)) +
                    chars("ячсмитьбю", ruAlt) +
                    Key("⌫", KeyType.BACKSPACE, 1f),
            )
        } else {
            width = 10f
            top = listOf(
                chars("qwertyuiop"),
                chars("asdfghjkl"),
                listOf(Key("⇧", KeyType.SHIFT, 1.5f)) +
                    chars("zxcvbnm") +
                    Key("⌫", KeyType.BACKSPACE, 1.5f),
            )
        }

        val modeLabel = if (symbols) (if (ru) "абв" else "ABC") else "123"
        val bottom = listOf(
            Key(modeLabel, KeyType.MODE, 1.5f),
            Key("lang", KeyType.LANG, 1.2f),
            Key(",", KeyType.CHAR, 1f, alt = "!"),
            Key(if (ru) "Русский" else "English", KeyType.SPACE, width - 6.3f),
            Key(".", KeyType.CHAR, 1f, alt = "?"),
            Key("enter", KeyType.ENTER, 1.6f),
        )
        return Pair(top + listOf(bottom), width)
    }
}
