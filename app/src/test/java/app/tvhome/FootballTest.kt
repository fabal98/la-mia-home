package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class FootballTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private val zone = ZoneId.of("Europe/Rome")
    private fun ms(s: String) = Instant.parse(s).toEpochMilli()
    private val m = Match(ms("2027-01-03T19:45:00Z"), true, "Bologna", "Juventus", "107", "111", "Serie A")

    @Test fun days() {
        assertEquals("dom 3 gen, 20:45", m.day(ms("2026-12-23T16:00:00Z"), zone))
        assertEquals("Domani, 20:45", m.day(ms("2027-01-01T23:30:00Z"), zone)) // already 2 January there
        assertEquals("Oggi, 20:45", m.day(ms("2027-01-03T08:00:00Z"), zone))
        assertEquals("In corso", m.day(ms("2027-01-03T20:30:00Z"), zone))
        assertEquals("dom 3 gen", m.copy(timeKnown = false).day(ms("2026-12-23T16:00:00Z"), zone))
    }

    @Test fun moods() {
        assertEquals(Fall.SNOW, Mood.of(73, 100).fall); assertEquals(Fall.RAIN, Mood.of(61, 90).fall)
        assertTrue(Mood.of(95, 100).storm); assertEquals(1f, Mood.of(45, 20).fog, 0f)
        assertEquals(Fall.NONE, Mood.of(3, 100).fall); assertEquals(0f, Mood.of(0, 0).cloud, 0f)
    }

    @Test fun matchDay() {
        val z = java.time.ZoneId.of("Europe/Paris"); fun at(x: String) = java.time.Instant.parse(x).toEpochMilli()
        val m = Match(at("2027-01-03T19:45:00Z"), true, "Bologna", "Juventus", "107", "111", "Serie A")
        assertNull(Fan.today(listOf(m), at("2027-01-02T22:30:00Z"), z))
        assertEquals(m, Fan.today(listOf(m), at("2027-01-02T23:30:00Z"), z)) // after midnight in Paris
        assertEquals(m, Fan.today(listOf(m), at("2027-01-03T21:00:00Z"), z))
        assertNull(Fan.today(listOf(m), at("2027-01-03T22:46:00Z"), z))
        assertEquals("tra 3 h 12 min", Football.countdown(m, m.start - 192 * 60_000)); assertEquals("tra 2 h", Football.countdown(m, m.start - 120 * 60_000))
        assertEquals("tra 1 min", Football.countdown(m, m.start - 5_000)); assertNull(Football.countdown(m, m.start)); assertNull(Football.countdown(m, m.start - 48 * 3_600_000L))
    }
}
