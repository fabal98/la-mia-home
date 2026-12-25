package app.tvhome

import org.junit.Assert.assertEquals
import org.junit.Test

class BrakeTest {
    @Test fun leavesGoogleTvAloneWhenTheAppNeverOpens() {
        val b = Brake()
        repeat(6) { assertEquals(Brake.Way.OPEN, b.next(it * 500L)) }
        assertEquals(Brake.Way.STOP, b.next(3_500))
        assertEquals(Brake.Way.OPEN, b.next(30_000))
    }

    @Test fun manyPressesOfHomeAreNoFailure() {
        val b = Brake()
        repeat(12) { assertEquals(Brake.Way.OPEN, b.next(it * 500L)); b.arrived() }
        assertEquals("waits, but does not give up", Brake.Way.WAIT, b.next(6_500))
        assertEquals(Brake.Way.OPEN, b.next(40_000))
    }
}
