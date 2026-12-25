package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class DressTest {
    private val red = (255 shl 24) or (200 shl 16) or (30 shl 8) or 40
    private val white = -1
    private val black = 255 shl 24
    /** A red square with a white one in the middle. */
    private fun icon(ground: Int = red, mark: Int = white) = IntArray(40 * 40) { val x = it % 40; val y = it / 40; if (x in 14..25 && y in 14..25) mark else ground }

    @Test fun keptAsText() {
        for (d in listOf(Dress.NONE, Dress(Front.NAME), Dress(shade = Shade.BLUE), Dress(Front.ICON_NAME, Shade.PINK, Scene.CINEMA))) assertEquals(d, Dress.of(d.text()))
    }
    @Test fun nonsenseIsLeftOut() {
        assertEquals(Dress.NONE, Dress.of(null)); assertEquals(Dress.NONE, Dress.of("")); assertEquals(Dress.NONE, Dress.of("a,b,c,d"))
        assertEquals(Dress(shade = Shade.RED), Dress.of("NEWER,RED,NEWER"))
        assertEquals("only what is offered", Dress.NONE, Dress.of("AUTO,,CONSOLE"))
    }
    @Test fun backgroundOfOneApp() {
        // Nothing chosen: as for all apps. Only an added app has no drawing, so its icon takes the place.
        assertEquals(Pictures.DRAWN, Dress.NONE.style(Scene.CINEMA, Pictures.DRAWN, true)); assertEquals(Pictures.FILMS, Dress.NONE.style(Scene.OWN, Pictures.FILMS, false))
        assertEquals(Pictures.LOGO, Dress.NONE.style(Scene.OWN, Pictures.DRAWN, false)); assertEquals(Pictures.LOGO, Dress.NONE.style(Scene.OWN, Pictures.SOLID, false))
        // Chosen: it is seen, whatever the others show.
        for (all in Pictures.values()) {
            assertEquals(Pictures.LIGHT, Dress(scene = Scene.LIGHT).style(Scene.LIGHT, all, false)); assertEquals(Pictures.LOGO, Dress(scene = Scene.OWN).style(Scene.OWN, all, false))
            assertTrue(Dress(scene = Scene.CINEMA).style(Scene.CINEMA, all, false) in listOf(Pictures.DRAWN, Pictures.SOLID))
        }
        assertEquals(Pictures.FILMS, Dress(scene = Scene.CINEMA).style(Scene.CINEMA, Pictures.FILMS, true))
    }
    @Test fun dressedIsTheSameApp() {
        val t = APPS[0]; val d = t.dressed(Dress(Front.NAME, Shade.GREEN, Scene.FOOTBALL))
        assertTrue(t.same(d)); assertEquals(Shade.GREEN.colour, d.accent); assertEquals(Scene.FOOTBALL, d.scene); assertEquals(t.logo, d.logo); assertSame(t, t.dressed(Dress.NONE))
        assertEquals(Wall.NETFLIX, Wall.of(t)); assertEquals(Wall.BADGES, Wall.of(d))
        assertEquals("a colour alone keeps the wall", Wall.NETFLIX, Wall.of(t.dressed(Dress(shade = Shade.GREEN))))
    }
    @Test fun everyBackgroundHasItsOwnWall() {
        val walls = Dress.SCENES.mapNotNull { Wall.of(APPS[0].dressed(Dress(scene = it))) }; assertEquals("no two show the same", walls.size, walls.distinct().size)
        assertEquals(Wall.CINEMA, Wall.of(APPS[0].dressed(Dress(scene = Scene.CINEMA))))
    }
    @Test fun ownPictures() {
        val both = Dress(Front.OWN, null, Scene.PHOTO, "t12x34", "p5x6")
        assertEquals(both, Dress.of(both.text())); assertEquals("as versions before 0.24 wrote it", Dress(Front.NAME, Shade.RED, Scene.PLAY), Dress.of("NAME,RED,PLAY"))
        assertEquals("a picture that is not there", Dress(scene = Scene.PHOTO, page = "p5x6"), both.only { it != "t12x34" }); assertEquals(Dress.NONE, both.only { false })
        // A file name from a backup may never lead out of the folder.
        for (bad in listOf("../home", "t1", "x1x2", "t1x2/../a", "")) assertEquals(bad, Dress.NONE, Dress.of("OWN,,PHOTO,$bad,$bad"))
        assertEquals("another choice lets go of the picture", Dress.NONE, both.with(Front.AUTO).with(null as Scene?)); assertNull(Wall.of(APPS[0].dressed(both)))
    }
    @Test fun inTheBackup() = assertTrue(Backup.keeps("home", "look:com.netflix.ninja"))

    @Test fun groundOfAnIcon() {
        assertEquals(red, Cut.plain(icon(), 40, 40))
        val round = icon().also { p -> for (i in p.indices) { val x = i % 40 - 20; val y = i / 40 - 20; if (x * x + y * y > 400) p[i] = 0 } }
        assertEquals("a round icon has no square", 0, Cut.plain(round, 40, 40)); assertFalse(Cut.square(round, 40, 40))
        val photo = IntArray(1600) { (255 shl 24) or ((it % 40 * 6) shl 16) or (it / 40 * 6) }
        assertEquals(0, Cut.plain(photo, 40, 40)); assertTrue(Cut.square(photo, 40, 40))
    }
    @Test fun takenOffItsGround() {
        val cut = Cut.without(icon(), 40, red)
        assertEquals(0, cut[0]); assertEquals(white, cut[20 * 40 + 20]); assertEquals(144 / 1600f, Cut.filled(cut), .001f)
        // Half white, half red at the edge: white, and half see-through.
        val soft = icon().also { it[20 * 40 + 13] = (255 shl 24) or (227 shl 16) or (142 shl 8) or 147 }
        val c = Cut.without(soft, 40, red)[20 * 40 + 13]; assertEquals(127f, (c ushr 24).toFloat(), 4f); assertTrue((c shr 8 and 255) > 245 && (c and 255) > 245)
    }
    @Test fun canBeSeen() {
        val mark = Cut.without(icon(white, black), 40, white)
        assertTrue(Cut.lost(mark, Dark.FACE)); assertFalse(Cut.lost(Cut.turned(mark, Dark.FACE), Dark.FACE)); assertFalse(Cut.lost(mark, white))
        for (s in Shade.values()) assertFalse(s.name, Cut.lost(intArrayOf(Cut.lettering(s.colour)), s.colour))
        assertEquals(red, Cut.readable(red, white)); assertNotEquals(Dark.FACE, Cut.readable(Dark.FACE, Dark.FACE))
    }
}
