package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import kotlin.random.Random

class BackgroundTest {
    private fun pool() = Executors.newFixedThreadPool(3)

    @Test fun answersKeepTheirOrder() {
        assertEquals(listOf(10, 20, 30, 40, 50), listOf(1, 2, 3, 4, 5).atOnce(pool()) { Thread.sleep(60L - it * 10); it * 10 })
        assertEquals(emptyList<Int>(), emptyList<Int>().atOnce(pool()) { it })
    }

    @Test fun aFaultIsPassedOn() {
        assertThrows(java.io.IOException::class.java) { listOf(1, 2).atOnce(pool()) { if (it == 2) throw java.io.IOException() else it } }
    }

    @Test fun nothingWhenThePageIsGone() {
        Thread.currentThread().interrupt()
        assertEquals(emptyList<Int>(), listOf(1, 2).atOnce(pool()) { Thread.sleep(500); it })
        assertTrue(Thread.interrupted())
    }

    /** The quick way gives the same picture as the plain sum for each colour. */
    @Test fun grainIsTheSameAsBefore() {
        val rnd = Random(3); val noise = IntArray(4096) { rnd.nextInt(-1, 2) }
        val row = IntArray(20_000) { val e = intArrayOf(0, 1, 254, 255, rnd.nextInt(256)); (255 shl 24) or (e[rnd.nextInt(5)] shl 16) or (e[rnd.nextInt(5)] shl 8) or e[rnd.nextInt(5)] }
        fun part(c: Int, n: Int) = ((c and 255) + n).coerceIn(0, 255)
        val wanted = IntArray(row.size) { val n = noise[(it + 77) and 4095]; val p = row[it]; (255 shl 24) or (part(p shr 16, n) shl 16) or (part(p shr 8, n) shl 8) or part(p, n) }
        Artwork.speckle(row, noise, 77)
        assertArrayEquals(wanted, row)
    }
}
