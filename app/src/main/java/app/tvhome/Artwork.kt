package app.tvhome

import android.graphics.*
import kotlin.math.ceil
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Atmospheric background of each tile: soft light in the app's colour and one quiet, glass-like motif.
 * Everything is drawn here, so no third-party artwork is needed.
 */
object Artwork {
    const val W = 1280
    const val H = 720
    /** Full size for a Full HD page. Drawn with SHARP the same picture has one and a half times as many points in each direction. */
    const val SHARP = 1.5f
    private fun page(k: Float) = Bitmap.createBitmap((W * k).toInt(), (H * k).toInt(), Bitmap.Config.ARGB_8888)
    /** Centre of the motif: right of the title, left of the clock, above the cards. */
    private const val FX = 800f
    private const val FY = 262f

    fun alpha(c: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
    fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    private fun paint(block: Paint.() -> Unit) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply(block)
    private fun blur(r: Float) = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)

    private fun Canvas.glow(x: Float, y: Float, r: Float, c: Int, a: Int) = drawCircle(x, y, r, paint {
        shader = RadialGradient(x, y, r, intArrayOf(alpha(c, a), alpha(c, (a * .55f).toInt()), alpha(c, (a * .16f).toInt()), alpha(c, 0)),
            floatArrayOf(0f, .3f, .65f, 1f), Shader.TileMode.CLAMP)
    })

    /**
     * A flat piece of coloured glass. It looks sharp because everything on it has a clean edge: a body in full colour, a reflection
     * that ends in a line, a bevel along the inside and a fine bright rim. Only the shadow and the light around it are soft.
     */
    private fun Canvas.glass(p: Path, c: Int, edge: Float = 1.6f, strength: Float = 1f) {
        val b = RectF().also { p.computeBounds(it, true) }
        fun a(v: Int) = (v * strength).toInt()
        val out = saveLayer(null, null) // light and shadow only around the shape, so that they do not muddy it
        drawPath(p, paint { color = alpha(c, a(120)); maskFilter = blur(30f) })
        save(); translate(0f, 12f); drawPath(p, paint { color = alpha(Color.BLACK, a(120)); maskFilter = blur(16f) }); restore()
        drawPath(p, paint { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        restoreToCount(out)
        drawPath(p, paint { shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(alpha(mix(c, Color.WHITE, .42f), a(252)), alpha(c, a(246)), alpha(mix(c, Color.BLACK, .42f), a(250))), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) })
        save(); clipPath(p)
        // The reflection: the upper left half, cut off along a slanted line.
        drawPath(polygon(PointF(b.left, b.top), PointF(b.left + b.width() * .78f, b.top), PointF(b.left + b.width() * .22f, b.bottom), PointF(b.left, b.bottom)), paint {
            shader = LinearGradient(b.left, b.top, b.centerX(), b.bottom, alpha(Color.WHITE, a(62)), alpha(Color.WHITE, a(10)), Shader.TileMode.CLAMP) })
        drawPath(p, paint { style = Paint.Style.STROKE; strokeWidth = edge * 5; shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(alpha(Color.WHITE, a(120)), alpha(Color.WHITE, a(14)), alpha(Color.BLACK, a(80))), null, Shader.TileMode.CLAMP) })
        restore()
        drawPath(p, paint { style = Paint.Style.STROKE; strokeWidth = edge; strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(alpha(Color.WHITE, a(255)), alpha(mix(c, Color.WHITE, .55f), a(170)), alpha(mix(c, Color.WHITE, .75f), a(215))), null, Shader.TileMode.CLAMP) })
    }

    /** Fine bright points and a few clear rings. */
    /** Where the clock, the date and the weather stand: nothing small floats behind them. */
    private fun clockCorner(x: Float, y: Float) = x > 975f && y < 235f
    private fun Canvas.dust(rnd: Random, n: Int, c: Int, x0: Float = 590f, x1: Float = 1250f, y0: Float = 40f, y1: Float = 440f) = repeat(n) { i ->
        val x = x0 + rnd.nextFloat() * (x1 - x0); val y = y0 + rnd.nextFloat() * (y1 - y0); val tint = mix(c, Color.WHITE, .3f + rnd.nextFloat() * .6f)
        val size = rnd.nextFloat(); val shine = rnd.nextInt(140)
        if (clockCorner(x, y)) return@repeat
        if (i % 6 == 5) { val r = 4f + size * 6
            drawCircle(x, y, r, paint { color = alpha(tint, 40) }); drawCircle(x, y, r, paint { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = alpha(tint, 150) })
        } else drawCircle(x, y, .9f + size * 1.9f, paint { color = alpha(tint, 110 + shine) })
    }

    /** A star with four long points. */
    private fun star(x: Float, y: Float, r: Float, thin: Float = .1f) = Path().apply {
        for (i in 0 until 8) { val q = if (i % 2 == 0) r else r * thin * 1.4f; val g = PI * i / 4 - PI / 2; val px = x + q * cos(g).toFloat(); val py = y + q * sin(g).toFloat(); if (i == 0) moveTo(px, py) else lineTo(px, py) }
        close()
    }

    private fun Canvas.beam(x: Float, y: Float, angle: Float, spread: Float, length: Float, c: Int, a: Int) {
        val g1 = Math.toRadians((angle - spread).toDouble()); val g2 = Math.toRadians((angle + spread).toDouble())
        val p = Path().apply {
            moveTo(x, y); lineTo(x + length * cos(g1).toFloat(), y + length * sin(g1).toFloat())
            lineTo(x + length * cos(g2).toFloat(), y + length * sin(g2).toFloat()); close()
        }
        drawPath(p, paint { shader = RadialGradient(x, y, length, alpha(c, a), alpha(c, 0), Shader.TileMode.CLAMP); maskFilter = blur(16f) })
    }

    private fun circle(x: Float, y: Float, r: Float) = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
    private fun rounded(x: Float, y: Float, w: Float, h: Float, r: Float) = Path().apply { addRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, r, r, Path.Direction.CW) }
    /** Outline of a thick line, so the PlayStation symbols become glass tubes. */
    private fun tube(p: Path, w: Float) = Path().also { out ->
        Paint().apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }.getFillPath(p, out)
        out.op(out, Path(), Path.Op.UNION)
    }

    private fun polygon(vararg p: PointF) = Path().apply { moveTo(p[0].x, p[0].y); for (i in 1 until p.size) lineTo(p[i].x, p[i].y); close() }

    /** Play triangle with soft corners. */
    private fun tri(x: Float, y: Float, s: Float): Path {
        val p = Path().apply { moveTo(x - 62 * s, y - 88 * s); lineTo(x + 92 * s, y); lineTo(x - 62 * s, y + 88 * s); close() }
        return Path().also { o ->
            Paint().apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 34 * s; strokeJoin = Paint.Join.ROUND }.getFillPath(p, o)
            o.op(o, Path(), Path.Op.UNION)
        }
    }

    /** A real football: the 12 pentagons and the seams of a truncated icosahedron, seen from the front. */
    private fun Canvas.football(cx: Float, cy: Float, r: Float, tint: Int) {
        val f = 1.618034f
        val v = ArrayList<FloatArray>()
        for (s in listOf(-1f, 1f)) for (t in listOf(-f, f)) { v.add(floatArrayOf(0f, s, t)); v.add(floatArrayOf(s, t, 0f)); v.add(floatArrayOf(t, 0f, s)) }
        fun dist(a: FloatArray, b: FloatArray) = sqrt((0..2).sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }).toFloat()
        fun turn(p: FloatArray): FloatArray { // unit length, then tilted for a natural angle
            val n = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]); val x = p[0] / n; val y = p[1] / n; val z = p[2] / n
            val a = .42f; val b = .30f
            val y1 = y * cos(a) - z * sin(a); val z1 = y * sin(a) + z * cos(a)
            return floatArrayOf(x * cos(b) + z1 * sin(b), y1, -x * sin(b) + z1 * cos(b))
        }
        fun third(a: FloatArray, b: FloatArray) = FloatArray(3) { a[it] + (b[it] - a[it]) / 3 }
        fun arc(a: FloatArray, b: FloatArray) = (0..8).map { i -> turn(FloatArray(3) { a[it] + (b[it] - a[it]) * i / 8f }) }
        drawCircle(cx, cy, r, paint { color = alpha(tint, 95); maskFilter = blur(44f) })
        drawCircle(cx, cy, r, paint { shader = RadialGradient(cx - r * .38f, cy - r * .45f, r * 1.55f, intArrayOf(Color.rgb(250, 252, 246), Color.rgb(176, 184, 184), Color.rgb(34, 40, 44)), floatArrayOf(0f, .48f, 1f), Shader.TileMode.CLAMP) })
        save(); clipPath(circle(cx, cy, r))
        val seam = paint { style = Paint.Style.STROKE; strokeWidth = 3f; color = alpha(Color.rgb(20, 24, 28), 190) }
        for (i in v.indices) for (j in i + 1 until v.size) if (dist(v[i], v[j]) < 2.01f) {
            val pts = arc(third(v[i], v[j]), third(v[j], v[i]))
            for (k in 0 until pts.size - 1) if (pts[k][2] > 0 && pts[k + 1][2] > 0) drawLine(cx + pts[k][0] * r, cy + pts[k][1] * r, cx + pts[k + 1][0] * r, cy + pts[k + 1][1] * r, seam)
        }
        for (u in v) {
            val m = turn(u); if (m[2] < -.15f) continue
            // Corners in order around the centre of the patch.
            val e1 = FloatArray(3).also { val h = if (kotlin.math.abs(m[0]) < .9f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f); val d = h[0] * m[0] + h[1] * m[1] + h[2] * m[2]; for (k in 0..2) it[k] = h[k] - d * m[k] }
            val e2 = floatArrayOf(m[1] * e1[2] - m[2] * e1[1], m[2] * e1[0] - m[0] * e1[2], m[0] * e1[1] - m[1] * e1[0])
            val c = v.filter { it !== u && dist(it, u) < 2.01f }.map { third(u, it) }.sortedBy { q ->
                val t = turn(q); atan2(t[0] * e2[0] + t[1] * e2[1] + t[2] * e2[2], (t[0] * e1[0] + t[1] * e1[1] + t[2] * e1[2]) * sqrt(e2[0] * e2[0] + e2[1] * e2[1] + e2[2] * e2[2]) / sqrt(e1[0] * e1[0] + e1[1] * e1[1] + e1[2] * e1[2]))
            }
            val path = Path()
            c.indices.forEach { k -> arc(c[k], c[(k + 1) % c.size]).forEachIndexed { n, p ->
                val z = if (p[2] < 0) 1 / sqrt(p[0] * p[0] + p[1] * p[1]) else 1f
                if (k == 0 && n == 0) path.moveTo(cx + p[0] * r * z, cy + p[1] * r * z) else path.lineTo(cx + p[0] * r * z, cy + p[1] * r * z)
            } }
            path.close(); drawPath(path, paint { color = Color.rgb(20, 24, 28) })
        }
        drawCircle(cx, cy, r, paint { shader = RadialGradient(cx - r * .3f, cy - r * .4f, r * 1.4f, intArrayOf(alpha(Color.BLACK, 0), alpha(Color.BLACK, 0), alpha(Color.BLACK, 175)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
        restore()
        drawArc(cx - r, cy - r, cx + r, cy + r, 20f, 130f, false, paint { style = Paint.Style.STROKE; strokeWidth = 4f; color = alpha(tint, 215); maskFilter = blur(2.4f) })
    }

    /** An icon that is a whole picture, with round corners. */
    fun rounded(b: Bitmap): Bitmap = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also {
        val r = b.width * .2f; Canvas(it).drawRoundRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
    }

    /** A picture of one's own over the whole page. What is too high is cut off, a little more at the bottom than at the top. */
    fun photo(b: Bitmap, k: Float): Bitmap = page(k).also {
        val z = maxOf(it.width / b.width.toFloat(), it.height / b.height.toFloat()); val x = (it.width - b.width * z) / 2; val y = (it.height - b.height * z) * .35f
        Canvas(it).drawBitmap(b, null, RectF(x, y, x + b.width * z, y + b.height * z), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    }

    /** Quiet page background: a wide glow of one colour from the top right. Small, as it is only soft light. */
    fun ambient(c: Int): Bitmap = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).apply {
            drawColor(Color.rgb(8, 9, 12))
            glow(400f, -10f, 330f, mix(c, Color.BLACK, .25f), 150)
            glow(60f, 290f, 240f, mix(c, Color.rgb(40, 60, 150), .5f), 46)
        }
    }

    /** The same light in the colours of two teams, one on each side. */
    fun ambient(home: Int, away: Int): Bitmap = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).apply {
            drawColor(Color.rgb(8, 9, 12))
            glow(10f, 40f, 330f, mix(home, Color.BLACK, .1f), 215)
            glow(450f, 20f, 340f, mix(away, Color.BLACK, .1f), 225)
        }
    }

    /** The colour of a sport, behind its pages. */
    fun tint(g: Group) = when (g) {
        Group.FOOTBALL -> Color.rgb(70, 110, 96); Group.MOTOR -> Color.rgb(190, 44, 40); Group.TENNIS -> Color.rgb(140, 160, 52); Group.BASKETBALL -> Color.rgb(204, 98, 40); Group.GRIDIRON -> Color.rgb(136, 88, 58)
        Group.HOCKEY -> Color.rgb(60, 130, 190); Group.BASEBALL -> Color.rgb(64, 84, 170); Group.RUGBY -> Color.rgb(44, 130, 84); Group.AUSSIE -> Color.rgb(200, 150, 48); Group.GOLF -> Color.rgb(66, 140, 74); Group.FIGHT -> Color.rgb(168, 40, 50)
    }

    /** The strongest colour in an app's icon or banner. */
    fun mainColour(d: android.graphics.drawable.Drawable): Int {
        val b = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val old = d.copyBounds(); d.setBounds(0, 0, 24, 24); d.draw(Canvas(b)); d.bounds = old
        var r = 0f; var g = 0f; var u = 0f; var n = .001f; val hsv = FloatArray(3)
        for (y in 0 until 24) for (x in 0 until 24) {
            val p = b.getPixel(x, y); if (Color.alpha(p) < 128) continue
            Color.colorToHSV(p, hsv); val w = hsv[1] * hsv[1] * hsv[2] + .002f
            r += Color.red(p) * w; g += Color.green(p) * w; u += Color.blue(p) * w; n += w
        }
        return if (n < .4f) Color.rgb(90, 100, 130) else Color.rgb((r / n).toInt(), (g / n).toInt(), (u / n).toInt())
    }

    /** Set once at the start; scenes computed in 3D (see tools/pictures) come with the app. */
    var resources: android.content.res.Resources? = null
    @Volatile var pictures = Pictures.DRAWN
    private fun computed(scene: Scene, style: Pictures): Int {
        if (style != Pictures.SOLID) return 0
        val light = Look.light
        return when (scene) {
            Scene.CONSOLE -> if (light) R.drawable.scene_console_light else R.drawable.scene_console
            Scene.HANDHELD -> if (light) R.drawable.scene_handheld_light else R.drawable.scene_handheld
            Scene.CINEMA -> if (light) R.drawable.scene_cinema_light else R.drawable.scene_cinema
            Scene.PLAY -> if (light) R.drawable.scene_play_light else R.drawable.scene_play
            Scene.ANIME -> if (light) R.drawable.scene_anime_light else R.drawable.scene_anime
            Scene.STARRY -> if (light) R.drawable.scene_starry_light else R.drawable.scene_starry
            Scene.SCREENS -> if (light) R.drawable.scene_screens_light else R.drawable.scene_screens
            Scene.FOOTBALL -> if (light) R.drawable.scene_football_light else R.drawable.scene_football
            Scene.EQUALIZER -> if (light) R.drawable.scene_equalizer_light else R.drawable.scene_equalizer
            Scene.VINYL -> if (light) R.drawable.scene_vinyl_light else R.drawable.scene_vinyl
            Scene.SHIELD -> if (light) R.drawable.scene_shield_light else R.drawable.scene_shield
            Scene.PAD, Scene.DECK, Scene.OWN, Scene.LIGHT, Scene.PHOTO -> 0
        }
    }
    /** True for pictures that have a light version of their own, so that nothing has to be turned round. */
    fun hasLight(tile: Tile, style: Pictures = pictures) = ownCorner(style) || computed(tile.scene, style) != 0

    internal val base get() = if (Look.light) Color.rgb(243, 244, 248) else Color.rgb(8, 9, 12)

    /** The neighbour of a colour: red goes with violet, green with blue. */
    fun neighbour(c: Int): Int {
        val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
        hsv[0] = (hsv[0] + (if (hsv[0] < 45f || hsv[0] > 330f) -46f else 48f) + 360f) % 360f; hsv[1] = maxOf(hsv[1], .6f) * .95f; hsv[2] = minOf(hsv[2], .8f)
        return Color.HSVToColor(hsv)
    }

    /** A long, slanted cloud of light without any edge. */
    class Cloud(val x: Float, val y: Float, val long: Float, val wide: Float, val angle: Float, val c: Int, val a: Int) {
        /** Made once, as a cloud that moves is drawn thirty times a second. */
        fun paint() = paint { shader = RadialGradient(0f, 0f, long, intArrayOf(alpha(c, a), alpha(c, (a * .86f).toInt()), alpha(c, (a * .5f).toInt()), alpha(c, (a * .15f).toInt()), alpha(c, 0)), floatArrayOf(0f, .25f, .5f, .77f, 1f), Shader.TileMode.CLAMP) }
        /** Moved and turned by a little. */
        fun put(on: Canvas, p: Paint, dx: Float = 0f, dy: Float = 0f, turn: Float = 0f, size: Float = 1f, strength: Float = 1f) {
            p.alpha = (255 * strength).toInt().coerceIn(0, 255)
            on.save(); on.translate(x + dx, y + dy); on.rotate(angle + turn); on.scale(size, size * wide / long); on.drawCircle(0f, 0f, long, p); on.restore()
        }
    }
    fun clouds(accent: Int): List<Cloud> { val s = if (Look.light) .62f else 1f; return listOf(
        Cloud(1190f, 330f, 620f, 330f, -30f, neighbour(accent), (150 * s).toInt()),
        Cloud(850f, 50f, 700f, 330f, -24f, accent, (205 * s).toInt()),
        Cloud(860f, 150f, 420f, 130f, -27f, mix(accent, Color.WHITE, .3f), (62 * s).toInt())) }
    /** Only there while the light moves. */
    fun ribbon(accent: Int) = Cloud(980f, 250f, 520f, 95f, -32f, mix(mix(accent, neighbour(accent), .5f), Color.WHITE, .18f), if (Look.light) 60 else 105)

    /** The three quiet styles leave room for the clock themselves: softly, so that no edge shows in the light and no logo turns grey. */
    val ownCorner get() = ownCorner(pictures)
    fun ownCorner(style: Pictures) = style == Pictures.LIGHT || style == Pictures.FILMS || style == Pictures.LOGO
    private fun Canvas.corner(a: Int, r: Float) = drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint {
        shader = RadialGradient(W - 90f, 90f, r, intArrayOf(alpha(base, a), alpha(base, (a * .92f).toInt()), alpha(base, (a * .5f).toInt()), alpha(base, (a * .14f).toInt()), alpha(base, 0)), floatArrayOf(0f, .3f, .6f, .82f, 1f), Shader.TileMode.CLAMP) })

    /** Nothing but light in the colours of the app. */
    fun light(accent: Int, k: Float = 1f): Bitmap = page(k).also { b ->
        Canvas(b).apply {
            scale(k, k); drawColor(base)
            clouds(accent).forEach { it.put(this, it.paint()) }
            corner(110, 620f)
        }
        grain(b, Random(accent))
    }

    /** The mark of an app in its own light, never larger than it is, so that it stays sharp. */
    class Logo(accent: Int, val mark: Bitmap) {
        private val s = if (Look.light) .5f else 1f
        // One point of the mark is one point of a Full HD page.
        private val z = minOf(1f, 560f / mark.width, 300f / mark.height)
        val box = RectF().apply { val w = mark.width * z; val h = mark.height * z; left = Math.round(FX * SHARP - w / 2) / SHARP; top = Math.round(FY * SHARP - h / 2) / SHARP; right = left + w / SHARP; bottom = top + h / SHARP }
        private val off = IntArray(2); private val halo = mark.extractAlpha(Paint().apply { maskFilter = blur(46f) }, off)
        private val round = (z / SHARP).let { q -> RectF(box.left + off[0] * q, box.top + off[1] * q, box.left + (off[0] + halo.width) * q, box.top + (off[1] + halo.height) * q) }
        private val deep = RectF(round).apply { offset(0f, 10f) }
        private fun shine(x: Float, y: Float, r: Float, c: Int, a: Int) = paint { shader = RadialGradient(x, y, r, intArrayOf(alpha(c, a), alpha(c, (a * .55f).toInt()), alpha(c, (a * .16f).toInt()), alpha(c, 0)), floatArrayOf(0f, .3f, .65f, 1f), Shader.TileMode.CLAMP) }
        private val far = shine(1240f, 560f, 520f, neighbour(accent), (80 * s).toInt()); private val near = shine(FX + 60, FY, 640f, accent, (120 * s * 1.35f).toInt())
        private val light = paint { isFilterBitmap = true; color = accent }; private val shadow = paint { isFilterBitmap = true; color = alpha(Color.BLACK, 110) }; private val plain = paint { isFilterBitmap = true }
        /** White on a coloured logo; on a white one that would not be seen. */
        val glint: Int = Bitmap.createScaledBitmap(mark, 24, 24, true).let { m -> val p = IntArray(576); m.getPixels(p, 0, 24, 0, 0, 24, 24)
            val seen = p.filter { it ushr 24 > 120 }; val bright = seen.count { minOf(it shr 16 and 255, it shr 8 and 255, it and 255) > 170 }
            if (bright * 2 > seen.size) mix(accent, Color.WHITE, .12f) else Color.WHITE }

        /** In a page of 1280 by 720. breath: from -1 to 1, how strong the light behind it is; 0 for the still picture. */
        fun draw(c: Canvas, breath: Float = 0f) {
            c.drawColor(base)
            far.alpha = (255 * (1 - .25f * breath)).toInt().coerceAtMost(255); c.drawCircle(1240f, 560f, 520f, far)
            near.alpha = (255 / 1.35f * (1 + .35f * breath)).toInt(); c.drawCircle(FX + 60, FY, 640f, near)
            light.alpha = (190 * s * (1 + .33f * breath)).toInt().coerceAtMost(255); c.drawBitmap(halo, null, round, light)
            if (!Look.light) c.drawBitmap(halo, null, deep, shadow)
            c.drawBitmap(mark, null, box, plain)
        }
        fun filter(f: ColorFilter?) { for (p in listOf(far, near, light, plain)) p.colorFilter = f }
        fun free() { halo.recycle(); mark.recycle() }
    }
    fun logo(accent: Int, mark: Bitmap, k: Float = 1f): Bitmap = page(k).also { b ->
        Canvas(b).apply { scale(k, k); Logo(accent, mark).draw(this) }
        grain(b, Random(accent))
    }

    /** How many posters a wall has room for. */
    const val WALL = 24

    /** Space around a tile on the sheet, so that its edges stay smooth when it is turned. */
    private const val RIM = 2

    /** All pictures of a wall on one sheet, each with round corners. draw fills the place of one. */
    fun reel(g: Grid, ground: Int = base, draw: Canvas.(Int, RectF) -> Unit): Bitmap {
        val w = (g.w * SHARP).toInt(); val h = (g.h * SHARP).toInt()
        return Bitmap.createBitmap(g.across * (w + 2 * RIM), (g.n + g.across - 1) / g.across * (h + 2 * RIM), Bitmap.Config.ARGB_8888).also { b -> Canvas(b).apply {
            drawColor(ground)
            for (i in 0 until g.n) {
                val r = RectF(0f, 0f, w.toFloat(), h.toFloat()).apply { offset((i % g.across * (w + 2 * RIM) + RIM).toFloat(), (i / g.across * (h + 2 * RIM) + RIM).toFloat()) }
                save(); clipPath(Path().apply { addRoundRect(r, 16f * SHARP, 16f * SHARP, Path.Direction.CW) }); draw(i, r); restore()
            }
        } }
    }

    private val from = Rect(); private val to = RectF()
    /** The tiles side by side, a little slanted. way: how far the columns have moved. Only for one thread at a time. */
    fun tiles(c: Canvas, reel: Bitmap, g: Grid, way: Float, p: Paint, from: Rect = this.from, to: RectF = this.to, ground: Int = base) {
        c.drawColor(ground); c.save(); c.rotate(-9f, g.midX, g.midY)
        val w = (g.w * SHARP).toInt() + 2 * RIM; val h = (g.h * SHARP).toInt() + 2 * RIM; val rim = RIM / SHARP; val high = g.h + Grid.GAP
        for (col in 0 until g.cols) {
            val x = g.left + col * (g.w + Grid.GAP); if (x > 1330f) break
            val y0 = -250f + (if (col % 2 == 0) 0f else high * .4255f) + way * g.direction(col)
            var row = ceil((-100f - g.h - y0) / high).toInt()
            while (y0 + row * high < g.foot) {
                val y = y0 + row * high; val i = g.at(row, col); val l = i % g.across * w; val t = i / g.across * h
                from.set(l, t, l + w, t + h); to.set(x - rim, y - rim, x + g.w + rim, y + g.h + rim); c.drawBitmap(reel, from, to, p); row++
            }
        }
        c.restore()
    }

    /** The wall as it stands still, in Full HD. It fades into the page towards the title. */
    fun wall(reel: Bitmap, g: Grid): Bitmap = page(SHARP).also { b -> Canvas(b).apply {
        scale(SHARP, SHARP); tiles(this, reel, g, 0f, paint { isFilterBitmap = true }, Rect(), RectF()); wallShade()
    } }
    private fun Canvas.wallShade() {
        drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, intArrayOf(base, base, alpha(base, 60), alpha(base, 40)), floatArrayOf(0f, .34f, .62f, 1f), Shader.TileMode.CLAMP) })
        corner(238, 540f)
        // The next match stands here, and the apps below it.
        drawRect(0f, 340f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 340f, 0f, 470f, alpha(base, 0), alpha(base, 190), Shader.TileMode.CLAMP) })
    }

    /** Everything that lies over a background and stays still while the background moves. */
    fun shade(style: Pictures): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).apply {
        if (style == Pictures.FILMS) wallShade() else if (style == Pictures.LIGHT) corner(110, 620f)
        if (Look.light) pageWash(false) else pageShade(false)
    } }.let { b -> b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b }

    /** How far one row is ahead of the one above. With too few pictures for all places, the same one comes again as far away as possible. */
    fun wallStep(n: Int, cols: Int, all: Int): Int {
        if (n >= all) return cols
        fun nearest(s: Int) = (0..6).minOf { r -> (1 - cols until cols).filter { c -> (r > 0 || c > 0) && Math.floorMod(r * s + c, n) == 0 }.minOfOrNull { c -> r * r + c * c } ?: 99 }
        return (cols until cols + n).maxByOrNull(::nearest)!!
    }

    /** A picture that fills its place; what is too much is cut off. */
    fun Canvas.fill(p: Bitmap, r: RectF) {
        val z = maxOf(r.width() / p.width, r.height() / p.height); val w = p.width * z; val h = p.height * z
        drawBitmap(p, null, RectF(r.centerX() - w / 2, r.centerY() - h / 2, r.centerX() + w / 2, r.centerY() + h / 2), paint { isFilterBitmap = true })
    }

    /** A badge on a tile in its own colour. */
    fun badge(b: Bitmap, side: Int, light: Boolean = Look.light): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { t ->
        val small = Bitmap.createScaledBitmap(b, 24, 24, true); val p = IntArray(24 * 24); small.getPixels(p, 0, 24, 0, 0, 24, 24); val c = mainColour(p)
        val (top, foot) = if (light) mix(c, Color.WHITE, .62f) to mix(c, Color.WHITE, .42f) else mix(c, Color.rgb(12, 13, 18), .45f) to mix(c, Color.rgb(12, 13, 18), .78f)
        Canvas(t).apply {
            drawRect(0f, 0f, side.toFloat(), side.toFloat(), paint { shader = LinearGradient(0f, 0f, side * .4f, side.toFloat(), top, foot, Shader.TileMode.CLAMP) })
            val z = side * .64f / maxOf(b.width, b.height); val w = b.width * z / 2; val h = b.height * z / 2; val m = side / 2f
            drawBitmap(b, null, RectF(m - w, m - h, m + w, m + h), paint { isFilterBitmap = true })
        }
    }

    /** The strong colour that covers most of a badge; grey for one in black and white. */
    fun mainColour(pixels: IntArray): Int {
        val sum = Array(12) { FloatArray(4) }
        for (c in pixels) {
            if (c ushr 24 < 160) continue
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val hi = maxOf(r, g, b); val span = hi - minOf(r, g, b)
            if (span < 50) continue
            val hue = when (hi) { r -> (g - b).toFloat() / span; g -> 2 + (b - r).toFloat() / span; else -> 4 + (r - g).toFloat() / span }.let { (it + 6) % 6 }
            sum[(hue * 2 + .5f).toInt() % 12].let { s -> val k = span / 255f; s[0] += r * k; s[1] += g * k; s[2] += b * k; s[3] += k }
        }
        val s = sum.maxByOrNull { it[3] }!!
        return if (s[3] < 4f) (255 shl 24) or 0x70747E else (255 shl 24) or (Math.round(s[0] / s[3]) shl 16) or (Math.round(s[1] / s[3]) shl 8) or Math.round(s[2] / s[3])
    }

    /** Without the black bars above and below a film. */
    fun withoutBars(b: Bitmap): Bitmap {
        val row = IntArray(b.width)
        fun black(y: Int): Boolean { b.getPixels(row, 0, b.width, 0, y, b.width, 1); return row.count { maxOf(it shr 16 and 255, it shr 8 and 255, it and 255) > 26 } < b.width / 50 }
        var top = 0; while (top < b.height / 3 && black(top)) top++
        var foot = b.height; while (foot > b.height * 2 / 3 && black(foot - 1)) foot--
        return if (top + b.height - foot < 6) b else Bitmap.createBitmap(b, 0, minOf(top + 2, b.height / 3), b.width, foot - top - 4)
    }

    /** A finished wall in the size that is wanted. */
    fun wall(full: Bitmap, k: Float): Bitmap = if (full.width == (W * k).toInt()) full.also { grain(it, Random(5)) } else page(k).also { Canvas(it).drawBitmap(full, null, Rect(0, 0, it.width, it.height), paint { isFilterBitmap = true }); full.recycle(); grain(it, Random(5)) }

    fun draw(tile: Tile, k: Float = 1f, pictures: Pictures = Artwork.pictures): Bitmap {
        val ready = computed(tile.scene, pictures)
        if (ready != 0) resources?.let { r -> BitmapFactory.decodeResource(r, ready, BitmapFactory.Options().apply { inScaled = false; inMutable = true }) }?.let { full ->
            if (full.width == (W * k).toInt() && full.isMutable) { grain(full, Random(5)); return full }
            return page(k).also { Canvas(it).drawBitmap(full, null, Rect(0, 0, it.width, it.height), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)); full.recycle(); grain(it, Random(5)) }
        }
        val bmp = page(k)
        val c = Canvas(bmp).apply { scale(k, k) }
        val a = tile.accent
        val rnd = Random(tile.name.hashCode())
        c.drawColor(mix(a, Color.rgb(7, 8, 11), .93f))
        // Light shared by every scene: a main glow, a second hue further away, a rim of light at the edge.
        fun light(second: Int, main: Int = 165) {
            c.glow(FX + 60, FY + 10, 640f, a, main)
            c.glow(1240f, 470f, 480f, second, 120)
            c.glow(430f, 40f, 420f, second, 42)
        }
        when (tile.scene) {
            Scene.CONSOLE -> {
                light(Color.rgb(124, 70, 255))
                c.dust(rnd, 40, a)
                val tri = Path().apply { moveTo(0f, -52f); lineTo(50f, 36f); lineTo(-50f, 36f); close() }
                val cross = Path().apply { moveTo(-38f, -38f); lineTo(38f, 38f); moveTo(38f, -38f); lineTo(-38f, 38f) }
                val older = tile.name == "PlayStation 4" // in shades of its blue, to be told from the PlayStation 5
                fun put(p: Path, x: Float, y: Float, s: Float, turn: Float, tone: Int) {
                    val tint = if (older) mix(tone, a, .72f) else tone
                    val m = Matrix().apply { postScale(s, s); postRotate(turn); postTranslate(x, y) }
                    c.glass(tube(Path(p).apply { transform(m) }, 25f * s), tint)
                }
                put(tri, 728f, 158f, 1.28f, -10f, Color.rgb(38, 200, 164))
                put(circle(0f, 0f, 47f), 906f, 176f, 1.26f, 0f, Color.rgb(250, 72, 104))
                put(cross, 704f, 342f, 1.16f, 8f, Color.rgb(74, 134, 255))
                put(rounded(0f, 0f, 84f, 84f, 6f), 878f, 354f, 1.1f, 14f, Color.rgb(226, 96, 208))
            }
            Scene.CINEMA -> {
                // Two film reels and the strip that runs between them.
                light(Color.rgb(255, 92, 40), 150)
                c.dust(rnd, 40, Color.rgb(255, 170, 140))
                fun reel(x: Float, y: Float, r: Float, turn: Float): Path = circle(x, y, r).also { p ->
                    for (i in 0 until 6) { val g = Math.toRadians((turn + i * 60).toDouble()); p.op(circle(x + r * .6f * cos(g).toFloat(), y + r * .6f * sin(g).toFloat(), r * .235f), Path.Op.DIFFERENCE) }
                    p.op(circle(x, y, r * .1f), Path.Op.DIFFERENCE)
                }
                val strip = Path().apply { moveTo(700f, 372f); cubicTo(790f, 420f, 850f, 462f, 1010f, 440f); cubicTo(1130f, 424f, 1180f, 380f, 1300f, 400f) }
                val film = Path().also { Paint().apply { style = Paint.Style.STROKE; strokeWidth = 58f }.getFillPath(strip, it) }
                val measure = PathMeasure(strip, false); val at = FloatArray(2); val way = FloatArray(2); var d = 12f
                val holes = Path()
                while (d < measure.length) {
                    measure.getPosTan(d, at, way)
                    val m = Matrix().apply { postRotate(Math.toDegrees(atan2(way[1], way[0]).toDouble()).toFloat()); postTranslate(at[0], at[1]) }
                    for (q in listOf(-22f, 22f)) holes.addPath(rounded(0f, q, 9f, 7f, 2f).apply { transform(m) })
                    if ((d / 18).toInt() % 3 == 0) holes.addPath(rounded(0f, 0f, 44f, 27f, 3f).apply { transform(m) })
                    d += 18f
                }
                film.op(holes, Path.Op.DIFFERENCE)
                c.glass(film, mix(a, Color.BLACK, .25f), 1.3f, .8f)
                c.glass(reel(912f, 318f, 92f, 20f), mix(a, Color.rgb(255, 110, 60), .45f), 1.5f)
                c.glass(reel(752f, 214f, 150f, 0f), a, 1.8f)
                c.glass(circle(752f, 214f, 26f).also { it.op(circle(752f, 214f, 9f), Path.Op.DIFFERENCE) }, mix(a, Color.WHITE, .5f), 1.4f)
            }
            Scene.PLAY -> {
                light(Color.rgb(255, 60, 130))
                c.dust(rnd, 40, a)
                fun play(x: Float, s: Float) = Path().apply { addPath(tri(0f, 0f, s)); transform(Matrix().apply { postTranslate(x, FY - 6) }) }
                c.glass(play(FX + 138, 1.02f), mix(a, Color.rgb(120, 0, 60), .5f), 1.3f, .75f)
                c.glass(play(FX + 62, 1.18f), mix(a, Color.rgb(150, 0, 50), .25f), 1.5f, .9f)
                c.glass(play(FX - 34, 1.36f), a, 1.8f)
            }
            Scene.ANIME -> {
                // Torii gate before a huge sun, with mountains in layers and drifting petals.
                val x = FX - 2; val y = FY - 24
                light(Color.rgb(214, 40, 110), 175)
                c.glow(x, y, 400f, Color.rgb(255, 150, 80), 150)
                c.drawCircle(x, y, 176f, paint { shader = LinearGradient(0f, y - 176, 0f, y + 176, intArrayOf(Color.rgb(255, 236, 190), Color.rgb(255, 170, 84), Color.rgb(238, 72, 62)), null, Shader.TileMode.CLAMP) })
                c.save(); c.clipPath(circle(x, y, 176f))
                for (i in 0 until 5) c.drawRect(x - 180, y + 58 + i * 22f, x + 180, y + 60.5f + i * 22f + i * 1.3f, paint { color = alpha(Color.rgb(150, 26, 58), 120) })
                c.restore()
                // Edges fade out to both sides, so that the land belongs to the page.
                fun hills(base: Float, colour: Int, vararg h: Float) { val step = 900f / (h.size - 1); val p = Path().apply { moveTo(400f, 560f); h.forEachIndexed { i, v -> lineTo(400f + i * step, base - v) }; lineTo(1300f, 560f); close() }
                    c.drawPath(p, paint { shader = ComposeShader(LinearGradient(420f, 0f, 1280f, 0f, intArrayOf(alpha(colour, 0), colour, colour, alpha(colour, 0)), floatArrayOf(0f, .22f, .8f, 1f), Shader.TileMode.CLAMP),
                        LinearGradient(0f, base, 0f, 560f, Color.BLACK, alpha(Color.BLACK, 0), Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN) }) }
                hills(424f, Color.rgb(150, 38, 62), 0f, 18f, 34f, 62f, 96f, 60f, 74f, 42f, 58f, 30f, 14f, 0f)
                hills(436f, Color.rgb(92, 20, 46), 0f, 26f, 12f, 38f, 22f, 44f, 26f, 50f, 34f, 18f, 30f, 0f)
                fun post(k: Float) = polygon(PointF(x + k * 92 - 13, y - 66), PointF(x + k * 92 + 13, y - 66), PointF(x + k * 106 + 15, y + 222), PointF(x + k * 106 - 15, y + 222))
                val red = Color.rgb(226, 48, 44)
                for (k in listOf(-1f, 1f)) { c.glass(post(k), red, 1.3f); c.glass(rounded(x + k * 106, y + 212, 42f, 26f, 4f), Color.rgb(52, 24, 32), 1.2f) }
                c.glass(rounded(x, y - 2, 272f, 22f, 3f), red, 1.3f)
                c.glass(rounded(x, y - 36, 26f, 50f, 2f), red, 1.2f)
                c.glass(Path().apply { moveTo(x - 178, y - 92); quadTo(x, y - 62, x + 178, y - 92); lineTo(x + 170, y - 62); quadTo(x, y - 36, x - 170, y - 62); close() }, red, 1.4f)
                c.glass(Path().apply { moveTo(x - 200, y - 122); quadTo(x, y - 82, x + 200, y - 122); lineTo(x + 188, y - 92); quadTo(x, y - 60, x - 188, y - 92); close() }, Color.rgb(64, 28, 38), 1.4f)
                hills(470f, Color.rgb(34, 9, 22), 0f, 14f, 24f, 18f, 30f, 22f, 26f, 18f, 30f, 20f, 10f, 0f)
                repeat(34) {
                    val q = 3.5f + rnd.nextFloat() * 7
                    val px = 600f + rnd.nextFloat() * 640; val py = 40f + rnd.nextFloat() * 380; val turn = rnd.nextFloat() * 360
                    if (clockCorner(px, py)) return@repeat
                    c.save(); c.translate(px, py); c.rotate(turn)
                    c.drawPath(Path().apply { moveTo(-q, 0f); cubicTo(-q * .3f, -q * .8f, q * .7f, -q * .6f, q, -q * .12f); lineTo(q * .72f, 0f); lineTo(q, q * .12f); cubicTo(q * .7f, q * .6f, -q * .3f, q * .8f, -q, 0f); close() },
                        paint { shader = LinearGradient(-q, -q, q, q, Color.rgb(255, 226, 232), Color.rgb(248, 140, 168), Shader.TileMode.CLAMP) }); c.restore()
                }
            }
            Scene.STARRY -> {
                light(Color.rgb(50, 80, 235), 150)
                repeat(190) { val sx = 430f + rnd.nextFloat() * 850; val sy = rnd.nextFloat() * 460; val r = .5f + rnd.nextFloat() * rnd.nextFloat() * 1.9f; val shine = 70 + rnd.nextInt(180); if (!clockCorner(sx, sy)) c.drawCircle(sx, sy, r, paint { color = alpha(Color.WHITE, shine) }) }
                repeat(9) { val sx = 620f + rnd.nextFloat() * 620; val sy = 40f + rnd.nextFloat() * 380; val r = 6f + rnd.nextFloat() * 9; if (!clockCorner(sx, sy)) c.drawPath(star(sx, sy, r), paint { color = alpha(Color.WHITE, 220) }) }
                // The path of a shooting star: many fine lines that come together at its head.
                val ox = FX - 30; val oy = FY + 88
                for (i in 0 until 9) { val r = 246f - i * 4.4f; val k = 1 - i / 9f
                    c.drawArc(ox - r, oy - r, ox + r, oy + r, 196f + i * 5, 142f - i * 5, false, paint { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = if (i == 0) 5f else 1.6f
                        shader = SweepGradient(ox, oy, intArrayOf(alpha(Color.WHITE, 0), alpha(Color.WHITE, 0), alpha(mix(a, Color.WHITE, .45f), (150 * k).toInt()), alpha(Color.WHITE, (255 * (.35f + .65f * k)).toInt())), floatArrayOf(0f, .54f, .78f, .94f)) }) }
                val g = Math.toRadians(338.0); val sx = ox + 240 * cos(g).toFloat(); val sy = oy + 240 * sin(g).toFloat()
                c.glow(sx, sy, 130f, Color.rgb(170, 235, 255), 190)
                c.drawPath(star(sx, sy, 62f, .085f), paint { color = Color.WHITE })
                c.save(); c.rotate(45f, sx, sy); c.drawPath(star(sx, sy, 26f, .12f), paint { color = Color.WHITE }); c.restore()
                c.drawCircle(sx, sy, 9f, paint { color = Color.WHITE })
                repeat(30) { val t = Math.toRadians(205.0 + rnd.nextFloat() * 125); val q = 246f + (rnd.nextFloat() - .5f) * 60; c.drawCircle(ox + q * cos(t).toFloat(), oy + q * sin(t).toFloat(), .9f + rnd.nextFloat() * 1.7f, paint { color = alpha(mix(a, Color.WHITE, .7f), 235) }) }
            }
            Scene.SCREENS -> {
                // Cinema screens floating one behind the other.
                light(Color.rgb(20, 205, 215))
                c.dust(rnd, 40, a)
                fun screen(x: Float, y: Float, w: Float, tint: Int, k: Float) {
                    val h = w * 9 / 16
                    val m = Matrix().apply { setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, floatArrayOf(x, y, x + w * .94f, y + h * .1f, x + w * .94f, y + h * .94f, x, y + h), 0, 4) }
                    c.glass(Path().apply { addRoundRect(0f, 0f, w, h, 14f, 14f, Path.Direction.CW); transform(m) }, tint, 1.7f, k)
                }
                screen(800f, 66f, 236f, mix(a, Color.rgb(20, 205, 215), .6f), .8f)
                screen(716f, 116f, 300f, mix(a, Color.rgb(20, 170, 230), .4f), .9f)
                screen(616f, 184f, 372f, a, 1f)
                c.glass(tri(790f, 290f, .42f), Color.rgb(236, 244, 255), 1.6f)
            }
            Scene.FOOTBALL -> {
                // A ball above a floodlit pitch, black with neon lines.
                c.drawColor(Color.rgb(7, 9, 11))
                c.glow(FX + 40, 520f, 620f, a, 100)
                c.glow(1230f, 40f, 420f, Color.rgb(190, 225, 235), 74)
                for ((x, g) in listOf(Pair(610f, 66f), Pair(1010f, 113f))) c.beam(x, -20f, g, 8f, 620f, Color.rgb(240, 250, 225), 95)
                fun chalk(w: Float, o: Int, soft: Float) = paint { style = Paint.Style.STROKE; strokeWidth = w; if (soft > 0) maskFilter = blur(soft); shader = RadialGradient(FX + 10, 440f, 540f, alpha(if (soft > 0) a else mix(a, Color.WHITE, .35f), o), alpha(a, 0), Shader.TileMode.CLAMP) }
                for (q in listOf(chalk(12f, 120, 9f), chalk(2.6f, 255, 0f))) { c.drawOval(FX - 230, 392f, FX + 250, 488f, q); c.drawLine(300f, 440f, 1280f, 440f, q) }
                // Blades of grass that catch the light.
                repeat(420) { val gx = 420f + rnd.nextFloat() * 820; val gy = 446f + rnd.nextFloat() * 120; val k = (1 - kotlin.math.abs(gx - FX) / 460).coerceAtLeast(0f)
                    c.drawLine(gx, gy, gx + (rnd.nextFloat() - .5f) * 5, gy - 5 - rnd.nextFloat() * 9, paint { strokeWidth = 1.1f; color = alpha(mix(a, Color.rgb(60, 120, 40), .55f), (130 * k * rnd.nextFloat()).toInt()) }) }
                c.drawOval(FX - 82, 428f, FX + 102, 458f, paint { color = alpha(Color.BLACK, 200); maskFilter = blur(10f) })
                c.football(FX + 10, FY - 14, 144f, a)
                c.dust(rnd, 34, Color.rgb(235, 245, 200), y1 = 400f)
            }
            Scene.EQUALIZER -> {
                light(Color.rgb(20, 150, 170), 165)
                c.dust(rnd, 40, a)
                val levels = floatArrayOf(.3f, .54f, .38f, .8f, 1f, .66f, .88f, .48f, .32f)
                levels.forEachIndexed { i, v -> c.glass(rounded(FX - 184 + i * 46f, FY - 8, 31f, 344f * v, 15.5f), mix(a, Color.rgb(20, 190, 190), i / 14f), 1.6f, .8f + .2f * v) }
            }
            Scene.HANDHELD -> {
                light(Color.rgb(40, 150, 255), 160)
                c.glow(560f, 330f, 330f, Color.rgb(40, 150, 255), 120)
                c.dust(rnd, 40, a)
                val y = FY - 8; val white = Color.rgb(226, 230, 238); val older = tile.name == "Switch" // the first one with white sides
                c.save(); c.rotate(-7f, FX, y)
                fun side(x: Float, tint: Int, stickUp: Boolean) {
                    val left = x < FX; val r = 46f
                    c.glass(Path().apply { addRoundRect(x - 40, y - 120, x + 40, y + 120, if (left) floatArrayOf(r, r, 8f, 8f, 8f, 8f, r, r) else floatArrayOf(8f, 8f, r, r, r, r, 8f, 8f), Path.Direction.CW) }, tint, 1.7f)
                    val ink = Color.rgb(30, 34, 46); val sy = y + if (stickUp) -56f else 30f; val by = y + if (stickUp) 34f else -56f
                    c.glass(circle(x, sy, 23f), ink, 1.5f); c.glass(circle(x, sy, 14f), Color.rgb(70, 76, 94), 1.2f)
                    for ((dx, dy) in listOf(Pair(0f, -19f), Pair(19f, 0f), Pair(0f, 19f), Pair(-19f, 0f))) c.glass(circle(x + dx, by + dy, 8.5f), ink, 1.1f)
                }
                side(FX - 172, if (older) white else Color.rgb(48, 156, 250), true); side(FX + 172, if (older) white else a, false)
                c.glass(rounded(FX, y, 264f, 240f, 9f), Color.rgb(34, 38, 52), 1.7f)
                // A small landscape on its screen.
                val view = rounded(FX, y, 236f, 196f, 6f); val l = FX - 118; val t = y - 98
                c.save(); c.clipPath(view)
                c.drawPath(view, paint { shader = LinearGradient(0f, t, 0f, t + 196, intArrayOf(Color.rgb(56, 60, 190), Color.rgb(226, 70, 128), Color.rgb(255, 170, 92)), null, Shader.TileMode.CLAMP) })
                c.drawCircle(FX + 30, y + 14, 38f, paint { color = Color.rgb(255, 238, 200) })
                c.drawPath(polygon(PointF(l, y + 50), PointF(l + 52, y - 4), PointF(l + 90, y + 30), PointF(l + 138, y + 2), PointF(l + 236, y + 60), PointF(l + 236, y + 98), PointF(l, y + 98)), paint { color = Color.rgb(116, 40, 122) })
                c.drawPath(polygon(PointF(l, y + 76), PointF(l + 60, y + 46), PointF(l + 126, y + 72), PointF(l + 184, y + 40), PointF(l + 236, y + 66), PointF(l + 236, y + 98), PointF(l, y + 98)), paint { color = Color.rgb(50, 22, 78) })
                c.drawPath(polygon(PointF(l, t), PointF(l + 150, t), PointF(l + 60, t + 196), PointF(l, t + 196)), paint { color = alpha(Color.WHITE, 26) })
                c.restore(); c.drawPath(view, paint { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = alpha(Color.BLACK, 170) })
                c.restore()
            }
            Scene.PAD -> {
                light(Color.rgb(24, 176, 160), 160)
                c.dust(rnd, 40, a)
                val x = FX; val y = FY + 4; val ink = Color.rgb(30, 36, 40)
                c.save(); c.rotate(-7f, x, y)
                c.glass(Path().apply {
                    moveTo(x - 92, y - 92); cubicTo(x - 44, y - 78, x + 44, y - 78, x + 92, y - 92); cubicTo(x + 150, y - 100, x + 180, y - 40, x + 196, y + 42)
                    cubicTo(x + 212, y + 120, x + 176, y + 156, x + 138, y + 134); cubicTo(x + 104, y + 114, x + 98, y + 68, x + 58, y + 66); lineTo(x - 58, y + 66)
                    cubicTo(x - 98, y + 68, x - 104, y + 114, x - 138, y + 134); cubicTo(x - 176, y + 156, x - 212, y + 120, x - 196, y + 42); cubicTo(x - 180, y - 40, x - 150, y - 100, x - 92, y - 92); close()
                }, a, 2f)
                fun stick(sx: Float, sy: Float) { c.glass(circle(sx, sy, 32f), ink, 1.6f); c.glass(circle(sx, sy, 20f), Color.rgb(70, 78, 84), 1.3f) }
                stick(x - 108, y - 30); stick(x + 50, y + 28)
                c.glass(rounded(x - 50, y + 28, 58f, 20f, 5f).also { it.op(rounded(x - 50, y + 28, 20f, 58f, 5f), Path.Op.UNION) }, ink, 1.5f)
                for ((dx, dy, tint) in listOf(Triple(0f, -26f, Color.rgb(250, 196, 60)), Triple(26f, 0f, Color.rgb(240, 84, 70)), Triple(0f, 26f, Color.rgb(120, 226, 110)), Triple(-26f, 0f, Color.rgb(74, 150, 250)))) c.glass(circle(x + 110 + dx, y - 30 + dy, 13f), tint, 1.4f)
                for (dx in listOf(-20f, 20f)) c.glass(rounded(x + dx, y - 34, 20f, 12f, 6f), Color.rgb(226, 236, 230), 1.1f)
                c.restore()
            }
            Scene.DECK -> {
                light(Color.rgb(150, 84, 240), 160)
                c.dust(rnd, 40, a)
                val x = FX; val y = FY - 4; val ink = Color.rgb(30, 34, 46)
                c.save(); c.rotate(-7f, x, y)
                c.glass(rounded(x, y, 436f, 186f, 62f), Color.rgb(52, 62, 86), 2f)
                for (side in listOf(-1f, 1f)) {
                    c.glass(circle(x + side * 146, y - 46, 21f), ink, 1.5f); c.glass(circle(x + side * 146, y - 46, 13f), Color.rgb(80, 88, 110), 1.2f)
                    c.glass(rounded(x + side * 160, y + 32, 54f, 54f, 10f), ink, 1.5f)
                }
                c.glass(rounded(x - 188, y - 34, 32f, 11f, 3f).also { it.op(rounded(x - 188, y - 34, 11f, 32f, 3f), Path.Op.UNION) }, ink, 1.1f)
                for ((dx, dy) in listOf(Pair(0f, -13f), Pair(13f, 0f), Pair(0f, 13f), Pair(-13f, 0f))) c.glass(circle(x + 188 + dx, y - 34 + dy, 6.5f), a, 1f)
                // A small planet on its screen.
                val view = rounded(x, y, 238f, 150f, 7f); val l = x - 119; val t = y - 75
                c.save(); c.clipPath(view)
                c.drawPath(view, paint { shader = LinearGradient(l, t, l + 238, t + 150, intArrayOf(Color.rgb(18, 26, 74), Color.rgb(70, 60, 170), Color.rgb(226, 110, 160)), null, Shader.TileMode.CLAMP) })
                for (i in 0 until 26) c.drawCircle(l + rnd.nextFloat() * 238, t + rnd.nextFloat() * 110, .7f + rnd.nextFloat() * 1.1f, paint { color = alpha(Color.WHITE, 190) })
                c.drawCircle(x + 34, y - 6, 34f, paint { shader = RadialGradient(x + 22, y - 20, 58f, Color.rgb(255, 214, 150), Color.rgb(196, 70, 96), Shader.TileMode.CLAMP) })
                c.save(); c.rotate(-16f, x + 34, y - 6); c.drawOval(x - 24, y - 16, x + 92, y + 6, paint { style = Paint.Style.STROKE; strokeWidth = 4f; color = alpha(Color.rgb(255, 232, 200), 210) }); c.restore()
                c.drawPath(polygon(PointF(l, y + 52), PointF(l + 70, y + 30), PointF(l + 150, y + 54), PointF(l + 238, y + 34), PointF(l + 238, y + 75), PointF(l, y + 75)), paint { color = Color.rgb(28, 18, 62) })
                c.drawPath(polygon(PointF(l, t), PointF(l + 140, t), PointF(l + 70, t + 150), PointF(l, t + 150)), paint { color = alpha(Color.WHITE, 24) })
                c.restore(); c.drawPath(view, paint { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = alpha(Color.BLACK, 170) })
                c.restore()
            }
            Scene.OWN, Scene.LIGHT, Scene.PHOTO -> light(a)
            Scene.SHIELD -> {
                light(Color.rgb(30, 190, 255))
                val x = FX; val y = FY - 8
                // Globe of connections behind the shield.
                val net = paint { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = alpha(mix(a, Color.WHITE, .6f), 130) }
                for (k in 0..4) { val w = 186f * sin(PI * k / 8).toFloat(); c.drawOval(x - w, y - 186, x + w, y + 186, net) }
                for (k in -2..2) { val dy = k * 62f; val w = sqrt(186f * 186f - dy * dy); c.drawOval(x - w, y + dy - w * .1f, x + w, y + dy + w * .1f, net) }
                repeat(12) {
                    val g = rnd.nextFloat() * 6.283f; val q = 134f + rnd.nextFloat() * 50; val px = x + q * cos(g); val py = y + q * sin(g)
                    c.drawCircle(px, py, 8f, paint { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = alpha(Color.WHITE, 130) }); c.drawCircle(px, py, 3.4f, paint { color = Color.WHITE })
                }
                val shield = Path().apply {
                    moveTo(x, y - 142); cubicTo(x + 42, y - 112, x + 82, y - 102, x + 116, y - 100)
                    lineTo(x + 116, y - 4); cubicTo(x + 116, y + 70, x + 62, y + 120, x, y + 150)
                    cubicTo(x - 62, y + 120, x - 116, y + 70, x - 116, y - 4); lineTo(x - 116, y - 100)
                    cubicTo(x - 82, y - 102, x - 42, y - 112, x, y - 142); close()
                }
                c.glass(shield, a, 2f)
                // A keyhole: a tick would say that the VPN is on.
                c.glass(circle(x, y - 22, 27f).also { it.op(Path().apply { moveTo(x - 11, y - 10); lineTo(x + 11, y - 10); lineTo(x + 21, y + 52); lineTo(x - 21, y + 52); close() }, Path.Op.UNION) }, Color.rgb(240, 246, 255), 1.4f)
            }
            Scene.VINYL -> {
                light(Color.rgb(130, 60, 255))
                c.dust(rnd, 40, a)
                val x = FX + 4; val y = FY - 10; val r = 186f
                c.glass(circle(x, y, r), Color.rgb(24, 20, 30), 1.8f)
                val sheen = SweepGradient(x, y, intArrayOf(16, 150, 20, 34, 190, 24, 16).map { alpha(Color.WHITE, it) }.toIntArray(), null)
                var q = 76f
                while (q < r - 7) { if (q !in 116f..120f && q !in 150f..154f) c.drawCircle(x, y, q, paint { style = Paint.Style.STROKE; strokeWidth = .9f; shader = sheen }); q += 3.4f }
                // Two clean wedges of light.
                c.save(); c.clipPath(circle(x, y, r - 4).also { it.op(circle(x, y, 70f), Path.Op.DIFFERENCE) })
                for (g in listOf(-58f, 122f)) c.drawArc(x - r, y - r, x + r, y + r, g, 26f, true, paint { color = alpha(Color.WHITE, 26) })
                c.restore()
                c.glass(circle(x, y, 64f), a, 1.7f)
                c.glass(tri(x + 1, y, .27f), Color.WHITE, 1.2f)
            }
        }
        grain(bmp, rnd)
        return bmp
    }

    /** Barely visible grain: keeps dark gradients from showing stripes on a big screen. */
    private fun grain(b: Bitmap, rnd: Random) {
        val w = b.width; val row = IntArray(w); val noise = IntArray(4096) { rnd.nextInt(-1, 2) }
        for (y in 0 until b.height) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            val o = rnd.nextInt(4096)
            speckle(row, noise, o)
            b.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    /** Makes every point of a row lighter or darker by its noise (-1, 0 or 1). It runs for every point of a page, so the usual case has no sums for single colours. */
    fun speckle(row: IntArray, noise: IntArray, from: Int) {
        for (x in row.indices) {
            val n = noise[(x + from) and 4095]; val p = row[x] or (255 shl 24)
            val end = if (n > 0) 255 else 0 // a colour that is there already cannot go further
            row[x] = when {
                n == 0 -> p
                (p and 255) != end && ((p shr 8) and 255) != end && ((p shr 16) and 255) != end -> p + n * 0x010101
                else -> (255 shl 24) or (moved(p shr 16, n) shl 16) or (moved(p shr 8, n) shl 8) or moved(p, n)
            }
        }
    }

    private fun moved(c: Int, n: Int) = ((c and 255) + n).coerceIn(0, 255)

    /** Match day: black and white stripes in the light of the stadium, with both badges. */
    fun match(home: Bitmap?, away: Bitmap?, k: Float = 1f): Bitmap = page(k).also { b ->
        Canvas(b).apply {
            scale(k, k)
            drawColor(Color.rgb(9, 10, 12))
            save(); rotate(14f, FX, FY)
            for (i in -5..6) drawRect(FX + i * 124f, -400f, FX + i * 124f + 62f, 1200f, paint { color = Color.rgb(196, 199, 206) })
            restore()
            drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = RadialGradient(FX, FY, 760f, intArrayOf(alpha(Color.rgb(9, 10, 12), 150), alpha(Color.rgb(9, 10, 12), 196), Color.rgb(9, 10, 12)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) })
            glow(FX - 330, -60f, 520f, Color.WHITE, 70); glow(FX + 380, -60f, 520f, Color.WHITE, 70)
            listOf(home to 740f, away to 932f).forEach { (badge, x) -> if (badge != null) {
                val k = 164f / maxOf(badge.width, badge.height); val w = badge.width * k / 2; val h = badge.height * k / 2
                // The badges for a bright page are dark ones.
                drawCircle(x, FY, if (Look.light) 112f else 100f, paint { color = if (Look.light) alpha(Color.WHITE, 235) else alpha(Color.BLACK, 150); maskFilter = blur(34f) })
                drawBitmap(badge, null, RectF(x - w, FY - h, x + w, FY + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            } }
        }
        grain(b, Random(7))
    }

    /** The day of a race, a final or a fight: black and white like a match day, with a sign of the sport instead of badges. */
    fun bigDay(group: Group, k: Float = 1f): Bitmap = page(k).also { b ->
        val night = Color.rgb(9, 10, 12); val bright = Color.rgb(196, 199, 206)
        Canvas(b).apply {
            scale(k, k); drawColor(night)
            save(); rotate(if (group == Group.MOTOR) -9f else 14f, FX, FY)
            if (group == Group.MOTOR) {
                // A chequered flag that moves a little in the wind.
                val w = 74f; val h = 58f
                for (x in -9..10) for (y in -8..9) if ((x + y) % 2 == 0) {
                    fun wave(i: Int) = 20f * sin(i * .62f)
                    val left = FX + x * w; val top = FY + y * h
                    drawPath(polygon(PointF(left, top + wave(x)), PointF(left + w, top + wave(x + 1)), PointF(left + w, top + h + wave(x + 1)), PointF(left, top + h + wave(x))), paint { color = mix(bright, night, (.18f + .16f * sin(x * .62f + 1f)).coerceIn(0f, 1f)) })
                }
            } else for (i in -5..6) drawRect(FX + i * 124f, -400f, FX + i * 124f + 62f, 1200f, paint { color = bright })
            restore()
            drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = RadialGradient(FX, FY, 760f, intArrayOf(alpha(night, if (group == Group.MOTOR) 70 else 150), alpha(night, if (group == Group.MOTOR) 150 else 196), night), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) })
            glow(FX - 330, -60f, 520f, Color.WHITE, 70); glow(FX + 380, -60f, 520f, Color.WHITE, 70)
            if (group == Group.MOTOR) return@apply
            drawCircle(FX, FY, 124f, paint { color = alpha(Color.BLACK, 170); maskFilter = blur(40f) })
            fun line(w: Float) = paint { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.WHITE }
            when (group) {
                Group.TENNIS -> {
                    drawCircle(FX, FY, 92f, paint { shader = RadialGradient(FX - 30, FY - 34, 150f, Color.rgb(244, 245, 248), Color.rgb(140, 143, 152), Shader.TileMode.CLAMP) })
                    save(); clipPath(circle(FX, FY, 92f)); for (side in listOf(-1f, 1f)) drawCircle(FX + side * 128, FY + side * 18, 88f, line(7f).apply { color = Color.rgb(60, 62, 70) }); restore()
                }
                Group.GOLF -> {
                    drawPath(polygon(PointF(FX - 22, FY - 104), PointF(FX + 82, FY - 68), PointF(FX - 22, FY - 32)), paint { color = Color.WHITE }); drawLine(FX - 22, FY - 104, FX - 22, FY + 92, line(8f))
                    drawOval(RectF(FX - 82, FY + 78, FX + 38, FY + 106), line(5f).apply { color = alpha(Color.WHITE, 150) })
                }
                else -> for ((r, w) in listOf(104f to 9f, 82f to 3f)) drawPath(polygon(*Array(8) { i -> val t = Math.PI * (2 * i + 1) / 8; PointF(FX + r * Math.cos(t).toFloat(), FY + r * Math.sin(t).toFloat()) }), line(w))
            }
        }
        grain(b, Random(7))
    }

    /**
     * The picture with the shadows that keep texts readable (left and bottom) already in it, and nothing see-through:
     * the TV then draws one layer behind the home screen instead of four.
     */
    fun backdrop(art: Bitmap, photo: Boolean = false, sharp: Float = 1f, turn: Boolean = !photo, corner: Boolean = true): Bitmap = if (Look.light) bright(art, photo, sharp, turn, corner) else page(sharp).let { b ->
        Canvas(b).apply {
            scale(sharp, sharp)
            drawColor(Color.rgb(8, 9, 12))
            // Fills the page; what is too high or too wide is cut off, a little more at the bottom than at the top.
            val k = maxOf(W / art.width.toFloat(), H / art.height.toFloat()); val x = (W - art.width * k) / 2; val y = (H - art.height * k) * .3f
            drawBitmap(art, null, RectF(x, y, x + art.width * k, y + art.height * k), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
            // Pictures of films can be bright anywhere: the title and the clock need more shade there.
            if (photo) {
                drawColor(Color.argb(45, 7, 8, 11))
                drawRect(0f, 0f, W.toFloat(), 300f, paint { shader = LinearGradient(0f, 0f, 0f, 300f, shades(140, 95, 0), null, Shader.TileMode.CLAMP) })
                drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 0f, W * .75f, 0f, shades(130, 120, 70, 0), null, Shader.TileMode.CLAMP) })
            }
            pageShade(corner)
        }
        b.setHasAlpha(false)
        // Only in the memory for graphics, not in both.
        b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b
    }

    /** The same for the light look: drawings are turned round, photos fade into the page where there is lettering. */
    private fun bright(art: Bitmap, photo: Boolean, sharp: Float, turn: Boolean, corner: Boolean): Bitmap = page(sharp).let { b ->
        Canvas(b).apply {
            scale(sharp, sharp)
            drawColor(Color.rgb(243, 244, 248))
            val k = maxOf(W / art.width.toFloat(), H / art.height.toFloat()); val x = (W - art.width * k) / 2; val y = (H - art.height * k) * .3f
            drawBitmap(art, null, RectF(x, y, x + art.width * k, y + art.height * k), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply { if (turn) colorFilter = Look.filter })
            if (photo) {
                drawRect(0f, 0f, W.toFloat(), 330f, paint { shader = LinearGradient(0f, 0f, 0f, 330f, wash(215, 185, 0), null, Shader.TileMode.CLAMP) })
                drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, wash(245, 238, 215, 90, 0), null, Shader.TileMode.CLAMP) })
            }
            pageWash(corner)
        }
        b.setHasAlpha(false)
        b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b
    }

    private fun shades(vararg alphas: Int) = alphas.map { Color.argb(it, 7, 8, 11) }.toIntArray()
    private fun wash(vararg alphas: Int) = alphas.map { Color.argb(it, 243, 244, 248) }.toIntArray()
    /** The shadows that keep texts readable: on the left, at the bottom, and in the corner of the clock. */
    private fun Canvas.pageShade(corner: Boolean) {
        drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, shades(215, 150, 30, 0, 0), null, Shader.TileMode.CLAMP) })
        // The corner of the clock.
        if (corner) drawRect(700f, 0f, W.toFloat(), 420f, paint { shader = RadialGradient(W - 60f, 40f, 400f, shades(185, 140, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
        drawRect(0f, 320f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, H.toFloat(), 0f, 320f, shades(250, 205, 90, 0), null, Shader.TileMode.CLAMP) })
    }
    private fun Canvas.pageWash(corner: Boolean) {
        drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, wash(190, 120, 20, 0, 0), null, Shader.TileMode.CLAMP) })
        if (corner) drawRect(700f, 0f, W.toFloat(), 420f, paint { shader = RadialGradient(W - 60f, 40f, 400f, wash(205, 150, 0), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
        drawRect(0f, 320f, W.toFloat(), H.toFloat(), paint { shader = LinearGradient(0f, H.toFloat(), 0f, 320f, wash(250, 205, 90, 0), null, Shader.TileMode.CLAMP) })
    }

    /** White soft rectangle, tinted and shown behind the selected card. All sizes in pixels. */
    fun halo(w: Int, h: Int, pad: Int, radius: Float): Bitmap {
        val b = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888)
        Canvas(b).drawRoundRect(pad.toFloat(), pad.toFloat(), (w + pad).toFloat(), (h + pad).toFloat(), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; maskFilter = blur(pad * .55f) })
        return b
    }
}
