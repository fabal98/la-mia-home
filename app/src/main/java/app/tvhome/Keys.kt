package app.tvhome

/** The letters of the search page's own keyboard, in the order one is used to. */
object Keys {
    const val BACK = "\u232B"
    const val MORE = "123"
    const val LETTERS = "abc"
    val SPACE get() = tr("Space")
    val CLEAR get() = tr("Clear")
    val DONE get() = tr("Results") + "  \u25BE"
    const val COLUMNS = 11

    /** Three rows of 11, 11 and 10 letters, and the signs behind "123" with the accents that are missing here. */
    enum class Layout(val title: String, val rows: List<String>, val signs: List<String>) {
        QWERTY("QWERTY", listOf("qwertyuiop-", "asdfghjkl':", "zxcvbnm,.&"), listOf("1234567890\u00F1", "!?/+@#%\u00E9\u00E8\u00E0\u00E7", "\u00E4\u00F6\u00FC\u00EA\u00E2\u00EE\u00F4\u00F2\u00F9\u00EC")),
        QWERTZ("QWERTZ", listOf("qwertzuiop\u00FC", "asdfghjkl\u00F6\u00E4", "yxcvbnm\u00DF'-"), listOf("1234567890&", "!?.,:;/+@#%", "\u00E9\u00E8\u00E0\u00E7\u00EA\u00E2\u00EE\u00F4\u00F2\u00F9")),
        SWISS("QWERTZ (CH)", listOf("qwertzuiop\u00E8", "asdfghjkl\u00E9\u00E0", "yxcvbnm\u00E7'-"), listOf("1234567890&", "!?.,:;/+@#%", "\u00E4\u00F6\u00FC\u00EA\u00E2\u00EE\u00F4\u00F2\u00F9\u00EC")),
        AZERTY("AZERTY", listOf("azertyuiop'", "qsdfghjklm\u00E9", "wxcvbn\u00E8\u00E0\u00E7-"), listOf("1234567890&", "!?.,:;/+@#%", "\u00E4\u00F6\u00FC\u00EA\u00E2\u00EE\u00F4\u00F2\u00F9\u00EC"));
        /** The letters that only some of the layouts have, to tell them apart. */
        val special get() = rows.joinToString("").filter { it.isLetter() && it !in 'a'..'z' }.toList().joinToString(" ")
    }
    @Volatile var layout = Layout.QWERTY
    /** The one chosen, else the one that is usual for the language and the country of the TV. */
    fun pick(chosen: String, language: String, country: String) = Layout.values().firstOrNull { it.name == chosen }
        ?: when { country == "CH" -> Layout.SWISS; language == "de" -> Layout.QWERTZ; language == "fr" && country != "CA" -> Layout.AZERTY; else -> Layout.QWERTY }

    private fun split(l: List<String>) = l.map { r -> r.map(Char::toString) }

    /** Four rows; the last has wide keys. */
    fun rows(more: Boolean) = split(if (more) layout.signs else layout.rows).let { listOf(it[0], it[1], it[2] + BACK, listOf(if (more) LETTERS else MORE, SPACE, CLEAR, DONE)) }

    /** How many columns each key of a row covers. */
    fun spans(row: Int) = if (row < 3) List(COLUMNS) { 1 } else listOf(2, 5, 2, 2)

    /** The key of another row that lies above or below. */
    fun across(from: Int, at: Int, to: Int): Int {
        val s = spans(from); val middle = s.take(at).sum() + s[at] / 2
        var end = 0
        spans(to).forEachIndexed { i, w -> end += w; if (middle < end) return i }
        return spans(to).lastIndex
    }

    /** The text after a key; null for keys that do not write. */
    fun type(text: String, key: String): String? = when (key) {
        BACK -> text.dropLast(1)
        CLEAR -> ""
        SPACE -> if (text.isEmpty() || text.endsWith(" ")) text else "$text "
        MORE, LETTERS, DONE -> null
        else -> text + key
    }
}
