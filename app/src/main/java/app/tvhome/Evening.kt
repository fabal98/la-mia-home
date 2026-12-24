package app.tvhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.view.View

/** Warmer and dimmer in the evening: comes within an hour and a half, and goes in the last hour. */
object Evening {
    private const val DAY = 24 * 60
    /** All in minutes of the day. */
    fun level(minute: Int, from: Int = 20 * 60, to: Int = 7 * 60): Float {
        val long = (to - from + DAY) % DAY; val gone = (minute - from + DAY) % DAY
        return if (gone >= long) 0f else minOf(1f, gone / 90f, (long - gone) / 60f)
    }
}

/** Lies on top of everything and tints what is below it. */
class EveningLayer(c: Context) : View(c) {
    var level = 0f
        set(v) { if (v != field) { field = v; visibility = if (v > 0f) VISIBLE else GONE; invalidate() } }
    init { visibility = GONE }
    override fun onDraw(canvas: Canvas) {
        fun part(full: Int) = (255 - (255 - full) * level).toInt()
        canvas.drawColor(Color.rgb(part(226), part(203), part(176)), PorterDuff.Mode.MULTIPLY)
    }
}
