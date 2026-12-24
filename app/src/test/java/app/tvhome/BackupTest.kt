package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val home = mapOf("light" to true, "saver_minutes" to 5, "order" to "a,b", "size" to 1.5f, "since" to 7_000_000_000L, "hidden" to setOf("x", "y"))

    @Test fun comesBackAsItWas() {
        val back = Backup.read(Backup.write(mapOf("home" to home, "football" to mapOf("team" to "111"), "weather" to mapOf("place" to "Paris", "latitude" to "48.85"))))!!
        assertEquals(home, back["home"]); assertEquals(mapOf("team" to "111"), back["football"]); assertEquals("Paris", back["weather"]!!["place"])
    }

    @Test fun onlySettings() {
        val text = Backup.write(mapOf("home" to mapOf("recent" to "secret film", "asked" to true, "demo_sun" to 1f), "football" to mapOf("list 111" to "x"), "weather" to mapOf("days" to "x"), "photos" to mapOf("last" to "x")))
        listOf("secret", "asked", "demo", "list", "days", "last").forEach { assertFalse(it, it in text) }
    }

    @Test fun refusesOtherFiles() {
        listOf("", "x", "{}", "[]", """{"la-mia-home":99,"settings":{}}""", """{"la-mia-home":1}""").forEach { assertNull(it, Backup.read(it)) }
    }

    @Test fun skipsWhatMakesNoSense() {
        val back = Backup.read("""{"la-mia-home":1,"settings":{"home":{"light":["yes","maybe"],"twelve":["yes",true],"x":["odd",1],"y":5,"asked":["yes",true]},"other":{"a":["int",1]}}}""")!!
        assertEquals(mapOf("home" to mapOf("twelve" to true)), back)
    }
}
