package app.tvhome

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// The pictures of the screensaver that are neither landscapes nor photos: a wall of pictures, films, northern lights and match day.

/** What the wall of the screensaver can show. */
enum class Theme(vararg val walls: Wall) {
    FILMS(Wall.NETFLIX, Wall.DISNEY, Wall.PRIME, Wall.CRUNCHYROLL, Wall.CINEMA, Wall.TRAILERS), GAMES(Wall.PLAYSTATION, Wall.NINTENDO), SPORT(Wall.BADGES), MUSIC(Wall.ALBUMS, Wall.SONGS), FLAGS(Wall.FLAGS);
    val title get() = when (this) { FILMS -> tr("Films and series"); GAMES -> tr("Games"); SPORT -> "Sport"; MUSIC -> tr("Music"); FLAGS -> tr("Flags") }
}

private fun Context.installed(app: String) = try { packageManager.getApplicationInfo(app, 0).enabled } catch (e: Exception) { false }
private fun Context.store() = getSharedPreferences("home", Context.MODE_PRIVATE)
private fun Context.country() = store().getString("country", BuildConfig.COUNTRY)!!

/** Which wall comes next. Another theme each time, as far as there are several. */
object SaverWalls {
    private var turn = Random.nextInt(100)
    private var shown: Wall? = null
    private var coming: Wall? = null

    /** One wall of each theme, beginning with another theme every time; then the others. */
    fun order(themes: List<Theme>, turn: Int, usable: (Wall) -> Boolean): List<Wall> {
        val sets = themes.map { it.walls.filter(usable) }.filter { it.isNotEmpty() }
        if (sets.isEmpty()) return emptyList()
        val first = sets.indices.map { val s = sets[(turn + it) % sets.size]; s[turn / sets.size % s.size] }
        return first + (sets.flatten() - first.toSet())
    }
    private fun order(c: Context) = order(Saver.themes(c), turn, { w -> (Where.hasKey || !w.needsKey) && w.service.let { it == null || Service.values().none { s -> c.installed(s.pkg) } || c.installed(it.pkg) } })

    /** Blocking, but without the internet: a wall that is there already. */
    @Synchronized fun next(c: Context): Pair<Bitmap, Grid>? {
        val all = order(c); val first = coming?.takeIf { it in all }; coming = null
        return (listOfNotNull(first) + (all - shown) + all).filterNotNull().firstNotNullOfOrNull { w -> Walls.big(c, w, c.country())?.also { shown = w; turn++ } }
    }

    /** Blocking. Makes the next one that is missing or old. */
    fun prepare(c: Context) {
        val land = c.country()
        for (w in order(c)) {
            if (Thread.currentThread().isInterrupted) return
            if (Walls.freshBig(c, w, land) || Walls.makeBig(c, w, land, if (w == Wall.BADGES) try { Fan.collect(c) } catch (e: Exception) { emptyList() } else emptyList())) { coming = w; return }
        }
    }
}

/** The whole screen full of pictures that glide past each other, dark enough for a room at night. */
class WallView(c: Context, private val reel: Bitmap, private val grid: Grid, font: Typeface, private val night: Float) : SaverView(c, font, .8f, Mood()) {
    override val rest = 22L
    private var veil: Bitmap? = null; private var veilFor: Any? = null
    private val page = RectF(0f, 0f, W, H)

    /** The shade over the pictures; darker where the clock stands. */
    private fun shade(): Bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).apply {
        scale(.5f, .5f); drawColor(Color.argb((78 + 62 * night).toInt(), 6, 7, 10))
        fun dark(x: Float, y: Float, wide: Float, high: Float, a: Int) { save(); translate(x, y); scale(1f, high / wide)
            drawCircle(0f, 0f, wide, Paint(Paint.DITHER_FLAG).apply { shader = RadialGradient(0f, 0f, wide, intArrayOf(Color.argb(a, 6, 7, 10), Color.argb(a * 3 / 4, 6, 7, 10), Color.argb(a / 4, 6, 7, 10), Color.argb(0, 6, 7, 10)), floatArrayOf(0f, .45f, .78f, 1f), Shader.TileMode.CLAMP) }); restore() }
        if (style == ClockStyle.LARGE) dark(W / 2, 285f, 640f, 330f, 190) else if (style == ClockStyle.SMALL) dark(200f, 640f, 520f, 280f, 215)
        // The weather of the next days.
        if (forecast != null) drawRect(0f, 480f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, H, 0f, 480f, intArrayOf(Color.argb(228, 6, 7, 10), Color.argb(180, 6, 7, 10), 0x0006070A), null, Shader.TileMode.CLAMP) })
        drawRect(0f, 0f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = RadialGradient(W / 2, H / 2, 800f, intArrayOf(0, 0, Color.argb(120, 6, 7, 10)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
    } }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        // The pictures rise into their places when they come, then glide without end.
        val far = 1 - arrive(t, 0f, 5f); val near = 1 + .05f * far
        canvas.save(); canvas.scale(near, near, W / 2, H / 2); canvas.translate(0f, 26 * far)
        pic.alpha = 255; Artwork.tiles(canvas, reel, grid, 7f * t, pic, ground = GROUND); canvas.restore()
        val now = style to (forecast != null); if (veilFor != now) { veil = shade(); veilFor = now }
        canvas.drawBitmap(veil!!, null, page, pic)
        largeClock(canvas, 392f)
    }
    companion object { val GROUND = Color.rgb(8, 9, 12) }
}

/** One film or series for the screensaver. logo: its name as it is written on the poster, if there is one that can be read on a dark picture. */
class FilmShot(val image: Bitmap, val logo: Bitmap?, val title: String, val line: String)

/** Films and series as in the window of a cinema, from TMDB. The last ones are kept, for the start and for times without internet. */
object SaverFilms {
    private const val KEEP = 8
    private val ready = ArrayDeque<Film>()
    private var asked = 0L
    private var old = 0

    /** The picture without lettering and the name as a drawing: in one's own language, else in English. */
    fun parse(json: String, language: String): Pair<String?, String?> {
        val o = JSONObject(json); val all = o.optJSONObject("images")
        fun list(name: String) = all?.optJSONArray(name)?.let { l -> (0 until l.length()).map(l::getJSONObject) }.orEmpty()
        fun JSONObject.land() = if (isNull("iso_639_1")) "" else optString("iso_639_1")
        val back = list("backdrops").firstOrNull { it.land() == "" && it.optInt("width") >= 1920 }?.optString("file_path") ?: if (o.isNull("backdrop_path")) null else o.optString("backdrop_path")
        val logos = list("logos").filter { it.optString("file_path").endsWith(".png") }
        val logo = listOf(language, "en", "").firstNotNullOfOrNull { l -> logos.firstOrNull { it.land() == l } }?.optString("file_path")
        return back?.takeIf { it.startsWith("/") } to logo?.takeIf { it.startsWith("/") }
    }

    private fun dir(c: Context) = File(c.cacheDir, "saver-films").apply { mkdirs() }

    /** Blocking. Null without a key or connection. */
    @Synchronized fun next(c: Context): FilmShot? {
        if (!Where.hasKey) return null
        val land = c.country()
        if (ready.isEmpty() || System.currentTimeMillis() - asked > 12 * 3_600_000L) {
            val services = Service.values().filter { c.installed(it.pkg) }
            val lists = listOf(Films.popular(), Films.popular(false, land, services), Films.popular(true, land, services))
            ready.clear(); ready.addAll(lists.flatten().distinctBy { it.id }.shuffled()); asked = System.currentTimeMillis()
        }
        repeat(4) {
            val f = ready.removeFirstOrNull() ?: return null
            try {
                val (back, logo) = parse(Where.tmdb(f.id, "language=${Lang.tmdb}&append_to_response=images&include_image_language=${Lang.code},en,null"), Lang.code)
                val picture = WatchNext.fetch("https://image.tmdb.org/t/p/w1920_and_h1080_bestv2${back ?: return@repeat}") ?: return@repeat
                val name = logo?.let { try { WatchNext.fetch("https://image.tmdb.org/t/p/w500$it") } catch (e: Exception) { null } }
                val offer = Where.offer(f.id, land)?.takeIf { it.services.isNotEmpty() || it.abroad.isNotEmpty() || it.others.isNotEmpty() }
                val stem = f.id.replace('/', '-'); val dir = dir(c)
                File(dir, "$stem.jpg").writeBytes(picture); File(dir, "$stem.png").let { if (name != null) it.writeBytes(name) else it.delete() }
                File(dir, "$stem.json").writeText(JSONObject().put("title", f.title).put("line", listOfNotNull(f.detail, offer?.line).joinToString("  ·  ")).toString())
                dir.listFiles { x -> x.extension == "json" }.orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP).forEach { j -> listOf("jpg", "png", "json").forEach { File(dir, "${j.nameWithoutExtension}.$it").delete() } }
                read(dir, stem)?.let { return it }
            } catch (e: Exception) { }
        }
        return null
    }

    /** One of the last ones, in turn. */
    @Synchronized fun kept(c: Context): FilmShot? {
        val dir = dir(c); val all = dir.listFiles { x -> x.extension == "json" }.orEmpty().sortedByDescending { it.lastModified() }
        return if (all.isEmpty()) null else read(dir, all[old++ % all.size].nameWithoutExtension)
    }

    private fun read(dir: File, stem: String): FilmShot? = try {
        val o = JSONObject(File(dir, "$stem.json").readText())
        val image = BitmapFactory.decodeFile(File(dir, "$stem.jpg").path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })
        if (image == null) null else FilmShot(image, BitmapFactory.decodeFile(File(dir, "$stem.png").path)?.let { Dark.trimmed(it) }?.takeIf(::readable), o.getString("title"), o.getString("line").replace(Regex("\\s*·\\s*"), "  ·  "))
    } catch (e: Exception) { null }

    /** A black name would vanish in the dark foot of the picture. */
    private fun readable(b: Bitmap): Boolean {
        val p = IntArray(32 * 16); Bitmap.createScaledBitmap(b, 32, 16, true).getPixels(p, 0, 32, 0, 0, 32, 16)
        return bright(p) && b.width > 150
    }
    fun bright(p: IntArray): Boolean { val seen = p.filter { it ushr 24 > 100 }; return seen.isNotEmpty() && seen.sumOf { max(max(it shr 16 and 255, it shr 8 and 255), it and 255) } / seen.size > 95 }
}

/** Now and then a fine light passes over a name or a badge. first, every: in seconds. */
class Glint(b: Bitmap, private val first: Float = 6f, private val every: Float = 14f) {
    private val shape = b.extractAlpha(); private val at = Matrix()
    private val light = LinearGradient(-WIDE, -WIDE * .35f, WIDE, WIDE * .35f, intArrayOf(0x00FFFFFF, Color.argb(150, 255, 255, 255), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = light }
    fun draw(c: Canvas, box: RectF, t: Float) {
        val f = (t - first).let { if (it < 0) return else it % every } / 1.7f; if (f >= 1) return
        at.setTranslate(box.left - 1.3f * WIDE + (box.width() + 2.6f * WIDE) * f * f * (3 - 2 * f), box.centerY()); light.setLocalMatrix(at); c.drawBitmap(shape, null, box, pen)
    }
    private companion object { const val WIDE = 40f }
}

/** A film that fills the screen and comes closer very slowly. The clock stands aside, whatever its size. */
class FilmView(c: Context, private val film: FilmShot, private val font: Typeface, private val night: Float) : SaverView(c, font, 1f, Mood()) {
    override val aside = true
    private fun black(a: Int) = Color.argb(a, 5, 6, 9)
    private var veil: Bitmap? = null; private var veilFor: Any? = null
    private val page = RectF(0f, 0f, W, H)
    /** All shades in one picture, so that the TV has two layers to draw and not five. */
    private fun shade(): Bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).apply {
        scale(.5f, .5f); drawColor(black((18 + 70 * night).toInt()))
        fun soft(s: Shader) = drawRect(0f, 0f, W, H, Paint(Paint.DITHER_FLAG).apply { shader = s })
        soft(LinearGradient(0f, 0f, 760f, 0f, black(140), black(0), Shader.TileMode.CLAMP)); soft(LinearGradient(0f, H, 0f, 300f, intArrayOf(black(235), black(150), black(0)), null, Shader.TileMode.CLAMP))
        if (style != ClockStyle.NONE || sport != null) soft(RadialGradient(W - 60f, 20f, 560f, intArrayOf(black(190), black(120), black(0)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP))
    } }
    private val glint = film.logo?.let { Glint(it) }
    private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; fontVariationSettings = "'wght' 480"; textSize = 23f; color = Color.argb(235, 255, 255, 255); setShadowLayer(4f, 0f, 1f, Color.argb(150, 0, 0, 0)) }
    private val name = TextPaint(small).apply { fontVariationSettings = "'wght' 640"; textSize = 60f; color = Color.WHITE }.let { p -> StaticLayout.Builder.obtain(film.title, 0, film.title.length, p, 640).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build() }
    private val line by lazy { TextUtils.ellipsize(film.line, small, 540f, TextUtils.TruncateAt.END).toString() }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        val near = (1 - glide) / 2; val b = film.image; val k = max(W / b.width, H / b.height) * (1.02f + .07f * near); val w = b.width * k; val h = b.height * k
        pic.alpha = 255; box.set((W - w) / 2 + glide * 8, (H - h) * .4f, (W - w) / 2 + glide * 8 + w, (H - h) * .4f + h); canvas.drawBitmap(b, null, box, pic)
        val now = style to (sport != null); if (veilFor != now) { veil = shade(); veilFor = now }
        canvas.drawBitmap(veil!!, null, page, pic)
        val x = 56f + shift.coerceAtLeast(-20f); val y = 654f
        // The name comes a moment after the picture, and the line below it last.
        val come = arrive(t, 1.2f, 2.4f); small.alpha = (235 * arrive(t, 2f, 2.4f)).toInt(); canvas.drawText(line, x, y, small)
        val logo = film.logo; canvas.save(); canvas.translate(0f, 18 * (1 - come)); pic.alpha = (255 * come).toInt()
        if (logo != null) { val z = min(440f / logo.width, 160f / logo.height); box.set(x, y - 46 - logo.height * z, x + logo.width * z, y - 46); canvas.drawBitmap(logo, null, box, pic); if (moving) glint?.draw(canvas, box, t) }
        else { canvas.translate(x, y - 42 - name.height); name.paint.alpha = (255 * come).toInt(); name.draw(canvas) }
        canvas.restore()
        cornerClock(canvas)
        days(canvas, .92f, W - 24 + shift.coerceAtMost(0f) - Forecast.W * .92f)
    }
}

/** Colours of the northern lights by the height of the sun: warm in the morning, blue in the evening, green and faint at night. */
object North {
    /** ground, then the three lights; strength from 0 to 1. */
    class Tint(val ground: Int, val lights: List<Int>, val strength: Float)
    private fun c(rgb: Int) = (255 shl 24) or rgb
    val NIGHT = Tint(c(0x04070A), listOf(c(0x1FAF7A), c(0x1C7FA0), c(0x5A3CB4)), .62f)
    val DAWN = Tint(c(0x100A10), listOf(c(0xE88A4A), c(0xD2557E), c(0xE8B45A)), .82f)
    val DAY = Tint(c(0x07111A), listOf(c(0x35B8B0), c(0x4A90E8), c(0xE0BE78)), .85f)
    val DUSK = Tint(c(0x080A18), listOf(c(0x3C6AE0), c(0x7A48D0), c(0x2FA0C8)), .8f)
    fun tint(sun: Double, morning: Boolean) = if (sun < -9) NIGHT else if (sun > 14) DAY else if (morning) DAWN else DUSK
}

/** Curtains of light that drift into each other over the whole screen. */
class NorthView(c: Context, private val tint: North.Tint, seed: Int, font: Typeface) : SaverView(c, font, .5f, Mood()) {
    override val rest = 22L
    private val rnd = Random(seed)
    private class Light(val cloud: Artwork.Cloud, val paint: Paint, val beat: FloatArray)
    private val lights = List(6) { i ->
        val long = 480f + rnd.nextFloat() * 260; val wide = if (i < 3) long * .52f else 80f + rnd.nextFloat() * 70
        val a = (if (i < 3) 175 else 105) * tint.strength; val hue = tint.lights[i % 3].let { if (i < 3) it else Artwork.mix(it, Color.WHITE, .16f) }
        Artwork.Cloud(150f + i % 3 * 440 + rnd.nextFloat() * 160, 130f + rnd.nextFloat() * 330, long, wide, -48f + rnd.nextFloat() * 34, hue, a.toInt()).let { Light(it, it.paint(), FloatArray(6) { rnd.nextFloat() }) }
    }
    private val stars = List(if (tint === North.NIGHT) 90 else 0) { floatArrayOf(rnd.nextFloat() * W, rnd.nextFloat() * H * .8f, .5f + rnd.nextFloat(), rnd.nextFloat() * 6.28f) }
    private val foot = Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, H, 0f, 330f, Artwork.alpha(tint.ground, 225), Artwork.alpha(tint.ground, 0), Shader.TileMode.CLAMP) }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        canvas.drawColor(tint.ground)
        for (s in stars) { dot.color = Artwork.alpha(Color.WHITE, (70 + 60 * sin(t * .9f + s[3])).toInt()); canvas.drawCircle(s[0], s[1], s[2], dot) }
        for (l in lights) {
            fun wave(i: Int, from: Float) = sin((t / (from + 14 * l.beat[i]) + l.beat[i]) * 2 * PI.toFloat())
            l.cloud.put(canvas, l.paint, 170 * wave(0, 34f), 80 * wave(1, 27f), 13 * wave(2, 41f), 1 + .16f * wave(3, 23f), .78f + .22f * wave(4, 17f))
        }
        canvas.drawRect(0f, 330f, W, H, foot)
        largeClock(canvas, 392f)
    }
}

/** The big match of the day. score is null before it begins and when results are hidden. */
class MatchDay(val match: Match, val score: Score?, val hidden: Boolean, val live: Boolean, val home: Bitmap?, val guest: Bitmap?, val colours: Pair<Int, Int>) {
    /** What stands large between the badges, and what stands below it. */
    fun words(now: Long): Pair<String, String> = when {
        score != null -> "${score.home} – ${score.away}" to score.state
        live -> tr("Live") to if (match.event && !hidden) match.note else ""
        now < match.start -> Football.countdown(match, now)?.let { it to match.day(now) } ?: (match.day(now) to "")
        else -> tr("Finished") to ""
    }
    /** Shown all the time from three hours before; earlier in the day in turn with the usual pictures. */
    fun close(now: Long) = match.start - now < 3 * 3_600_000L

    companion object {
        /** Where there are no badges: the colour of the sport. */
        fun colour(g: Group): Int = (255 shl 24) or when (g) { Group.MOTOR -> 0xE0302A; Group.TENNIS -> 0xB4CE3A; Group.GOLF -> 0x3AA864; Group.FIGHT -> 0xD23A3A; Group.BASKETBALL -> 0xE8803A; else -> 0x3C78E0 }
        /** The strong colour of a badge, light enough for a dark page. */
        fun colour(b: Bitmap?): Int? = b?.let { val p = IntArray(24 * 24); Bitmap.createScaledBitmap(it, 24, 24, true).getPixels(p, 0, 24, 0, 0, 24, 24); Artwork.mainColour(p) }
    }
}

/** The page of a match day: both badges in the light of their colours, the countdown or the score between them. */
class MatchView(c: Context, day: MatchDay, private val face: Typeface, night: Float) : SaverView(c, face, .5f, Mood()) {
    init { match = day }
    override val aside = true
    override val rest = 22L
    private val s = 1 - .35f * night
    private val lights = listOf(
        Artwork.Cloud(150f, 330f, 640f, 430f, -28f, day.colours.first, (190 * s).toInt()), Artwork.Cloud(1130f, 390f, 640f, 430f, -28f, day.colours.second, (190 * s).toInt()),
        Artwork.Cloud(420f, 90f, 460f, 110f, -24f, Artwork.mix(day.colours.first, Color.WHITE, .25f), (80 * s).toInt()), Artwork.Cloud(900f, 640f, 460f, 110f, -24f, Artwork.mix(day.colours.second, Color.WHITE, .25f), (80 * s).toInt())).map { it to it.paint() }
    private fun pen(size: Float, weight: Int, a: Int = 255) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; fontVariationSettings = "'wght' $weight"; textSize = size; color = Color.argb(a, 255, 255, 255); textAlign = Paint.Align.CENTER; setShadowLayer(size * .14f, 0f, 2f, Color.argb(120, 0, 0, 0)) }
    private val score = pen(150f, 300).apply { letterSpacing = -.02f }; private val large = pen(62f, 420); private val state = pen(25f, 480); private val team = pen(31f, 560); private val league = pen(20f, 480, 190)
    private val clock = timePen(pen(118f, 210).apply { letterSpacing = -.03f }, 210); private val day = pen(23f, 450, 235)

    private fun Canvas.fitted(text: String, x: Float, y: Float, p: TextPaint, wide: Float) {
        val size = p.textSize; val w = p.measureText(text); if (w > wide) p.textSize = max(size * .6f, size * wide / w)
        drawText(TextUtils.ellipsize(text, p, wide, TextUtils.TruncateAt.END).toString(), x, y, p); p.textSize = size
    }
    private val glints = listOf(day.home, day.guest).mapIndexed { i, b -> b?.let { Glint(it, 5f + i * .8f, 16f) } }
    private fun Canvas.crest(b: Bitmap, x: Float, y: Float, glint: Glint?, t: Float) { val k = 216f / max(b.width, b.height); val w = b.width * k / 2; val h = b.height * k / 2; pic.alpha = 255; box.set(x - w, y - h, x + w, y + h); drawBitmap(b, null, box, pic); if (moving) glint?.draw(this, box, t) }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        canvas.drawColor(Color.rgb(7, 8, 12))
        lights.forEachIndexed { i, (l, p) -> 
            fun wave(seconds: Float) = sin(t * 2 * PI.toFloat() / seconds + i * 1.7f)
            l.put(canvas, p, 80 * wave(31f + i * 3), 50 * wave(23f + i * 2), 8 * wave(37f), 1 + .1f * wave(19f))
        }
        val d = match ?: return; val m = d.match; val (big, below) = d.words(System.currentTimeMillis()); val mid = W / 2 + shift; val top = if (style == ClockStyle.LARGE) 400f else 340f
        if (style == ClockStyle.LARGE) { sign(canvas, date, mid, 62f, day); hour(canvas, mid, 178f, clock, 98f) }
        else if (style == ClockStyle.SMALL) cornerClock(canvas)
        if (m.event) { canvas.fitted(m.title, mid, top - 40, large, 1000f); canvas.fitted(big, mid, top + 50, large, 1000f) }
        else {
            // The two sides come towards each other.
            val far = 46 * (1 - arrive(t, .4f, 3f))
            for ((i, side) in listOf(Triple(d.home, m.host, 262f - far), Triple(d.guest, m.guest, W - 262f + far)).withIndex()) { val (b, name, x) = side; if (b != null) canvas.crest(b, x + shift, top - 20, glints[i], t); canvas.fitted(name, x + shift, top + 138, team, 380f) }
            canvas.fitted(big, mid, if (d.score != null) top + 34 else top + 8, if (d.score != null) score else large, 420f)
        }
        state.color = if (d.live) Color.rgb(120, 236, 156) else Color.WHITE; if (d.live && moving) state.alpha = (215 + 40 * sin(t * 2.6f)).toInt()
        val under = top + (if (m.event) 96f else if (d.score != null) 84f else 52f)
        if (below.isNotEmpty()) canvas.fitted((if (d.live) "●  " else "") + below, mid, under, state, 420f)
        canvas.fitted(m.league, mid, top + 138, league, 420f)
        days(canvas, 1f, mid - Forecast.W / 2)
    }
}
