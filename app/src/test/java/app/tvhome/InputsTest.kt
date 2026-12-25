package app.tvhome

import android.media.tv.TvInputManager.*
import org.junit.Assert.*
import org.junit.Test

class InputsTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private val cec = listOf(
        Port("HW1", "HDMI 1", state = INPUT_STATE_DISCONNECTED),
        Port("HW2", "HDMI 2", state = INPUT_STATE_CONNECTED),
        Port("HW2/cec", "PlayStation 5", parentId = "HW2", state = INPUT_STATE_CONNECTED),
        Port("HW3", "HDMI 3", custom = "Soundbar"),
        Port("HW5", "AV", hdmi = false, state = INPUT_STATE_CONNECTED),
    )
    @Test fun deviceReplacesItsPort() {
        val r = Inputs.rows(cec)
        assertEquals(listOf("HDMI 1", "PlayStation 5", "Soundbar", "AV"), r.map { it.title })
        assertEquals("HDMI 2", r[1].port); assertEquals("HW2/cec", r[1].id)
        assertEquals(listOf(false, true, null, null), r.map { it.connected })
    }
    @Test fun allConnectedMeansUnknown() {
        assertTrue(Inputs.rows((1..4).map { Port("HW$it", "HDMI $it", state = INPUT_STATE_CONNECTED) }).all { it.connected == null })
    }
    /** With all ports in use nothing is known about them, except where a device says its name. */
    @Test fun namedDeviceIsThereInAnyCase() {
        val all = (1..4).map { Port("HW$it", "HDMI $it", state = INPUT_STATE_CONNECTED) } + Port("HW2/cec", "PlayStation 5", parentId = "HW2", state = INPUT_STATE_CONNECTED)
        assertEquals(listOf(null, true, null, null), Inputs.rows(all).map { it.connected })
        assertEquals(false, Inputs.rows(all.dropLast(1) + Port("HW2/cec", "PlayStation 5", parentId = "HW2", state = INPUT_STATE_DISCONNECTED))[1].connected)
    }
    @Test fun consoles() {
        fun name(r: InputRow, chosen: String? = null) = Inputs.console(r, chosen)?.name
        for (n in 1..4) assertNull(name(InputRow("a", "HDMI $n", "", true)))          // nothing is guessed from the number
        assertEquals("PlayStation 5", name(InputRow("a", "PS5", "HDMI 2", true)))     // its own name wins
        assertEquals("Switch 2", name(InputRow("a", "Nintendo Switch 2", "HDMI 4", true)))
        assertNull(name(InputRow("a", "Soundbar", "HDMI 2", true)))
        assertNull(name(InputRow("a", "HDMI 3", "", true)))
        assertEquals("PlayStation 5", name(InputRow("a", "HDMI 3", "", true), "PlayStation 5"))
        assertNull(name(InputRow("a", "HDMI 2", "", true), "-"))                      // "no console here"
    }
}
