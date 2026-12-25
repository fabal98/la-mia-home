package app.tvhome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable

/** How much of what lies behind shines through the menus at the side. cover: how strong their own colour is, from 0 to 255. room: how much brighter a bright picture may make them. */
enum class Glass(val cover: Int, val room: Int) {
    SOLID(252, 0), SOFT(206, 24), CLEAR(138, 54);

    val title get() = when (this) { SOLID -> tr("Solid"); SOFT -> tr("Soft glass"); CLEAR -> tr("Clear glass") }
    val about get() = when (this) {
        SOLID -> tr("Nothing shines through. The easiest to read.")
        SOFT -> tr("What lies behind shines through a little, blurred.")
        CLEAR -> tr("More of the picture and its colours shine through.")
    }

    companion object {
        /** The picture behind the glass is this small: it is blurred anyway, and a TV has little time and memory. */
        const val W = 160
        const val H = 90
        var now = SOFT; private set
        private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
        fun load(c: Context) { now = store(c).getString("glass", null).let { n -> values().firstOrNull { it.name == n } } ?: SOFT }
        fun choose(c: Context, g: Glass) { now = g; store(c).edit().putString("glass", g.name).apply() }

        fun tint(cover: Int) = if (Look.light) Color.argb(if (cover > 250) cover else cover + (255 - cover) / 4, 250, 251, 253) else Color.argb(cover, 22, 25, 32)

        /** How far the picture has to step back, 1 for not at all, so that lettering stays readable on its brightest place (in the light look: its darkest). */
        fun calm(b: Bitmap, g: Glass): Float {
            val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
            var low = 255; var high = 0 // counted by hand, as it happens while a menu slides in
            for (c in p) { val l = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000; if (l < low) low = l; if (l > high) high = l }
            return calm(if (Look.light) 255 - low else high, Color.alpha(tint(g.cover)), if (Look.light) g.room * .65f else g.room.toFloat())
        }
        fun calm(most: Int, cover: Int, room: Float) = minOf(1f, room / ((255 - cover) / 255f) / maxOf(1, most))

        /** Three soft passes in both directions, which look like a real blur. Changes b, which has to be small. */
        fun blur(b: Bitmap, r: Int = 4) {
            val w = b.width; val h = b.height; val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h)
            blur(p, w, h, r); b.setPixels(p, 0, w, 0, 0, w, h)
        }
        fun blur(p: IntArray, w: Int, h: Int, r: Int) {
            val line = IntArray(maxOf(w, h))
            repeat(3) { for (y in 0 until h) pass(p, y * w, 1, w, r, line); for (x in 0 until w) pass(p, x, w, h, r, line) }
        }
        private fun pass(p: IntArray, from: Int, step: Int, n: Int, r: Int, line: IntArray) {
            var red = 0; var green = 0; var blue = 0; val all = 2 * r + 1
            for (i in 0 until n) line[i] = p[from + i * step]
            for (i in -r..r) { val c = line[i.coerceIn(0, n - 1)]; red += c shr 16 and 255; green += c shr 8 and 255; blue += c and 255 }
            for (i in 0 until n) {
                p[from + i * step] = (255 shl 24) or (red / all shl 16) or (green / all shl 8) or (blue / all)
                val a = line[minOf(i + r + 1, n - 1)]; val z = line[maxOf(i - r, 0)]
                red += (a shr 16 and 255) - (z shr 16 and 255); green += (a shr 8 and 255) - (z shr 8 and 255); blue += (a and 255) - (z and 255)
            }
        }
    }
}

/** Frosted glass: the blurred page behind it, its own colour above, and a fine edge. Solid until there is a picture. left and top: where it lies on the page, which is wide points wide. */
class Frost(private val radius: Float, private val edge: Float, private val glass: Glass) : Drawable() {
    private val behind = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private var there = 0f

    fun put(b: Bitmap, left: Float, top: Float, wide: Float) {
        val calm = Glass.calm(b, glass)
        // Dark: bright pictures get darker. Light: dark ones get brighter.
        val lift = if (Look.light) 255 * (1 - calm) else 0f
        behind.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.3f); postConcat(ColorMatrix(floatArrayOf(calm, 0f, 0f, 0f, lift, 0f, calm, 0f, 0f, lift, 0f, 0f, calm, 0f, lift, 0f, 0f, 0f, 1f, 0f))) })
        behind.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(wide / b.width, wide / b.width); postTranslate(-left, -top) }) }
        invalidateSelf()
    }
    /** From solid to glass, 0 to 1. */
    fun clear(k: Float) { there = k; invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = bounds; val l = b.left.toFloat(); val t = b.top.toFloat(); val r = b.right.toFloat(); val f = b.bottom.toFloat(); val seen = behind.shader != null && there > 0
        if (seen) c.drawRoundRect(l, t, r, f, radius, radius, behind)
        pen.style = Paint.Style.FILL; pen.color = Glass.tint(if (seen) (252 + (glass.cover - 252) * there).toInt() else 252); c.drawRoundRect(l, t, r, f, radius, radius, pen)
        pen.style = Paint.Style.STROKE; pen.strokeWidth = edge; pen.color = tone(if (glass == Glass.SOLID) 48 else 66, 255, 255, 255)
        c.drawRoundRect(l + edge / 2, t + edge / 2, r - edge / 2, f - edge / 2, radius, radius, pen)
    }
    override fun getOutline(o: Outline) { o.setRoundRect(bounds, radius); o.alpha = 1f }
    override fun setAlpha(alpha: Int) { }
    override fun setColorFilter(f: ColorFilter?) { }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
