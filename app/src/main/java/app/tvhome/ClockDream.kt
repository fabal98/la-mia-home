package app.tvhome

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.dreams.DreamService
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*

private const val FADE_MS = 4_000L
/** How long the preview shows the chosen picture before a match may come. */
private const val FIRST_MS = 30_000L

/** What the screensaver shows, as chosen in the settings. */
object Saver {
    const val PAINTED = "painted"; const val SOLID = "solid"; const val ONLINE = "online"; const val OWN = "own"
    const val WALL = "wall"; const val FILMS = "films"; const val NORTH = "north"
    val KINDS = listOf(PAINTED, SOLID, WALL, FILMS, NORTH, ONLINE, OWN)
    private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    private fun read(c: Context, key: String, usual: String) = store(c).getString(key, usual)!!
    fun set(c: Context, key: String, value: String) = store(c).edit().putString(key, value).apply()
    fun kind(c: Context) = read(c, "saver", PAINTED)
    fun theme(c: Context) = read(c, "saver_theme", "").takeIf { it in OnlinePhotos.THEMES } ?: ""
    fun folder(c: Context) = read(c, "saver_folder", "")
    fun style(c: Context) = ClockStyle.values().firstOrNull { it.name == read(c, "saver_clock", "LARGE") } ?: ClockStyle.LARGE
    /** Null as long as it is the same as on the home screen. */
    fun face(c: Context) = store(c).getString("saver_face", null)?.let { ClockFace.of(it) }
    fun setFace(c: Context, f: ClockFace?) = store(c).edit().apply { if (f == null) remove("saver_face") else putString("saver_face", f.name) }.apply()
    fun forecast(c: Context) = store(c).getBoolean("saver_forecast", true)
    fun sport(c: Context) = store(c).getBoolean("saver_sport", false)
    /** As long as nobody has chosen, the setting of the TV that removes animations counts. */
    fun lively() = android.animation.ValueAnimator.areAnimatorsEnabled()
    fun moving(c: Context) = store(c).getBoolean("saver_moving", lively())
    /** The page of a match day, in place of the pictures. */
    fun match(c: Context) = store(c).let { it.getBoolean("saver_match", true) && it.getBoolean("matches", true) }
    /** What the wall shows; everything when nothing was chosen. */
    fun themes(c: Context): List<Theme> = read(c, "saver_walls", "").split(",").let { l -> Theme.values().filter { it.name in l } }.ifEmpty { Theme.values().toList() }
    val MINUTES = listOf(1, 2, 5, 10, 30)
    fun minutes(c: Context) = store(c).getInt("saver_minutes", 2)
    fun kindName(kind: String) = when (kind) { SOLID -> tr("3D landscapes"); ONLINE -> tr("Online photos"); OWN -> tr("My photos"); WALL -> tr("Picture wall"); FILMS -> tr("Film posters"); NORTH -> tr("Northern lights"); else -> tr("Painted landscapes") }
    fun styleName(style: ClockStyle) = when (style) { ClockStyle.LARGE -> tr("Large"); ClockStyle.SMALL -> tr("Small, in the corner"); ClockStyle.NONE -> tr("No clock") }
}

/** Screensaver: a clock in landscapes that follow the real light outside, or on photos. */
class ClockDream : DreamService() {
    private var scenery: Scenery? = null
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); Where.load(this); Lang.load(this); Clock.load(this); ClockFace.load(this); Weather.loadUnit(this)
        isInteractive = false; isFullscreen = true
        scenery = Scenery(this).also { setContentView(it.stage) }
    }
    override fun onDreamingStarted() { super.onDreamingStarted(); Report.saver = true; MainActivity.rest(); scenery?.start() }
    override fun onDreamingStopped() { super.onDreamingStopped(); Report.saver = false; scenery?.pause() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); scenery?.end(); scenery = null }
}

/** The same picture on request, from the settings page. Any key closes it. */
class PreviewActivity : Activity() {
    private lateinit var scenery: Scenery
    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state); Lang.load(this); Clock.load(this); ClockFace.load(this); Weather.loadUnit(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        scenery = Scenery(this, true); setContentView(scenery.stage); scenery.start()
    }
    override fun onStop() { super.onStop(); finish() }
    override fun onDestroy() { super.onDestroy(); scenery.end() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) finish(); return true }
}

/** The changing landscapes with the clock. preview: the chosen pictures come first, even on a match day. small: on the small TV of the settings, without sport. shown: each time a picture comes. */
class Scenery(private val c: Context, private val preview: Boolean = false, private val small: Boolean = false, private val kind: String = Saver.kind(c), private val shown: () -> Unit = { }) {
    /** Only the small preview shows another one than the one that is chosen. */
    var clock: ClockStyle? = null
    var face: ClockFace? = null

    val stage = FrameLayout(c).apply { setBackgroundColor(Color.BLACK) }
    private val main = Handler(Looper.getMainLooper())
    private val worker = background()
    private var count = 0
    private var first = Random().nextInt(100)
    private var weather: Now? = null
    /** The next photo, loaded while the one before is shown. */
    private var waiting: Shot? = null
    private var nextFilm: FilmShot? = null

    private val minute = object : Runnable {
        override fun run() { showTime(); main.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000) }
    }
    private val change = object : Runnable {
        override fun run() { nextScene(); main.postDelayed(this, Saver.minutes(c) * 60_000L) }
    }
    private val forecast = object : Runnable {
        override fun run() {
            worker.execute { val w = Weather.load(c); main.post { if (w != null) weather = w; showTime() } }
            main.postDelayed(this, 30 * 60_000L)
        }
    }

    private var sport: SportLine? = null
    /** Apart from the pictures, so that neither waits for the other. */
    private val reporter = background()
    private val game = object : Runnable {
        override fun run() {
            if (small || !Saver.sport(c) && !Saver.match(c)) return
            reporter.execute {
                val l = try { Fan.collect(c) } catch (e: Exception) { emptyList() }
                val s = if (Saver.sport(c)) try { report(l) } catch (e: Exception) { null } else null
                val d = if (Saver.match(c)) try { today(l) } catch (e: Exception) { null } else null
                main.post {
                    // The page of the match comes when it begins soon, and goes when it is over, without waiting for the next picture.
                    val shown = stage.getChildAt(stage.childCount - 1) is MatchView; val news = if (d == null) shown else !shown && d.close(System.currentTimeMillis()) && !(preview && count < 2 && SystemClock.uptimeMillis() - began < FIRST_MS)
                    sport = s; day = d; showTime()
                    if (news) { main.removeCallbacks(change); change.run() }
                }
            }
            main.postDelayed(this, 60_000L)
        }
    }

    private var day: MatchDay? = null
    /** Results that will not change any more. */
    private val ended = HashMap<String, Score>()
    private fun scoreOf(m: Match) = ended[m.key] ?: Football.score(m)?.also { if (!it.live) ended[m.key] = it }
    private val hidden get() = c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("hide_score", false)

    /** Blocking. The match that makes this a big day. */
    private fun today(all: List<Match>): MatchDay? {
        val now = System.currentTimeMillis(); val prefs = c.getSharedPreferences("home", Context.MODE_PRIVATE)
        // Debug builds can be shown a match that is on, see MainActivity.
        val demo = if (c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) prefs.getString("demo_match", null) else null
        val m = if (demo != null) (all.firstOrNull { it.event == (demo == "event") } ?: return null).let { it.copy(start = now + if (demo == "live") -3_600_000L else 5_400_000L, end = now + 7_200_000L, timeKnown = true, live = false, over = false) }
            else Fan.today(all, now) { it.over || it.key in ended } ?: return null
        val score = if (m.event || now < m.start || hidden) null else if (demo != null) Score(2, 1, "63'", true) else scoreOf(m)
        fun badge(home: Boolean) = if (m.event) null else Football.badge(m, home, large = true, light = false)
        val home = badge(true); val guest = badge(false); val own = MatchDay.colour(m.group)
        return MatchDay(m, score, hidden, score?.live ?: Fan.playing(m, now) { it.over || it.key in ended }, home, guest, (MatchDay.colour(home) ?: own) to (MatchDay.colour(guest) ?: Artwork.neighbour(own)))
    }
    /** Blocking. What is on, or comes next within a week. Answers are kept for a while, so this may be asked every minute. */
    private fun report(all: List<Match>): SportLine? {
        val now = System.currentTimeMillis()
        val m = Fan.first(all, now) { it.over || it.key in ended }?.takeIf { it.start - now < 7 * 24 * 3_600_000L } ?: return null
        val score = if (m.event || now < m.start) null else scoreOf(m)
        val live = score?.live ?: Fan.playing(m, now) { it.over }
        val state = listOf(if (score != null && !hidden) score.state else if (live) tr("Live") else if (score != null) tr("Finished") else m.day(now), if (m.event && !hidden) m.note else "").filter { it.isNotEmpty() }.joinToString("  ")
        fun badge(home: Boolean) = if (m.event) null else Football.badge(m, home, light = false)
        return SportLine(badge(true), badge(false), if (hidden) m.teams else score?.teams(m) ?: m.teams, state, live)
    }

    private var began = 0L
    fun start() { began = SystemClock.uptimeMillis(); weather = Weather.last(c); minute.run(); change.run(); forecast.run(); game.run() }
    fun pause() = main.removeCallbacksAndMessages(null)
    fun end() { pause(); for (i in 0 until stage.childCount) stage.getChildAt(i).animate().cancel(); while (stage.childCount > 0) drop(); worker.shutdownNow(); reporter.shutdownNow() }

    private var strip: Pair<List<Day>, Bitmap?>? = null
    /** Drawn once, and again when the forecast or the day changes. */
    private fun forecastStrip(): Bitmap? {
        val days = weather?.days(LocalDate.now().plusDays(1)).orEmpty().take(5)
        if (strip?.first != days) strip = days to Forecast.strip(days, c.resources.getFont(R.font.outfit))
        return strip?.second
    }

    fun showTime() { for (i in 0 until stage.childCount) dress(stage.getChildAt(i) as SaverView) }

    private fun dress(v: SaverView) {
        val now = Date()
        v.time = Clock.big(now)
        v.date = listOfNotNull(SimpleDateFormat(Lang.date("EEEE d MMMM"), Lang.locale).format(now), weather?.text).joinToString("   ·   ")
        v.forecast = if (Saver.forecast(c)) forecastStrip() else null
        v.sport = sport; v.match = day ?: v.match
        v.moving = Saver.moving(c); v.style = clock ?: Saver.style(c); v.wear(face ?: Saver.face(c) ?: ClockFace.now, ClockFace.minutes(now)); v.span = Saver.minutes(c) * 60f
        // Never stands still in one place for hours.
        v.shift = (Calendar.getInstance().get(Calendar.MINUTE) % 9 - 4) * 5f
        if (!v.moving) v.invalidate()
    }

    private fun nextScene() {
        // Debug builds can be shown a certain light and place, see MainActivity.
        val p = c.getSharedPreferences("home", Context.MODE_PRIVATE)
        val demo = c.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && p.contains("demo_sun")
        val now = System.currentTimeMillis()
        val sun = if (demo) p.getFloat("demo_sun", 0f).toDouble() else Weather.spot(c).let { Sky.sunHeight(now, it.latitude, it.longitude) }
        if (demo) first = p.getInt("demo_place", 0)
        val turn = first + count++
        val mood = if (demo) Mood.of(p.getInt("demo_code", 0), p.getInt("demo_cover", 0)) else weather?.mood ?: Mood()
        val today = day?.takeIf { it.close(now) || count % 2 == 1 }
        val morning = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 13; val night = ((2 - sun) / 11).toFloat().coerceIn(0f, 1f)
        worker.execute {
            val font = c.resources.getFont(R.font.outfit); val seed = if (demo) turn + 3 else Random().nextInt()
            val north: () -> SaverView = { NorthView(c, North.tint(sun, morning), seed, font) }
            fun place(v: () -> SaverView) = main.post { if (!worker.isShutdown) show(v()) }
            if (today != null) { place { MatchView(c, today, font, night) }; return@execute }
            when (kind) {
                Saver.NORTH -> { place(north); return@execute }
                Saver.WALL -> {
                    // Nothing there yet: the northern lights fill the time until the first wall is ready.
                    val wall = SaverWalls.next(c) ?: run { place(north); SaverWalls.prepare(c); SaverWalls.next(c) }
                    if (wall != null) place { WallView(c, wall.first, wall.second, font, night) }
                    if (!Thread.currentThread().isInterrupted) SaverWalls.prepare(c)
                    return@execute
                }
                Saver.FILMS -> {
                    val film = nextFilm ?: (if (turn == first) SaverFilms.kept(c) else null) ?: run { if (turn == first) place(north); SaverFilms.next(c) } ?: SaverFilms.kept(c)
                    nextFilm = null
                    place(if (film != null) ({ FilmView(c, film, font, night) }) else north)
                    if (!Thread.currentThread().isInterrupted) nextFilm = SaverFilms.next(c)
                    return@execute
                }
            }
            val shot = when (kind) {
                // At the start the one that was kept from the last time, so that nobody has to wait for the internet.
                Saver.ONLINE -> waiting ?: (if (turn == first) OnlinePhotos.last(c, Saver.theme(c)) else null) ?: OnlinePhotos.next(c, Saver.theme(c)) ?: OnlinePhotos.last(c, Saver.theme(c))
                Saver.OWN -> OwnPhotos.next(c, Saver.folder(c))
                else -> null
            }
            // Without a photo a landscape takes its place.
            val make: () -> SaverView = if (shot != null) ({ PhotoView(c, shot, font) }) else if (kind == Saver.SOLID) {
                val land = Landscape(c.assets, Place.values().let { it[turn % it.size] }, sun, Sky.moonPhase(now), seed, mood); { LandscapeView(c, land, font) }
            } else {
                val land = Painted(PaintedPlace.values().filter { it != PaintedPlace.AURORA || sun < -9 }.let { it[turn % it.size] }, sun, Sky.moonPhase(now), seed, mood).settle(); { PaintedView(c, land, font) }
            }
            main.post { if (!worker.isShutdown) show(make()) }
            waiting = if (!small && kind == Saver.ONLINE && !Thread.currentThread().isInterrupted) OnlinePhotos.next(c, Saver.theme(c)) else null
        }
    }

    /** Takes the lowest picture away, and its memory with it. */
    private fun drop() { val v = stage.getChildAt(0) as SaverView; stage.removeViewAt(0); v.free() }

    private fun show(v: SaverView) {
        dress(v); v.alpha = 0f
        stage.addView(v, FrameLayout.LayoutParams(-1, -1))
        v.animate().alpha(1f).setDuration(if (small) 500 else FADE_MS).withEndAction { while (stage.childCount > 1 && stage.getChildAt(0) !== v) drop() }
        shown()
    }
}
