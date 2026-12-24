package app.tvhome

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/** What the screensaver says about sport: two badges, or none for a race. */
class SportLine(val home: Bitmap?, val guest: Bitmap?, val name: String, val state: String, val live: Boolean)

/** How the clock looks on the screensaver. */
enum class ClockStyle { LARGE, SMALL, NONE }

/**
 * What every picture of the screensaver has in common: the clock, the next days, rain and snow, and the slow glide.
 * Units are those of a 1280 x 720 screen. veiled is how much shadow the lettering needs, from 0 to 1.
 */
abstract class SaverView(c: Context, private val font: Typeface, private val veiled: Float, protected val mood: Mood) : View(c) {
    var time = ""
    var date = ""
    var shift = 0f
    var forecast: Bitmap? = null
    var sport: SportLine? = null
    /** Where the clock stands so high that there is no room above it. */
    private var lowGame = false
    var style = ClockStyle.LARGE
    /** How long this picture stays, in seconds. */
    var span = 80f

    private val born = SystemClock.uptimeMillis()
    protected val pic = Paint(Paint.FILTER_BITMAP_FLAG)
    protected val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val box = RectF()

    private fun writer(size: Float, weight: Int, side: Paint.Align = Paint.Align.CENTER) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font; fontVariationSettings = "'wght' $weight"; textSize = size; color = Color.WHITE; textAlign = side
        setShadowLayer(max(4f, size * .16f), 0f, 2f, Color.argb(70 + (60 * veiled).toInt(), 0, 0, 0))
    }
    private val big = writer(236f, 170).apply { letterSpacing = -.035f }
    private val small = writer(25f, 450).apply { letterSpacing = .01f }
    private val corner = writer(92f, 250, Paint.Align.LEFT).apply { letterSpacing = -.03f }
    private val cornerDate = writer(21f, 480, Paint.Align.LEFT)

    /** t: seconds since the picture came; glide: from +1 to -1 while it is shown. */
    protected abstract fun picture(canvas: Canvas, t: Float, glide: Float)

    final override fun onDraw(canvas: Canvas) {
        val t = (SystemClock.uptimeMillis() - born) / 1000f
        canvas.save(); canvas.scale(width / W, height / H)
        picture(canvas, t, 1f - (t / (span / 2 + 5)).coerceAtMost(2f))
        fall(canvas, t)
        if (style == ClockStyle.LARGE && lowGame) game(canvas, W / 2 + shift, if (forecast == null) 674f else H - Forecast.H * 1.2f - 34, true)
        if (style != ClockStyle.LARGE) game(canvas, 56f + shift, if (style == ClockStyle.SMALL) 540f else 674f, false)
        if (style == ClockStyle.SMALL) { canvas.drawText(time, 52f + shift, 640f, corner); canvas.drawText(date, 56f + shift, 674f, cornerDate) }
        forecast?.let { b ->
            pic.alpha = 235; val k = if (style == ClockStyle.LARGE) 1.2f else .92f
            val x = if (style == ClockStyle.LARGE) W / 2 + shift - Forecast.W * k / 2 else W - 24 + shift - Forecast.W * k
            box.set(x, H - Forecast.H * k - 12, x + Forecast.W * k, H - 12); canvas.drawBitmap(b, null, box, pic)
        }
        canvas.restore()
        postInvalidateOnAnimation()
    }

    /** One line of sport. Its middle is at x, or its beginning when there is a small clock. */
    private fun game(canvas: Canvas, x: Float, y: Float, middle: Boolean) {
        val s = sport ?: return; val pen = if (middle) small else cornerDate
        val side = pen.textAlign; pen.textAlign = Paint.Align.LEFT
        val badge = pen.textSize * 1.35f; val gap = pen.textSize * .45f; val state = (if (s.live) "●  " else "") + s.state
        val name = pen.measureText(s.name); val wide = (if (s.home == null) 0f else badge + gap) + name + (if (s.guest == null) 0f else badge + gap) + gap * 2 + pen.measureText(state)
        var at = if (middle) x - wide / 2 else x
        fun crest(b: Bitmap?) { if (b == null) return; val k = badge / max(b.width, b.height); val w = b.width * k; val h = b.height * k; val cy = y - pen.textSize * .34f
            pic.alpha = 255; box.set(at + (badge - w) / 2, cy - h / 2, at + (badge + w) / 2, cy + h / 2); canvas.drawBitmap(b, null, box, pic) }
        if (s.home != null) { crest(s.home); at += badge + gap }
        canvas.drawText(s.name, at, y, pen); at += name + gap
        if (s.guest != null) { crest(s.guest); at += badge + gap }
        pen.color = if (s.live) Color.rgb(120, 236, 156) else Color.WHITE
        canvas.drawText(state, at + gap, y, pen)
        pen.color = Color.WHITE; pen.textAlign = side
    }

    /** The large clock, drawn by the picture itself, as mountains may stand in front of it. */
    protected fun largeClock(canvas: Canvas, foot: Float) {
        if (style != ClockStyle.LARGE) return
        lowGame = foot < 300; if (!lowGame) game(canvas, W / 2 + shift, foot - 254, true)
        canvas.drawText(date, W / 2 + shift, foot - 206, small); canvas.drawText(time, W / 2 + shift, foot, big)
    }

    protected fun Canvas.put(b: Bitmap, top: Float, bottom: Float, dx: Float) { box.set(-EDGE + dx, top, W + EDGE + dx, bottom); drawBitmap(b, null, box, pic) }

    /** Rain or snow in three depths, and now and then a faint far-off flash. */
    private val drops = List(if (mood.fall == Fall.NONE) 0 else (60 + 170 * mood.strength).toInt()) { i -> val r = Random(i * 7 + 1); floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat() * 6.28f) }
    private val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private fun fall(c: Canvas, t: Float) {
        val w = W; val h = H
        val snow = mood.fall == Fall.SNOW
        for (d in drops) {
            val near = d[2]
            if (snow) {
                val y = (d[1] * (h + 40) + t * (26 + near * 48)) % (h + 40) - 20
                val x = (d[0] * (w + 80) + t * (6 + near * 12) + 16 * sin(t * (.5f + near * .5f) + d[3])) % (w + 80) - 40
                dot.color = Artwork.alpha(Color.WHITE, (95 + 140 * near).toInt()); c.drawCircle(x, y, 1.1f + near * near * 3.1f, dot)
            } else {
                val long = 13 + near * 24
                val y = (d[1] * (h + 80) + t * (560 + near * 620)) % (h + 80) - 40
                val x = (d[0] * (w + 200) - y * .13f + 100) % (w + 200) - 50
                streak.strokeWidth = .7f + near * .9f; streak.color = Artwork.alpha(Color.rgb(205, 220, 245), (38 + 75 * near).toInt()); c.drawLine(x, y, x - long * .13f, y + long, streak)
            }
        }
        if (mood.storm) {
            val k = t % 17 - 9
            if (k in 0f..1.1f) c.drawColor(Artwork.alpha(Color.rgb(190, 205, 255), (46 * (1 - k / 1.1f) * (.6f + .4f * cos(k * 22))).toInt()))
        }
    }

    private val tail = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.8f; strokeCap = Paint.Cap.ROUND }
    /** One crosses the night sky every 23 seconds. */
    protected fun shootingStar(c: Canvas, t: Float) {
        if (t % 23 !in 11f..11.8f) return
        val k = (t % 23 - 11f) / .8f; val n = (t / 23).toInt()
        val x = 180f + n * 311 % 700 + k * 230; val y = 50f + n * 97 % 90 + k * 88; val v = sin(k * PI).toFloat()
        tail.shader = LinearGradient(x, y, x - 105 * v, y - 40 * v, Artwork.alpha(Color.WHITE, (235 * v).toInt()), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawLine(x, y, x - 105 * v, y - 40 * v, tail)
    }

    companion object {
        const val W = 1280f
        const val H = 720f
        const val EDGE = 70f
    }
}
