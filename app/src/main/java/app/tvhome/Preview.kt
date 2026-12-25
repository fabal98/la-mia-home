package app.tvhome

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewOutlineProvider
import java.util.Date

/**
 * A small TV with the home screen of this TV on it: its own apps, in front of the pictures that are about to be chosen.
 * Everything is measured as on the home screen, which is 960 wide.
 */
internal class Preview(private val a: MainActivity, of: Tile? = null) : View(a) {
    /** Another clock than the one that is chosen. */
    var clock = ClockFace.now
        set(v) { field = v; invalidate() }
    /** With a menu open at the side, in this glass. */
    var menu: Glass? = null
        set(v) { field = v; invalidate() }
    private val panes = HashMap<Bitmap, Bitmap>()
    private val hands = ClockArt(a::outfit)
    private val tiles = a.homeTiles().toMutableList()
    /** The first app whose wall can be shown, so that all styles are seen behind the same one. The badges wait for the matches. */
    private val at = (if (of != null) tiles.indexOfFirst(of::same) else tiles.indexOfFirst { t -> t.dress.scene == null && Wall.of(t).let { it != null && it != Wall.BADGES && (Where.hasKey || !it.needsKey) } }).coerceAtLeast(0)
    private val tile get() = tiles.getOrNull(at)
    private fun faceOf(t: Tile) = a.faceOn(t).let { f -> f to f.picture?.let { it.constantState?.newDrawable(resources) ?: it } }
    private val faces by lazy { tiles.drop(maxOf(0, at - 1)).take(6).map(::faceOf).toMutableList() }
    private val first = maxOf(0, at - 1)
    private val icons by lazy { listOf(R.drawable.ic_home to 54f, R.drawable.ic_search to 101f, R.drawable.ic_apps to 149f, R.drawable.ic_input to 197f, R.drawable.ic_settings to 487f).filter { a.hasPorts || it.first != R.drawable.ic_input }.map { (id, y) -> a.getDrawable(id)!!.mutate().apply { setTint(tone(if (id == R.drawable.ic_home) 255 else 170, 255, 255, 255)); setBounds(24, (y - 10).toInt(), 44, (y + 10).toInt()) } } }
    private val halo = Artwork.halo(88, 50, 17, 8f)

    private val made = HashMap<String, Bitmap>()
    private var style = Artwork.pictures
    private var wanted: String? = null
    private var now: Bitmap? = null
    private var old: Bitmap? = null
    private var fade = 1f
    private val fading = ValueAnimator.ofFloat(0f, 1f).apply { duration = 240; addUpdateListener { fade = it.animatedValue as Float; invalidate() } }

    init { a.prepare(200, 220, 300, 600, 700);
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, a.dp(16).toFloat()) }
        clipToOutline = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        // What is on the page stands there until the present choice has been drawn.
        if (of != null) { now = tile?.let(a::artOf); show(style) }
    }

    fun show(style: Pictures) {
        this.style = style; val key = key(); if (key == wanted) return
        wanted = key; made[key]?.let(::put) ?: load()
    }
    /** What decides how the background looks. */
    private fun key() = tile?.let { "${a.styleOf(it, style)} ${Wall.of(it)} ${it.scene} ${it.accent}" }

    /** The app in the middle, in other clothes. */
    fun wear(t: Tile) { if (at !in tiles.indices) return; faces[at - first] = faceOf(t); tiles[at] = t; show(style); invalidate() }

    private fun load() {
        val t = tile ?: return; val key = wanted ?: return; val style = a.styleOf(t, style)
        if (a.quiet.isShutdown) return
        a.quiet.execute {
            // Somebody who runs through the list does not wait for what was passed.
            if (key != wanted) return@execute
            val b = try { a.drawing(t, SIZE, style).let { big -> Artwork.backdrop(big, sharp = SIZE, turn = !Artwork.hasLight(t, style), corner = !Artwork.ownCorner(style)).also { big.recycle() } } } catch (e: Exception) { return@execute }
            val missing = style == Pictures.FILMS && !a.hasWall(t)
            a.main.post { if (isAttachedToWindow) { if (made.size > 5) made.clear(); made[key] = b; if (key == wanted) put(b); if (missing) a.makeWall(t) } }
        }
    }

    private fun put(b: Bitmap) { if (b === now) return; old = now; now = b; if (old == null) { fade = 1f; invalidate() } else fading.start() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); a.wallMade = { made.keys.removeAll { it.startsWith(Pictures.FILMS.name) }; if (wanted?.startsWith(Pictures.FILMS.name) == true) load() } }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); fading.cancel(); a.wallMade = null; made.clear(); panes.clear(); old = null; now = null; wanted = null }

    private val pic = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { fontFeatureSettings = "'liga' 0" }
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val path = Path()

    private fun Canvas.words(s: String, x: Float, y: Float, size: Float, weight: Int, colour: Int = INK, side: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f) {
        pen.textSize = Look.size(size); pen.typeface = a.outfit(weight); pen.color = colour; pen.textAlign = side; pen.letterSpacing = spacing; drawText(s, x, y, pen)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Artwork.base)
        c.save(); c.scale(width / 960f, height / 540f)
        r.set(0f, 0f, 960f, 540f)
        old?.takeIf { fade < 1f }?.let { pic.alpha = 255; c.drawBitmap(it, null, r, pic) }
        now?.let { pic.alpha = (255 * fade).toInt(); c.drawBitmap(it, null, r, pic) }
        icons.forEach { it.draw(c) }
        val date = Date()
        hands.draw(c, clock, date, 912f, 30f, 1f, tile?.takeIf { clock == ClockFace.COLOUR }?.let { ClockFace.tint(it.accent) } ?: INK)
        c.words(ClockFace.day(clock, date), 912f, 48f + hands.height(clock, 1f), 14f, 400, tone(215, 255, 255, 255), Paint.Align.RIGHT)
        tile?.let { t -> c.words(t.name, 104f, 224f, if (t.name.length <= 14) 48f else 36f, 600, spacing = -.025f) }
        c.save(); c.clipRect(68f, 0f, 960f, 540f)
        faces.indices.filter { first + it != at }.plus(at - first).forEach { i -> if (i in faces.indices) card(c, i, first + i == at) }
        c.restore(); menu?.let { side(c, it) }; c.restore()
        shape.style = Paint.Style.STROKE; shape.strokeWidth = a.dp(2).toFloat(); shape.color = tone(70, 255, 255, 255)
        val round = a.dp(16).toFloat(); c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), round, round, shape); shape.style = Paint.Style.FILL
    }

    /** What the quick settings look like in this glass, above the page. */
    private fun side(c: Canvas, g: Glass) {
        c.drawColor(Color.argb(150, 0, 0, 0))
        val f = Frost(26f, 1.5f, g); f.setBounds(0, 0, 436, 504)
        if (g != Glass.SOLID) now?.let { f.put(panes.getOrPut(it) { pane(it) }, 506f, 18f, 960f); f.clear(1f) }
        c.save(); c.translate(506f, 18f); f.draw(c)
        c.words(tr("Quick settings"), 24f, 62f, 28f, 600)
        val names = listOf("Wi-Fi", "Bluetooth", tr("Picture"), "Audio", tr("Sleep timer"), tr("Evening light"), tr("Screensaver"), tr("Help"))
        for ((i, name) in names.withIndex()) {
            val x = 24f + i % 2 * 198.5f; val y = 86f + i / 2 * 73f; val chosen = i == 0
            r.set(x, y, x + 189.5f, y + 64f); shape.color = if (chosen) INK else tone(34, 255, 255, 255); c.drawRoundRect(r, 16f, 16f, shape)
            c.words(name, x + 18, y + 37, 14f, 600, if (chosen) tone(16, 17, 22) else INK)
        }
        r.set(24f, 392f, 412f, 446f); shape.color = tone(34, 255, 255, 255); c.drawRoundRect(r, 16f, 16f, shape); c.words(tr("All settings"), 42f, 425f, 16f, 500)
        c.restore()
    }

    /** The page behind the glass: its picture and the colours of the tiles are enough, as all of it is blurred. */
    private fun pane(from: Bitmap): Bitmap = Bitmap.createBitmap(Glass.W, Glass.H, Bitmap.Config.ARGB_8888).also { b ->
        val soft = if (from.config == Bitmap.Config.HARDWARE) from.copy(Bitmap.Config.ARGB_8888, false) else from
        Canvas(b).apply {
            drawColor(Artwork.base); scale(Glass.W / 960f, Glass.H / 540f)
            if (soft != null) drawBitmap(soft, null, RectF(0f, 0f, 960f, 540f), Paint(Paint.FILTER_BITMAP_FLAG))
            faces.forEachIndexed { i, (f, _) -> val x = 104f + 194 * i; shape.color = f.colour; drawRoundRect(x, 395f, x + 176, 494f, 16f, 16f, shape) }
        }
        if (soft != null && soft !== from) soft.recycle()
        Glass.blur(b)
    }

    private fun card(c: Canvas, i: Int, chosen: Boolean) {
        val (f, picture) = faces[i]; val x = 104f + 194 * i; val y = 395f
        c.save()
        if (chosen) {
            c.scale(1.1f, 1.1f, x + 88, y + 49.5f)
            pic.alpha = 255; pic.colorFilter = PorterDuffColorFilter(Artwork.mix(tiles[at].accent, Color.WHITE, .12f), PorterDuff.Mode.SRC_IN)
            r.set(x - 34, y - 34, x + 210, y + 133); c.drawBitmap(halo, null, r, pic); pic.colorFilter = null
        }
        r.set(x, y, x + 176, y + 99); shape.color = f.colour; c.drawRoundRect(r, 16f, 16f, shape)
        if (picture != null) place(c, picture, f, x, y)
        if (f.word.isNotEmpty()) c.words(f.word, x + 88, y + 59, a.wordSize(f.word), 700, Cut.readable(tiles[first + i].ink, f.colour), Paint.Align.CENTER, -.02f)
        shape.style = Paint.Style.STROKE; shape.strokeWidth = if (chosen) 2.5f else 1f; shape.color = tone(if (chosen) 235 else 28, 255, 255, 255)
        r.set(x, y, x + 176, y + 99); c.drawRoundRect(r, 16f, 16f, shape); shape.style = Paint.Style.FILL
        c.restore()
    }

    private fun place(c: Canvas, d: Drawable, f: MainActivity.Face, x: Float, y: Float) {
        val w = 176f - 2 * f.x; val h = 99f - 2 * f.y; val dw = d.intrinsicWidth.coerceAtLeast(1); val dh = d.intrinsicHeight.coerceAtLeast(1)
        val k = if (f.crop) maxOf(w / dw, h / dh) else minOf(w / dw, h / dh)
        c.save(); path.rewind(); path.addRoundRect(x, y, x + 176, y + 99, 16f, 16f, Path.Direction.CW); c.clipPath(path)
        // Drawn in its own size, as the edges of a drawable are whole numbers.
        c.translate(x + 88 - dw * k / 2, y + 49.5f - dh * k / 2); c.scale(k, k); d.setBounds(0, 0, dw, dh); d.draw(c); c.restore()
    }

    /** Of the size at which backgrounds are drawn: a little more than what the preview shows on a Full HD page. */
    private companion object { const val SIZE = .8f }
}
