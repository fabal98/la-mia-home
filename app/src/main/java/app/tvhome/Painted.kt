package app.tvhome

import android.content.Context
import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

enum class PaintedPlace { LAKE, FOREST, SEA, AURORA }

/**
 * One painted landscape for the screensaver, in the light of the given height of the sun.
 * Flat shapes with hard edges, like a printed poster. It is painted once, in layers; the layers then glide past each other. Units are those of a 1280 x 720 screen.
 */
class Painted(val place: PaintedPlace, private val sun: Double, moon: Double, seed: Int, real: Mood = Mood()) {
    /** The northern lights need a gap in the clouds, so there the sky is never quite covered. */
    val mood = if (place == PaintedPlace.AURORA) real.copy(cloud = min(real.cloud, .3f)) else real
    class Layer(var image: Bitmap, val top: Float, val depth: Float)
    class Star(val x: Float, val y: Float, val r: Float, val beat: Float)

    companion object {
        const val W = 1280f
        const val H = 720f
        const val EDGE = 70f
        const val SHARP = 1.5f
        private fun c(hex: Int) = hex or (0xFF shl 24)
        /** Height of the sun, then colours: top, middle and foot of the sky, nearest hill, light. */
        private val LIGHT = listOf(
            doubleArrayOf(-14.0) to intArrayOf(c(0x040919), c(0x0C2150), c(0x2F6095), c(0x030815), c(0xCFDEFB)),
            doubleArrayOf(-6.0) to intArrayOf(c(0x0A1440), c(0x3B3F7E), c(0xD0708C), c(0x070A1C), c(0xFFB890)),
            doubleArrayOf(-0.5) to intArrayOf(c(0x1C2664), c(0x964F89), c(0xFF8E55), c(0x180C24), c(0xFFD7A6)),
            doubleArrayOf(8.0) to intArrayOf(c(0x2A5EA4), c(0x7DA6D2), c(0xFFD69E), c(0x173039), c(0xFFF0CC)),
            doubleArrayOf(28.0) to intArrayOf(c(0x1C62B0), c(0x58A2DD), c(0xD0ECF6), c(0x123A40), c(0xFFFFFF)),
        )
        fun colours(sun: Double): IntArray {
            if (sun <= LIGHT.first().first[0]) return LIGHT.first().second
            val i = LIGHT.indexOfFirst { it.first[0] >= sun }
            if (i < 0) return LIGHT.last().second
            val (a, b) = LIGHT[i - 1] to LIGHT[i]
            val t = ((sun - a.first[0]) / (b.first[0] - a.first[0])).toFloat()
            return IntArray(5) { Artwork.mix(a.second[it], b.second[it], t) }
        }
    }

    private val rnd = Random(seed)
    /** 0 by day, 1 in full night. */
    val dark = ((-sun - 4) / 8).coerceIn(0.0, 1.0).toFloat()
    /** How much the clouds take from the light; some always comes through. */
    private val dull = mood.cloud * mood.cloud * .78f
    val ink get() = col[3]
    private val snowy = mood.fall == Fall.SNOW
    private val col = colours(sun).let { c ->
        val grey = c.map { val l = Color.luminance(it).pow(.45f); Color.rgb((l * 172).toInt(), (l * 186).toInt(), (l * 210).toInt()) }
        IntArray(5) { Artwork.mix(c[it], Artwork.mix(grey[it], c[2], .18f), if (it == 3) dull * .5f else dull) }
    }
    val light = col[4]
    val hazeColour = Artwork.mix(Artwork.mix(col[2], col[1], .2f), Color.rgb(214, 222, 236), .16f + .1f * (1 - dark))
    /** Colour of the farthest hills: the foot of the sky, bluer the higher the sun. */
    private val far = Artwork.mix(col[2], col[1], if (dark > .5f) 0f else (.24f + (sun / 9).toFloat().coerceIn(0f, 1f) * .46f))
    val lightX = if (dark > .5f) 1030f else 905f + ((sun - 1) / 5).toFloat().coerceIn(0f, 1f) * 165
    private val lightY = if (dark > .5f) 128f else (430 - sun * 16).toFloat().coerceAtLeast(74f)
    val shore = when (place) { PaintedPlace.LAKE -> 520f; PaintedPlace.SEA -> 500f; else -> null }
    private val clear = 1 - dull
    val stars = if (dark < .3f) emptyList() else List(46) { Star(rnd.nextFloat() * W, rnd.nextFloat().pow(1.4f) * 400, .9f + rnd.nextFloat() * 1.2f, rnd.nextFloat() * 6.28f) }

    private fun paint(b: Paint.() -> Unit) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG).apply(b)
    private fun blur(r: Float) = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
    private fun a(c: Int, v: Float) = Artwork.alpha(c, (v * 255).toInt())

    private fun picture(top: Float, bottom: Float, sharp: Float = SHARP, draw: Canvas.() -> Unit): Bitmap {
        val b = Bitmap.createBitmap(((W + 2 * EDGE) * sharp).toInt(), ((bottom - top) * sharp).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(b).apply { scale(sharp, sharp); translate(EDGE, -top); draw() }
        return b
    }

    var sky: Bitmap = picture(0f, H) {
        drawRect(-EDGE, 0f, W + EDGE, H, paint { shader = LinearGradient(0f, 0f, 0f, 540f, intArrayOf(col[0], col[1], Artwork.mix(col[1], col[2], .55f), col[2]), floatArrayOf(0f, .48f, .78f, 1f), Shader.TileMode.CLAMP) })
        if (dark > .3f) {
            // Milky Way: a soft band with many faint stars in it.
            save(); rotate(-28f, 400f, 200f)
            repeat(44) { val x = -240f + it * 36f; val y = 210f + (rnd.nextFloat() - .5f) * 70; val r = 90f + rnd.nextFloat() * 100; val c = Color.rgb(150, 165, 225)
                drawCircle(x, y, r, paint { shader = RadialGradient(x, y, r, intArrayOf(a(c, .075f * dark * clear), a(c, .03f * dark * clear), a(c, 0f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) }) }
            repeat(900) { val spread = (rnd.nextFloat() + rnd.nextFloat() + rnd.nextFloat() - 1.5f) * 120
                drawCircle(-300f + rnd.nextFloat() * 1900, 210f + spread, .35f + rnd.nextFloat() * .5f, paint { color = a(Color.WHITE, clear * dark * (.15f + rnd.nextFloat() * .4f)) }) }
            restore()
            repeat(420) { val y = rnd.nextFloat().pow(1.3f) * 470
                drawCircle(-EDGE + rnd.nextFloat() * (W + 2 * EDGE), y, .45f + rnd.nextFloat().pow(3) * 1.2f, paint { color = a(Color.WHITE, clear * dark * (.25f + rnd.nextFloat() * .6f) * (1 - y / 560)) }) }
        } else if (sun > -3) {
            // Thin high clouds: long slivers, lit from below when the sun is low.
            repeat(15) {
                val x = rnd.nextFloat() * W; val y = 60f + rnd.nextFloat() * 300; val w = 60f + rnd.nextFloat() * 210; val h = 2.5f + rnd.nextFloat() * 6
                val sliver = Path().apply { moveTo(x - w, y); quadTo(x - w * .2f, y - h * 2, x + w, y); quadTo(x + w * .3f, y + h * .7f, x - w, y); close() }
                drawPath(sliver, paint { color = a(Artwork.mix(col[2], Color.WHITE, .4f), .2f + rnd.nextFloat() * .3f) })
            }
        }
        val glow = if (dark > .5f) 250f else 560f
        drawCircle(lightX, lightY, glow, paint { shader = RadialGradient(lightX, lightY, glow, intArrayOf(a(light, .5f * (.35f + .65f * clear)), a(light, .16f), a(light, 0f)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) })
        val veil = saveLayerAlpha(null, (255 * ((.88f - mood.cloud) / .5f).coerceIn(0f, 1f)).toInt()) // sun and moon grow pale behind clouds
        if (dark > .5f) moon(this, moon.toFloat()) else if (sun > -3) {
            // Two pale rings around a clear disc.
            drawCircle(lightX, lightY, 92f, paint { color = a(light, .13f) }); drawCircle(lightX, lightY, 62f, paint { color = a(light, .2f) }); drawCircle(lightX, lightY, 38f, paint { color = Artwork.mix(light, Color.WHITE, .6f) })
        }
        restoreToCount(veil)
    }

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
        for ((x, y, s) in listOf(Triple(-9f, -8f, 8f), Triple(7f, -12f, 5f), Triple(9f, 5f, 9f), Triple(-6f, 12f, 6f))) c.drawCircle(lightX + x, lightY + y, s, paint { color = Color.argb(40, 90, 105, 145) })
        c.restore()
    }

    /** Outline of a mountain range: every halving of the distance adds smaller, random detail. */
    private fun outline(base: Float, height: Float, rough: Float): FloatArray {
        val n = 1024; val v = FloatArray(n + 1)
        val coarse = 128
        for (i in 0..n step coarse) v[i] = rnd.nextFloat() * height
        var step = coarse; var amp = height * .52f
        while (step > 1) {
            for (i in step / 2 until n step step) v[i] = (v[i - step / 2] + v[i + step / 2]) / 2 + (rnd.nextFloat() - .5f) * amp
            step /= 2; amp *= rough
        }
        // Peaks may only cover the feet of the clock, so a range that is too high is lowered as a whole.
        val k = min(1f, (base - 293f) / v.max())
        return FloatArray(n + 1) { base - v[it] * k }
    }

    private fun x(i: Int) = -EDGE + i * (W + 2 * EDGE) / 1024

    /** A line that goes down in small, uneven steps, as the edge between the light and the dark side of a mountain. */
    private fun edge(x0: Float, y0: Float, y1: Float, lean: Float): List<PointF> {
        val l = ArrayList<PointF>(); var x = x0; var y = y0; var side = 1
        while (y < y1) { l.add(PointF(x, y)); val step = 7f + rnd.nextFloat() * 15; y += step; x += step * lean + side * step * (.22f + rnd.nextFloat() * .5f); side = -side }
        l.add(PointF(x, y1)); return l
    }

    /** relief: how clearly the sides stand out; cap: how much of the peaks lies under snow; more is painted on top. */
    private fun range(base: Float, height: Float, rough: Float, near: Float, foot: Float, firs: Float = 0f, relief: Float = 0f, cap: Float = 0f, more: Canvas.() -> Unit = { }): Layer {
        val bottom = if (foot == H) H + 6 else foot // no gap at the screen's edge
        val o = outline(base, height, rough)
        val top = (o.min() - firs * 1.3f - 8).coerceAtLeast(0f)
        val tint = Artwork.mix(far, col[3], near)
        val haze = Artwork.mix(far, col[3], (near - .3f).coerceAtLeast(0f))
        val white = Artwork.mix(Artwork.mix(Color.rgb(240, 246, 255), col[2], .2f), Color.rgb(62, 86, 136), dark * (.38f + near * .22f) + near * .1f)
        val image = picture(top, bottom) {
            val p = Path().apply { moveTo(x(0), bottom); o.forEachIndexed { i, y -> lineTo(x(i), y) }; lineTo(x(1024), bottom); close() }
            val low = max(base + 60, o.min() + 120)
            drawPath(p, paint { shader = LinearGradient(0f, o.min() - firs, 0f, low, intArrayOf(tint, Artwork.mix(tint, haze, .35f), haze), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
            if (snowy) {
                // Fresh snow: brightest on the ridge, fading into blue shade below.
                val shade = Artwork.mix(white, col[3], .34f + near * .16f)
                drawPath(p, paint { shader = LinearGradient(0f, o.min(), 0f, max(base + 50, o.min() + 130), intArrayOf(white, Artwork.mix(white, shade, .55f), shade), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) })
            }
            if (relief > 0) {
                save(); clipPath(p)
                val peaks = (4..1020).filter { i -> (max(0, i - 40)..min(1024, i + 40)).all { o[it] >= o[i] } && base - o[i] > height * .3f }.fold(ArrayList<Int>()) { l, i -> if (l.isEmpty() || i - l.last() > 40) l.add(i); l }
                val valleys = listOf(0) + peaks.zipWithNext { m, n -> (m..n).maxByOrNull { o[it] }!! } + 1024
                if (cap > 0 && !snowy) peaks.forEachIndexed { n, i ->
                    val deep = (base - o[i]) * cap
                    if (deep > 14) {
                        val snow = Path().apply { moveTo(x(valleys[n]) - 4, 0f); lineTo(x(valleys[n + 1]) + 4, 0f) }
                        var sx = x(valleys[n + 1]) + 4; var up = false
                        while (sx > x(valleys[n]) - 4) { snow.lineTo(sx, o[i] + deep * (if (up) .5f + rnd.nextFloat() * .25f else .85f + rnd.nextFloat() * .4f)); up = !up; sx -= 5 + rnd.nextFloat() * 11 }
                        snow.close(); drawPath(snow, paint { color = white })
                    }
                }
                val shadow = Path()
                peaks.forEachIndexed { n, i ->
                    val left = x(i) < lightX; val v = valleys[if (left) n else n + 1]; val out = if (left) 1f else -1f
                    val side = Path().apply {
                        val down = edge(x(v), o[v] - 3, bottom, -out * (.1f + rnd.nextFloat() * .15f)).reversed()
                        moveTo(down[0].x, down[0].y); down.drop(1).forEach { lineTo(it.x, it.y) }; lineTo(x(v), 0f); lineTo(x(i), 0f)
                        for (q in edge(x(i), o[i], bottom, out * (.08f + rnd.nextFloat() * .2f))) lineTo(q.x, q.y); close()
                    }
                    shadow.op(side, Path.Op.UNION)
                    // Smaller folds on the bright side.
                    val far = valleys[if (left) n + 1 else n]
                    repeat(3) { k ->
                        val at = i + ((far - i) * (.22f + k * .24f + rnd.nextFloat() * .12f)).toInt(); val y0 = o[at] - 2; val y1 = y0 + 26 + rnd.nextFloat() * height * .4f
                        val a = edge(x(at), y0, y1, out * .35f); val wide = 9f + rnd.nextFloat() * 17
                        shadow.op(Path().apply { moveTo(a[0].x, a[0].y); a.drop(1).forEach { lineTo(it.x, it.y) }; lineTo(x(at) - out * wide * .4f, (y0 + y1) / 2); close() }, Path.Op.UNION)
                    }
                }
                val deep = Artwork.mix(tint, if (dark > .5f) col[0] else Artwork.mix(col[3], col[1], .35f), .55f)
                drawPath(shadow, paint { shader = LinearGradient(0f, o.min(), 0f, base + 30, a(deep, relief), a(deep, relief * .12f), Shader.TileMode.CLAMP) })
                restore()
                // The edge that catches the light.
                val rim = Path()
                for (i in 0 until 1024) if ((o[i + 1] > o[i]) == (x(i) < lightX)) { rim.moveTo(x(i), o[i] + .6f); rim.lineTo(x(i + 1), o[i + 1] + .6f) }
                drawPath(rim, paint { style = Paint.Style.STROKE; strokeWidth = 1.5f; strokeCap = Paint.Cap.ROUND; color = a(light, .5f * (.3f + .7f * clear) * (1 - near * .7f)) })
            }
            if (firs > 0) {
                val trees = Path(); val bright = Path(); var i = 0
                while (i < 1024) { if (o[i] < base - 7) fir(trees, bright, x(i), o[i] + 5, firs * (.45f + rnd.nextFloat() * .75f)); i += (firs * (.12f + rnd.nextFloat() * .32f)).toInt().coerceAtLeast(2) }
                wood(trees, bright, if (snowy) Artwork.mix(tint, col[3], .55f) else tint, white, firs)
                if (!snowy) { save(); clipRect(-EDGE, base, W + EDGE, bottom); drawPath(trees, paint { shader = LinearGradient(0f, base, 0f, low, a(haze, 0f), haze, Shader.TileMode.CLAMP) }); restore() }
            }
            // A breath of light on the slopes that face the sun or moon.
            save(); clipPath(p)
            drawCircle(lightX, base - height * .6f, 420f, paint { shader = RadialGradient(lightX, base - height * .6f, 420f, a(light, .15f * (1 - near * .8f)), a(light, 0f), Shader.TileMode.CLAMP) })
            restore()
            more()
        }
        return Layer(image, top, .15f + near)
    }

    /** Trees with a brighter side towards the light, or powdered with snow. */
    private fun Canvas.wood(trees: Path, bright: Path, tint: Int, white: Int, size: Float) {
        drawPath(trees, paint { color = tint })
        drawPath(bright, paint { color = if (snowy) a(white, .72f) else Artwork.mix(tint, Artwork.mix(col[2], light, .5f), if (size > 100) .1f else .16f) })
    }

    private fun fir(p: Path, bright: Path, x: Float, y: Float, h: Float) {
        val w = h * .21f; val tiers = (h / 9).toInt().coerceIn(5, 15); val out = if (x < lightX) 1f else -1f
        val wide = FloatArray(2 * tiers) { .82f + rnd.nextFloat() * .36f }
        /** The outline of one side, from the tip down. */
        fun side(s: Float, from: Int, inner: Float = .55f) = (1..tiers).flatMap { t -> val f = t / tiers.toFloat(); listOf(PointF(x + s * w * f * wide[from + t - 1], y - h + h * f), PointF(x + s * w * f * inner, y - h + h * f - h * .22f / tiers)) }
        p.moveTo(x, y - h); side(1f, 0).forEach { p.lineTo(it.x, it.y) }; side(-1f, tiers).reversed().forEach { p.lineTo(it.x, it.y) }; p.close()
        val lit = side(out, if (out > 0) 0 else tiers)
        // Each layer of branches is bright at its outer end.
        for (t in 0 until tiers) {
            val tip = lit[2 * t]; val f = (t + 1f) / tiers; val above = if (t == 0) PointF(x, y - h) else lit[2 * t - 1]
            bright.moveTo(above.x, above.y); bright.lineTo(tip.x, tip.y); bright.lineTo(x + out * w * f * .34f, tip.y - h * .3f / tiers); bright.lineTo(x + out * w * f * .1f, tip.y - h * .75f / tiers); bright.close()
        }
    }

    /** A hut by the water, with light in its windows once it gets dark. */
    private fun Canvas.cabin(x: Float, y: Float, k: Float) {
        val wall = Artwork.mix(col[3], Color.rgb(120, 72, 48), .42f * (1 - dark * .6f)); val roof = if (snowy) Color.rgb(214, 224, 240) else Artwork.mix(wall, col[3], .6f)
        val lamp = Artwork.mix(Artwork.mix(col[3], col[2], .5f), Color.rgb(255, 208, 120), if (sun < 3) 1f else 0f)
        if (sun < 3) drawCircle(x + 15 * k, y - 8 * k, 44 * k, paint { shader = RadialGradient(x + 15 * k, y - 8 * k, 44 * k, a(lamp, .38f), a(lamp, 0f), Shader.TileMode.CLAMP) })
        drawRect(x, y - 15 * k, x + 30 * k, y, paint { color = wall })
        drawRect(x + 23 * k, y - 31 * k, x + 26 * k, y - 20 * k, paint { color = roof })
        drawPath(Path().apply { moveTo(x - 4 * k, y - 14 * k); lineTo(x + 15 * k, y - 29 * k); lineTo(x + 34 * k, y - 14 * k); close() }, paint { color = roof })
        for (n in 0..1) drawRect(x + (5 + n * 13) * k, y - 11 * k, x + (12 + n * 13) * k, y - 5 * k, paint { color = lamp })
    }

    /** From far to near. */
    val ranges: List<Layer> = when (place) {
        PaintedPlace.LAKE -> listOf(range(470f, 215f, .5f, .22f, 520f, relief = .62f, cap = .42f), range(500f, 150f, .5f, .44f, 520f, relief = .6f, cap = .2f), range(520f, 85f, .5f, .72f, 520f, 21f) { cabin(292f, 519f, 1.15f) })
        PaintedPlace.FOREST -> listOf(range(430f, 175f, .5f, .2f, H, relief = .5f, cap = .3f), range(480f, 130f, .48f, .36f, H, relief = .42f), range(540f, 105f, .46f, .53f, H, 17f), range(610f, 90f, .44f, .74f, H, 36f), range(710f, 75f, .42f, .95f, H, 78f))
        PaintedPlace.SEA -> listOf(range(502f, 105f, .46f, .24f, 500f, relief = .5f), range(506f, 46f, .44f, .46f, 500f, relief = .45f))
        PaintedPlace.AURORA -> listOf(range(520f, 200f, .51f, .36f, H, relief = .62f, cap = .4f), range(590f, 130f, .5f, .64f, H, 17f), range(715f, 80f, .43f, .95f, H, 70f))
    }

    /** The lake or sea: the picture above it, upside down and softened, with quiet ripples. */
    var water: Bitmap? = shore?.let { y0 ->
        val mirror = picture(y0, H, 1f) {
            save(); translate(0f, 2 * y0); scale(1f, -1f)
            drawBitmap(sky, null, RectF(-EDGE, 0f, W + EDGE, H), paint { })
            for (l in ranges) drawBitmap(l.image, null, RectF(-EDGE, l.top, W + EDGE, l.top + l.image.height / SHARP), paint { })
            restore()
        }
        picture(y0, H) {
            // Line by line, each pushed a little to the side: the closer, the wilder.
            val from = Rect(); val to = RectF()
            for (n in 0 until mirror.height step 2) {
                val f = n / mirror.height.toFloat(); val push = (sin(n * .55f / (1 + f * 2.2f)) + .5f * sin(n * 1.7f / (1 + f * 2) + 1)) * (.6f + f * 9)
                from.set(0, n, mirror.width, min(n + 2, mirror.height)); to.set(-EDGE - 14 + push, y0 + n, W + EDGE + 14 + push, y0 + n + 2.4f); drawBitmap(mirror, from, to, paint { })
            }
            drawRect(-EDGE, y0, W + EDGE, H, paint { shader = LinearGradient(0f, y0, 0f, H, a(col[3], .16f), a(col[3], .86f), Shader.TileMode.CLAMP) })
            repeat(230) {
                val f = rnd.nextFloat().pow(1.5f); val y = y0 + 2 + f * (H - y0); val w = 14f + f * 130 * rnd.nextFloat(); val px = rnd.nextFloat() * W
                drawLine(px - w, y, px + w, y, paint { strokeWidth = .7f + f * 1.6f; strokeCap = Paint.Cap.ROUND; color = a(if (it % 3 == 0) Artwork.mix(col[2], Color.WHITE, .25f) else col[3], .07f + rnd.nextFloat() * .14f) })
            }
            drawRect(-EDGE, y0, W + EDGE, y0 + 1.3f, paint { color = a(Artwork.mix(col[2], Color.WHITE, .3f), .3f) })
        }
    }

    /** What stands close by, at both sides, so that the middle stays free. */
    val front: Layer = run {
        val top = 330f; val ink = Artwork.mix(col[3], Color.BLACK, .25f); val white = Artwork.mix(Color.rgb(226, 235, 250), Color.rgb(62, 86, 136), dark * .7f)
        Layer(picture(top, H + 6) {
            if (place == PaintedPlace.SEA) {
                // A headland with a lighthouse.
                val rock = Path().apply { moveTo(-EDGE, H + 6); lineTo(-EDGE, 560f); lineTo(20f, 552f); lineTo(96f, 566f); lineTo(150f, 562f); lineTo(196f, 590f); lineTo(232f, 598f); lineTo(262f, 640f); lineTo(318f, 662f); lineTo(352f, 700f); lineTo(400f, H + 6); close() }
                drawPath(rock, paint { color = ink })
                save(); clipPath(rock)
                for (q in listOf(floatArrayOf(-70f, 560f, 20f, 552f, 48f, 604f, -30f, 640f), floatArrayOf(150f, 562f, 196f, 590f, 184f, 662f, 128f, 616f), floatArrayOf(232f, 598f, 262f, 640f, 258f, 706f, 212f, 662f), floatArrayOf(318f, 662f, 352f, 700f, 340f, 726f, 296f, 708f)))
                    drawPath(Path().apply { moveTo(q[0], q[1]); for (n in 1..3) lineTo(q[2 * n], q[2 * n + 1]); close() }, paint { color = Artwork.mix(ink, Artwork.mix(col[2], light, .4f), .11f) })
                restore()
                if (snowy) drawPath(Path().apply { moveTo(-EDGE, 560f); lineTo(20f, 552f); lineTo(96f, 566f); lineTo(150f, 562f); lineTo(196f, 590f); lineTo(150f, 572f); lineTo(90f, 576f); lineTo(20f, 562f); lineTo(-EDGE, 572f); close() }, paint { color = white })
                val cx = 96f; val foot = 568f; val wall = Artwork.mix(Color.rgb(238, 236, 230), col[3], .12f + dark * .62f); val red = Artwork.mix(Color.rgb(206, 66, 54), col[3], .12f + dark * .6f)
                val tower = Path().apply { moveTo(cx - 15, foot); lineTo(cx - 9, 430f); lineTo(cx + 9, 430f); lineTo(cx + 15, foot); close() }
                drawPath(tower, paint { color = wall }); save(); clipPath(tower)
                for (n in 0..1) drawRect(cx - 20, 458f + n * 50, cx + 20, 483f + n * 50, paint { color = red })
                drawRect(cx - 20, 420f, cx - 3, foot, paint { color = a(col[3], .28f) }); restore()
                drawRect(cx - 13, 426f, cx + 13, 430f, paint { color = ink }); drawRect(cx - 7, 411f, cx + 7, 426f, paint { color = if (sun < 3) Color.rgb(255, 232, 170) else Artwork.mix(wall, col[1], .4f) })
                drawPath(Path().apply { moveTo(cx - 10, 411f); lineTo(cx, 400f); lineTo(cx + 10, 411f); close() }, paint { color = red })
            } else {
                val ground = Path().apply { moveTo(-EDGE, H + 6); lineTo(-EDGE, 664f); quadTo(70f, 650f, 210f, 694f); quadTo(290f, 716f, 380f, H + 6); close(); moveTo(W + EDGE, H + 6); lineTo(W + EDGE, 672f); quadTo(1210f, 664f, 1110f, 698f); quadTo(1050f, 716f, 990f, H + 6); close() }
                val trees = Path(); val bright = Path()
                for ((fx, tall) in listOf(-34f to 300f, 38f to 236f, 96f to 170f, 142f to 104f, 188f to 62f, 1322f to 318f, 1256f to 214f, 1206f to 138f, 1158f to 78f)) fir(trees, bright, fx + rnd.nextFloat() * 14, 700f, tall * (.9f + rnd.nextFloat() * .16f))
                wood(trees, bright, ink, white, 200f)
                drawPath(ground, paint { color = if (snowy) Artwork.mix(white, col[3], .3f) else ink })
                // Blades of grass along the edge.
                if (!snowy) repeat(150) { n -> val left = n % 2 == 0; val gx = if (left) rnd.nextFloat() * 300 - 40 else W + 40 - rnd.nextFloat() * 240
                    val gy = if (left) 672f + maxOf(0f, gx - 60) * .19f else 676f + maxOf(0f, 1200 - gx) * .2f; val t = 7 + rnd.nextFloat() * 15; val bend = (rnd.nextFloat() - .5f) * 12
                    drawPath(Path().apply { moveTo(gx - 1.4f, gy + 8); quadTo(gx, gy - t * .4f, gx + bend, gy - t); quadTo(gx + 1.6f, gy - t * .3f, gx + 1.6f, gy + 8); close() }, paint { color = ink }) }
            }
        }, top, 1.45f)
    }
    /** Where the lamp of the lighthouse is, if it burns. */
    val lamp: PointF? = if (place == PaintedPlace.SEA && sun < 3) PointF(96f, 418f) else null
    val day = sun > -2 && mood.fall == Fall.NONE && mood.cloud < .8f

    /** Two curtains of northern lights that sway against each other. */
    var curtains: List<Bitmap> = if (place != PaintedPlace.AURORA || dark < .5f) emptyList() else List(2) { n ->
        picture(0f, 500f, .4f) {
            val p1 = rnd.nextFloat() * 6; val p2 = rnd.nextFloat() * 6
            var px = -EDGE
            while (px < W + EDGE) {
                val u = px / W
                val foot = 330f - n * 50 + 58 * sin(u * 5.2f + p1) + 24 * sin(u * 12f + p2)
                val tall = 150f + 110 * (.5f + .5f * sin(u * 8f + p2)) + rnd.nextFloat() * 42
                val k = (.32f + .34f * sin(u * 6.5f + p1 * 2).pow(2)) * (.75f + rnd.nextFloat() * .25f) * sin(PI * ((u + .06f) / 1.12f).coerceIn(0f, 1f)).toFloat().pow(.6f)
                drawRect(px, foot - tall, px + 5, foot + 26, paint {
                    shader = LinearGradient(0f, foot - tall, 0f, foot + 26, intArrayOf(0, a(Color.rgb(120, 80, 220), k * .45f), a(Color.rgb(50, 225, 160), k), a(Color.rgb(130, 255, 190), k * .9f), 0), floatArrayOf(0f, .35f, .74f, .88f, 1f), Shader.TileMode.CLAMP)
                })
                px += 5
            }
        }
    }

    /** Banks of cloud that cross the sky in two layers. */
    var clouds: List<Bitmap> = if (mood.cloud < .15f) emptyList() else List(2) { n ->
        picture(0f, 420f) {
            val body = if (dark > .5f) Artwork.mix(col[2], col[0], .42f) else Artwork.mix(col[2], Color.WHITE, .3f - mood.cloud * .15f)
            val shade = if (dark > .5f) Artwork.mix(col[1], col[0], .3f) else Artwork.mix(col[1], col[2], .45f - mood.cloud * .2f)
            repeat((4 + mood.cloud * 12).toInt()) {
                val cx = rnd.nextFloat() * W; val foot = 70f + rnd.nextFloat() * (if (n == 0) 290 else 190); val w = 80f + rnd.nextFloat() * 150
                // Round heads on a flat foot.
                val puffs = Path(); var px = cx - w
                while (px < cx + w) { val u = (px - cx) / w; val r = (12f + rnd.nextFloat() * 20) * (1.15f - u * u) + 6; puffs.addCircle(px, foot - r * .35f - (1 - u * u) * w * .13f * rnd.nextFloat(), r, Path.Direction.CW); px += r * .85f }
                puffs.addRoundRect(cx - w - 16, foot - 13, cx + w + 16, foot, 7f, 7f, Path.Direction.CW)
                val warm = Artwork.mix(body, light, (.55f - hypot(cx - lightX, foot - lightY) / 1500).coerceIn(.05f, .5f) * (if (dark > .5f) .35f else 1f))
                val strong = .5f + mood.cloud * .36f; val out = if (cx < lightX) -1f else 1f
                save(); clipRect(-EDGE, 0f, W + EDGE, foot); clipPath(puffs)
                drawPath(puffs, paint { color = a(warm, strong) })
                // Everything but the edge towards the light lies in shade.
                translate(out * 4, 6f); drawPath(puffs, paint { shader = LinearGradient(0f, foot - 60, 0f, foot, a(Artwork.mix(warm, shade, .45f), strong), a(shade, strong * .75f), Shader.TileMode.CLAMP) })
                restore()
            }
        }
    }

    /** A bank of mist that drifts between the hills. */
    var mist: Bitmap = picture(0f, 200f, .3f) {
        repeat(34) {
            val mx = rnd.nextFloat() * W; val w = 120f + rnd.nextFloat() * 220; val my = 100f + (rnd.nextFloat() - .5f) * 70
            drawOval(mx - w, my - 22, mx + w, my + 22, paint { color = a(Artwork.mix(col[2], Color.WHITE, .12f), .1f); maskFilter = blur(24f) })
        }
    }

    /** Does something with every layer, and keeps what comes back. */
    fun each(f: (Bitmap) -> Bitmap) {
        sky = f(sky); water = water?.let(f); curtains = curtains.map(f); clouds = clouds.map(f); mist = f(mist)
        for (l in ranges + front) l.image = f(l.image)
    }

    /** Once painted, the layers only need to be in the memory for graphics, not a second time in the app's. */
    fun settle() = apply { each { b -> b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b } }
}

/** Shows a painted landscape: its layers glide past each other. The clock stands behind the mountains. */
class PaintedView(c: Context, private val land: Painted, font: Typeface) : SaverView(c, font, 1 - land.dark, land.mood) {
    override fun free() { super.free(); land.each { it.recycle(); it } }
    private val veil = Paint(Paint.DITHER_FLAG).apply { if (land.mood.fog > 0) {
        val c = land.hazeColour
        shader = LinearGradient(0f, 230f, 0f, 640f, intArrayOf(Artwork.alpha(c, 0), Artwork.alpha(c, (105 * land.mood.fog).toInt()), Artwork.alpha(c, (70 * land.mood.fog).toInt())), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
    } }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        val w = Painted.W; val h = Painted.H
        pic.alpha = 255; canvas.put(land.sky, 0f, h, glide * 7)
        for (s in land.stars) {
            dot.color = Artwork.alpha(Color.WHITE, (land.dark * (1 - land.mood.cloud * .9f) * (120 + 110 * sin(t * 1.3f + s.beat))).toInt()); canvas.drawCircle(s.x + glide * 7, s.y, s.r, dot)
        }
        if (land.dark > .6f && land.mood.cloud < .5f) shootingStar(canvas, t)
        land.curtains.forEachIndexed { i, b ->
            pic.alpha = (190 + 60 * sin(t * .21f + i * 2.4f)).toInt()
            canvas.save(); canvas.scale(1f, 1f + .06f * sin(t * .17f + i), 640f, 330f); canvas.put(b, 0f, 500f, 46 * sin(t * .09f + i * 2)); canvas.restore()
        }
        land.clouds.forEachIndexed { i, b ->
            pic.alpha = 235; canvas.put(b, 0f, 420f, glide * (22 + i * 26) + if (i == 0) 18f else -18f)
        }
        largeClock(canvas, 318f)
        land.ranges.forEachIndexed { i, l ->
            pic.alpha = 255; canvas.put(l.image, l.top, l.top + l.image.height / Painted.SHARP, glide * if (land.shore != null) 7f else 46 * l.depth) // a shore moves with its reflection
            val fog = land.mood.fog
            if (fog > 0) { canvas.drawRect(0f, 230f, w, h + 2, veil); pic.alpha = (255 * fog).toInt(); repeat(if (fog > .6f) 3 else 1) { n -> canvas.put(land.mist, 330f + i * 62 + n * 34, 530f + i * 62 + n * 34, (50 + n * 24) * sin(t * .04f + i * 2 + n * 1.7f)) } }
            else if (land.shore == null && i in 1..2) { pic.alpha = 215; canvas.put(land.mist, 400f + i * 70, 560f + i * 70, 60 * sin(t * .035f + i * 2)) }
        }
        land.water?.let { b ->
            val y0 = land.shore!!; pic.alpha = 255; canvas.put(b, y0, h, glide * 7)
            for (i in 0 until 60) {
                val f = (i / 60f).pow(1.35f); val beat = sin(t * (.7f + i % 7 * .13f) + i * 1.9f)
                if (beat < 0) continue
                val half = (5 + f * 30) * (.4f + .6f * beat); val x = land.lightX + glide * 7 + sin(i * 12.99f) * (8 + f * 62)
                dot.color = Artwork.alpha(land.light, (150 * beat * (1 - f * .55f)).toInt())
                box.set(x - half, y0 + 3 + f * 200, x + half, y0 + 4.2f + f * 202); canvas.drawRoundRect(box, 1.5f, 1.5f, dot)
            }
        }
        if (land.day) birds(canvas, t)
        land.front.let { l ->
            val dx = glide * 46 * l.depth
            land.lamp?.let { p ->
                // The beam turns: long when it points to the side, short when it points here.
                val turn = cos(t * .5f); val long = 560 * turn; val x = p.x + dx
                beam.shader = LinearGradient(x, 0f, x + long, 0f, Color.argb((70 * abs(turn)).toInt(), 255, 236, 180), 0, Shader.TileMode.CLAMP)
                cone.rewind(); cone.moveTo(x, p.y - 3); cone.lineTo(x + long, p.y - 44 * abs(turn)); cone.lineTo(x + long, p.y + 30 * abs(turn)); cone.lineTo(x, p.y + 3); cone.close(); canvas.drawPath(cone, beam)
                val s = 26 + 20 * sin(t * .5f).coerceAtLeast(0f); glow.shader = RadialGradient(x, p.y, s, Color.argb(150, 255, 236, 180), 0, Shader.TileMode.CLAMP); canvas.drawCircle(x, p.y, s, glow)
            }
            pic.alpha = 255; canvas.put(l.image, l.top, l.top + l.image.height / Painted.SHARP, dx)
        }
        if (land.water != null && land.mood.fog > 0) { canvas.drawRect(0f, 230f, w, h + 2, veil); pic.alpha = (255 * land.mood.fog).toInt(); canvas.put(land.mist, land.shore!! - 110, land.shore + 90, 70 * sin(t * .05f)) }
    }

    private val beam = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val cone = Path()
    private val wing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Artwork.alpha(land.ink, 190) }

    /** A few birds that cross the sky by day. */
    private fun birds(c: Canvas, t: Float) {
        for (i in 0 until 5) {
            val x = 180f + t * 9 + i * 27 + (i % 2) * 12; val y = 372f - t * .7f + abs(i - 2) * 13 + 4 * sin(t * .6f + i); val s = 7f + i % 3
            val up = 4.5f * sin(t * (4.2f + i * .3f) + i * 1.7f) * (if (sin(t * .5f + i) > -.2f) 1f else .25f)
            cone.rewind(); cone.moveTo(x - s, y - up); cone.quadTo(x - s * .45f, y - up * .7f - 2, x, y); cone.quadTo(x + s * .45f, y - up * .7f - 2, x + s, y - up); c.drawPath(cone, wing)
        }
    }
}
