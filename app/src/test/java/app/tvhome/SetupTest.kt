package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class SetupTest {
    @Test fun newerVersions() {
        assertTrue(Updates.newer("0.12", "0.11")); assertTrue(Updates.newer("v0.12", "0.9")); assertTrue(Updates.newer("1.0", "0.99")); assertTrue(Updates.newer("0.12.1", "0.12"))
        assertFalse(Updates.newer("0.12", "0.12")); assertFalse(Updates.newer("0.12.0", "0.12")); assertFalse(Updates.newer("0.9", "0.12")); assertFalse(Updates.newer("", "0.12")); assertFalse(Updates.newer("nightly", "0.12"))
    }
    @Test fun answerOfGitHub() { assertEquals("0.13", Updates.parse("""{"tag_name":"v0.13","name":"x"}""")); assertEquals("", Updates.parse("{}")) }
    @Test fun townOfTheTimeZone() {
        assertEquals("Paris", Weather.townOf("Europe/Paris")); assertEquals("New York", Weather.townOf("America/New_York")); assertEquals("Buenos Aires", Weather.townOf("America/Argentina/Buenos_Aires"))
        assertNull(Weather.townOf("GMT")); assertNull(Weather.townOf("Etc/GMT+1"))
    }
    @Test fun shapeOfAKey() {
        assertTrue(Where.looksLikeKey("0".repeat(32))); assertTrue(Where.looksLikeKey("a.b-c_".repeat(30))); assertFalse(Where.looksLikeKey("hello")); assertFalse(Where.looksLikeKey("0".repeat(20) + " &x=1"))
    }
    /** The key is private: it never gets into a backup. */
    @Test fun noKeyInTheBackup() { assertFalse("keys" in Backup.STORES); assertFalse(Backup.keeps("keys", "tmdb")) }
}
