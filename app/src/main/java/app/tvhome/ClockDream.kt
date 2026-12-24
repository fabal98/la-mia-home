package app.tvhome

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*
import java.util.concurrent.Executors

private const val FADE_MS = 4_000L

/** What the screensaver shows, as chosen in the settings. */
object Saver {
    const val PAINTED = "painted"; const val SOLID = "solid"; const val ONLINE = "online"; const val OWN = "own"
    private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    private fun read(c: Context, key: String, usual: String) = store(c).getString(key, usual)!!
    fun set(c: Context, key: String, value: String) = store(c).edit().putString(key, value).apply()
    fun kind(c: Context) = read(c, "saver", PAINTED)
    fun theme(c: Context) = read(c, "saver_theme", "").takeIf { it in OnlinePhotos.THEMES } ?: ""
    fun folder(c: Context) = read(c, "saver_folder", "")
    fun style(c: Context) = ClockStyle.values().firstOrNull { it.name == read(c, "saver_clock", "LARGE") } ?: ClockStyle.LARGE
    fun forecast(c: Context) = store(c).getBoolean("saver_forecast", true)
    fun sport(c: Context) = store(c).getBoolean("saver_sport", false)
    val MINUTES = listOf(1, 2, 5, 10, 30)
    fun minutes(c: Context) = store(c).getInt("saver_minutes", 2)
    fun kindName(kind: String) = when (kind) { SOLID -> tr("3D landscapes"); ONLINE -> tr("Online photos"); OWN -> tr("My photos"); else -> tr("Painted landscapes") }
    fun styleName(style: ClockStyle) = when (style) { ClockStyle.LARGE -> tr("Large"); ClockStyle.SMALL -> tr("Small, in the corner"); ClockStyle.NONE -> tr("No clock") }
}

/** Screensaver: a clock in landscapes that follow the real light outside, or on photos. */
class ClockDream : DreamService() {
    private var scenery: Scenery? = null
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); Lang.load(this); Clock.load(this); Weather.loadUnit(this)
        isInteractive = false; isFullscreen = true
        scenery = Scenery(this).also { setContentView(it.stage) }
    }
    override fun onDreamingStarted() { super.onDreamingStarted(); scenery?.start() }
    override fun onDreamingStopped() { super.onDreamingStopped(); scenery?.pause() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); scenery?.end(); scenery = null }
}

/** The same picture on request, from the settings page. Any key closes it. */
class PreviewActivity : Activity() {
    private lateinit var scenery: Scenery
    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state); Lang.load(this); Clock.load(this); Weather.loadUnit(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        scenery = Scenery(this); setContentView(scenery.stage); scenery.start()
    }
    override fun onStop() { super.onStop(); finish() }
    override fun onDestroy() { super.onDestroy(); scenery.end() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) finish(); return true }
}

/** The changing landscapes with the clock. */
class Scenery(private val c: Context) {
    val stage = FrameLayout(c).apply { setBackgroundColor(Color.BLACK) }
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var count = 0
    private var first = Random().nextInt(100)
    private var weather: Now? = null
    /** The next photo, loaded while the one before is shown. */
    private var waiting: Shot? = null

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
    private val reporter = Executors.newSingleThreadExecutor()
    private val game = object : Runnable {
        override fun run() {
            if (!Saver.sport(c)) return
            reporter.execute { val s = try { report() } catch (e: Exception) { null }; main.post { sport = s; showTime() } }
            main.postDelayed(this, 60_000L)
        }
    }

    private var ended: Score? = null
    private var endedFor = ""
    /** Blocking. What is on, or comes next within a week. Answers are kept for a while, so this may be asked every minute. */
    private fun report(): SportLine? {
        val now = System.currentTimeMillis(); val hidden = c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("hide_score", false)
        val m = Fan.first(Fan.collect(c), now) { it.over || it.key == endedFor }?.takeIf { it.start - now < 7 * 24 * 3_600_000L } ?: return null
        val score = if (m.event || now < m.start) null else if (m.key == endedFor) ended else Football.score(m)?.also { if (!it.live) { ended = it; endedFor = m.key } }
        val live = score?.live ?: Fan.playing(m, now) { it.over }
        val state = listOf(if (score != null && !hidden) score.state else if (live) tr("Live") else if (score != null) tr("Finished") else m.day(now), if (m.event && !hidden) m.note else "").filter { it.isNotEmpty() }.joinToString("  ")
        fun badge(home: Boolean) = if (m.event) null else Football.badge(m, home, light = false)
        return SportLine(badge(true), badge(false), if (hidden) m.teams else score?.teams(m) ?: m.teams, state, live)
    }

    fun start() { weather = Weather.last(c); minute.run(); change.run(); forecast.run(); game.run() }
    fun pause() = main.removeCallbacksAndMessages(null)
    fun end() { pause(); stage.removeAllViews(); worker.shutdownNow(); reporter.shutdownNow() }

    private var strip: Pair<List<Day>, Bitmap?>? = null
    /** Drawn once, and again when the forecast or the day changes. */
    private fun forecastStrip(): Bitmap? {
        val days = weather?.days(LocalDate.now().plusDays(1)).orEmpty().take(5)
        if (strip?.first != days) strip = days to Forecast.strip(days, c.resources.getFont(R.font.outfit))
        return strip?.second
    }

    private fun showTime() { for (i in 0 until stage.childCount) dress(stage.getChildAt(i) as SaverView) }

    private fun dress(v: SaverView) {
        val now = Date()
        v.time = Clock.big(now)
        v.date = listOfNotNull(SimpleDateFormat("EEEE d MMMM", Lang.locale).format(now), weather?.text).joinToString("   ·   ")
        v.forecast = if (Saver.forecast(c)) forecastStrip() else null
        v.sport = sport
        v.style = Saver.style(c); v.span = Saver.minutes(c) * 60f
        // Never stands still in one place for hours.
        v.shift = (Calendar.getInstance().get(Calendar.MINUTE) % 9 - 4) * 5f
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
        worker.execute {
            val font = c.resources.getFont(R.font.outfit); val seed = if (demo) turn + 3 else Random().nextInt()
            val shot = when (Saver.kind(c)) {
                // At the start the one that was kept from the last time, so that nobody has to wait for the internet.
                Saver.ONLINE -> waiting ?: (if (turn == first) OnlinePhotos.last(c, Saver.theme(c)) else null) ?: OnlinePhotos.next(c, Saver.theme(c)) ?: OnlinePhotos.last(c, Saver.theme(c))
                Saver.OWN -> OwnPhotos.next(c, Saver.folder(c))
                else -> null
            }
            // Without a photo a landscape takes its place.
            val make: () -> SaverView = if (shot != null) ({ PhotoView(c, shot, font) }) else if (Saver.kind(c) == Saver.SOLID) {
                val land = Landscape(c.assets, Place.values().let { it[turn % it.size] }, sun, Sky.moonPhase(now), seed, mood); { LandscapeView(c, land, font) }
            } else {
                val land = Painted(PaintedPlace.values().filter { it != PaintedPlace.AURORA || sun < -9 }.let { it[turn % it.size] }, sun, Sky.moonPhase(now), seed, mood); { PaintedView(c, land, font) }
            }
            main.post { if (!worker.isShutdown) show(make()) }
            waiting = if (Saver.kind(c) == Saver.ONLINE && !Thread.currentThread().isInterrupted) OnlinePhotos.next(c, Saver.theme(c)) else null
        }
    }

    private fun show(v: SaverView) {
        dress(v); v.alpha = 0f
        stage.addView(v, FrameLayout.LayoutParams(-1, -1))
        v.animate().alpha(1f).setDuration(FADE_MS).withEndAction { while (stage.childCount > 1 && stage.getChildAt(0) !== v) stage.removeViewAt(0) }
    }
}
