package app.tvhome

import android.content.res.AssetManager
import android.content.Context
import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

/** The clock stands higher where the mountains are taller, so that they only cover its feet; the land may also lie a little lower. */
enum class Place(val file: String, val clock: Float, val lower: Float, val shore: Float?) { LAKE("lake", 284f, 0f, 486f), FOREST("forest", 262f, 50f, null), SEA("sea", 306f, 0f, 452f), NORTH("north", 256f, 34f, 520f) }

/**
 * One landscape for the screensaver in the light of the given height of the sun. The pictures were computed in 3D
 * (tools/pictures) and come with the app: a sky, and the land in front of it. Units are those of a 1280 x 720 screen.
 */
class Landscape(assets: AssetManager, val place: Place, sun: Double, moonPhase: Double, seed: Int, val mood: Mood = Mood()) {
    class Star(val x: Float, val y: Float, val r: Float, val beat: Float)

    companion object {
        const val W = 1280f
        const val H = 720f
        const val EDGE = 70f

        fun hour(sun: Double) = when { sun > 20 -> "day"; sun > 5 -> "morning"; sun > -3 -> "sunset"; sun > -11 -> "twilight"; else -> "night" }

        /** Name of the picture: place, light and weather. Under a covered sky there are three lights, not five. */
        fun file(place: Place, sun: Double, mood: Mood): String {
            val hour = hour(sun)
            val weather = when { mood.fall == Fall.SNOW -> "snow"; mood.fall == Fall.RAIN || mood.cloud > .65f || mood.fog > .5f -> "covered"; else -> "clear" }
            val light = if (weather == "clear") hour else when (hour) { "night" -> "night"; "twilight", "sunset" -> "twilight"; else -> "day" }
            return "${place.file}_${light}_$weather"
        }
    }

    private val rnd = Random(seed)
    private val name = file(place, sun, mood)
    val clear = name.endsWith("clear")
    /** 0 by day, 1 in full night. */
    val dark = ((-sun - 4) / 8).coerceIn(0.0, 1.0).toFloat()
    val light = Color.rgb(201, 217, 248)
    val lightX = 1030f
    private val lightY = 128f
    val hazeColour = when (hour(sun)) {
        "night" -> Color.rgb(38, 48, 70); "twilight" -> Color.rgb(104, 98, 124); "sunset" -> if (clear) Color.rgb(196, 160, 166) else Color.rgb(120, 116, 132)
        else -> Color.rgb(206, 214, 224)
    }
    val stars = if (dark < .3f || !clear) emptyList() else List(40) { Star(rnd.nextFloat() * W, rnd.nextFloat().pow(1.4f) * 400, .8f + rnd.nextFloat() * 1.1f, rnd.nextFloat() * 6.28f) }

    private fun paint(b: Paint.() -> Unit) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG).apply(b)
    private fun blur(r: Float) = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
    private fun a(c: Int, v: Float) = Artwork.alpha(c, (v * 255).toInt())

    /** Straight into the memory for graphics: these pictures are only shown, never changed. */
    private val load = { file: String -> assets.open("landscapes/$file.webp").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })!! } }
    val sky: Bitmap = load("${name}_sky")
    val land: Bitmap = load("${name}_land")
    val lights: Bitmap? = if (place == Place.NORTH && clear && hour(sun) == "night") load("north_lights") else null

    /** The moon as it really is tonight, with its glow. */
    val moon: Bitmap? = if (!clear || dark < .5f || lights != null) null else Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).apply {
            scale(1.5f, 1.5f); translate(200 - lightX, 200 - lightY)
            val veil = 1 - mood.cloud * .7f
            drawCircle(lightX, lightY, 200f, paint { shader = RadialGradient(lightX, lightY, 200f, intArrayOf(a(light, .34f * veil), a(light, .10f * veil), a(light, 0f)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) })
            moon(this, moonPhase.toFloat())
        }
    }
    val moonBox = RectF(lightX - 200, lightY - 200, lightX + 200, lightY + 200)

    private fun moon(c: Canvas, phase: Float) {
        val r = 30f
        c.save(); c.rotate(-18f, lightX, lightY)
        c.drawCircle(lightX, lightY, r, paint { color = Color.argb(46, 200, 214, 245) })
        // The lit part: half a disc, plus or minus the half ellipse of the shadow line.
        val k = cos(phase * 2 * PI).toFloat()
        val lit = Path().apply { addArc(lightX - r, lightY - r, lightX + r, lightY + r, -90f, 180f); close() }
        val belly = Path().apply { addOval(lightX - r * abs(k), lightY - r, lightX + r * abs(k), lightY + r, Path.Direction.CW) }
        lit.op(belly, if (k > 0) Path.Op.DIFFERENCE else Path.Op.UNION)
        if (phase > .5f) lit.transform(Matrix().apply { setScale(-1f, 1f, lightX, lightY) })
        c.drawPath(lit, paint { color = a(light, .55f); maskFilter = blur(9f) })
        c.drawPath(lit, paint { shader = LinearGradient(lightX - r, lightY - r, lightX + r, lightY + r, Color.rgb(255, 253, 244), Color.rgb(214, 222, 240), Shader.TileMode.CLAMP) })
        c.clipPath(lit)
        for ((x, y, s) in listOf(Triple(-9f, -8f, 8f), Triple(7f, -12f, 5f), Triple(9f, 5f, 9f), Triple(-6f, 12f, 6f))) c.drawCircle(lightX + x, lightY + y, s, paint { color = Color.argb(34, 90, 105, 145); maskFilter = blur(2.5f) })
        c.restore()
    }

    /** A bank of mist that drifts between the hills. */
    val mist: Bitmap? = if (mood.fog <= 0) null else Bitmap.createBitmap(426, 60, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).apply {
            scale(.3f, .3f); translate(EDGE, 0f)
            repeat(34) {
                val mx = rnd.nextFloat() * W; val w = 120f + rnd.nextFloat() * 220; val my = 100f + (rnd.nextFloat() - .5f) * 70
                drawOval(mx - w, my - 22, mx + w, my + 22, paint { color = a(Artwork.mix(hazeColour, Color.WHITE, .12f), .1f); maskFilter = blur(24f) })
            }
        }
    }
}

/** Shows a landscape: slow glide, twinkling stars, glittering water. The clock stands behind the mountains. */
class LandscapeView(c: Context, private val land: Landscape, font: Typeface) : SaverView(c, font, 1 - land.dark, land.mood) {
    override fun free() { super.free(); for (b in listOfNotNull(land.sky, land.land, land.lights, land.moon, land.mist)) b.recycle() }
    private val glow = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val veil = Paint(Paint.DITHER_FLAG).apply { if (land.mood.fog > 0) {
        val c = land.hazeColour
        shader = LinearGradient(0f, 230f, 0f, 640f, intArrayOf(Artwork.alpha(c, 0), Artwork.alpha(c, (105 * land.mood.fog).toInt()), Artwork.alpha(c, (70 * land.mood.fog).toInt())), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
    } }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        val w = Landscape.W; val h = Landscape.H
        pic.alpha = 255; canvas.put(land.sky, 0f, h, glide * 7)
        for (s in land.stars) {
            dot.color = Artwork.alpha(Color.WHITE, (land.dark * (1 - land.mood.cloud * .9f) * (95 + 95 * sin(t * 1.3f + s.beat))).toInt()); canvas.drawCircle(s.x + glide * 7, s.y, s.r, dot)
        }
        if (land.dark > .6f && land.clear) shootingStar(canvas, t)
        // Northern lights: they sway, stretch and breathe.
        land.lights?.let { b ->
            glow.alpha = (205 + 50 * sin(t * .23f)).toInt()
            box.set(-Landscape.EDGE + 34 * sin(t * .07f), 0f, w + Landscape.EDGE + 34 * sin(t * .07f + .5f), h * (1f + .05f * sin(t * .11f))); canvas.drawBitmap(b, null, box, glow)
        }
        land.moon?.let { b -> pic.alpha = 255; canvas.save(); canvas.translate(glide * 7, 0f); canvas.drawBitmap(b, null, land.moonBox, pic); canvas.restore() }
        largeClock(canvas, land.place.clock)
        pic.alpha = 255; canvas.put(land.land, land.place.lower, h + land.place.lower, glide * 24)
        // The moon glitters on the water.
        if (land.moon != null) land.place.shore?.let { y0 ->
            for (i in 0 until 46) {
                val f = (i / 46f).pow(1.35f); val beat = sin(t * (.7f + i % 7 * .13f) + i * 1.9f)
                if (beat < 0) continue
                val half = (4 + f * 24) * (.4f + .6f * beat); val x = land.lightX + glide * 7 + sin(i * 12.99f) * (8 + f * 52)
                dot.color = Artwork.alpha(land.light, (80 * beat * (1 - f * .55f) * (1 - land.mood.cloud)).toInt())
                box.set(x - half, y0 + f * 200, x + half, y0 + 1.1f + f * 202); canvas.drawRoundRect(box, 1.5f, 1.5f, dot)
            }
        }
        land.mist?.let { b ->
            val fog = land.mood.fog
            canvas.drawRect(0f, 230f, w, h + 2, veil); pic.alpha = (255 * fog).toInt()
            repeat(if (fog > .6f) 5 else 2) { n -> canvas.put(b, 350f + n * 58, 550f + n * 58, (50 + n * 14) * sin(t * .04f + n * 1.7f)) }
        }
    }
}
