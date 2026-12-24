package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    @Test fun ignoresCapitalsAccentsAndSpaces() {
        assertTrue(Search.matches("YouTube", "you tube"))
        assertTrue(Search.matches("La città sommersa", "CITTA"))
        assertTrue(Search.matches("Disney+", "disney"))
        assertFalse(Search.matches("Netflix", "dazn"))
    }
    @Test fun emptyWordsFindNothing() = assertFalse(Search.matches("Netflix", "  "))
}
