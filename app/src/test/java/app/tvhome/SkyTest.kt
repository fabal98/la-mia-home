package app.tvhome

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SkyTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private fun ms(s: String) = Instant.parse(s).toEpochMilli()
    /** Greenwich: noon height is 90 - latitude + tilt; at sunset the height is about -0.8 degrees. */
    @Test fun sun() {
        assertEquals(15.1, Sky.sunHeight(ms("2026-12-21T11:58:00Z"), 51.48, 0.0), .6)
        assertEquals(62.0, Sky.sunHeight(ms("2026-06-21T12:02:00Z"), 51.48, 0.0), .6)
        assertEquals(-62.0, Sky.sunHeight(ms("2026-12-21T23:58:00Z"), 51.48, 0.0), .8)
    }
    /** Known: total solar eclipse (new moon) 12 Aug 2026 17:37 UTC; lunar eclipse (full moon) 28 Aug 2026 04:18 UTC. */
    @Test fun moon() {
        assertEquals(0.0, Sky.moonPhase(ms("2026-08-12T17:37:00Z")).let { if (it > .5) it - 1 else it }, .03)
        assertEquals(.5, Sky.moonPhase(ms("2026-08-28T04:18:00Z")), .03)
    }
}
