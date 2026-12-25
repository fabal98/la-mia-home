package app.tvhome

import android.media.tv.TvInputManager.INPUT_STATE_CONNECTED
import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    /** The message of an error can hold an address with a key in it, or what somebody searched for. */
    @Test fun neverTheMessage() {
        val t = Report.crash(IllegalStateException("https://example.org/?api_key=SECRET", java.io.IOException("Low Tide")))
        assertFalse(t, "SECRET" in t || "Low Tide" in t || "example" in t); assertFalse('\n' in t)
        assertTrue(t, t.startsWith("java.lang.IllegalStateException | ReportTest.neverTheMessage:")); assertTrue(t, "< because of java.io.IOException" in t)
    }
    @Test fun staysSmall() {
        val all = (1..1000).map { "line $it" }; val kept = Report.shorter(all)
        assertEquals("line 1000", kept.last()); assertTrue(kept.size <= 100)
        assertTrue(Report.shorter(List(50) { "x".repeat(2000) }).sumOf { it.length } <= 16_000)
    }
    @Test fun countsWhatSomebodyNoticed() {
        val l = listOf("2026-12-10 10:00:00  The app crashed: x", "2026-12-24 10:00:00  Started, version 0.22, 900 MB free", "2026-12-24 11:00:00  The app crashed: x", "2026-12-24 11:00:01  The app was ended: it crashed",
            "2026-12-24 12:00:00  The screen did not answer for 5 s, at y", "2026-12-24 12:00:10  It answers again, after at most 15 s")
        assertEquals(2, Report.troubles(l, "2026-12-18 00:00:00"))
    }
    @Test fun consoles() {
        fun found(title: String) = Inputs.console(Inputs.rows(listOf(Port("d/HW1", "HDMI 1", custom = title, state = INPUT_STATE_CONNECTED))).single(), null)?.name
        assertEquals("PlayStation 5", found("PS5")); assertEquals("PlayStation 4", found("PS4")); assertEquals("PlayStation 4", found("PlayStation 4")); assertEquals("PlayStation 5", found("PlayStation"))
        assertEquals("Switch 2", found("Nintendo Switch 2")); assertEquals("Switch", found("Nintendo Switch")); assertEquals("Xbox", found("XBOX Series X")); assertEquals("Steam Deck", found("Steam Deck")); assertNull(found("Soundbar"))
    }
    /** "Xbox" was only a name before 0.22. Who had chosen it now gets its tile. */
    @Test fun oldChoiceStays() {
        val r = Inputs.rows(listOf(Port("d/HW1", "HDMI 1", state = INPUT_STATE_CONNECTED))).single()
        assertEquals("Xbox", Inputs.console(r, "Xbox")?.name); assertFalse("Xbox" in Inputs.OTHERS)
        assertEquals(listOf("PlayStation 5", "PlayStation 4", "Switch 2", "Switch", "Xbox"), CONSOLES.filter { it.news }.map { it.name })
    }
}
