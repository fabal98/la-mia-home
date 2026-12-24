package app.tvhome

import org.junit.Assert.assertEquals
import org.junit.Test

class EveningTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    @Test fun followsTheClock() {
        fun at(h: Int, m: Int = 0) = Evening.level(h * 60 + m)
        assertEquals(0f, at(12), 0f); assertEquals(0f, at(20), 0f); assertEquals(.5f, at(20, 45), .01f)
        assertEquals(1f, at(21, 30), 0f); assertEquals(1f, at(3), 0f); assertEquals(.5f, at(6, 30), .01f); assertEquals(0f, at(7), 0f)
    }
    @Test fun programLine() {
        assertEquals(listOf("Netflix", "S1 E3", "27 min rimasti"), Program("a", "A", "1", "3", position = 21 * 60_000, duration = 48 * 60_000).detail("Netflix"))
        assertEquals(listOf("Crunchyroll", "S2 E8", "Nuovo episodio"), Program("b", "B", "2", "8", type = 2).detail("Crunchyroll"))
    }
}
