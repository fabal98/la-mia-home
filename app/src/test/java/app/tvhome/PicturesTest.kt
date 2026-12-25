package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class PicturesTest {
    /** Whoever had the 3D pictures on keeps them, and an unknown word does no harm. */
    @Test fun theOldSwitchStillCounts() {
        assertEquals(Pictures.DRAWN, Pictures.of(null, false)); assertEquals(Pictures.SOLID, Pictures.of(null, true))
        assertEquals(Pictures.LOGO, Pictures.of("LOGO", true)); assertEquals(Pictures.DRAWN, Pictures.of("other", false))
    }

    @Test fun everyAppOfOursHasAWallOfItsOwn() {
        val all = APPS.map { Wall.of(it) }
        assertEquals(Wall.values().toSet(), (all + CONSOLES.mapNotNull { Wall.of(it) } + Wall.CINEMA).toSet()); assertEquals(all.size, all.distinct().size)
        // Consoles of the same maker share theirs, and where no pictures are known it stays soft light.
        for (t in CONSOLES) assertEquals(t.name, when (t.scene) { Scene.CONSOLE -> Wall.PLAYSTATION; Scene.HANDHELD -> Wall.NINTENDO; else -> null }, Wall.of(t))
        assertNull(Wall.of(Tile("Added", "", Scene.OWN, 0, 0, packages = listOf("some.app"))))
        assertTrue(Wall.NETFLIX.needsKey && Wall.TRAILERS.needsKey && !Wall.BADGES.needsKey && !Wall.FLAGS.needsKey)
    }

    /** The same picture must not come again near itself, however few there are. */
    @Test fun picturesDoNotRepeatSideBySide() {
        for (cols in 4..6) for (n in 10..40) { val s = Artwork.wallStep(n, cols, cols * 7); val at = { r: Int, c: Int -> (r * s + c) % n }
            for (r in 0..4) for (c in 0 until cols) for (dr in 0..2) for (dc in -1..1) if ((dr > 0 || dc > 0) && c + dc in 0 until cols) assertNotEquals("$n $cols", at(r, c), at(r + dr, c + dc)) }
    }

    /** Columns that pass each other in both ways must not share a picture, and a column repeats only when the first is out of sight. */
    @Test fun aMovingWallNeverShowsAPictureTwice() {
        for (w in Wall.values()) for (n in 10..40) { val g = Grid(n, w.w, w.h); val seen = kotlin.math.ceil(470 / (w.h + Grid.GAP)).toInt()
            for (row in -30..30) for (col in 0 until g.cols) {
                assertTrue(g.at(row, col) in 0 until n)
                if (g.own) { for (other in 0 until col) assertTrue((0..40).none { g.at(it, other) == g.at(row, col) }); for (d in 1 until seen) assertNotEquals("$w $n", g.at(row, col), g.at(row + d, col)) }
                else assertEquals(-1, g.direction(col))
            }
            assertEquals((0 until n).toSet(), if (g.own) (0 until g.cols).flatMap { c -> (0..n).map { g.at(it, c) } }.toSet() else (0 until n).toSet())
        }
        assertEquals((0 until 24).toList(), Grid(24, 176f, 264f).let { g -> (0..3).flatMap { r -> (0..5).map { g.at(r, it) } } })
    }

    @Test fun coversComeOnceAndLarge() {
        fun one(n: Int) = """{"artworkUrl100":"https://a/$n/100x100bb.jpg"}"""
        assertEquals("nothing explicit", emptyList<String>(), Charts.parse("""{"feed":{"results":[{"contentAdvisoryRating":"Explict","artworkUrl100":"https://a/3/100x100bb.jpg"}]}}"""))
        assertEquals(listOf("https://a/1/400x400bb.jpg", "https://a/2/400x400bb.jpg"), Charts.parse("""{"feed":{"results":[${one(1)},${one(2)},${one(1)},{}]}}"""))
    }

    @Test fun theColourOfABadge() {
        val red = (255 shl 24) or 0xC01020; val white = -1; val clear = 0
        assertEquals(red, Artwork.mainColour(IntArray(200) { if (it < 60) red else if (it < 150) white else clear }))
        assertEquals((255 shl 24) or 0x70747E, Artwork.mainColour(IntArray(200) { white }))
    }

    @Test fun picturesOfTheBlogComeInASmallSize() {
        assertEquals("https://blog.fr.playstation.com/tachyon/a.jpg?w=960", Games.sized("https://blog.fr.playstation.com/tachyon/a.jpg?fit=300%2C300")); assertEquals("https://live.staticflickr.com/a_k.jpg", Games.sized("https://live.staticflickr.com/a_k.jpg"))
    }

    @Test fun picturesOfEachPost() {
        val feed = """<rss><item><img width="9" src="https://a.b/1-scaled.jpg?fit=1"><img class="x" data-src="https://a.b/1.jpg"><img src="https://a.b/1.jpg"><img src="https://a.b/2.png"></item><item>text</item><item><img src="https://i.ytimg.com/vi/x/a.jpg"><img src="https://a.b/3.jpg"></item></rss>"""
        assertEquals(listOf(listOf("https://a.b/1-scaled.jpg?fit=1", "https://a.b/2.png"), listOf("https://a.b/3.jpg")), Games.parsePictures(feed))
    }

    @Test fun allFlagsAreKnown() { assertTrue(Flags.ALL.all(Flags::known)); assertEquals(25, Flags.ALL.distinct().size) }

    @Test fun aWallTakesMoreThanTheSearch() {
        val json = """{"results":[${(1..20).joinToString(",") { """{"id":$it,"title":"Film $it","poster_path":"/$it.jpg"}""" }}]}"""
        assertEquals(20, Films.parseTmdb(json, "movie", 20).size); assertEquals(6, Films.parseTmdb(json, "movie").size)
    }

    @Test fun letteringOnABrightPageIsDark() {
        val white = -1; val red = (255 shl 24) or (214 shl 16) or (26 shl 8) or 36
        assertTrue(Dark.ink(white) and 255 < 60); assertEquals(red, Dark.ink(red)); assertEquals(0x00FFFFFF, Dark.ink(0x00FFFFFF))
    }
}
