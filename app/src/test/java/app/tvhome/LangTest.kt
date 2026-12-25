package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LangTest {
    @Test fun values() {
        Lang.code = "it"; assertEquals("Apri Netflix", tr("Open %s", "Netflix")); assertEquals("Attiva", tr("On|f")); assertEquals("en only", tr("en only"))
        Lang.code = "en"; assertEquals("Open Netflix", tr("Open %s", "Netflix")); assertEquals("On", tr("On|f"))
        assertEquals("5% off", tr("%s off", "5%"))
    }
    @Test fun whichLanguage() {
        assertEquals("it", Lang.pick("", "it")); assertEquals("en", Lang.pick("", "ja")); assertEquals("en", Lang.pick("en", "it")); assertEquals("en", Lang.pick("xx", "yy"))
    }
    /** Every text in the code is there in each language with as many values, and none is left over. */
    @Test fun nothingMissing() {
        val used = HashSet<String>()
        File("src/main/java/app/tvhome").listFiles()!!.forEach { f ->
            Regex("\\btr\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).forEach { m ->
                used += m.groupValues[1].replace("\\n", "\n").replace(Regex("\\\\u([0-9A-Fa-f]{4})")) { it.groupValues[1].toInt(16).toChar().toString() }
            }
        }
        used += APPS.map { it.subtitle } + "App"
        assertEquals(Lang.NAMES.keys - "en", Lang.TEXTS.keys)
        for ((language, texts) in Lang.TEXTS) {
            assertEquals("Not translated yet, in the file of \"$language\"", emptySet<String>(), used - texts.keys)
            assertEquals("No longer used in the code, take it out of the file of \"$language\"", emptySet<String>(), texts.keys - used)
            texts.forEach { (en, it) -> assertEquals("$language: $en", en.split("%s").size, it.split("%s").size) }
        }
    }
    @Test fun lookTurnsGreysRound() {
        assertEquals(251, Look.turned(0)); assertTrue(Look.turned(255) < 25)
    }
    @Test fun teams() = assertEquals(listOf("110" to "Inter", "111" to "Juventus"), Football.parseTeams(
        """{"sports":[{"leagues":[{"teams":[{"team":{"id":"111","displayName":"Juventus"}},{"team":{"id":"110","displayName":"Internazionale"}}]}]}]}"""))
}
