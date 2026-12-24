package app.tvhome

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

/**
 * Dark or light. The pages are written with the colours of the dark look; in the light one every grey is turned round
 * here, so that no page needs to know about it. Colours that lie on pictures use Color directly and stay as they are.
 */
object Look {
    @Volatile var light = false
    /** Larger lettering, for those who sit far away. */
    @Volatile var large = false
    fun load(c: Context) { c.getSharedPreferences("home", Context.MODE_PRIVATE).let { light = it.getBoolean("light", false); large = it.getBoolean("large_text", false) } }

    /** Small texts grow by a fifth, titles less and less: they are large enough, and have to fit. */
    fun size(sp: Float) = if (!large) sp else sp * (1.2f - .2f * ((sp - 17f) / 23f).coerceIn(0f, 1f))
    /** How much a card with text has to grow with it. */
    val room get() = if (large) 1.17f else 1f

    private val COLOURS = mapOf(
        Color.rgb(92, 224, 132) to Color.rgb(16, 128, 58), Color.rgb(255, 206, 92) to Color.rgb(146, 96, 0), Color.rgb(122, 186, 255) to Color.rgb(20, 98, 190),
        Color.rgb(48, 54, 78) to Color.rgb(200, 212, 246),
    )

    /** 0 to 255, for a grey of the dark look. */
    fun turned(level: Int) = (251 - level * 233 / 255).coerceIn(0, 251)

    fun tone(c: Int): Int {
        if (!light) return c
        COLOURS[c]?.let { return it }
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c); val a = Color.alpha(c)
        if (maxOf(r, g, b) - minOf(r, g, b) > 30) return c
        val v = turned((r * 299 + g * 587 + b * 114) / 1000)
        // Half-clear lettering needs a little more strength on white than on black.
        return Color.argb(if (r == 255 && a > 110) a + (255 - a) * 2 / 5 else a, v - 3.coerceAtMost(v), v - 2.coerceAtMost(v), v + 2)
    }

    /** Dark becomes light and the other way round, but blue stays blue: for the drawn backgrounds, softer than exact opposites. Null in the dark look. */
    val filter get() = if (!light) null else ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        .54f, -.872f, -.088f, 0f, 250f,
        -.26f, -.072f, -.088f, 0f, 251f,
        -.26f, -.872f, .712f, 0f, 254f,
        0f, 0f, 0f, 1f, 0f)))
}

fun tone(r: Int, g: Int, b: Int) = Look.tone(Color.rgb(r, g, b))
fun tone(a: Int, r: Int, g: Int, b: Int) = Look.tone(Color.argb(a, r, g, b))
/** The colour of lettering: white, or nearly black in the light look. */
val INK get() = Look.tone(Color.WHITE)
