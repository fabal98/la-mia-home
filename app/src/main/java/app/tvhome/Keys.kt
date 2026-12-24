package app.tvhome

/** The letters of the search page's own keyboard, as on a Swiss French one (QWERTZ). */
object Keys {
    const val BACK = "\u232B"
    const val MORE = "123"
    const val LETTERS = "abc"
    val SPACE get() = tr("Space")
    val CLEAR get() = tr("Clear")
    val DONE get() = tr("Results") + "  \u25BE"
    const val COLUMNS = 11

    private val letters = listOf("qwertzuiop\u00E8", "asdfghjkl\u00E9\u00E0", "yxcvbnm\u00E7'-").map { r -> r.map(Char::toString) }
    private val signs = listOf("1234567890&", "!?.,:;/+@#%", "\u00E4\u00F6\u00FC\u00EA\u00E2\u00EE\u00F4\u00F2\u00F9\u00EC").map { r -> r.map(Char::toString) }

    /** Four rows; the last has wide keys. */
    fun rows(more: Boolean) = (if (more) signs else letters).let { listOf(it[0], it[1], it[2] + BACK, listOf(if (more) LETTERS else MORE, SPACE, CLEAR, DONE)) }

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
