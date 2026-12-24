package app.tvhome

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LandscapeTest {
    /** Every hour in every weather needs its two pictures in the app. */
    @Test fun everyLandscapeHasItsPictures() {
        val folder = File("src/main/assets/landscapes")
        for (place in Place.values()) for (sun in listOf(-40.0, -7.0, 0.0, 12.0, 50.0)) for (code in listOf(0, 3, 45, 61, 73, 95)) for (cover in listOf(0, 50, 100)) {
            val name = Landscape.file(place, sun, Mood.of(code, cover))
            for (layer in listOf("sky", "land")) assertTrue(name, File(folder, "${name}_$layer.webp").isFile)
        }
        assertTrue(File(folder, "north_lights.webp").isFile)
    }
}
