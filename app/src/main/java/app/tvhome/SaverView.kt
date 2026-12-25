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
    /** Only looked at by the page of a match day. */
    var match: MatchDay? = null
    /** True for pictures that place the clock and all the rest themselves. */
    protected open val aside = false
    /** Milliseconds between two drawings; 0 for every turn of the screen. */
    protected open val rest = 0L
    /** Where the clock stands so high that there is no room above it. */
    private var lowGame = false
    var style = ClockStyle.LARGE
    /** False: the picture stands still, and is only drawn again when something on it changes. */
    var moving = true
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
    /** How the time is written, and the minute of the day for the one with hands. */
    private var face = ClockFace.THIN
    private var minutes = 0
    private class Pen(val paint: Paint, val size: Float, val weight: Int)
    private val timePens = ArrayList<Pen>()
    protected fun <T : Paint> timePen(p: T, weight: Int): T { timePens += Pen(p, p.textSize, weight); return p }
    private var tint = Color.WHITE
    fun wear(f: ClockFace, at: Int) {
        minutes = at; val colour = if (f == ClockFace.COLOUR) ClockFace.ofDay(at / 60) else Color.WHITE
        if (f == face && colour == tint) return
        face = f; tint = colour
        for (p in timePens) { p.paint.color = colour; p.paint.fontVariationSettings = "'wght' ${f.weight(p.weight)}"; p.paint.textSize = p.size * (if (f == ClockFace.SMALL) .62f else if (f == ClockFace.THIN) 1f else .91f); signs.remove(p.paint) }
    }
    private val weights = HashMap<Int, Typeface>()
    private val art by lazy { ClockArt { w -> weights.getOrPut(w) { Paint().apply { typeface = font; fontVariationSettings = "'wght' $w" }.typeface } } }
    private var stamp: Bitmap? = null; private var stampFor = ""
    /** The dial, or hours above minutes, as a ready picture. high: how much there is above its foot. */
    private fun stamp(canvas: Canvas, x: Float, foot: Float, high: Float, side: Paint.Align) {
        if (width == 0 || !time.contains(":")) return
        val k = width / W; val edge = 24f; val (h, m) = time.split(":")
        val wide = if (face == ClockFace.DIAL) high else art.stackedWidth(h, m, null, high)
        val now = "$face $time $minutes $high $k $side"
        if (stampFor != now) { stampFor = now; stamp = Bitmap.createBitmap(ceil((wide + 2 * edge) * k).toInt(), ceil((high + 2 * edge) * k).toInt(), Bitmap.Config.ARGB_8888).also { Canvas(it).apply {
            scale(k, k); art.pen.color = Color.WHITE; art.pen.setShadowLayer(12f, 0f, 2f, Color.argb(70 + (60 * veiled).toInt(), 0, 0, 0))
            if (face == ClockFace.DIAL) { art.pen.clearShadowLayer(); drawCircle(edge + high / 2, edge + high / 2, high / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60 + (40 * veiled).toInt(), 0, 0, 0) }); art.dial(this, minutes, edge + high / 2, edge + high / 2, high / 2) }
            else art.stacked(this, h, m, null, edge + when (side) { Paint.Align.CENTER -> wide / 2; Paint.Align.RIGHT -> wide; else -> 0f }, edge + high, high, side)
        } } }
        val left = round((x - edge - when (side) { Paint.Align.CENTER -> wide / 2; Paint.Align.RIGHT -> wide; else -> 0f }) * k) / k; val top = round((foot - high - edge) * k) / k; val b = stamp!!
        pic.alpha = 255; box.set(left, top, left + b.width / k, top + b.height / k); canvas.drawBitmap(b, null, box, pic)
    }
    /** The time with its foot at y. high: for the two styles that are not one line. */
    protected fun hour(canvas: Canvas, x: Float, y: Float, pen: Paint, high: Float) = if (face.drawn) stamp(canvas, x, y, high, pen.textAlign) else sign(canvas, time, x, y, pen)

    private val signs = java.util.IdentityHashMap<Paint, Sign>()
    private val big = writer(236f, 170).apply { letterSpacing = -.035f }.also { timePen(it, 170) }
    private val small = writer(25f, 450).apply { letterSpacing = .01f }
    private val corner = writer(92f, 250, Paint.Align.LEFT).apply { letterSpacing = -.03f }.also { timePen(it, 250) }
    private val cornerDate = writer(21f, 480, Paint.Align.LEFT)

    private class Sign(val text: String, val size: Float, val k: Float, val picture: Bitmap, val left: Float, val top: Float, val wide: Float)
    /** Lettering that stays the same for a minute, as a ready picture: letters this large, with their shadow, would cost the TV time at every drawing. */
    protected fun sign(canvas: Canvas, text: String, x: Float, y: Float, pen: Paint) {
        if (text.isEmpty() || width == 0) return
        val k = width / W
        val s = signs[pen]?.takeIf { it.text == text && it.size == pen.textSize && it.k == k } ?: run {
            val room = Rect(); pen.getTextBounds(text, 0, text.length, room); val edge = pen.textSize * .4f + 12; val wide = pen.measureText(text)
            val left = min(0f, room.left.toFloat()) - edge; val right = max(wide, room.width().toFloat()) + edge; val top = room.top - edge
            val b = Bitmap.createBitmap(ceil((right - left) * k).toInt(), ceil((room.height() + 2 * edge) * k).toInt(), Bitmap.Config.ARGB_8888)
            val side = pen.textAlign; pen.textAlign = Paint.Align.LEFT
            Canvas(b).apply { scale(k, k); drawText(text, -left, -top, pen) }; pen.textAlign = side
            Sign(text, pen.textSize, k, b, left, top, wide).also { signs[pen] = it }
        }
        val from = x - when (pen.textAlign) { Paint.Align.CENTER -> s.wide / 2; Paint.Align.RIGHT -> s.wide; else -> 0f }
        // On whole points of the screen, so that it stays sharp.
        val l = round((from + s.left) * k) / k; val t = round((y + s.top) * k) / k
        pic.alpha = 255; box.set(l, t, l + s.picture.width / k, t + s.picture.height / k); canvas.drawBitmap(s.picture, null, box, pic)
    }

    /** Called when it has left the screen for good. Without it the large pictures of several scenes would stay until Android tidies up. */
    open fun free() { signs.values.forEach { it.picture.recycle() }; signs.clear(); stamp?.recycle(); stamp = null; stampFor = "" }

    /** t: seconds since the picture came; glide: from +1 to -1 while it is shown. */
    protected abstract fun picture(canvas: Canvas, t: Float, glide: Float)

    final override fun onDraw(canvas: Canvas) {
        val t = if (moving) (SystemClock.uptimeMillis() - born) / 1000f else STILL
        canvas.save(); canvas.scale(width / W, height / H)
        picture(canvas, t, if (moving) 1f - (t / (span / 2 + 5)).coerceAtMost(2f) else 0f)
        if (moving) fall(canvas, t)
        if (!aside) lettering(canvas)
        canvas.restore()
        if (moving) { if (rest > 0) postInvalidateDelayed(rest) else postInvalidateOnAnimation() }
    }

    private fun lettering(canvas: Canvas) {
        if (style == ClockStyle.LARGE && lowGame) game(canvas, W / 2 + shift, if (forecast == null) 674f else H - Forecast.H * 1.2f - 34, true)
        if (style != ClockStyle.LARGE) game(canvas, 56f + shift, if (style != ClockStyle.SMALL) 674f else if (face.drawn) 466f else 540f, false)
        if (style == ClockStyle.SMALL) { hour(canvas, if (face.drawn) 56f + shift else 52f + shift, 640f, corner, 146f); sign(canvas, date, 56f + shift, 674f, cornerDate) }
        val k = if (style == ClockStyle.LARGE) 1.2f else .92f
        days(canvas, k, if (style == ClockStyle.LARGE) W / 2 + shift - Forecast.W * k / 2 else W - 24 + shift - Forecast.W * k)
    }

    /** The weather of the next days along the bottom. */
    protected fun days(canvas: Canvas, k: Float, x: Float) = forecast?.let { b ->
        pic.alpha = 235; box.set(x, H - Forecast.H * k - 12, x + Forecast.W * k, H - 12); canvas.drawBitmap(b, null, box, pic)
    }

    /** Clock, date and sport in the corner at the top right. */
    protected fun cornerClock(canvas: Canvas) {
        val x = W - 56 + shift.coerceAtMost(0f); val size = corner.textSize; val below = if (style == ClockStyle.NONE) 62f else {
            corner.textAlign = Paint.Align.RIGHT; cornerDate.textAlign = Paint.Align.RIGHT; if (style == ClockStyle.LARGE) corner.textSize = size * 1.348f
            val high = if (style == ClockStyle.LARGE) 170f else 130f; val foot = if (face.drawn) 44 + high else 46 + corner.textSize * .74f; hour(canvas, x, foot, corner, high); sign(canvas, date, x, foot + 36, cornerDate)
            corner.textSize = size; corner.textAlign = Paint.Align.LEFT; cornerDate.textAlign = Paint.Align.LEFT; foot + 72 }
        game(canvas, x, below, false, right = true)
    }

    /** One line of sport. Its middle is at x, or its beginning when there is a small clock, or its end. */
    private fun game(canvas: Canvas, x: Float, y: Float, middle: Boolean, right: Boolean = false) {
        val s = sport ?: return; val pen = if (middle) small else cornerDate
        val side = pen.textAlign; pen.textAlign = Paint.Align.LEFT
        val badge = pen.textSize * 1.35f; val gap = pen.textSize * .45f; val state = (if (s.live) "●  " else "") + s.state
        val name = pen.measureText(s.name); val wide = (if (s.home == null) 0f else badge + gap) + name + (if (s.guest == null) 0f else badge + gap) + gap * 2 + pen.measureText(state)
        var at = if (right) x - wide else if (middle) x - wide / 2 else x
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
        // The two high styles become smaller where the clock stands high.
        val high = min(244f, foot - 78); val above = if (face.drawn) foot - high - 28 else foot - big.textSize * .873f
        lowGame = above < 94; if (!lowGame) game(canvas, W / 2 + shift, above - 48, true)
        sign(canvas, date, W / 2 + shift, above, small); hour(canvas, W / 2 + shift, foot, big, high)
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
        /** The moment in which a picture stands that does not move: whatever comes in at the beginning has arrived. */
        const val STILL = 6f
        /** From 0 to 1 within some seconds, fast at first and then ever more slowly. */
        fun arrive(t: Float, from: Float, lasts: Float) = ((t - from) / lasts).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
    }
}
