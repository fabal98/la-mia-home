package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class SaverTest {
    /** No picture may be seen twice at the same time, wherever the columns stand. */
    @Test fun aFullWallNeverShowsAPictureTwice() {
        for (w in Wall.values()) for (n in 10..36) { val g = Grid(n, w.w * 1.3f, w.h * 1.3f, true); val high = g.h + Grid.GAP
            assertTrue("$w covers the screen", g.left <= -44 && g.left + g.cols * (g.w + Grid.GAP) >= 1320)
            for (row in -20..20) for (col in 0 until g.cols) {
                assertTrue(g.at(row, col) in 0 until n)
                if (g.own) { for (other in 0 until col) assertTrue((0..40).none { g.at(it, other) == g.at(row, col) }); for (d in 1..(720 / high).toInt()) assertNotEquals("$w $n", g.at(row, col), g.at(row + d, col)) }
            }
        }
    }

    @Test fun themesTakeTurns() {
        val all = Theme.values().toList()
        for (t in 0 until 40) assertNotEquals(all.first { SaverWalls.order(all, t) { true }[0] in it.walls }, all.first { SaverWalls.order(all, t + 1) { true }[0] in it.walls })
        assertEquals(Wall.values().toSet(), SaverWalls.order(all, 3) { true }.toSet())
        // Without a key there are no walls of films.
        assertTrue(SaverWalls.order(all, 0) { !it.needsKey }.none { it.needsKey })
        assertEquals(emptyList<Wall>(), SaverWalls.order(listOf(Theme.FILMS), 0) { !it.needsKey })
        assertEquals(setOf(Wall.ALBUMS, Wall.SONGS), (0..3).map { SaverWalls.order(listOf(Theme.MUSIC), it) { true }[0] }.toSet())
    }

    @Test fun filmsHaveAPictureWithoutLettering() {
        val json = """{"backdrop_path":"/usual.jpg","images":{"backdrops":[{"file_path":"/english.jpg","iso_639_1":"en","width":3840},{"file_path":"/small.jpg","iso_639_1":null,"width":1280},{"file_path":"/plain.jpg","iso_639_1":null,"width":3840}],
            "logos":[{"file_path":"/drawing.svg","iso_639_1":"it"},{"file_path":"/en.png","iso_639_1":"en"},{"file_path":"/it.png","iso_639_1":"it"}]}}"""
        assertEquals("/plain.jpg" to "/it.png", SaverFilms.parse(json, "it"))
        assertEquals("/plain.jpg" to "/en.png", SaverFilms.parse(json, "de"))
        assertEquals("/usual.jpg" to null, SaverFilms.parse("""{"backdrop_path":"/usual.jpg"}""", "de"))
        assertEquals(null to null, SaverFilms.parse("""{"backdrop_path":null}""", "de"))
        assertTrue(SaverFilms.bright(IntArray(9) { 0xFFE01020.toInt() })); assertFalse(SaverFilms.bright(IntArray(9) { 0xFF101010.toInt() })); assertFalse(SaverFilms.bright(IntArray(9)))
    }

    @Test fun lightsFollowTheSun() {
        assertSame(North.NIGHT, North.tint(-30.0, true)); assertSame(North.DAWN, North.tint(2.0, true)); assertSame(North.DAY, North.tint(40.0, false)); assertSame(North.DUSK, North.tint(-3.0, false))
    }

    @Test fun aMatchDaySaysWhatCounts() {
        val at = 1_800_000_000_000L; val m = Match(at, true, "Juventus", "Milan", "111", "103", "Serie A", "7")
        fun day(score: Score?, live: Boolean = false, hidden: Boolean = false) = MatchDay(m, score, hidden, live, null, null, 0 to 0)
        assertTrue(day(null).words(at - 5_400_000L).first.contains("1 h 30 min"))
        assertEquals("2 – 1" to "63'", day(Score(2, 1, "63'", true), true).words(at + 3_600_000L))
        assertFalse(day(null, true, true).words(at + 60_000L).toString().contains("–"))
        assertEquals("", day(null).words(at + 9_000_000L).second)
        assertTrue(day(null).close(at - 3_600_000L)); assertFalse(day(null).close(at - 8 * 3_600_000L)); assertTrue(day(null).close(at + 60_000L))
    }

    /** An unknown word in a backup does no harm. */
    @Test fun clockStyles() {
        assertEquals(ClockFace.DIAL, ClockFace.of("DIAL")); assertEquals(ClockFace.THIN, ClockFace.of("other")); assertEquals(ClockFace.THIN, ClockFace.of(null))
        assertEquals(listOf(ClockFace.STACKED, ClockFace.DIAL), ClockFace.values().filter { it.drawn })
    }
}
