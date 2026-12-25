package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class GlassTest {
    private fun grey(v: Int) = (255 shl 24) or (v shl 16) or (v shl 8) or v
    @Test fun blurKeepsAPlainPicture() {
        val p = IntArray(40 * 20) { grey(90) }; Glass.blur(p, 40, 20, 4)
        assertTrue(p.all { it == grey(90) })
    }
    @Test fun blurSoftensAnEdge() {
        val p = IntArray(40 * 20) { if (it % 40 < 20) grey(0) else grey(255) }; Glass.blur(p, 40, 20, 4)
        val row = (0 until 40).map { p[10 * 40 + it] and 255 }
        assertEquals(row.sorted(), row); assertEquals(0, row.first()); assertEquals(255, row.last()); assertTrue(row.zipWithNext().all { (a, b) -> b - a < 45 })
    }
    @Test fun onlyBrightPicturesStepBack() {
        assertEquals(1f, Glass.calm(60, 158, 38f), 0f)
        assertEquals(38f, 255 * Glass.calm(255, 158, 38f) * (255 - 158) / 255f, .1f)
    }
}
