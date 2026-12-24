package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class KeysTest {
    @org.junit.Before fun italian() { Lang.code = "it"; Keys.layout = Keys.Layout.SWISS }
    @Test fun swissFrench() { assertEquals("qwertz", Keys.rows(false)[0].take(6).joinToString("")); assertEquals("y", Keys.rows(false)[2][0]) }
    @Test fun everyLayoutIsWhole() { for (l in Keys.Layout.values()) {
        assertEquals(l.name, listOf(11, 11, 10), l.rows.map { it.length }); assertEquals(l.name, listOf(11, 11, 10), l.signs.map { it.length })
        val all = (l.rows + l.signs).joinToString(""); assertEquals(l.name, all.length, all.toSet().size)
        assertEquals(l.name, emptySet<Char>(), (('a'..'z') + ('0'..'9') + "\u00E9\u00E8\u00E0\u00E7'-".toList()).toSet() - all.toSet())
    } }
    @Test fun usualLayout() {
        assertEquals(Keys.Layout.QWERTY, Keys.pick("", "en", "US")); assertEquals(Keys.Layout.AZERTY, Keys.pick("", "fr", "FR")); assertEquals(Keys.Layout.QWERTZ, Keys.pick("", "de", "DE"))
        assertEquals(Keys.Layout.SWISS, Keys.pick("", "fr", "CH")); assertEquals(Keys.Layout.SWISS, Keys.pick("SWISS", "en", "US")); assertEquals(Keys.Layout.QWERTY, Keys.pick("nonsense", "it", "IT"))
    }
    @Test fun rowsMatchTheirSpans() { for (l in Keys.Layout.values()) for (m in listOf(true, false)) { Keys.layout = l; Keys.rows(m).forEachIndexed { i, r -> assertEquals(Keys.spans(i).size, r.size); assertEquals(Keys.COLUMNS, Keys.spans(i).sum()) } } }
    @Test fun typing() {
        assertEquals("ab", Keys.type("a", "b")); assertEquals("a", Keys.type("ab", Keys.BACK)); assertEquals("a ", Keys.type("a", Keys.SPACE)); assertEquals("a ", Keys.type("a ", Keys.SPACE))
        assertEquals("", Keys.type("abc", Keys.CLEAR)); assertEquals("", Keys.type("", Keys.BACK)); assertNull(Keys.type("a", Keys.DONE))
    }
    @Test fun upAndDown() { assertEquals(0, Keys.across(2, 1, 3)); assertEquals(1, Keys.across(2, 4, 3)); assertEquals(3, Keys.across(2, 10, 3)); assertEquals(4, Keys.across(3, 1, 2)); assertEquals(7, Keys.across(0, 7, 1)) }
}
