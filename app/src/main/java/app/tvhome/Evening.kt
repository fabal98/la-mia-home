package app.tvhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.view.View

/** Warmer and dimmer in the evening: fades in from 20:00 to 21:30 and out from 6:00 to 7:00. */
object Evening {
    fun level(minute: Int): Float = when (minute) {
        in 0 until 360 -> 1f
        in 360 until 420 -> 1f - (minute - 360) / 60f
        in 1200 until 1290 -> (minute - 1200) / 90f
        in 1290..1440 -> 1f
        else -> 0f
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
