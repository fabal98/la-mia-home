package app.tvhome

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The moving background: the picture glides slowly, two lights wander over it and soft dots rise.
 * Nothing is drawn anew while it moves: a few small pictures are only put in other places, which the TV's graphics chip does.
 */
class Drift(c: Context, private val pictures: List<View>) : View(c) {
    private class Dot(val x: Float, val y: Float, val size: Float, val speed: Float, val beat: Float)

    /** Colour of the lights and dots; null over photos, where only the picture glides. */
    var accent: Int? = null
        set(v) { if (v != field) { field = v; if (v != null) for (p in listOf(light, dot)) p.colorFilter = PorterDuffColorFilter(tint(v), PorterDuff.Mode.SRC_IN) } }
    var running = false
        set(v) {
            if (v == field) return
            field = v
            if (v) { born = SystemClock.uptimeMillis() - gone; visibility = VISIBLE; invalidate() }
            else { gone = SystemClock.uptimeMillis() - born; visibility = GONE; for (p in pictures) { p.scaleX = 1f; p.scaleY = 1f; p.translationX = 0f; p.translationY = 0f } }
        }

    // Where it stopped, so that it goes on from there.
    private var born = 0L
    private var gone = 0L
    private val light = Paint(Paint.FILTER_BITMAP_FLAG); private val dot = Paint(Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private val rnd = Random(4)
    private val dots = List(26) { Dot(.42f + rnd.nextFloat() * .58f, rnd.nextFloat(), 5f + rnd.nextFloat() * rnd.nextFloat() * 24f, .010f + rnd.nextFloat() * .016f, rnd.nextFloat() * 6.3f) }

    init { visibility = GONE }

    private fun tint(c: Int) = if (Look.light) Artwork.mix(c, Color.WHITE, .25f) else Artwork.mix(c, Color.WHITE, .35f)

    private fun put(canvas: Canvas, b: Bitmap, x: Float, y: Float, r: Float, p: Paint, alpha: Float) {
        p.alpha = (alpha * 255).toInt().coerceIn(0, 255); box.set(x - r, y - r, x + r, y + r); canvas.drawBitmap(b, null, box, p)
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val t = (SystemClock.uptimeMillis() - born) / 1000f; val w = width.toFloat(); val h = height.toFloat()
        // Starts exactly where the still picture was, and stays large enough to cover the page.
        val zoom = 1f + .035f * (1 - cos(t * .16f)); val x = w * .012f * sin(t * .16f); val y = h * .010f * sin(t * .11f)
        val room = (zoom - 1) / 2
        for (p in pictures) { p.scaleX = zoom; p.scaleY = zoom; p.translationX = x.coerceIn(-w * room, w * room); p.translationY = y.coerceIn(-h * room, h * room) }
        if (accent != null) {
            val come = (t / 3f).coerceAtMost(1f)
            put(canvas, SOFT, w * (.66f + .13f * sin(t * .19f)), h * (.34f + .12f * cos(t * .23f)), h * .46f, light, come * (.17f + .05f * sin(t * .5f)))
            put(canvas, SOFT, w * (.86f + .10f * cos(t * .15f)), h * (.52f + .14f * sin(t * .17f)), h * .36f, light, come * .13f)
            for (d in dots) {
                val rise = (d.y + t * d.speed) % 1f // from the apps up to the top
                val edge = (minOf(rise, 1 - rise) * 6).coerceAtMost(1f)
                put(canvas, SOFT, w * (d.x + .012f * sin(t * .4f + d.beat)), h * (.66f - .64f * rise), d.size * h / 1080f, dot, come * edge * (.42f + .28f * sin(t * .9f + d.beat)))
            }
        }
        postInvalidateDelayed(FRAME)
    }

    private companion object {
        /** Thirty pictures a second are enough for something this slow. */
        const val FRAME = 33L
        val SOFT: Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawCircle(64f, 64f, 64f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                shader = RadialGradient(64f, 64f, 64f, intArrayOf(Color.WHITE, Color.argb(150, 255, 255, 255), Color.argb(42, 255, 255, 255), Color.TRANSPARENT), floatArrayOf(0f, .3f, .65f, 1f), Shader.TileMode.CLAMP)
            })
        }
    }
}
