package app.tvhome

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FixesTest {
    @Before fun english() { Lang.code = "en" }

    /** The same number is somebody else in another sport. */
    @Test fun onlyWhoIsFollowedHere() {
        val all = listOf(Follow("soccer/ita.1", "111", "Juventus"), Follow("basketball/nba", "2", "Celtics"), Follow("rugby/270559", "9", "Toulouse"), Follow.league(Leagues.of("racing/f1")!!))
        assertEquals(setOf("111"), Following.within(all, "soccer/uefa.champions")); assertEquals(setOf("2"), Following.within(all, "basketball/nba"))
        assertEquals(setOf("9"), Following.within(all, "rugby/271937")); assertEquals(emptySet<String>(), Following.within(all, "hockey/nhl")); assertEquals(emptySet<String>(), Following.within(all, "racing/f1"))
    }
    private fun table(name: String, vararg ids: String) = Table(name, ids.mapIndexed { i, id -> Line(i + 1, id, id, "0") })
    @Test fun theTableOfTheOwnTeam() {
        val all = listOf(table("East", "1", "2"), table("West", "3", "4"))
        assertEquals("West", MatchInfo.table(all, "1", "3", setOf("3"))!!.name); assertEquals("East", MatchInfo.table(all, "1", "3", setOf("1", "3"))!!.name)
        assertEquals("West", MatchInfo.table(all, "3", "1", emptySet())!!.name); assertEquals("East", MatchInfo.table(all, "8", "2", emptySet())!!.name); assertNull(MatchInfo.table(all, "8", "9", emptySet()))
    }
    @Test fun aGapIsWhereLinesAreMissing() {
        val full = (1..20).map { Standing(it, "T$it", "$it", 0, "") }; val part = MatchInfo.part(full, "2", "18", 8)
        assertEquals(1, part.indices.count { MatchInfo.gap(full, part, it) }); assertEquals(0, MatchInfo.part(full, "4", "6", 8).let { p -> p.indices.count { MatchInfo.gap(full, p, it) } })
        val tied = listOf(1, 1, 3).mapIndexed { i, r -> Standing(r, "T$i", "$i", 0, "") }; assertFalse(MatchInfo.gap(tied, tied, 2))
    }
    @Test fun theVeryTitleComesFirst() =
        assertEquals(listOf("Dune", "Dune: Part Two", "The Dunes"), Search.exactFirst(listOf("Dune: Part Two", "The Dunes", "Dune"), " dune ") { it })
    @Test fun eveningHours() {
        fun at(h: Int, m: Int = 0) = Evening.level(h * 60 + m, 22 * 60, 5 * 60)
        assertEquals(0f, at(21, 59), 0f); assertEquals(.5f, at(22, 45), .01f); assertEquals(1f, at(0, 30), 0f); assertEquals(.5f, at(4, 30), .01f); assertEquals(0f, at(5), 0f); assertEquals(0f, at(12), 0f)
    }
    @Test fun outOfTheRowUntilWatchedAgain() {
        val p = Program("a.b", "Sintel | Film", seen = 5); val gone = WatchNext.hide(emptySet(), p, true)
        assertTrue(WatchNext.hidden(p, gone)); assertFalse(WatchNext.hidden(p.copy(seen = 6), gone)); assertFalse(WatchNext.hidden(p.copy(title = "Sintel"), gone)); assertFalse(WatchNext.hidden(p, WatchNext.hide(gone, p, false)))
        assertFalse(Backup.keeps("home", "watch_hidden")); assertTrue(Backup.keeps("home", "evening_from"))
    }
    @Test fun lettersThatTellTheKeyboardsApart() {
        assertEquals("", Keys.Layout.QWERTY.special); assertEquals("ü ö ä ß", Keys.Layout.QWERTZ.special); assertEquals("è é à ç", Keys.Layout.SWISS.special)
    }
    @Test fun ownNamesAreNoConsoles() {
        val r = InputRow("x", "HDMI 2", "", true)
        for (name in Inputs.OTHERS + Inputs.ELSE) assertNull(name, Inputs.console(r, name)); assertEquals(Inputs.OTHERS.size, Inputs.OTHERS.map(Inputs::other).toSet().size)
    }
}
