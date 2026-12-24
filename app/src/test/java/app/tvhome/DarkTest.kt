package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class DarkTest {
    private val white = -1; private val red = (255 shl 24) or (250 shl 16) or 20

    /** A red sign on white with a white patch in it, like the logo of YouTube, and black lettering beside it. */
    private fun sign(w: Int, h: Int) = IntArray(w * h) { i -> val x = i % w; val y = i / w
        when { x in 40..60 && y in 30..50 -> white; x in 20..80 && y in 15..65 -> red; x in 100..130 && y in 30..50 -> 255 shl 24; else -> white } }

    @Test fun whiteInsideAColourStays() {
        val out = Dark.onWhite(sign(160, 90), 160, 90)
        assertEquals(white, out[40 * 160 + 50]); assertEquals(red, out[40 * 160 + 30]); assertEquals(Dark.FACE, out[2 * 160 + 2])
        assertTrue(out[40 * 160 + 110] shr 8 and 255 > 235) // black letters turn light
        assertEquals(0, Dark.onWhite(IntArray(0), 0, 0).size)
    }
}
