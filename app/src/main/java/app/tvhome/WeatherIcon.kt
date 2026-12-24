package app.tvhome

import android.graphics.*
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin

/** Small weather signs, drawn: sun, clouds, fog, rain, snow and thunder. */
object WeatherIcon {
    private val SUN = Color.rgb(255, 206, 92)
    private val CLOUD = Color.rgb(236, 240, 247)
    private val DROP = Color.rgb(122, 186, 255)

    /** Fills a square of the given size around the centre. */
    fun draw(c: Canvas, x: Float, y: Float, size: Float, code: Int, onLight: Boolean = false) {
        val CLOUD = if (onLight) Color.rgb(140, 150, 170) else CLOUD; val SUN = if (onLight) Color.rgb(238, 160, 20) else SUN; val DROP = if (onLight) Color.rgb(40, 120, 215) else DROP
        val u = size / 48f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        c.save(); c.translate(x, y); c.scale(u, u)
        fun sun(sx: Float, sy: Float, r: Float) {
            p.color = SUN; p.style = Paint.Style.FILL; c.drawCircle(sx, sy, r, p); p.strokeWidth = r * .27f
            for (i in 0 until 8) { val a = i * Math.PI / 4; val k = cos(a).toFloat(); val s = sin(a).toFloat(); c.drawLine(sx + k * r * 1.45f, sy + s * r * 1.45f, sx + k * r * 1.85f, sy + s * r * 1.85f, p) }
        }
        fun cloud(dx: Float, dy: Float, k: Float, colour: Int) {
            val shape = Path().apply { addCircle(-8f, 0f, 8f, Path.Direction.CW)
                for (part in listOf(Path().apply { addCircle(3f, -5f, 11f, Path.Direction.CW) }, Path().apply { addCircle(13f, 2f, 6.5f, Path.Direction.CW) }, Path().apply { addRoundRect(-16f, -1f, 19.5f, 8.5f, 4.75f, 4.75f, Path.Direction.CW) })) op(part, Path.Op.UNION) }
            c.save(); c.translate(dx, dy); c.scale(k, k); p.style = Paint.Style.FILL; p.color = colour; c.drawPath(shape, p); c.restore()
        }
        fun drops(n: Int) { p.color = DROP; p.strokeWidth = 2.6f; for (i in 0 until n) { val dx = (i - (n - 1) / 2f) * 9f + 1; c.drawLine(dx + 1.4f, 13f, dx - 1.4f, 20f, p) } }
        when (code) {
            0 -> sun(0f, 0f, 11f)
            1, 2 -> { sun(9f, -7f, 8f); cloud(-3f, 5f, .95f, CLOUD) }
            45, 48 -> { cloud(-1f, -5f, .95f, CLOUD); p.color = CLOUD; p.strokeWidth = 2.6f; c.drawLine(-15f, 11f, 13f, 11f, p); c.drawLine(-9f, 18f, 18f, 18f, p) }
            in 51..57 -> { cloud(-1f, -4f, 1f, CLOUD); drops(2) }
            in 61..67, in 80..82 -> { cloud(-1f, -4f, 1f, CLOUD); drops(3) }
            in 71..77, 85, 86 -> { cloud(-1f, -4f, 1f, CLOUD); p.color = if (onLight) CLOUD else Color.WHITE; for (dx in listOf(-9f, 0f, 9f)) c.drawCircle(dx + 1, if (dx == 0f) 19f else 14f, 2.1f, p) }
            in 95..99 -> { cloud(-1f, -4f, 1f, CLOUD); p.color = SUN; p.style = Paint.Style.FILL
                c.drawPath(Path().apply { moveTo(3f, 7f); lineTo(-5f, 16f); lineTo(0f, 16f); lineTo(-3f, 23f); lineTo(7f, 13f); lineTo(2f, 13f); close() }, p) }
            else -> { cloud(6f, -5f, .72f, Color.rgb(150, 158, 174)); cloud(-3f, 4f, 1f, CLOUD) }
        }
        c.restore()
    }

    class Picture(private val code: Int) : Drawable() {
        override fun draw(c: Canvas) = bounds.let { draw(c, it.exactCenterX(), it.exactCenterY(), minOf(it.width(), it.height()).toFloat(), code, Look.light) }
        override fun setAlpha(a: Int) { }
        override fun setColorFilter(f: ColorFilter?) { }
        @Deprecated("Asked for by Android") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

/** The next days in a row, for the screensaver. */
object Forecast {
    const val W = 700f
    const val H = 104f
    private const val SHARP = 2f

    fun strip(days: List<Day>, font: Typeface): Bitmap? = if (days.isEmpty()) null else Bitmap.createBitmap((W * SHARP).toInt(), (H * SHARP).toInt(), Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.scale(SHARP, SHARP)
        fun writer(size: Float, weight: Int, k: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font; fontVariationSettings = "'wght' $weight"; textSize = size; color = Color.argb(k, 255, 255, 255); textAlign = Paint.Align.CENTER; setShadowLayer(5f, 0f, 1f, Color.argb(170, 0, 0, 0))
        }
        // Soft dark ground, so that it can be read on snow and glittering water.
        c.drawRoundRect(24f, 16f, W - 24, H - 14, 34f, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(92, 6, 9, 16); maskFilter = BlurMaskFilter(13f, BlurMaskFilter.Blur.NORMAL) })
        val name = writer(16f, 500, 215); val high = writer(20f, 600, 255); val low = writer(16f, 450, 190)
        val step = (W - 60) / days.size
        days.forEachIndexed { i, d ->
            val x = 30 + step * (i + .5f)
            c.drawText(d.short, x, 30f, name)
            WeatherIcon.draw(c, x - 26, 62f, 38f, d.code)
            c.drawText("${Weather.degrees(d.max)}°", x + 22, 60f, high); c.drawText("${Weather.degrees(d.min)}°", x + 22, 82f, low)
        }
    }
}
