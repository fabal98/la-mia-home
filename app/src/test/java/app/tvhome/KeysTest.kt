package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class KeysTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    @Test fun swissFrench() { assertEquals("qwertz", Keys.rows(false)[0].take(6).joinToString("")); assertEquals("y", Keys.rows(false)[2][0]) }
    @Test fun rowsMatchTheirSpans() { for (m in listOf(true, false)) Keys.rows(m).forEachIndexed { i, r -> assertEquals(Keys.spans(i).size, r.size); assertEquals(Keys.COLUMNS, Keys.spans(i).sum()) } }
    @Test fun typing() {
        assertEquals("ab", Keys.type("a", "b")); assertEquals("a", Keys.type("ab", Keys.BACK)); assertEquals("a ", Keys.type("a", Keys.SPACE)); assertEquals("a ", Keys.type("a ", Keys.SPACE))
        assertEquals("", Keys.type("abc", Keys.CLEAR)); assertEquals("", Keys.type("", Keys.BACK)); assertNull(Keys.type("a", Keys.DONE))
    }
    @Test fun upAndDown() { assertEquals(0, Keys.across(2, 1, 3)); assertEquals(1, Keys.across(2, 4, 3)); assertEquals(3, Keys.across(2, 10, 3)); assertEquals(4, Keys.across(3, 1, 2)); assertEquals(7, Keys.across(0, 7, 1)) }
}
