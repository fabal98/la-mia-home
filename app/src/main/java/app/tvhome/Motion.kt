package app.tvhome

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** A background that moves. At the time 0 it looks exactly like the still picture, so that one can take the place of the other. */
abstract class Moving {
    /** In a page of 1280 by 720. t: seconds since it began. */
    abstract fun draw(c: Canvas, t: Float)
    /** Black and white on a match day. */
    abstract fun filter(f: ColorFilter?)
    abstract fun free()
    /** Goes from 0 to 1 in some seconds, so that every movement begins softly. */
    protected fun come(t: Float, slow: Float = 4f) = 1 - exp(-t / slow)
}

/** The columns of a wall glide past each other, one up and the next one down, without end. */
class MovingWall(private val reel: Bitmap, private val grid: Grid, private val shade: Bitmap) : Moving() {
    private val tile = Paint(Paint.FILTER_BITMAP_FLAG); private val over = Paint(Paint.FILTER_BITMAP_FLAG); private val page = RectF(0f, 0f, Artwork.W.toFloat(), Artwork.H.toFloat())
    override fun draw(c: Canvas, t: Float) { Artwork.tiles(c, reel, grid, way(t), tile); c.drawBitmap(shade, null, page, over) }
    override fun filter(f: ColorFilter?) { tile.colorFilter = f }
    override fun free() { reel.recycle(); shade.recycle() }
    /** How far it has come after t seconds: about a row of posters in a minute. */
    private fun way(t: Float) = SPEED * (t - 3f * come(t, 3f))
    private companion object { const val SPEED = 5f }
}

/** Clouds of light that drift into each other, like northern lights. */
class MovingLight(accent: Int, private val shade: Bitmap) : Moving() {
    private val clouds = Artwork.clouds(accent).map { it to it.paint() }
    private val ribbon = Artwork.ribbon(accent).let { it to it.paint() }
    private val over = Paint(Paint.FILTER_BITMAP_FLAG); private val page = RectF(0f, 0f, Artwork.W.toFloat(), Artwork.H.toFloat())

    override fun draw(c: Canvas, t: Float) {
        c.drawColor(Artwork.base); val k = come(t)
        fun wave(seconds: Float, late: Float = 0f) = k * sin(t * 2 * PI.toFloat() / seconds + late)
        clouds[0].let { (a, p) -> a.put(c, p, -120f * wave(31f), 70f * wave(23f), 11f * wave(37f), 1f + .12f * wave(19f)) }
        clouds[1].let { (a, p) -> a.put(c, p, 110f * wave(29f), 45f * wave(21f), -9f * wave(33f), 1f - .10f * wave(17f)) }
        ribbon.let { (a, p) -> a.put(c, p, 150f * wave(27f), 80f * wave(34f), 14f * wave(25f), 1f, k * (.75f + .25f * wave(13f))) }
        clouds[2].let { (a, p) -> a.put(c, p, 190f * wave(26f), 60f * wave(19f), -12f * wave(28f), 1f + .2f * wave(15f)) }
        c.drawBitmap(shade, null, page, over)
    }
    override fun filter(f: ColorFilter?) { (clouds + ribbon).forEach { it.second.colorFilter = f } }
    override fun free() = shade.recycle()
}

/** The light behind a logo breathes, and now and then a glint passes over it. */
class MovingLogo(private val logo: Artwork.Logo, private val shade: Bitmap) : Moving() {
    private val over = Paint(Paint.FILTER_BITMAP_FLAG); private val page = RectF(0f, 0f, Artwork.W.toFloat(), Artwork.H.toFloat())
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val at = Matrix(); private val alphas = logo.mark.extractAlpha()
    private val glint = LinearGradient(-WIDE, -WIDE * .35f, WIDE, WIDE * .35f, intArrayOf(Artwork.alpha(logo.glint, 0), Artwork.alpha(logo.glint, 165), Artwork.alpha(logo.glint, 0)), null, Shader.TileMode.CLAMP)
    init { shine.shader = glint }

    override fun draw(c: Canvas, t: Float) {
        logo.draw(c, come(t, 3f) * sin(t * 2 * PI.toFloat() / 9f))
        val since = (t - FIRST) % EVERY
        if (t >= FIRST && since < LASTS) {
            val f = since / LASTS; val smooth = f * f * (3 - 2 * f)
            at.setTranslate(logo.box.left - 1.3f * WIDE + (logo.box.width() + 2.6f * WIDE) * smooth, logo.box.centerY()); glint.setLocalMatrix(at)
            c.drawBitmap(alphas, null, logo.box, shine)
        }
        c.drawBitmap(shade, null, page, over)
    }
    override fun filter(f: ColorFilter?) { logo.filter(f); shine.colorFilter = f }
    override fun free() { logo.free(); alphas.recycle(); shade.recycle() }
    private companion object { const val WIDE = 42f; const val FIRST = 3f; const val EVERY = 13f; const val LASTS = 1.6f }
}

/** Shows a moving background over the still one. Only ready pictures are put in other places while it moves, which the TV's graphics chip does. */
class Motion(c: Context, private val still: View) : View(c) {
    private var scene: Moving? = null
    /** What is shown, to tell whether it is still the right one. */
    var key: String? = null; private set
    val showing get() = scene != null
    private var born = 0L; private var gone = 0L
    var running = false
        set(v) { if (v == field) return; field = v; val now = SystemClock.uptimeMillis(); if (v) { born = now - gone; invalidate() } else gone = now - born }

    init { visibility = GONE }

    fun enter(s: Moving, name: String) {
        drop(); scene = s; key = name; gone = 0; born = SystemClock.uptimeMillis(); running = true
        visibility = VISIBLE; alpha = 0f; invalidate()
        // What is behind it need not be drawn any more.
        animate().alpha(1f).setDuration(500).withEndAction { if (scene === s) still.visibility = INVISIBLE }
    }

    fun filter(f: ColorFilter?) { scene?.filter(f); invalidate() }

    /** Back to the still picture. */
    fun leave(fade: Long = 0) {
        key = null; if (scene == null) return
        still.visibility = VISIBLE; animate().cancel()
        if (fade > 0 && isShown) { running = false; animate().alpha(0f).setDuration(fade).withEndAction(::drop) } else drop()
    }

    private fun drop() { animate().cancel(); running = false; visibility = GONE; val old = scene; scene = null; key = null; old?.free() }

    override fun onDraw(canvas: Canvas) {
        val s = scene ?: return
        val t = (if (running) SystemClock.uptimeMillis() - born else gone) / 1000f
        canvas.save(); canvas.scale(width / Artwork.W.toFloat(), height / Artwork.H.toFloat()); s.draw(canvas, t); canvas.restore()
        if (running) postInvalidateDelayed(FRAME)
    }
    /** Thirty pictures a second are enough for something this slow. A little less than a thirtieth, as the screen then waits for its next turn. */
    private companion object { const val FRAME = 22L }
}
