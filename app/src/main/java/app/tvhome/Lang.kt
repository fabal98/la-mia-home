package app.tvhome

import android.content.Context
import android.content.res.Resources
import java.util.Locale

/** The language of the app: the one chosen in the settings, otherwise the TV's, otherwise English. */
object Lang {
    /** Every language with its own name for itself. */
    val NAMES = linkedMapOf("en" to "English", "de" to "Deutsch", "es" to "Espa\u00F1ol", "fr" to "Fran\u00E7ais", "it" to "Italiano", "nl" to "Nederlands", "pt" to "Portugu\u00EAs")
    internal val TEXTS = mapOf("de" to GERMAN, "es" to SPANISH, "fr" to FRENCH, "it" to ITALIAN, "nl" to DUTCH, "pt" to PORTUGUESE)

    @Volatile var code = "en"
    val locale: Locale get() = if (code == "en") Locale.UK else Locale(code)
    /** As TMDB writes it. */
    val tmdb get() = if (code == "en") "en-US" else "$code-${code.uppercase()}"

    private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    /** Empty when it follows the TV. */
    fun chosen(c: Context) = store(c).getString("language", "")!!
    fun choose(c: Context, language: String) = store(c).edit().putString("language", language).apply()
    fun load(c: Context) { code = pick(chosen(c), Resources.getSystem().configuration.locales[0].language) }
    fun pick(chosen: String, tv: String) = listOf(chosen, tv).firstOrNull { it in NAMES } ?: "en"

    /** The way a language writes a date, from a pattern such as "EEEE d MMMM": Freitag, 25. Dezember; viernes, 25 de diciembre. */
    fun date(pattern: String, language: String = code): String {
        val p = if (language in listOf("de", "es", "pt") && pattern.startsWith("E") && "MMMM" in pattern) pattern.replaceFirst(" ", ", ") else pattern
        return if (language == "de") p.replace(Regex("d(?= |$)"), "d.") else if (language == "es" || language == "pt") p.replace("d MMMM", "d 'de' MMMM") else p
    }

    fun text(english: String) = TEXTS[code]?.get(english) ?: english.substringBefore("|")
}

/** A text of the app in the chosen language. The English one is the key; %s is replaced by the values. */
fun tr(english: String, vararg values: Any): String = values.fold(Lang.text(english)) { s, v -> s.replaceFirst("%s", v.toString()) }
