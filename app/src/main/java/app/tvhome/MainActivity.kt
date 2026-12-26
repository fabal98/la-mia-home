package app.tvhome

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.database.ContentObserver
import android.graphics.*
import android.graphics.drawable.*
import android.content.pm.ApplicationInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.TextUtils
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

private val LABEL get() = tr("Your apps")
private val WATCH_LABEL get() = tr("Continue watching")
private const val CARD_W = 176
private const val CARD_H = 99
private const val HALO = 34
private const val RAIL = 400
private const val PORT_H = 42
private const val POSTER_H = 164
private const val POSTER_W = 112
private const val WIDE_W = 292
/** How far the rows step aside for the open menu. */
private const val ASIDE = 142
private val FORGET get() = "\u2715  " + tr("Clear")
private const val YOUTUBE = "com.google.android.youtube.tv"
private const val TCL = "com.tcl."
private val GREEN get() = tone(92, 224, 132)
/** The posters of films. */
private const val FILM_W = 124
private const val FILM_H = 184
private val YELLOW get() = tone(255, 206, 92)
private val LIVE get() = tr("Live")
private val GREY = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })

/** Set just before the page is built again in another language, to come back to the settings. */
private var reopenSettings = -1
/** The line on it that was pressed, to be on it again. */
private var reopenRow = -1
/** The step of the setup to go on with after the language was changed. */
private var reopenSetup = -1

class MainActivity : Activity() {
    companion object {
        /** So many pictures of one folder are listed, the newest first. */
        private const val MOST = 200
        private const val DOT = "   \u00B7   "
        /** Opened since the app started? */
        var shown = false
        /** The games for which there was a reminder already. */
        private val reminded = HashSet<String>()
        private var current: java.lang.ref.WeakReference<MainActivity>? = null
        /** Builds the page anew, after settings were put back from outside. */
        /** The screensaver covers the home screen: what it keeps in memory for speed can go meanwhile. */
        fun rest() { current?.get()?.takeIf { !it.isDestroyed }?.onTrimMemory(TRIM_MEMORY_BACKGROUND) }
        fun again() { current?.get()?.takeIf { !it.isDestroyed }?.recreate() }
    }

    internal val main = Handler(Looper.getMainLooper())
    private val worker = background()
    /** Draws the backgrounds, so that the weather, the matches and the posters do not wait behind them. */
    private val painter = background()
    /** Reads the titles to continue from the TV itself: they are there also when the internet is slow or gone. */
    private val reader = background()
    /** For questions to the internet of which there are several at once. */
    internal val lookups = background(3)
    /** For looking up new episodes, so that a search never waits behind them. */
    private val filmWork = background(6)
    internal val quiet = background()
    internal val art = HashMap<String, Bitmap>()
    /** Small pieces of the backgrounds, shown in "Continua a guardare" until the poster has loaded. */
    private val stills = HashMap<String, Bitmap>()
    private lateinit var dateLine: TextView
    private lateinit var halo: Bitmap
    internal val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    /** Consoles that are on, then the apps in the order chosen on the TV. */
    private val tiles = ArrayList<Tile>()
    private lateinit var line: LinearLayout
    private var moving = false
    private val pages by lazy { Pages(this) }
    /** The news of a goal, on top of whatever page is open. */
    private lateinit var cheer: LinearLayout
    internal var demo: String? = null
    private var inputRows: List<InputRow> = emptyList()
    internal lateinit var panel: FrameLayout
    private lateinit var filmPage: FrameLayout
    private lateinit var hint: TextView
    private val inputCallback = object : TvInputManager.TvInputCallback() {
        override fun onInputAdded(id: String) = refreshInputs()
        override fun onInputRemoved(id: String) = refreshInputs()
        override fun onInputUpdated(id: String) = refreshInputs()
        override fun onInputStateChanged(id: String, state: Int) = refreshInputs()
    }
    internal val cards = ArrayList<Card>()
    internal val keyRules = HashMap<View, HashMap<Int, () -> Unit>>()
    internal var selected = 0
    private var weather: Now? = null
    private var weatherAt = 0L

    private lateinit var homeButton: RailItem
    private lateinit var hdmiItem: RailItem
    private var namedPort = -1
    private lateinit var railTop: List<RailItem>
    private lateinit var railEnd: RailItem
    private lateinit var rail: View
    private lateinit var portBox: LinearLayout
    private var portBoxTarget = 0
    private var railSync: () -> Unit = {}
    private lateinit var liveBox: FrameLayout
    private lateinit var liveShade: FrameLayout
    private lateinit var liveButton: TextView
    /** To the page of a console or of today's match. */
    private lateinit var moreButton: TextView
    private lateinit var heroBack: ImageView
    private lateinit var drift: Drift
    private lateinit var motion: Motion
    private lateinit var heroFront: ImageView
    private lateinit var title: TextView
    private lateinit var subtitle: Chips
    private lateinit var installButton: TextView
    /** The button below the title, if this tile has one. */
    private fun heroButton(): View? = listOf(installButton, liveButton, moreButton).firstOrNull { it.visibility == View.VISIBLE }
    private lateinit var greeting: TextView
    private lateinit var clock: ClockView
    private lateinit var clockBox: View
    private lateinit var row: HorizontalScrollView
    internal lateinit var home: View
    internal lateinit var allApps: FrameLayout
    private var allAppCards: List<Card> = emptyList()
    private lateinit var appsBox: View
    private lateinit var watchBox: View
    private lateinit var watchLine: LinearLayout
    private lateinit var watchHead: View
    private lateinit var watchTitle: TextView
    private lateinit var watchFacts: Chips
    private lateinit var watchAbout: TextView
    /** Pictures and story by title; the large pictures only for the last few. */
    private val watchArt = HashMap<String, Films.Art?>()
    private val scenes = android.util.LruCache<String, Bitmap>(5)
    private lateinit var dock: LinearLayout
    private lateinit var dockRow: HorizontalScrollView
    private var heroTexts: List<View> = emptyList()
    private lateinit var watchRow: HorizontalScrollView
    private lateinit var peek: View
    internal lateinit var matchStrip: LinearLayout
    private lateinit var vpnSign: View
    private lateinit var evening: EveningLayer
    private var programs: List<Program> = emptyList()
    private val programCards = ArrayList<Poster>()
    /** The entry of "Continua a guardare" on show, -1 while the apps are. */
    private var watching = -1
    private var demoHour = -1
    private val watchObserver = object : ContentObserver(main) { override fun onChange(self: Boolean) = refreshPrograms() }

    private val tick = object : Runnable {
        override fun run() {
            updateClock(); refreshOld(); pages.tick()
            if (SystemClock.elapsedRealtime() - lastKey > 10 * 60_000 && liveId != null) { liveHeld = true; stopLive() }
            main.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }

    internal class Card(val view: FrameLayout, val cell: View, val logo: ImageView, val word: TextView, val frame: GradientDrawable, val face: GradientDrawable, val glow: ImageView)

    internal fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    internal fun dp(v: Int) = dp(v.toFloat())

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        current = java.lang.ref.WeakReference(this)
        Artwork.resources = resources; Artwork.pictures = Pictures.read(getSharedPreferences("home", MODE_PRIVATE))
        Lang.load(this); Look.load(this); Clock.load(this); ClockFace.load(this); Glass.load(this); Weather.loadUnit(this); Where.load(this)
        // Used before there was a setup: nothing to ask, and the keyboard stays the one of then.
        if (!prefs.contains("setup") && prefs.contains("asked")) prefs.edit().putBoolean("setup", true).apply { if (!prefs.contains("keyboard")) putString("keyboard", Keys.Layout.SWISS.name) }.apply()
        val first = !prefs.contains("setup")
        loadKeyboard()
        val root = FrameLayout(this).apply { setBackgroundColor(tone(8, 9, 12)); clipChildren = false }
        // Emulator only: "--es demo_inputs ps5,switch" invents inputs in a debug build.
        demo = intent.getStringExtra("demo_inputs").takeIf { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
        if (demo?.contains("offers") == true) Where.sample = """{"results":{"FR":{"flatrate":[{"provider_name":"Canal+"}],"rent":[{"provider_name":"Apple TV"},{"provider_name":"Amazon Video"}]},"JP":{"flatrate":[{"provider_name":"Netflix"}]},"IT":{"flatrate":[{"provider_name":"Netflix"},{"provider_name":"Disney Plus"}]},"DE":{"flatrate":[{"provider_name":"Netflix"}]},"PL":{"flatrate":[{"provider_name":"Netflix"}]},"AR":{"flatrate":[{"provider_name":"Netflix"}]}}}"""
        if (first && reopenSetup < 0) tidyApps()
        inputRows = readInputs()
        tiles.addAll(activeConsoles().map { it.first } + orderedApps())
        home = buildHome()
        allApps = FrameLayout(this).apply { setBackgroundColor(tone(8, 9, 12)); visibility = View.GONE }
        root.addView(home, FrameLayout.LayoutParams(-1, -1))
        root.addView(allApps, FrameLayout.LayoutParams(-1, -1))
        filmPage = FrameLayout(this).apply { setBackgroundColor(tone(8, 9, 12)); clipChildren = false; visibility = View.GONE }
        root.addView(filmPage, FrameLayout.LayoutParams(-1, -1))
        root.addView(pages.box, FrameLayout.LayoutParams(-1, -1))
        root.addView(setup.box, FrameLayout.LayoutParams(-1, -1))
        panel = FrameLayout(this).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); visibility = View.GONE }
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        evening = EveningLayer(this)
        root.addView(evening, FrameLayout.LayoutParams(-1, -1))
        cheer = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false; visibility = View.GONE; background = glassCard(30, solid = true); setPadding(dp(16), 0, dp(24), 0); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE }
        root.addView(cheer, FrameLayout.LayoutParams(-2, dp(60), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(26) })
        setContentView(root)
        window.setBackgroundDrawable(null) // the page covers it anyway
        if (demo == null) prefs.edit().remove("demo_sun").remove("demo_match").apply() else {
            demoHour = intent.getIntExtra("demo_hour", -1)
            prefs.edit().apply { // light and place of the screensaver
                putString("demo_match", intent.getStringExtra("demo_match"))
                if (intent.hasExtra("demo_sun")) putFloat("demo_sun", intent.getFloatExtra("demo_sun", 0f)).putInt("demo_place", intent.getIntExtra("demo_place", 0)).putInt("demo_code", intent.getIntExtra("demo_code", 0)).putInt("demo_cover", intent.getIntExtra("demo_cover", 0)) else remove("demo_sun")
                listOf("saver", "saver_theme", "saver_clock", "saver_walls").forEach { k -> intent.getStringExtra("demo_$k")?.let { putString(k, it) } }
            }.apply()
        }
        select(0, animate = false)
        cards[0].view.requestFocus()
        (tiles + myConsoles()).distinct().forEach(::paintArt); loadWalls()
        reopenSettings.let { at -> if (at >= 0) { reopenSettings = -1; val row = reopenRow; reopenRow = -1; main.post { if (!isDestroyed) openSettings(at, row) } } }
        if (first || reopenSetup >= 0) { setup.start(maxOf(0, reopenSetup)); reopenSetup = -1 }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { goBack() }
        }
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (demo != null) i.getStringExtra("demo_inputs")?.let { demo = it }
        toStart()
    }

    /** The Home key leads to the first page from everywhere. */
    private fun toStart() {
        if (setup.open) return // it can be skipped, but not lost by accident
        if (moving) endMove()
        closePanel(); pages.leave(); closeFilm(all = true)
        if (allApps.visibility == View.VISIBLE) closeAllApps()
        if (!cards[selected].view.hasFocus()) cards[selected].view.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        AutoHome.guest = false; AutoHome.here = true; shown = true; touched = false
        front = true; main.post(replanDrift); liveHeld = false; lastKey = SystemClock.elapsedRealtime(); planLive()
        quick.forEach { it() }
        settingRows.forEach { it.second() }
        main.removeCallbacks(tick); tick.run()
        refreshInstalled()
        refreshPrograms()
        try { contentResolver.registerContentObserver(WatchNext.URI, true, watchObserver) } catch (e: Exception) { }
        if (!setup.open) { askForPrograms(); lookForUpdate() }
        refreshMatches(); vpn.watch()
        refreshInputs(); Inputs.watch(this, inputCallback, main)
    }

    private fun askForPrograms() {
        if (WatchNext.allowed(this) || prefs.getBoolean("asked", false)) return
        if (panelOpen) return
        prefs.edit().putBoolean("asked", true).apply()
        val from = currentFocus; explainPrograms { from }
    }

    /** Says what the question of Android is for, before it comes. */
    private fun explainPrograms(from: () -> View?) = showPanel(tr("Continue watching"), tr("The row with what you started in other apps, to go on with one press. For this Android asks whether La mia Home may read the TV programmes that apps share. Nothing of it leaves the TV."), listOf(
        tr("Continue") to { closePanel(); prefs.edit().putBoolean("watch", true).apply(); requestPermissions(arrayOf(WatchNext.PERMISSION), 1) },
        tr("Not now") to { closePanel(); say(tr("You can turn it on later: Settings, Films and series")) }), back = from)

    /** A dot on the settings says that there is a newer version. */
    private fun lookForUpdate() {
        railEnd.showDot(Updates.waiting(this) != null)
        if (Updates.due(this) && !quiet.isShutdown) quiet.execute { Updates.look(this); main.post { if (!isDestroyed) railEnd.showDot(Updates.waiting(this) != null) } }
    }

    // ---------- Setup ----------

    private val setup by lazy { Setup(this) }
    internal val panelOpen get() = panel.visibility == View.VISIBLE

    /** To begin with, only apps that are on this TV. If it has none of them, they all stay as ideas. */
    private fun tidyApps() {
        val missing = APPS.filter { installed(it) == null }
        if (missing.size < APPS.size && demo?.contains("apps") != true) prefs.edit().putStringSet("removed", missing.map { it.name }.toSet()).apply()
    }

    internal fun setupLanguage(code: String) { Lang.choose(this, code); reopenSetup = 1; recreate() }
    internal fun setKeyboard(l: Keys.Layout) { prefs.edit().putString("keyboard", l.name).apply(); Keys.layout = l }
    private fun loadKeyboard() { Keys.layout = Keys.pick(prefs.getString("keyboard", "")!!, Lang.code, android.content.res.Resources.getSystem().configuration.locales[0].country) }

    internal fun setupApps(): List<Setup.Choice> {
        val (mine, rest) = allEntries()
        val (tcl, others) = rest.partition { it.info?.activityInfo?.packageName?.startsWith(TCL) == true }
        val here = (mine + others + tcl).mapNotNull { e -> (e.tile ?: e.info?.let { ownTile(it.activityInfo.packageName) })?.let { it to "" } }
        val missing = APPS.filter { t -> here.none { it.first.same(t) } }.map { it to tr("Not installed on this TV") }
        return (here + missing).map { (t, about) ->
            val on = { orderedApps().any { it.name == t.name } }
            Setup.Choice(t.name, about, on = on) { setOnHome(t, !on(), silent = true) }
        }
    }

    /** After the last step, or when it was skipped. */
    internal fun setupDone(town: Spot?) {
        prefs.edit().putBoolean("setup", true).apply()
        home.visibility = View.VISIBLE
        // The town entered on the computer, else that of the time zone: better than one in another country.
        if (!Weather.chosen(this) && town != null) setPlace(town, land = true)
        loadKeyboard(); rebuildTiles(); select(0, animate = false); cards[0].view.requestFocus(); updateClock()
        askForPrograms(); lookForUpdate()
    }

    /** land: films are looked for in the country of this place too, unless one was chosen. */
    internal fun setPlace(s: Spot, land: Boolean = false) {
        Weather.choose(this, s); weather = null; weatherAsked = 0; updateClock(); refreshOld()
        if (land && !prefs.contains("country") && s.land in Where.COUNTRIES) prefs.edit().putString("country", s.land).apply()
    }

    internal fun swapDegrees() { prefs.edit().putBoolean("fahrenheit", !Weather.fahrenheit).apply(); Weather.loadUnit(this); updateClock(); settingRows.forEach { it.second() } }

    private var weatherAsked = 0L
    private var weatherFailed = false
    private var matchesAsked = 0L

    /** Called every minute while the page is open, so nothing on it grows old. */
    private fun refreshOld() {
        val now = SystemClock.elapsedRealtime()
        if (now - wallsAsked > 10 * 60_000) loadWalls()
        if (matchesAsked > 0 && now - matchesAsked > (if (matches.any { closeBy(it) }) 3 else 30) * 60_000) refreshMatches()
        if ((weather == null || now - weatherAt > 30 * 60_000) && (weatherAsked == 0L || now - weatherAsked > 5 * 60_000) && !worker.isShutdown) {
            weatherAsked = now
            worker.execute {
                val w = Weather.load(this)
                main.post { if (w != null) { weather = w; weatherAt = SystemClock.elapsedRealtime(); updateClock() } else { weatherAsked = SystemClock.elapsedRealtime() - 4 * 60_000; weatherFailed = true; updateClock() } }
            }
        }
    }

    override fun onPause() { super.onPause(); AutoHome.here = false; front = false; planDrift(); main.removeCallbacks(goLive); stopLive(); main.removeCallbacks(tick); vpn.unwatch(); Inputs.unwatch(this, inputCallback); contentResolver.unregisterContentObserver(watchObserver); if (moving) endMove() }
    override fun onDestroy() { super.onDestroy(); worker.shutdownNow(); painter.shutdownNow(); reader.shutdownNow(); lookups.shutdownNow(); filmWork.shutdownNow(); quiet.shutdownNow() }

    /** Android needs the memory, for example for a film: pictures that are not on screen go, and are loaded again when wanted. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_BACKGROUND) { posters.evictAll(); scenes.evictAll(); sharpArt.evictAll(); pages.forget() }
        if (!front) motion.leave()
    }

    @Deprecated("Used before Android 13")
    @android.annotation.SuppressLint("GestureBackNavigation") // newer ones use the callback in onCreate
    override fun onBackPressed() = goBack()

    private fun goBack() = when {
        cheerButton?.hasFocus() == true -> leaveCheer()
        moving -> endMove()
        setup.open && !panelOpen -> setup.back()
        portBox.hasFocus() && panel.visibility != View.VISIBLE -> { hdmiItem.requestFocus(); Unit }
        panel.visibility == View.VISIBLE -> panelUp?.invoke() ?: closePanel()
        pages.open -> pages.back()
        filmPage.visibility == View.VISIBLE -> closeFilm()
        settingRows.any { it.first.hasFocus() } -> { settingGroup?.requestFocus(); Unit }
        allApps.visibility == View.VISIBLE -> if (searchField != null && allAppCards.any { it.view.hasFocus() }) toKeys() else closeAllApps()
        watchBox.hasFocus() -> { cards[selected].view.requestFocus(); Unit }
        AutoHome.on(this) -> { } // this is home: there is nothing to go back to
        else -> finish()
    }

    // ---------- Layout ----------

    /** Fixed destination for one arrow key, instead of Android's "nearest view" guess. */
    internal fun View.onKey(code: Int, go: () -> Unit) {
        val previous = keyRules.getOrPut(this) { HashMap() }
        previous[code] = go
        setOnKeyListener { v, k, e ->
            val rule = keyRules[v]?.get(k)
            if (rule != null && e.action == KeyEvent.ACTION_DOWN) rule()
            rule != null
        }
    }

    private val outfit by lazy { resources.getFont(R.font.outfit) }
    /** The font in each weight, made once: a TV takes about 11 ms for it, and a page has dozens of texts. */
    private val weights = HashMap<Int, android.graphics.Typeface>()
    internal fun outfit(weight: Int) = weights.getOrPut(weight) { android.graphics.Paint().apply { typeface = outfit; fontVariationSettings = "'wght' $weight" }.typeface }
    /** Prepares letterings away from the screen: the first use of a weight takes longer than a frame. */
    internal fun prepare(vararg all: Int) { all.filter { it !in weights }.forEach { w -> quiet.execute { val t = android.graphics.Paint().apply { typeface = outfit; fontVariationSettings = "'wght' $w" }.typeface; main.post { if (w !in weights) weights[w] = t } } } }

    /** weight: 100 (thin) to 900 (black). */
    internal fun text(size: Float, color: Int = INK, weight: Int = 400) = TextView(this).apply {
        textSize = Look.size(size); setTextColor(color); typeface = outfit(weight); fontFeatureSettings = "'liga' 0"; includeFontPadding = false
    }

    // ---------- What all pages are made of ----------

    /** The size of a large title, so that long ones fit too. */
    internal fun titleSize(name: String) = if (name.length <= 16) 42f else if (name.length <= 28) 32f else 24f

    /** Facts in small glass pills, one beside the other. */
    internal inner class Chips : LinearLayout(this@MainActivity) {
        private var shown: List<String> = emptyList()
        fun show(facts: List<String>) {
            if (facts == shown) return
            shown = facts
            // Runs on every press of an arrow: the labels that are there already are used again.
            if (childCount > facts.size) removeViews(facts.size, childCount - facts.size)
            facts.forEachIndexed { i, name -> (getChildAt(i) as? TextView)?.let { it.text = name } ?: addView(text(14f, tone(238, 255, 255, 255), 500).apply {
                text = name; maxLines = 1; setPadding(dp(13), dp(6), dp(13), dp(6)); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(tone(168, 58, 61, 70)) }
            }, LayoutParams(-2, -2).apply { if (i > 0) leftMargin = dp(7) }) }
        }
    }

    /** A sheet of dark (or bright) glass. solid: for text over anything that may lie behind it. */
    internal fun glassCard(radius: Int, solid: Boolean = false) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat(); setStroke(dp(1), tone(48, 255, 255, 255))
        setColor(if (Look.light) Color.argb(if (solid) 252 else 170, 250, 251, 253) else Color.argb(if (solid) 252 else 150, 22, 25, 32))
    }

    /** Colours of a glass button or tile, and of what is written on it: bright when it is chosen. */
    internal fun GradientDrawable.glass(chosen: Boolean, lit: Boolean = false) { setColor(if (chosen) INK else tone(if (lit) 74 else 34, 255, 255, 255)); setStroke(dp(1), tone(if (chosen) 0 else if (lit) 92 else 38, 255, 255, 255)) }

    private fun buildHome(): View {
        val page = FrameLayout(this)
        heroBack = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        heroFront = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        liveBox = FrameLayout(this).apply { visibility = View.GONE }
        page.addView(liveBox, FrameLayout.LayoutParams(-1, -1))
        page.addView(heroBack, FrameLayout.LayoutParams(-1, -1))
        page.addView(heroFront, FrameLayout.LayoutParams(-1, -1))
        drift = Drift(this, listOf(heroBack, heroFront))
        page.addView(drift, FrameLayout.LayoutParams(-1, -1))
        motion = Motion(this, heroFront); page.addView(motion, FrameLayout.LayoutParams(-1, -1))
        fun shade(o: GradientDrawable.Orientation, vararg alphas: Int) = View(this).apply { background = GradientDrawable(o, alphas.map { tone(it, 7, 8, 11) }.toIntArray()) }
        liveShade = FrameLayout(this).apply {
            visibility = View.GONE
            addView(shade(GradientDrawable.Orientation.LEFT_RIGHT, 225, 150, 45, 40, 95), FrameLayout.LayoutParams(-1, -1))
            addView(shade(GradientDrawable.Orientation.BOTTOM_TOP, 250, 215, 95, 0), FrameLayout.LayoutParams(-1, dp(300), Gravity.BOTTOM))
        }
        page.addView(liveShade, FrameLayout.LayoutParams(-1, -1))

        // Top line
        greeting = text(18f, tone(205, 255, 255, 255))
        clock = ClockView(this)
        dateLine = text(14f, tone(215, 255, 255, 255)).apply { gravity = Gravity.END; setLineSpacing(dp(4).toFloat(), 1f) }
        val time = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.END; isFocusable = true; isClickable = true; contentDescription = tr("Weather for the next days")
            setPadding(dp(18), dp(4), dp(18), dp(12))
            val bg = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.TRANSPARENT) }
            background = bg
            setOnFocusChangeListener { _, f -> bg.setColor(if (f) tone(40, 255, 255, 255) else Color.TRANSPARENT); bg.setStroke(dp(2), if (f) INK else Color.TRANSPARENT) }
            setOnClickListener { openForecast() }
            onKey(KeyEvent.KEYCODE_DPAD_LEFT) { (heroButton() ?: homeButton).requestFocus() }
            onKey(KeyEvent.KEYCODE_DPAD_DOWN) { (if (matchStrip.visibility == View.VISIBLE) matchStrip else heroButton() ?: cards[selected].view).requestFocus() }
            onKey(KeyEvent.KEYCODE_DPAD_UP) { }
            onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { }
        }
        clockBox = time
        time.addView(clock, LinearLayout.LayoutParams(-2, -2))
        time.addView(dateLine, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) })
        vpnSign = buildVpnSign()
        time.addView(vpnSign, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        page.addView(greeting, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { leftMargin = dp(104); topMargin = dp(44) })
        page.addView(time, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { rightMargin = dp(48 - 18); topMargin = dp(30 - 4) })

        // Hero text
        title = text(48f, weight = 600).apply { letterSpacing = -.025f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(430) }
        subtitle = Chips()
        fun pill(click: () -> Unit, left: () -> View, right: () -> View) = text(14f, weight = 500).apply {
            isFocusable = true; isClickable = true
            setPadding(dp(24), dp(11), dp(24), dp(11))
            val bg = GradientDrawable().apply { cornerRadius = dp(24).toFloat() }
            background = bg
            fun paint(f: Boolean) {
                bg.glass(f)
                setTextColor(if (f) tone(16, 17, 22) else INK)
            }
            paint(false)
            setOnClickListener { click() }
            onKey(KeyEvent.KEYCODE_DPAD_LEFT) { left().requestFocus() }
            onKey(KeyEvent.KEYCODE_DPAD_DOWN) { cards[selected].view.requestFocus() }
            onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { right().requestFocus() }
            onKey(KeyEvent.KEYCODE_DPAD_UP) { clockBox.requestFocus() }
            setOnFocusChangeListener { v, f ->
                paint(f); v.animate().scaleX(if (f) 1.06f else 1f).scaleY(if (f) 1.06f else 1f).setDuration(140)
            }
        }
        fun beyond() = if (matchStrip.visibility == View.VISIBLE) matchStrip else clockBox
        installButton = pill({ open(selected) }, { homeButton }, { beyond() }).apply { text = tr("Install"); visibility = View.INVISIBLE }
        liveButton = pill({ if (liveId == null) startLive() else { liveHeld = true; stopLive() } }, { homeButton }, { moreButton }).apply { text = LIVE; visibility = View.GONE }
        moreButton = pill({ if (showsGame()) pages.match(game!!) { moreButton } else tiles[selected].let { t -> if (t.isConsole) pages.console(t) { moreButton.takeIf { it.visibility == View.VISIBLE } } } },
            { if (liveButton.visibility == View.VISIBLE) liveButton else homeButton }, { beyond() }).apply { visibility = View.GONE }
        // The padding is room for the button, which grows when it is chosen.
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; setPadding(dp(12), 0, dp(12), dp(12)) }
        texts.addView(subtitle, LinearLayout.LayoutParams(-2, dp(if (Look.large) 34 else 29)))
        texts.addView(title, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) })
        texts.addView(LinearLayout(this).apply {
            clipChildren = false; clipToPadding = false
            addView(installButton); addView(liveButton); addView(moreButton, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(20) })
        page.addView(texts, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { leftMargin = dp(104 - 12); topMargin = dp(134) })

        // Apps
        hint = text(14f, tone(190, 255, 255, 255), 500).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(400) }; tell(rowName())
        line = tileLine()
        halo = Artwork.halo(dp(CARD_W) / 2, dp(CARD_H) / 2, dp(HALO) / 2, dp(16) / 2f)
        fillRow()
        row = scroller(line)
        appsBox = rowBox(hint, row)
        page.addView(appsBox, FrameLayout.LayoutParams(-1, dp(210), Gravity.BOTTOM))

        watchBox = buildWatch().apply { alpha = 0f; translationY = dp(70).toFloat(); visibility = View.INVISIBLE }
        page.addView(watchBox, FrameLayout.LayoutParams(-1, -1))
        peek = text(14f, tone(165, 255, 255, 255), 500).apply { text = "$WATCH_LABEL  ▾"; visibility = View.GONE }
        page.addView(peek, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(104); bottomMargin = dp(13) })
        matchStrip = buildMatchStrip()
        page.addView(matchStrip, FrameLayout.LayoutParams(-2, dp(38), Gravity.BOTTOM or Gravity.END).apply { rightMargin = dp(48); bottomMargin = dp(162) })
        heroTexts = listOf(greeting, texts, dateLine, vpnSign, matchStrip)
        page.addView(buildRail(listOf(greeting, texts, hint, watchHead, peek)), FrameLayout.LayoutParams(dp(RAIL), -1))
        return page
    }

    private fun tileLine() = LinearLayout(this).apply { clipChildren = false; clipToPadding = false; setPadding(dp(36), dp(40), dp(60), dp(46)) }

    private fun scroller(content: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(dp(34)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false
        clipChildren = true; addView(content) // tiles must not slide over the left menu
    }

    private fun rowBox(label: View, tiles: View) = FrameLayout(this).apply {
        addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(104); bottomMargin = dp(172) })
        addView(tiles, FrameLayout.LayoutParams(-1, dp(CARD_H + 86), Gravity.BOTTOM).apply { leftMargin = dp(68) })
    }

    // ---------- Left menu: quiet icons, opens with labels when reached ----------

    private fun buildRail(covered: List<View>): View {
        val curtain = View(this).apply {
            alpha = 0f
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(tone(255, 7, 8, 11), tone(250, 7, 8, 11), tone(225, 7, 8, 11), tone(80, 7, 8, 11), tone(0, 7, 8, 11))).apply { setDither(true) }
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(32), 0, dp(26)) }
        rail = list
        railSync = {
            val now = list.hasFocus()
            curtain.animate().alpha(if (now) 1f else 0f).setDuration(200)
            covered.forEach { it.animate().alpha(if (now || (watching >= 0 && it in heroTexts)) 0f else 1f).setDuration(160) }
            // The tiles step aside, so that none is half hidden behind the menu.
            for (v in listOf(row, watchRow, dockRow)) v.animate().translationX(if (now) dp(ASIDE).toFloat() else 0f).setDuration(220).setInterpolator(DecelerateInterpolator())
            unfoldPorts(portsOpen())
            (railTop + railEnd).forEach { it.labels.animate().alpha(if (now) 1f else 0f).translationX(if (now) 0f else -dp(10).toFloat()).setDuration(200) }
        }
        homeButton = RailItem(R.drawable.ic_home, "Home", active = true) { cards[selected].view.requestFocus() }
        railTop = listOf(homeButton,
            RailItem(R.drawable.ic_search, tr("Search")) { openSearch() },
            RailItem(R.drawable.ic_apps, tr("All apps")) { openAllApps() },
            RailItem(R.drawable.ic_input, tr("HDMI inputs")) { enterPorts() }.also { hdmiItem = it })
        hdmiItem.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { if (portBox.childCount > 0) enterPorts() else cards[selected].view.requestFocus() }
        railEnd = RailItem(R.drawable.ic_settings, tr("Settings")) { openQuick() }
        fun size() = LinearLayout.LayoutParams(dp(212), dp(42)).apply { bottomMargin = dp(6) }
        railTop.forEach { list.addView(it, size()) }
        // The ports unfold here, below their menu entry and lined up with its name.
        portBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; alpha = 0f }
        list.addView(portBox, LinearLayout.LayoutParams(dp(212 - 28), 0).apply { leftMargin = dp(28) })
        list.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        list.addView(railEnd, size())
        fillPorts()
        return FrameLayout(this).apply { addView(curtain, FrameLayout.LayoutParams(dp(270), -1)); addView(list, FrameLayout.LayoutParams(-1, -1))
        }
    }

    private fun portsOpen() = hdmiItem.hasFocus() || portBox.hasFocus()

    private fun unfoldPorts(open: Boolean) {
        val to = if (open) portBox.childCount * dp(PORT_H) else 0
        if (to == portBoxTarget) return
        portBoxTarget = to
        portBox.animate().alpha(if (open) 1f else 0f).setDuration(if (open) 240 else 120)
        ValueAnimator.ofInt(portBox.layoutParams.height, to).apply {
            duration = 200; interpolator = DecelerateInterpolator()
            addUpdateListener { if (portBoxTarget == to) { portBox.layoutParams.height = it.animatedValue as Int; portBox.requestLayout() } }
            start()
        }
    }

    /** Goes to the port that is on, else to the first. */
    private fun enterPorts() {
        if (portBox.childCount == 0) return say(tr("No HDMI input found"))
        portBox.getChildAt(ports().indexOfFirst { it.connected == true }.coerceAtLeast(0)).requestFocus()
    }

    /** False on a box, which has no inputs: then nothing speaks of them. */
    internal val hasPorts get() = inputRows.ifEmpty { readInputs() }.any { it.port.contains("HDMI", true) }
    /** What is on an input, as far as it is known. */
    private fun portName(r: InputRow) = givenName(r) ?: consoleOn(r)?.name ?: ownName(r) ?: r.title.takeIf { it != r.port } ?: if (prefs.getString("port:" + r.port, null) == Inputs.ELSE) tr("Something else") else null
    internal fun setupPorts(from: () -> View?) = allPorts().map { r -> Setup.Choice(r.port, if (r.connected == true) tr("On") else "", { portName(r) ?: tr("Choose") }) { choosePort(r, from) } }

    private fun allPorts() = inputRows.filter { it.port.contains("HDMI", true) }

    /** The ports worth showing: something is on there, or it is known what is plugged in. All of them if that leaves none. */
    private fun ports() = allPorts().let { all -> if (prefs.getBoolean("all_ports", false)) all else
        all.filter { it.connected == true || consoleOn(it) != null || ownName(it) != null || givenName(it) != null || it.title != it.port }.ifEmpty { all } }

    /** The menu from top to bottom, with the ports while they are unfolded. */
    private fun railItems(): List<View> = railTop.filter { it.visibility == View.VISIBLE } + (if (portsOpen()) (0 until portBox.childCount).map(portBox::getChildAt) else emptyList()) + railEnd

    /** One menu line: icon (with a green dot when something is on), then name and detail once the menu is open. */
    private inner class RailItem(icon: Int, name: String, detail: String? = null, on: Boolean = false, active: Boolean = false, inPorts: Boolean = false, action: () -> Unit) : LinearLayout(this@MainActivity) {
        val labels = LinearLayout(context).apply { orientation = VERTICAL; if (!inPorts) { alpha = 0f; translationX = -dp(10).toFloat() } }
        private val dot = View(context).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(48, 209, 88)) } }
        fun showDot(on: Boolean) { dot.visibility = if (on) View.VISIBLE else View.GONE }
        init {
            val image = ImageView(context).apply { setImageResource(icon); scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(dp(11), dp(10), dp(11), dp(10)) }
            showDot(on)
            val title = text(if (inPorts) 14f else 16f, weight = 500).apply { text = name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            val small = text(12f).apply { text = detail; visibility = if (detail == null) View.GONE else View.VISIBLE }
            labels.addView(title); labels.addView(small, LayoutParams(-2, -2).apply { topMargin = dp(2) })
            val bg = GradientDrawable().apply { cornerRadius = dp(14).toFloat() }
            fun paint(f: Boolean) {
                bg.setColor(if (f) INK else Color.TRANSPARENT)
                val ink = if (f) tone(16, 17, 22) else INK
                image.setColorFilter(ink); image.imageAlpha = if (f || active || on) 255 else 130
                title.setTextColor(if (f) ink else tone(225, 255, 255, 255))
                small.setTextColor(if (f) tone(80, 83, 92) else tone(165, 255, 255, 255))
            }
            paint(false)
            gravity = Gravity.CENTER_VERTICAL; background = bg; isFocusable = true; isClickable = true
            contentDescription = listOfNotNull(name, detail).joinToString(", ")
            if (inPorts) addView(FrameLayout(context).apply { addView(dot, FrameLayout.LayoutParams(dp(7), dp(7), Gravity.CENTER)) }, LayoutParams(dp(22), -1))
            else addView(FrameLayout(context).apply {
                addView(image, FrameLayout.LayoutParams(-1, -1))
                addView(dot, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.TOP or Gravity.END).apply { topMargin = dp(8); rightMargin = dp(6) })
            }, LayoutParams(dp(44), dp(42)))
            addView(labels, LayoutParams(0, -2, 1f).apply { leftMargin = dp(if (inPorts) 0 else 6); rightMargin = dp(8) })
            setOnFocusChangeListener { _, f -> paint(f); main.post(railSync) }
            setOnClickListener { action() }
            // Up and Down never leave the menu, whatever lies next to it on the page. Up from the top goes to the bottom.
            onKey(KeyEvent.KEYCODE_DPAD_UP) { railItems().let { it[(it.indexOf(this) - 1 + it.size) % it.size].requestFocus() } }
            onKey(KeyEvent.KEYCODE_DPAD_DOWN) { railItems().let { it[minOf(it.indexOf(this) + 1, it.lastIndex)].requestFocus() } }
            onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { cards[selected].view.requestFocus() }
            if (inPorts) onKey(KeyEvent.KEYCODE_DPAD_LEFT) { hdmiItem.requestFocus() }
        }
    }

    /** The HDMI ports in the menu, and the green dot on its menu entry. */
    private fun fillPorts() {
        val focused = (0 until portBox.childCount).firstOrNull { portBox.getChildAt(it).hasFocus() }
        (0 until portBox.childCount).forEach { keyRules.remove(portBox.getChildAt(it)) }
        portBox.removeAllViews()
        if (!hasPorts && hdmiItem.hasFocus()) homeButton.requestFocus()
        hdmiItem.visibility = if (hasPorts) View.VISIBLE else View.GONE
        hdmiItem.showDot(ports().any { it.connected == true })
        ports().forEachIndexed { i, r ->
            val console = consoleOn(r)
            val name = givenName(r) ?: console?.name ?: ownName(r) ?: r.title
            val detail = listOfNotNull(r.port.takeIf { it != name }, if (r.connected == true) tr("On") else null).joinToString("  ·  ")
            val item = RailItem(if (console != null) R.drawable.ic_gamepad else R.drawable.ic_hdmi, name, detail.ifEmpty { null }, on = r.connected == true, inPorts = true) { openInput(r.id) }
            item.setOnLongClickListener { namedPort = i; choosePort(r); true }
            portBox.addView(item, LinearLayout.LayoutParams(-1, dp(PORT_H)))
        }
        if (focused != null) (portBox.getChildAt(minOf(focused, portBox.childCount - 1)) ?: hdmiItem).requestFocus()
        railSync()
    }

    // ---------- Cards ----------

    private fun names(key: String) = prefs.getStringSet(key, emptySet())!!
    private val ownTiles = HashMap<String, Tile>()

    /** Tile of an app that was added on the TV, in the colour of its icon. */
    internal fun ownTile(pkg: String): Tile? = try {
        val info = packageManager.getApplicationInfo(pkg, 0)
        ownTiles.getOrPut(pkg) {
            val colour = Artwork.mainColour(packageManager.getApplicationIcon(info))
            Tile(packageManager.getApplicationLabel(info).toString(), "App", Scene.OWN, colour, Artwork.mix(colour, Color.rgb(16, 18, 24), .66f), packages = listOf(pkg))
        }.let(::worn)
    } catch (e: Exception) { null } // no longer installed

    private val wornTiles = HashMap<String, Tile>()
    /** The app as somebody dressed it on this TV. Always the same object, as long as nothing else is chosen. */
    private fun worn(t: Tile): Tile {
        val s = prefs.getString("look:" + t.packages.first(), null) ?: return t
        // What is there now counts: a picture can be missing after a restore and come back when it is chosen again.
        val d = Dress.of(s).only { OwnPicture.there(this, it) }
        return wornTiles.getOrPut(t.packages.first() + d.text()) { t.dressed(d) }
    }
    private fun undressed(t: Tile) = APPS.firstOrNull { it.same(t) } ?: ownTiles[t.packages.first()] ?: t

    /** The style of the background of one app. Somebody who chose football sees the drawing until the wall is there. */
    internal fun styleOf(t: Tile, all: Pictures = Artwork.pictures) = t.dress.style(t.scene, all, all == Pictures.FILMS && t.dress.scene != null && Wall.of(t)?.let { Walls.there(this, it, country()) } == true)

    internal fun orderedApps(): List<Tile> {
        val order = prefs.getString("order", "")!!.split("|")
        val all = APPS.filter { it.name !in names("removed") }.map(::worn) + names("added").sorted().mapNotNull(::ownTile)
        val mine = all.sortedBy { t -> order.indexOf(t.name).let { if (it < 0) all.size + 99 else it } }
        return if (game == null) mine else mine.sortedBy { it.name != matchApp } // in front while there is a match
    }

    /** Puts an app on the home screen or takes it off. False if it was the last one. */
    private fun setOnHome(t: Tile, yes: Boolean, silent: Boolean = false, tell: Boolean = true): Boolean {
        if (!yes && orderedApps().size <= 1) { say(tr("At least one app has to stay on Home")); return false }
        val builtIn = APPS.any(t::same)
        val key = if (builtIn) "removed" else "added"
        val id = if (builtIn) t.name else t.packages.first()
        prefs.edit().putStringSet(key, if (yes != builtIn) names(key) + id else names(key) - id).apply()
        if (silent) return true
        rebuildTiles()
        if (tell) say(if (yes) tr("%s is on Home", t.name) else tr("%s is no longer on Home", t.name))
        return true
    }

    private fun rebuildTiles() {
        val current = tiles.getOrNull(selected)
        val at = selected
        tiles.clear(); tiles.addAll(activeConsoles().map { it.first } + orderedApps())
        fillRow()
        tiles.forEach(::paintArt); loadWalls()
        select(tiles.indexOf(current).let { if (it >= 0) it else at.coerceIn(0, tiles.lastIndex) }, animate = false)
        showTile(selected)
    }

    internal fun drawing(tile: Tile, k: Float = 1f, style: Pictures = Artwork.pictures): Bitmap = ownPage(tile, k) ?: when (val s = styleOf(tile, style)) {
        Pictures.LIGHT -> Artwork.light(tile.accent, k)
        Pictures.LOGO -> markOf(tile)?.let { Artwork.logo(tile.accent, it, k) } ?: Artwork.light(tile.accent, k)
        Pictures.FILMS -> Wall.of(tile)?.let { Walls.read(this, it, country()) }?.let { Artwork.wall(it, k) } ?: Artwork.light(tile.accent, k)
        else -> Artwork.draw(tile, k, s)
    }

    private fun ownPage(t: Tile, k: Float): Bitmap? = if (t.scene != Scene.PHOTO) null else OwnPicture.read(this, t.dress.page)?.let { b ->
        // A logo without a ground stands in the light of the app.
        if (b.hasAlpha() && IntArray(b.width * b.height).let { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); Cut.filled(it) } < .97f) Artwork.logo(t.accent, Dark.trimmed(b), k) else Artwork.photo(b, k)
    }
    /** The background as it lies on the page, with the shade that its style needs for the lettering. */
    internal fun backdropOf(big: Bitmap, t: Tile, style: Pictures, sharp: Float = 1f) = if (t.scene == Scene.PHOTO) Artwork.backdrop(big, photo = true, sharp = sharp) else
        Artwork.backdrop(big, sharp = sharp, turn = !Artwork.hasLight(t, style), corner = !Artwork.ownCorner(style))

    /** The logo of an app, else its icon in the largest size it has. Null when it is not on this TV. */
    private fun markOf(t: Tile): Bitmap? = try {
        val id = resources.getIdentifier(t.logo.ifEmpty { "none" }, "drawable", packageName)
        if (id != 0) Dark.recolour(BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false }), if (Look.light) Dark::ink else Dark::lettering)
        else t.packages.firstNotNullOfOrNull { p -> try { packageManager.getApplicationInfo(p, 0) } catch (e: Exception) { null } }?.let { app ->
            val icon = packageManager.getResourcesForApplication(app).getDrawableForDensity(app.icon, 640, null) ?: packageManager.getApplicationIcon(app)
            // Without the square it lies on; a picture that cannot be taken apart gets round corners.
            Icon.of(icon, if (icon is android.graphics.drawable.AdaptiveIconDrawable) 640 else icon.intrinsicWidth.coerceIn(160, 640)).let { if (it.whole) Artwork.rounded(it.front) else TileFront.seen(it.front, Artwork.base) }.let { b ->
                // Small ones grow a little, else they would be lost on the page.
                val k = 330f / maxOf(b.width, b.height); if (k <= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
            }
        }
    } catch (e: Exception) { null }

    private var wallsAsked = 0L
    private val wallsBusy = HashSet<Wall>()
    /** Makes the walls that are missing or old. They take the place of the light when they are ready. */
    private fun loadWalls() {
        if (Artwork.pictures != Pictures.FILMS || lookups.isShutdown) return
        wallsAsked = SystemClock.elapsedRealtime(); val land = country(); val games = matches
        // The flags need no internet, then the one that is looked at. Those of matches wait until the matches are known.
        val all = tiles.withIndex().sortedBy { it.index != selected }.mapNotNull { (_, t) -> Wall.of(t)?.let { t to it } }.filter { (_, w) -> (Where.hasKey || !w.needsKey) && (w != Wall.BADGES || matchesKnown) && wallsBusy.add(w) }.sortedBy { it.second != Wall.FLAGS }
        if (all.isNotEmpty()) lookups.execute { for ((t, w) in all) {
            val new = !isDestroyed && !Walls.fresh(this, w, land) && Walls.make(this, w, land, games)
            main.post { wallsBusy -= w; if (new && !isDestroyed) { (tiles.filter { Wall.of(it) == w } + t).distinct().forEach { paintArt(it, again = true) }; wallMade?.invoke() } }
        } }
    }

    /** Told each time a wall is ready, while a preview is open. */
    internal var wallMade: (() -> Unit)? = null
    /** Blocking. */
    internal fun hasWall(t: Tile) = Wall.of(t)?.let { Walls.fresh(this, it, country()) } != false
    /** For the preview, before anybody has chosen the walls. */
    internal fun makeWall(t: Tile) {
        val w = Wall.of(t) ?: return; val land = country(); val games = matches
        if (lookups.isShutdown || (w.needsKey && !Where.hasKey) || !wallsBusy.add(w)) return
        lookups.execute { val new = !isDestroyed && Walls.make(this, w, land, games); main.post { wallsBusy -= w; if (new && !isDestroyed) { if (Artwork.pictures == Pictures.FILMS) paintArt(t, again = true); wallMade?.invoke() } } }
    }
    /** The background of an app, as it is on the page now. */
    internal fun artOf(t: Tile) = art[t.name]
    /** What stands on the home screen, as it is chosen now. */
    internal fun homeTiles() = activeConsoles().map { it.first } + orderedApps()
    internal fun chooseClock(f: ClockFace) { ClockFace.choose(this, f); updateClock() }
    internal fun choosePictures(p: Pictures) { if (p != Artwork.pictures) { Pictures.choose(prefs, p); Artwork.pictures = p; repaint() } }

    /** The last few backgrounds at the full size of the page. All of them would take too much of the TV's memory. */
    private val sharpArt = android.util.LruCache<String, Bitmap>(4)
    private var sharpening = false

    /** Once a background has stood still for a moment, its finer version takes its place. */
    private val sharpen = object : Runnable { override fun run() {
        val tile = tiles.getOrNull(selected) ?: return
        val name = if (showsGame()) gameArt else tile.name; val rough = art[name] ?: return
        if (watching >= 0 || shownPicture() !== rough || quiet.isShutdown) return
        if (sharpening) { main.postDelayed(this, 200); return }
        val match = game.takeIf { name == gameArt }
        sharpening = true
        quiet.execute {
            val big = if (match != null) gamePicture(match, Artwork.SHARP) else drawing(tile, Artwork.SHARP)
            val fine = if (match != null) Artwork.backdrop(big, photo = Look.light, sharp = Artwork.SHARP, turn = false) else backdropOf(big, tile, styleOf(tile), Artwork.SHARP); big.recycle()
            main.post {
                sharpening = false
                if (!isDestroyed && art[name] === rough) { sharpArt.put(name, fine); if (shownPicture() === rough) heroFront.setImageBitmap(fine) }
            }
        }
    } }
    private val replanDrift = Runnable { if (!isDestroyed) planDrift() }

    /** Moves the background when that is wanted. Behind other pages it stands still by itself, as nothing is drawn there. */
    private fun planDrift() {
        drift.accent = if (watching >= 0 || showsGame()) null else tiles.getOrNull(selected)?.accent
        val wanted = !liveSeen && prefs.getBoolean("animated", false)
        // The three quiet styles have a movement of their own.
        val own = tiles.getOrNull(selected)?.let { Artwork.ownCorner(styleOf(it)) } == true && watching < 0 && !showsGame()
        drift.running = front && wanted && !own
        main.removeCallbacks(raise)
        if (!wanted || !own) motion.leave(500)
        else if (motion.key == sceneKey()) motion.running = front
        else if (front) main.postDelayed(raise, 900)
    }
    private fun sceneKey() = tiles.getOrNull(selected)?.let { "${it.name} ${it.dress.text()} ${styleOf(it)}" }

    /** Once somebody has stayed on an app for a moment, its picture begins to move. */
    private val raise: Runnable = Runnable {
        val tile = tiles.getOrNull(selected); val key = sceneKey(); val under = shownPicture()
        if (tile == null || isDestroyed || quiet.isShutdown) return@Runnable
        quiet.execute {
            val scene = try { sceneOf(tile) } catch (e: Exception) { null } ?: return@execute
            main.post {
                val fits = !isDestroyed && front && !liveSeen && watching < 0 && !showsGame() && key == sceneKey() && motion.key != key && prefs.getBoolean("animated", false) && (shownPicture() === under || shownPicture() === sharpArt.get(tile.name))
                if (fits) { motion.enter(scene, key!!); motion.filter(heroFront.colorFilter) } else scene.free()
            }
        }
    }
    private fun sceneOf(tile: Tile): Moving {
        val style = styleOf(tile); fun shade(s: Pictures) = Artwork.shade(s)
        if (style == Pictures.LOGO) markOf(tile)?.let { return MovingLogo(Artwork.Logo(tile.accent, it), shade(style)) }
        if (style == Pictures.FILMS) Wall.of(tile)?.let { Walls.reel(this, it, country()) }?.let { (reel, grid) -> return MovingWall(reel, grid, shade(style)) }
        return MovingLight(tile.accent, shade(Pictures.LIGHT))
    }

    /** With the moving background a new wall rises softly into its place. */
    private val settle = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
        duration = 1000; interpolator = android.view.animation.DecelerateInterpolator(2.2f)
        addUpdateListener { settled(it.animatedValue as Float) }
    }
    private fun settled(f: Float) { heroFront.scaleX = 1 + .05f * f; heroFront.scaleY = 1 + .05f * f; heroFront.translationY = heroFront.height * .025f * f }
    private fun shownPicture() = (heroFront.drawable as? BitmapDrawable)?.bitmap

    private val painting = HashSet<String>()
    private val paintOnceMore = HashSet<String>()

    /** After another style was chosen: new pictures take the place of the old ones, and nothing else on the page changes. */
    private fun repaint() {
        val shown = (tiles + myConsoles() + programs.mapNotNull(::tileOf)).distinct()
        art.keys.retainAll(shown.map { it.name }.toSet() + gameArt)
        shown.forEach { paintArt(it, again = true) }; loadWalls()
    }

    /** Only what is shown somewhere gets a background: the tiles, and the apps of the titles to continue. */
    internal fun paintArt(tile: Tile) = paintArt(tile, again = false)
    private fun paintArt(tile: Tile, again: Boolean) {
        if (painter.isShutdown || tile.name in art && !again) return
        if (!painting.add(tile.name)) { if (again) paintOnceMore += tile.name; return }
        painter.execute {
            val big = drawing(tile)
            val style = styleOf(tile); val back = backdropOf(big, tile, style)
            val still = Bitmap.createScaledBitmap(Bitmap.createBitmap(big, 400, 25, 800, 450), 400, 225, true)
            big.recycle()
            main.post {
                painting -= tile.name; sharpArt.remove(tile.name); art[tile.name] = back; stills[tile.name] = still
                val i = tiles.indexOf(tile)
                if (watching < 0 && i >= 0 && i == selected) showHero(i, animate = false)
                programs.forEachIndexed { n, p -> if (tileOf(p) === tile) bindProgram(n) }
                if (paintOnceMore.remove(tile.name)) paintArt(tiles.firstOrNull(tile::same) ?: tile, again = true) // as it is dressed now
            }
        }
    }

    private fun fillRow() {
        cards.forEach { keyRules.remove(it.view) }
        cards.clear(); line.removeAllViews()
        tiles.indices.forEach { i -> line.addView(card(i), LinearLayout.LayoutParams(dp(CARD_W), dp(CARD_H)).apply { rightMargin = dp(18) }) }
    }

    private fun card(i: Int): View {
        val c = newCard(click = { open(i) }) { v -> if (cards.getOrNull(i)?.view === v) { leaveWatch(); select(i, animate = true); showTile(i) } }
        c.view.setOnLongClickListener { tileMenu(tiles[i]); true }
        c.view.staysIn(tiles.size, i) { cards[it].view }
        c.view.onKey(KeyEvent.KEYCODE_DPAD_UP) { (heroButton() ?: if (matchStrip.visibility == View.VISIBLE) matchStrip else clockBox).requestFocus() }
        c.view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { programCards.firstOrNull()?.view?.requestFocus() }
        cards.add(c)
        // At the start the logos of the tiles out of sight wait until the page is there: preparing one takes a while.
        if (front || i < 6) bind(i) else { c.view.contentDescription = tiles[i].name; main.postDelayed({ if (cards.getOrNull(i) === c && i < tiles.size) bind(i) }, 200L + 40 * i) }
        return c.cell
    }

    /** The two rows lie on top of each other, so Left and Right name their neighbour. Left of the first is the menu. */
    private fun View.staysIn(size: Int, i: Int, at: (Int) -> View) {
        onKey(KeyEvent.KEYCODE_DPAD_LEFT) { (if (i > 0) at(i - 1) else homeButton).requestFocus() }
        onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { if (i < size - 1) at(i + 1).requestFocus() }
    }

    /** An empty tile that grows and glows when it is reached. */
    private fun newCard(w: Int = CARD_W, h: Int = CARD_H, halo: Int = HALO, click: () -> Unit, reached: (View) -> Unit): Card {
        val radius = dp(16).toFloat()
        val face = GradientDrawable().apply { cornerRadius = radius }
        val logo = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val word = text(28f, Color.WHITE, 700).apply { gravity = Gravity.CENTER; letterSpacing = -.02f; maxLines = 1 }
        val frame = GradientDrawable().apply { cornerRadius = radius }
        val glow = ImageView(this).apply { setImageBitmap(this@MainActivity.halo); scaleType = ImageView.ScaleType.FIT_XY; alpha = 0f }
        val cell = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        val view = FrameLayout(this).apply {
            isFocusable = true; isClickable = true; background = face; foreground = frame
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, radius)
            }
            clipToOutline = true
            addView(logo, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            addView(word, FrameLayout.LayoutParams(-1, -1))
            setOnClickListener { click() }
        }
        val c = Card(view, cell, logo, word, frame, face, glow)
        view.setOnFocusChangeListener { v, f ->
            outline(c, f)
            val s = if (f) 1.1f else 1f
            for (x in listOf(v, glow)) x.animate().scaleX(s).scaleY(s).alpha(if (x === glow && !f) 0f else 1f).setDuration(200).setInterpolator(DecelerateInterpolator())
            cell.translationZ = if (f) 1f else 0f
            if (f) reached(v)
        }
        cell.addView(glow, FrameLayout.LayoutParams(dp(w + 2 * halo), dp(h + 2 * halo), Gravity.TOP or Gravity.START).apply { leftMargin = -dp(halo); topMargin = -dp(halo) })
        cell.addView(view, FrameLayout.LayoutParams(-1, -1))
        return c
    }

    private fun showTile(i: Int) = row.post { cards.getOrNull(i)?.let { row.smoothScrollTo(maxOf(0, it.cell.left - dp(232)), 0) } }

    private fun outline(c: Card, focused: Boolean) = when {
        focused && moving -> c.frame.setStroke(dp(4), INK)
        focused -> c.frame.setStroke(dp(2), tone(235, 255, 255, 255))
        else -> c.frame.setStroke(dp(1), tone(28, 255, 255, 255))
    }

    private val darkPictures = HashMap<Any, Drawable>()
    /** Tiles made from the icon or the name of an app. */
    private val fronts = java.util.concurrent.ConcurrentHashMap<String, TileFront.Made>()
    private val tileFront = TileFront(::outfit)
    private fun darkTiles() = !Look.light && prefs.getBoolean("dark_tiles", true)
    private fun goesDark(t: Tile) = darkTiles() && Dark.white(t.face)
    private fun faceOf(t: Tile) = if (goesDark(t) || (darkTiles() && Dark.black(t.face))) Dark.FACE else t.face
    private val logoIds = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** 0 when this copy of the app was built without the logo. */
    private fun logoId(t: Tile) = if (t.logo.isEmpty()) 0 else logoIds.getOrPut(t.logo) { resources.getIdentifier(t.logo, "drawable", packageName) }
    private fun logoOf(t: Tile): Drawable = if (!goesDark(t)) getDrawable(logoId(t))!! else darkPictures.getOrPut(t.logo) {
        BitmapDrawable(resources, Dark.recolour(BitmapFactory.decodeResource(resources, logoId(t), BitmapFactory.Options().apply { inScaled = false }), Dark::lettering))
    }
    /** An app's own banner; darkened if it is a logo on white. */
    private fun bannerOf(pkg: String, banner: Drawable): Drawable = if (!darkTiles()) banner else synchronized(darkPictures) { darkPictures.getOrPut(pkg) {
        val b = Dark.picture(banner)
        if (Dark.hasWhiteEdge(b)) BitmapDrawable(resources, Dark.onWhite(b)) else banner
    } }

    /** Fills tile i: the original logo, else the app's own banner, else its icon, else its name. */
    private fun bind(i: Int) {
        val c = cards[i]; val t = tiles[i]
        c.view.contentDescription = t.name
        val f = readyFace(t, wait = false) ?: run {
            // Taking an icon apart takes a while: the page does not wait for it.
            val first = c.logo.drawable == null; if (first) c.face.setColor(faceOf(t))
            c.glow.setColorFilter(Artwork.mix(t.accent, Color.WHITE, .12f)); outline(c, c.view.hasFocus())
            if (!worker.isShutdown) worker.execute { faceOn(t); main.post { if (!isDestroyed && cards.getOrNull(i) === c && tiles.getOrNull(i) === t) { bind(i); if (first) { c.logo.alpha = 0f; c.logo.animate().alpha(1f).setDuration(180) } } } }
            return
        }
        c.face.setColor(f.colour); c.glow.setColorFilter(Artwork.mix(t.accent, Color.WHITE, .12f))
        c.logo.setImageDrawable(f.picture)
        c.logo.scaleType = if (f.crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        c.logo.setPadding(dp(f.x), dp(f.y), dp(f.x), dp(f.y))
        c.word.text = f.word; c.word.textSize = Look.size(wordSize(f.word))
        c.word.setTextColor(Cut.readable(t.ink, f.colour))
        outline(c, c.view.hasFocus())
    }

    /** Long names keep some air at both sides, also on the larger tile that is selected. */
    internal fun wordSize(word: String) = if (word.length > 11) 22f else if (word.length > 9) 25f else 28f
    /** x, y: the room around the picture. */
    internal class Face(val colour: Int, val picture: Drawable?, val crop: Boolean, val x: Int, val y: Int, val word: String)
    internal fun faceOn(t: Tile): Face = readyFace(t, wait = true)!!
    /** Null when it has to be made first and nobody wants to wait for that. */
    private fun readyFace(t: Tile, wait: Boolean): Face? {
        val look = t.dress.front; val wanted = t.dress.shade?.colour ?: 0
        if (look == Front.AUTO && logoId(t) != 0) return Face(faceOf(t), logoOf(t), false, 24, 20, "")
        val app = installed(t)?.component
        val banner = if (look != Front.AUTO) null else app?.let { a -> try { (packageManager.getActivityBanner(a) ?: packageManager.getApplicationBanner(a.packageName))?.let { bannerOf(a.packageName, it) } } catch (e: Exception) { null } }
        if (banner != null) return Face(faceOf(t), banner, true, 0, 0, "")
        val plain = if (wanted != 0) wanted else faceOf(t)
        if (app == null && look != Front.NAME && look != Front.OWN) return Face(plain, null, false, 0, 0, t.name)
        val key = "${t.packages.first()} ${t.dress.text()}"
        val made = fronts[key] ?: if (!wait) return null else try {
            if (look == Front.OWN) tileFront.own(OwnPicture.read(this, t.dress.tile)!!, wanted, faceOf(t), darkTiles()) else if (look == Front.NAME) tileFront.name(t.name, t.ink, plain) else Icon.of(packageManager.getApplicationIcon(app!!.packageName), 216).let { i ->
                if (look == Front.ICON_NAME) tileFront.iconAndName(i, t.name, wanted, faceOf(t), darkTiles()) else tileFront.icon(i, wanted, faceOf(t), darkTiles()) }
        } catch (e: Exception) { return Face(plain, null, false, 0, 0, t.name) }.also { if (fronts.size > 40) fronts.clear(); fronts[key] = it }
        return Face(made.colour, BitmapDrawable(resources, made.picture), true, 0, 0, "")
    }

    // ---------- Hero ----------

    private fun select(i: Int, animate: Boolean) {
        val changed = i != selected
        selected = i
        clock.accent = tiles[i].accent
        if (watching >= 0) return
        writeTitle()
        updateState()
        planLive()
        if (changed || !animate) showHero(i, animate)
        if (changed && animate) slideTexts()
        if (game != null) showMatch() else placeStrip()
    }

    private fun writeTitle() {
        val s = if (showsGame()) result(game!!)?.let { "${it.home} – ${it.away}" } ?: game!!.teams else tiles[selected].name
        title.textSize = s.length.let { if (it <= 14) 48f else if (it <= 20 && !showsGame()) 40f else if (it <= 20) 38f else if (showsGame()) 30f else 32f }
        title.text = s
    }

    private fun slideTexts() {
        for (v in listOf(title, subtitle)) {
            v.animate().cancel(); v.alpha = 0f; v.translationX = dp(18).toFloat()
            v.animate().alpha(1f).translationX(0f).setDuration(260).setInterpolator(DecelerateInterpolator())
        }
    }

    private fun showHero(i: Int, animate: Boolean) = if (liveShows()) revealLive() else showArt(if (showsGame(i) && gameArt in art) gameArt else tiles[i].name, animate)

    /** Everything in black and white on a match day, except the badges. */
    private fun showArt(name: String, animate: Boolean) {
        val rough = art[name] ?: return; val fine = sharpArt.get(name)
        showPicture(fine ?: rough, animate, if (game != null && !name.startsWith("match ")) GREY else null)
        main.removeCallbacks(sharpen); if (fine == null) main.postDelayed(sharpen, 110)
    }

    private fun showPicture(next: Bitmap, animate: Boolean, filter: android.graphics.ColorFilter? = null) {
        val fromLive = liveSeen
        main.removeCallbacks(replanDrift); main.post(replanDrift)
        if (fromLive) { liveSeen = false; liveShade.animate().cancel(); liveShade.visibility = View.GONE }
        else if (shownPicture() === next) { heroFront.colorFilter = filter; motion.filter(filter); return }
        heroFront.animate().cancel(); if (settle.isStarted) { settle.cancel(); settled(0f) }
        val moved = motion.showing; motion.leave(if (animate) 450 else 0)
        heroBack.setImageDrawable(heroFront.drawable); heroBack.colorFilter = heroFront.colorFilter; heroFront.colorFilter = filter
        heroFront.setImageBitmap(next)
        // The old picture is only drawn while the new one fades in over it. One that moved fades out by itself.
        if (animate && !moved) {
            heroBack.visibility = if (fromLive) View.INVISIBLE else View.VISIBLE; heroFront.alpha = 0f
            heroFront.animate().alpha(1f).setDuration(450).withEndAction { heroBack.visibility = View.INVISIBLE }
        } else { heroFront.alpha = 1f; heroBack.visibility = View.INVISIBLE }
        if (animate && styleOf(tiles[selected]) == Pictures.FILMS && filter == null && watching < 0 && !showsGame() && prefs.getBoolean("animated", false)) settle.start()
    }

    private fun updateState() {
        if (watching >= 0) return showProgram()
        val t = tiles[selected]
        val ready = t.isConsole || installed(t) != null || demo?.contains("apps") == true
        subtitle.show(if (showsGame()) gameLine(game!!) else if (t.isConsole) listOfNotNull(consoleRow(t)?.let(::givenName), consoleRow(t)?.port)
            else listOf(if (ready && t.scene == Scene.SHIELD) (if (vpnOn) tr("VPN on") else tr("VPN off")) else if (ready) tr(t.subtitle) else tr("Not installed on this TV")))
        // OK on the tile opens an app. Without a button its place stays free, so that the title does not jump from tile to tile.
        val more = t.news || showsGame()
        val leaving = if (t.isConsole) installButton.hasFocus() else liveButton.hasFocus() || (ready && installButton.hasFocus()) || (!more && moreButton.hasFocus())
        if (leaving) cards[selected].view.requestFocus()
        installButton.visibility = if (t.isConsole || (ready && more)) View.GONE else if (ready) View.INVISIBLE else View.VISIBLE
        liveButton.visibility = if (t.isConsole) View.VISIBLE else View.GONE
        moreButton.visibility = if (more) View.VISIBLE else View.GONE; moreButton.text = if (t.isConsole) tr("What is new") else if (game?.event == true) tr("Details") else tr("The match")
        (moreButton.layoutParams as ViewGroup.MarginLayoutParams).leftMargin = if (t.isConsole || !ready) dp(10) else 0
        liveButton.text = if (liveId != null && consoleRow(t)?.id == liveId) tr("Stop") else LIVE
    }

    private fun updateClock() {
        val now = Date()
        val cal = Calendar.getInstance()
        val hour = if (demoHour >= 0) demoHour else cal.get(Calendar.HOUR_OF_DAY)
        evening.level = if (prefs.getBoolean("evening", true)) Evening.level(hour * 60 + cal.get(Calendar.MINUTE), prefs.getInt("evening_from", 20) * 60, prefs.getInt("evening_to", 7) * 60) else 0f
        val hello = when (hour) { in 5..12 -> tr("Good morning"); in 13..17 -> tr("Good afternoon"); else -> tr("Good evening") }
        val day = ClockFace.day(ClockFace.now, now)
        greeting.text = hello
        val off = SleepTimer.at(this)
        // An empty place would leave somebody guessing.
        val sky = weather?.text ?: if (weatherFailed && !online) tr("No internet") else null
        dateLine.text = (if (ClockFace.now == ClockFace.SMALL) listOf(listOfNotNull(day, sky).joinToString(" · ")) else listOf(day, sky)).plus(if (off > 0) tr("Turns off at %s", Clock.time(off)) else null).filterNotNull().joinToString("\n")
        clock.show(now); clockBox.contentDescription = "${Clock.time(now)}, ${dateLine.text}. ${tr("Weather for the next days")}"
        if (matches.isNotEmpty()) { syncGame(); showMatch(); announceStarts(); refreshScore() }
    }

    // ---------- Apps ----------

    internal fun installed(t: Tile): Intent? = t.packages.firstNotNullOfOrNull {
        packageManager.getLeanbackLaunchIntentForPackage(it) ?: packageManager.getLaunchIntentForPackage(it)
    }

    private fun refreshInstalled() {
        if (tiles.filter { !it.isConsole } != orderedApps()) { // an added app was uninstalled
            val inRow = cards[selected].view.hasFocus()
            rebuildTiles()
            if (inRow) cards[selected].view.requestFocus()
        }
        tiles.indices.forEach(::bind)
        updateState()
    }

    private fun open(i: Int) { open(tiles[i]) }

    internal fun open(t: Tile) {
        if (t.isConsole) { consoleRow(t)?.let { openInput(it.id) }; return }
        val app = installed(t)
        if (app != null) launch(app, tr("Cannot open %s", t.name))
        else launch(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${t.packages.first()}")), tr("Play Store not available"))
    }

    private fun launch(intent: Intent, error: String) = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { say(error) }

    /** A short message in the look of the app; from Android itself when another app is in front or one is on show already. */
    private fun say(s: String) {
        if (!front || cheers.isNotEmpty()) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); return }
        cheers.add {
            cheer.removeAllViews(); cheerButton = null; cheerSeen = false
            cheer.addView(ImageView(this).apply { setImageResource(R.drawable.ic_info); setColorFilter(INK) }, LinearLayout.LayoutParams(dp(22), dp(22)))
            cheer.addView(text(16f, weight = 500).apply { text = s; maxLines = 2; maxWidth = dp(620) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
            cheer.setPadding(dp(18), 0, dp(24), 0); cheer.contentDescription = s; dropCheer(4500)
        }
        cheers[0].invoke()
    }

    // ---------- Continua a guardare ----------

    override fun onRequestPermissionsResult(code: Int, names: Array<String>, results: IntArray) {
        if (code != 3) {
            settingRows.forEach { it.second() }; refreshPrograms()
            // After two times "no" Android does not ask any more; then only its own page helps.
            if (names.isNotEmpty() && !WatchNext.allowed(this) && !shouldShowRequestPermissionRationale(WatchNext.PERMISSION) && settingRows.isNotEmpty()) appInfo(packageName)
            return
        }
        val then = afterPhotos; afterPhotos = null
        if (OwnPhotos.allowed(this)) then?.invoke() else say(tr("Without the permission no photos can be shown"))
    }

    private fun refreshPrograms() {
        if (reader.isShutdown) return
        reader.execute {
            val gone = prefs.getStringSet("watch_hidden", emptySet())!!
            val found = if (!prefs.getBoolean("watch", true)) emptyList() else if (demo?.contains("watch") == true) WatchNext.DEMO.filterNot { WatchNext.hidden(it, gone) } else WatchNext.read(this, gone)
            main.post { if (found != programs && !isDestroyed) fillPrograms(found) }
        }
    }

    /** What the chosen title is, over a large picture of it; below, posters of which the chosen one is wide, and a dock with the apps. */
    private fun buildWatch(): FrameLayout {
        watchTitle = text(40f, weight = 600).apply { letterSpacing = -.02f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(600) }
        watchFacts = Chips()
        watchAbout = text(14f, tone(195, 255, 255, 255)).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(520); setLineSpacing(dp(3).toFloat(), 1f) }
        watchHead = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(14f, tone(190, 255, 255, 255), 500).apply { text = WATCH_LABEL })
            addView(watchFacts, LinearLayout.LayoutParams(-2, dp(29)).apply { topMargin = dp(12) })
            addView(watchTitle, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(9) })
            addView(watchAbout, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(9) })
        }
        watchLine = LinearLayout(this).apply { setPadding(dp(36), dp(6), dp(60), 0); clipChildren = false; clipToPadding = false }
        watchRow = scroller(watchLine)
        dock = LinearLayout(this).apply { setPadding(dp(14), dp(12), dp(4), dp(12)); clipChildren = false; clipToPadding = false }
        dockRow = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; clipToOutline = true
            background = glassCard(24)
            addView(dock)
        }
        return FrameLayout(this).apply {
            addView(watchHead, FrameLayout.LayoutParams(-2, -2).apply { leftMargin = dp(104); topMargin = dp(36) })
            addView(watchRow, FrameLayout.LayoutParams(-1, dp(POSTER_H + 40)).apply { leftMargin = dp(68); topMargin = dp(216) })
            addView(dockRow, FrameLayout.LayoutParams(-2, dp(80), Gravity.BOTTOM).apply { leftMargin = dp(104); rightMargin = dp(48); bottomMargin = dp(26) })
        }
    }

    /** One title: the picture of its app and wide while it is chosen, a tall poster without writing otherwise. */
    private inner class Poster(val p: Program, i: Int) : LinearLayout(this@MainActivity) {
        val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        private val cover = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        private val frame = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
        private val name = text(14f, tone(215, 255, 255, 255), 500).apply { text = p.title; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        private val bar = LinearLayout(context).apply {
            background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(Color.argb(95, 255, 255, 255)) }; clipToOutline = true
            addView(View(context).apply { setBackgroundColor(Color.WHITE) }, LayoutParams(0, -1, p.progress)); addView(View(context), LayoutParams(0, -1, 1f - p.progress))
            visibility = if (p.progress > 0f) View.VISIBLE else View.GONE
        }
        val view: FrameLayout = FrameLayout(context).apply {
            isFocusable = true; isClickable = true; foreground = frame; contentDescription = p.title
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(tone(30, 32, 40)) }; clipToOutline = true
            addView(picture, FrameLayout.LayoutParams(-1, -1))
            addView(cover, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(-1, dp(3), Gravity.BOTTOM).apply { setMargins(dp(12), 0, dp(12), dp(10)) })
            setOnClickListener { resume(i) }
            setOnLongClickListener { programMenu(p, i); true }
            setOnFocusChangeListener { v, f -> edge(f); if (f && programCards.getOrNull(i)?.view === v) enterWatch(i) }
        }
        private var wide = false
        private val pill = text(12f, weight = 600).apply { setPadding(dp(8), dp(3), dp(8), dp(3)); visibility = View.GONE }.also { view.addView(it, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { leftMargin = dp(8); topMargin = dp(8) }) }
        private var sign: String? = null

        /** White for an episode that is out, dark for the date of the next one. */
        fun mark(sign: String?) {
            this.sign = sign
            pill.visibility = if (sign == null) View.GONE else View.VISIBLE; writePill()
            val out = sign == Episodes.NEW
            pill.background = GradientDrawable().apply { cornerRadius = dp(11).toFloat(); setColor(if (out) Color.WHITE else Color.argb(205, 14, 15, 20)) }
            pill.setTextColor(if (out) Color.rgb(16, 17, 22) else Color.WHITE)
            view.contentDescription = listOfNotNull(p.title, sign).joinToString(", ")
        }

        /** A tall poster only has room for the short form. */
        private fun writePill() { pill.text = sign.orEmpty().let { if (wide) it else if (it == Episodes.NEW) tr("New") else it.removePrefix(Episodes.soon("")) } }

        fun cover(b: Bitmap) { cover.setImageBitmap(b); cover.alpha = if (wide) 0f else 1f }

        init {
            orientation = VERTICAL; edge(false)
            addView(view, LayoutParams(-1, dp(POSTER_H)))
            addView(name, LayoutParams(-1, -2).apply { topMargin = dp(8); leftMargin = dp(3) })
        }

        private fun edge(f: Boolean) = frame.setStroke(dp(if (f) 3 else 1), if (f) INK else tone(28, 255, 255, 255))

        fun open(yes: Boolean) {
            if (yes == wide) return
            wide = yes
            writePill()
            name.animate().alpha(if (yes) 0f else 1f).setDuration(160); cover.animate().alpha(if (yes) 0f else 1f).setDuration(260)
            ValueAnimator.ofInt(layoutParams.width, dp(if (yes) WIDE_W else POSTER_W)).apply {
                duration = 260; interpolator = DecelerateInterpolator()
                addUpdateListener { if (wide == yes) { layoutParams.width = it.animatedValue as Int; requestLayout() } }
                start()
            }
        }
    }

    /** Opened by holding OK on something in the row. */
    private fun programMenu(p: Program, i: Int) {
        fun here() = programCards.getOrNull(minOf(i, programCards.lastIndex))?.view ?: cards[selected].view
        fun hide(yes: Boolean) { prefs.edit().putStringSet("watch_hidden", WatchNext.hide(prefs.getStringSet("watch_hidden", emptySet())!!, p, yes)).apply(); refreshPrograms() }
        showPanel(p.title, p.detail(appName(p)).joinToString("   \u00B7   "), listOf(
            tr("Open") to { closePanel(); resume(i) },
            tr("Remove from this row") to { hide(true)
                showPanel(p.title, tr("It is no longer in this row. In the app nothing changes, and it comes back when you go on watching it."), listOf(tr("Undo") to { hide(false); closePanel() }, tr("Done") to { closePanel() }), slide = false) { here() } },
            tr("Cancel") to { closePanel() })) { here() }
    }

    private fun fillPrograms(found: List<Program>) {
        val hadFocus = watchBox.hasFocus()
        val at = watching
        if (hadFocus) cards[selected].view.requestFocus()
        programCards.forEach { keyRules.remove(it.view) }
        programs = found; programCards.clear(); watchLine.removeAllViews()
        found.mapNotNull(::tileOf).distinct().forEach(::paintArt)
        found.indices.forEach { i ->
            val c = Poster(found[i], i)
            c.view.staysIn(found.size, i) { programCards[it].view }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_UP) { cards[selected].view.requestFocus() }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { dock.getChildAt(0)?.requestFocus() }
            programCards.add(c)
            watchLine.addView(c, LinearLayout.LayoutParams(dp(POSTER_W), -2).apply { rightMargin = dp(18) })
            bindProgram(i)
            found[i].poster?.let { address -> if (!lookups.isShutdown) lookups.execute {
                val b = WatchNext.poster(this, address)
                main.post { if (b != null && programs === found) c.picture.setImageBitmap(b) }
            } }
            val p = found[i]
            if (!lookups.isShutdown) lookups.execute {
                val a = Films.art(this, p.title, p.season != null || p.episode != null)
                val tall = a?.poster?.let { WatchNext.poster(this, it, 300) }
                val broad = if (p.poster == null) a?.backdrop?.let { WatchNext.poster(this, it, 600) } else null
                main.post { if (!isDestroyed && programs === found) {
                    watchArt[p.title] = a
                    if (tall != null) c.cover(tall)
                    if (broad != null) c.picture.setImageBitmap(broad)
                    if (watching == i) showProgram()
                } }
                a?.backdrop?.let { WatchNext.save(this, it) }
            }
        }
        markEpisodes()
        programCards.firstOrNull()?.open(true)
        peek.visibility = if (found.isEmpty() || watching >= 0) View.GONE else View.VISIBLE
        if (hadFocus && found.isNotEmpty()) programCards[at.coerceIn(0, found.lastIndex)].view.requestFocus()
    }

    private fun markEpisodes() {
        val found = programs
        val wanted = prefs.getBoolean("episodes", true)
        found.forEachIndexed { i, p ->
            programCards[i].mark(if (wanted) Episodes.sign(p, null, System.currentTimeMillis()) else null)
            if (wanted && p.type != 2 && !quiet.isShutdown) quiet.execute {
                val now = System.currentTimeMillis()
                val a = if (demo?.contains("watch") == true) null else Episodes.of(this, p)
                val sign = Episodes.sign(p, a, now)
                main.post { if (programs === found && sign != null && !isDestroyed) programCards[i].mark(sign) }
            }
        }
    }

    /** The apps as small tiles below the posters, in the order of the home screen. */
    private fun fillDock() {
        (0 until dock.childCount).forEach { keyRules.remove(dock.getChildAt(it)) }
        dock.removeAllViews()
        val apps = orderedApps().filter { installed(it) != null || (demo != null && logoId(it) != 0) }
        apps.forEachIndexed { i, t ->
            val frame = GradientDrawable().apply { cornerRadius = dp(13).toFloat() }
            val v = FrameLayout(this).apply dock@{
                isFocusable = true; isClickable = true; foreground = frame; contentDescription = t.name; clipToOutline = true
                background = GradientDrawable().apply { cornerRadius = dp(13).toFloat(); setColor(faceOf(t)) }
                addView(ImageView(context).apply {
                    val f = faceOn(t); (this@dock.background as GradientDrawable).setColor(f.colour); setImageDrawable(f.picture)
                    if (f.crop) scaleType = ImageView.ScaleType.CENTER_CROP else { scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(dp(13), dp(10), dp(13), dp(10)) }
                }, FrameLayout.LayoutParams(-1, -1))
                setOnClickListener { open(t) }
                setOnFocusChangeListener { v, f ->
                    frame.setStroke(if (f) dp(2) else 0, INK)
                    v.animate().scaleX(if (f) 1.1f else 1f).scaleY(if (f) 1.1f else 1f).setDuration(160)
                    if (f) dockRow.smoothScrollTo(maxOf(0, v.left - dp(330)), 0)
                }
                staysIn(apps.size, i) { dock.getChildAt(it) }
                onKey(KeyEvent.KEYCODE_DPAD_UP) { programCards.getOrNull(watching)?.view?.requestFocus() }
                onKey(KeyEvent.KEYCODE_DPAD_DOWN) { }
            }
            dock.addView(v, LinearLayout.LayoutParams(dp(98), dp(56)).apply { rightMargin = dp(12) })
        }
        dockRow.visibility = if (apps.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun tileOf(p: Program) = APPS.firstOrNull { p.pkg in it.packages }?.let(::worn)

    private fun appName(p: Program) = tileOf(p)?.name
        ?: try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.pkg, 0)).toString() } catch (e: Exception) { "" }

    /** The app's background stands in until the poster has loaded. */
    private fun bindProgram(i: Int) {
        val c = programCards[i]
        val scene = tileOf(programs[i])?.let { stills[it.name] }
        if (scene != null && c.picture.drawable == null) c.picture.setImageBitmap(scene)
    }

    private fun enterWatch(i: Int) {
        val first = watching < 0
        watching = i
        if (first) { fillDock(); switchRows(true) }
        programCards.forEachIndexed { n, c -> c.open(n == i) }
        showProgram()
        // The title before the chosen one stays in view.
        watchRow.smoothScrollTo(maxOf(0, i - 1) * dp(POSTER_W + 18), 0)
        watchRow.postDelayed({ if (watching == i) watchRow.smoothScrollTo(maxOf(0, i - 1) * dp(POSTER_W + 18), 0) }, 280)
    }

    private fun leaveWatch() {
        if (watching < 0) return
        watching = -1
        switchRows(false)
        select(selected, animate = false)
        slideTexts()
    }

    private fun switchRows(watch: Boolean) {
        watchBox.visibility = View.VISIBLE
        appsBox.animate().alpha(if (watch) 0f else 1f).translationY(if (watch) -dp(70).toFloat() else 0f).setDuration(260).setInterpolator(DecelerateInterpolator()).withLayer()
        watchBox.animate().alpha(if (watch) 1f else 0f).translationY(if (watch) 0f else dp(70).toFloat()).setDuration(260).setInterpolator(DecelerateInterpolator()).withLayer()
        heroTexts.forEach { it.animate().alpha(if (watch) 0f else 1f).setDuration(200) }
        peek.visibility = if (watch || programs.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showProgram() {
        val p = programs.getOrNull(watching) ?: return
        watchTitle.textSize = titleSize(p.title)
        watchTitle.text = p.title; watchFacts.show(p.detail(appName(p)) + watchArt[p.title]?.kinds.orEmpty())
        watchAbout.text = watchArt[p.title]?.about.orEmpty()
        val ready = scenes.get(p.title)
        if (ready != null) { main.removeCallbacks(loadScene); showPicture(ready, animate = true); return prepareScenes() }
        // The app's colour stands in for the first one; after that the last picture stays until the next one is there.
        if (scenes.size() == 0 || shownPicture().let { it in art.values || it in sharpArt.snapshot().values }) showGlow(p)
        main.removeCallbacks(loadScene); main.postDelayed(loadScene, 90)
    }

    private fun showGlow(p: Program) {
        val glow = "glow " + (tileOf(p)?.name ?: "")
        art.getOrPut(glow) { Artwork.backdrop(Artwork.ambient(tileOf(p)?.accent ?: Color.rgb(90, 100, 130))) }
        showArt(glow, animate = true)
    }

    /** The large picture behind the chosen title: from TMDB, else the one the app shares. */
    private val loadScene = Runnable {
        val p = programs.getOrNull(watching) ?: return@Runnable
        // Still being looked up: this runs again when the answer is there.
        if (p.title !in watchArt) return@Runnable
        if (sceneOf(p) == null) return@Runnable showGlow(p)
        makeScene(p)
        prepareScenes()
    }

    private val making = HashSet<String>()
    private fun sceneOf(p: Program) = watchArt[p.title]?.backdrop ?: p.poster

    /** Shown when it is ready, if its title is then the chosen one. */
    private fun makeScene(p: Program) {
        val address = sceneOf(p) ?: return
        if (filmWork.isShutdown || scenes.get(p.title) != null || !making.add(p.title)) return
        filmWork.execute {
            val b = WatchNext.poster(this, address, 1920, toDraw = true)?.let { raw -> Artwork.backdrop(raw, photo = true, sharp = Artwork.SHARP).also { raw.recycle() } }
            main.post { making.remove(p.title); if (!isDestroyed) {
                if (b != null) scenes.put(p.title, b)
                if (programs.getOrNull(watching)?.title == p.title) { if (b != null) showPicture(b, animate = true) else showGlow(p) }
            } }
        }
    }

    /** The ones to the left and right of the chosen title, so that they are there before it is their turn. */
    private fun prepareScenes() { for (step in listOf(1, -1, 2)) programs.getOrNull(watching + step)?.takeIf { it.title in watchArt }?.let(::makeScene) }

    private fun resume(i: Int) {
        val p = programs.getOrNull(i) ?: return
        val go = WatchNext.intent(p) ?: packageManager.getLeanbackLaunchIntentForPackage(p.pkg)
        if (go == null) say(tr("Cannot open %s", appName(p))) else launch(go, tr("Cannot open %s", appName(p)))
    }

    // ---------- HDMI ----------

    private fun readInputs() = demo?.let { Inputs.rows(Inputs.demo(it)) } ?: Inputs.read(this)

    private fun consoleOn(r: InputRow) = Inputs.console(r, prefs.getString("port:" + r.port, null))
    /** What was chosen by hand for something that is not one of the known consoles; null when nothing was. */
    private fun ownName(r: InputRow) = prefs.getString("port:" + r.port, null)?.takeIf { it in Inputs.OTHERS }?.let(Inputs::other)
    /** Named by hand, whatever it is. */
    private fun givenName(r: InputRow) = prefs.getString("name:" + r.port, null)?.takeIf { it.isNotEmpty() }
    /** Those that somebody has here or reads about: only their pictures are kept, as each takes memory. */
    private fun myConsoles() = CONSOLES.filter { t -> readsAbout(t) || inputRows.any { consoleOn(it) === t } }
    /** The two that are sold now, and what is connected, unless somebody has chosen. */
    private fun readsAbout(t: Tile) = t.news && prefs.getBoolean("news:" + t.name, t.name == "PlayStation 5" || t.name == "Switch 2" || inputRows.any { consoleOn(it) === t })
    private fun activeConsoles() = inputRows.filter { it.connected == true }.mapNotNull { r -> consoleOn(r)?.let { it to r } }.distinctBy { it.first }
    internal fun consoleRow(t: Tile) = activeConsoles().firstOrNull { it.first === t }?.second

    private fun refreshInputs(force: Boolean = false) {
        val before = inputRows
        inputRows = readInputs()
        if (liveId != null && activeConsoles().none { it.second.id == liveId }) stopLive()
        if (moving || (before == inputRows && !force)) return
        updateConsoles()
        fillPorts()
        updateState()
    }

    /** Puts the consoles that are on in front of the apps. One that has just been switched on becomes the selected tile. */
    private fun updateConsoles() {
        val now = activeConsoles().map { it.first }
        val old = tiles.filter { it.isConsole }
        if (now == old) return
        val current = tiles[selected]
        val inRow = cards[selected].view.hasFocus() || (watchBox.hasFocus() && now.any { it !in old })
        tiles.clear(); tiles.addAll(now + orderedApps()); now.filter { it !in old }.forEach(::paintArt)
        val started = now.firstOrNull { it !in old }
        val target = tiles.indexOf(started ?: current).coerceAtLeast(0)
        fillRow()
        select(target, animate = false)
        if (inRow) cards[target].view.requestFocus()
        showTile(target)
    }

    private fun openInput(id: String) {
        if (!Inputs.open(this, id)) say(tr("Cannot open the input"))
    }

    /** Opened by holding OK on a port: which console is plugged in here? */
    private fun choosePort(r: InputRow, from: () -> View? = { portBox.getChildAt(namedPort) }) {
        val current = prefs.getString("port:" + r.port, "")!!; val found = Inputs.console(r, null)?.name
        val options = listOf("" to tr("Detected by itself") + (found?.let { ":  $it" } ?: "")) + CONSOLES.map { it.name to it.name } + Inputs.OTHERS.map { it to Inputs.other(it) } + (Inputs.ELSE to tr("Something else"))
        showPanel(r.port, tr("What is connected here?"), options.map { (value, name) ->
            (if (value == current) "$name   ✓" else name) to { prefs.edit().apply { if (value.isEmpty()) remove("port:" + r.port) else putString("port:" + r.port, value) }.apply(); closePanel(); refreshInputs(force = true) }
        }.toMutableList().apply { add(1, tr("Own name") + (givenName(r)?.let { ":  $it" } ?: "\u2026") to { nameInput(r, from) }) }, options.indexOfFirst { it.first == current }.let { if (it > 0) it + 1 else 0 }, back = from)
    }

    /** One line to type into, for the panels at the side. kind: flags of InputType. */
    private fun typingLine(prompt: String, kind: Int, action: Int, words: String = "") = EditText(this).apply {
        val ground = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(tone(34, 255, 255, 255)) }
        textSize = Look.size(18f); typeface = outfit(500); setTextColor(INK); setHintTextColor(tone(150, 255, 255, 255)); hint = prompt; setText(words); setSelection(length()); isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or kind; imeOptions = action
        background = ground; setPadding(dp(18), 0, dp(18), 0); minimumHeight = dp(54); minHeight = dp(54)
        setOnFocusChangeListener { _, f -> ground.setStroke(dp(2), if (f) INK else Color.TRANSPARENT) }
    }

    /** A name of one's own for an input, such as "Bedroom PC". What is connected stays as it was chosen. */
    private fun nameInput(r: InputRow, from: () -> View?) {
        val typing = keyboard(); val field = typingLine(tr("Name"), InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, EditorInfo.IME_ACTION_DONE, givenName(r).orEmpty()).apply { filters += android.text.InputFilter.LengthFilter(24) }
        fun use(name: String) {
            typing.hideSoftInputFromWindow(field.windowToken, 0)
            prefs.edit().apply { if (name.isEmpty()) remove("name:" + r.port) else putString("name:" + r.port, name) }.apply(); closePanel(); refreshInputs(force = true)
        }
        fun save() = use(field.text.toString().trim())
        field.setOnEditorActionListener { _, _, _ -> save(); true }
        field.setOnClickListener { typing.showSoftInput(field, 0) }
        showPanel(tr("Own name"), tr("How %s is called in the menu", r.port), listOfNotNull(tr("Save") to ::save, if (givenName(r) != null) tr("Remove the name") to { use("") } else null, tr("Cancel") to { closePanel() }), body = field, slide = false, back = from)
        field.requestFocus(); field.post { typing.showSoftInput(field, 0) }
    }

    /** Opened by holding OK on a tile of the home screen. */
    /** After an app was taken off the home screen: that it is gone, and the way back. */
    private fun removed(t: Tile, from: () -> View?, then: () -> Unit) = showPanel(t.name, tr("%s is no longer on Home", t.name), listOf(tr("Undo") to { closePanel(); setOnHome(t, true, tell = false); then() }, tr("Done") to { closePanel() }), start = 1, back = from)

    /** The heading above the apps. In the first week, until somebody has held OK once, it says what the remote can do here. */
    /** The line above the apps. Beside it there is room for a match. What does not fit into it, in larger lettering or another language, loses its last part, or gets a little smaller. */
    private fun tell(what: String) {
        hint.textSize = Look.size(14f); val room = dp(385)
        hint.text = if (hint.paint.measureText(what) <= room) what else what.substringBefore(DOT)
        hint.fit(room)
    }
    private fun rowName(): String {
        if (prefs.getBoolean("held", false)) return LABEL
        val now = System.currentTimeMillis(); val since = prefs.getLong("hint_since", 0L)
        if (since == 0L) prefs.edit().putLong("hint_since", now).apply() else if (now - since > 7 * 24 * 3_600_000L) return LABEL
        return tr("Hold OK on an app: move, change, remove") + DOT + "\u25C0 " + tr("Menu")
    }

    private fun tileMenu(t: Tile) {
        if (!prefs.getBoolean("held", false)) { prefs.edit().putBoolean("held", true).apply(); tell(rowName()) }
        if (t.isConsole) return say(tr("A console that is on always stays first"))
        val app = installed(t)
        showPanel(t.name, "", listOfNotNull(
            tr("Move") to { closePanel(); startMove() },
            tr("Change picture") to { dressApp(t, { cards[selected].view }) { closePanel() } },
            tr("Remove from Home") to { closePanel(); if (setOnHome(t, false, tell = false)) { cards[selected].view.requestFocus(); removed(t, { cards[selected].view }) { tiles.indexOfFirst { it.name == t.name }.let { i -> if (i >= 0) { select(i, animate = false); cards[i].view.requestFocus() } } } } },
            app?.let { tr("App info") to { closePanel(); appInfo(it.component!!.packageName) } },
        )) { cards[selected].view }
    }

    /** How one app looks: its tile, its colour and what lies behind it. The small TV shows each choice before it is made. */
    /** Makes the wall of a background that is only looked at, once somebody stays on it, so that the small TV shows what they would get. */
    private fun wallFor(t: Tile, then: () -> Unit) {
        val w = Wall.of(t); val land = country(); panelLook = t
        if (w == null || t.dress.scene == null || Artwork.pictures != Pictures.FILMS || (!Where.hasKey && w.needsKey) || (w == Wall.BADGES && !matchesKnown) || Walls.there(this, w, land)) return
        main.postDelayed({
            if (isDestroyed || lookups.isShutdown || panelLook !== t || !wallsBusy.add(w)) return@postDelayed
            val games = matches
            lookups.execute { val made = Walls.make(this, w, land, games); main.post { wallsBusy -= w; if (made && !isDestroyed) then() } }
        }, 500)
    }
    private var panelLook: Tile? = null

    private fun dressApp(t: Tile, from: () -> View?, at: Int = 0, done: () -> Unit) {
        val plain = undressed(t); val now = t.dress
        fun again(to: Dress, line: Int) = dressApp(wear(t, to), from, line, done)
        fun <T> choose(line: Int, name: String, about: List<String>, all: List<T>, chosen: T, label: (T) -> String, own: Boolean? = null, with: (T) -> Dress) {
            val preview = Preview(this, t); var seen: Tile? = null
            // One's own picture is the second line, so that nobody has to go through the whole list for it.
            val lines = all.map { x -> x to (label(x) + (if (x == chosen) "   \u2713" else "") to { again(with(x), line) }) }.toMutableList<Pair<T?, Pair<String, () -> Unit>>>()
            if (own != null) lines.add(1, null to (tr("My picture") + (if (own) "   \u2713" else "\u2026") to { ownPicture(t, line == 2, from, { choose(line, name, about, all, chosen, label, own, with) }) { d -> again(d, line) } }))
            fun mine(i: Int) = own != null && i == 1
            fun at(x: T) = all.indexOf(x).let { if (own != null && it >= 1) it + 1 else it }
            showPanel(name, "", lines.map { it.second }, start = if (own == true) 1 else maxOf(0, at(chosen)), about = about,
                beside = preview, reached = { i -> (if (mine(i)) t else plain.dressed(with(all[if (own != null && i > 1) i - 1 else i]))).let { seen = it; preview.wear(it); wallFor(it) { if (seen === it && preview.isAttachedToWindow) preview.wear(it) } } }, slide = false, back = from)
            all.forEach { x -> (x as? Shade)?.let { panelButtons[at(x)].setCompoundDrawables(null, null, Dot(it.colour, dp(22)).apply { setBounds(0, 0, dp(22), dp(22)) }, null) } }
            panelUp = { dressApp(t, from, line, done) }
        }
        val shades = listOf<Shade?>(null) + Shade.values(); val scenes = listOf<Scene?>(null) + Dress.SCENES
        showPanel(t.name, tr("Only for this app. All others stay as they are."), listOfNotNull(
            tr("Tile") + ":  " + now.front.title to { choose(0, tr("Tile"), emptyList(), Front.values().toList() - Front.OWN, now.front, { it.title }, now.front == Front.OWN) { now.with(it) } },
            tr("Colour") + ":  " + (now.shade?.title ?: tr("Automatic")) to { choose(1, tr("Colour"), shades.map { tr("For the light around the app, and for its tile when that shows the icon or the name.") }, shades, now.shade, { it?.title ?: tr("Automatic") }) { now.copy(shade = it) } },
            tr("Background") + ":  " + Dress.title(now.scene) to { choose(2, tr("Background"), emptyList(), scenes, now.scene, Dress::title, now.scene == Scene.PHOTO) { now.with(it) } },
            tr("Done") to done,
            if (now != Dress.NONE) tr("Set all to automatic") to { again(Dress.NONE, 0) } else null,
        ), start = at, beside = Preview(this, t), slide = false, back = from)
        panelUp = done
    }

    /** A picture from the TV or a USB stick for the tile, or for the page behind it. Going through the list shows each one on the small TV. */
    private fun ownPicture(t: Tile, page: Boolean, from: () -> View?, up: () -> Unit, use: (Dress) -> Unit) {
        val name = tr("My picture")
        fun leave() { tidyPictures(); up() }
        if (!OwnPhotos.allowed(this)) {
            showPanel(name, tr("The TV asks for permission to see the photos on it and on a USB stick. They are only shown here and never sent anywhere."), listOf(
                tr("Continue") to { afterPhotos = { ownPicture(t, page, from, up, use) }; requestPermissions(arrayOf(OwnPhotos.PERMISSION), 3) }, tr("Cancel") to up), slide = false, back = from)
            panelUp = up; return
        }
        showPanel(name, tr("One moment…"), listOf(tr("Cancel") to up), slide = false, back = from); panelUp = up
        val waiting = panel.getChildAt(0)
        fun pictures(some: List<OwnPicture.Found>, back: () -> Unit) {
            val preview = Preview(this, t); val plain = undressed(t); var at = -1
            // Made in the background, and shown if it is still the one that is looked at.
            fun make(i: Int, then: (Dress?) -> Unit) { if (!lookups.isShutdown) lookups.execute {
                if (i != at) return@execute
                val d = OwnPicture.keep(this, some[i], page)?.let { if (page) t.dress.copy(scene = Scene.PHOTO, page = it) else t.dress.copy(front = Front.OWN, tile = it) }
                d?.let { faceOn(plain.dressed(it)) }
                main.post { if (!isDestroyed && i == at && preview.isAttachedToWindow) then(d) }
            } }
            showPanel(name, tr("The app keeps a copy. You can take the USB stick out afterwards."), some.mapIndexed { i, f -> f.name.substringBeforeLast('.').ifEmpty { "${i + 1}" } to { make(i) { d -> if (d == null) say(tr("This picture cannot be read")) else use(d) } } },
                beside = preview, reached = { i -> at = i; make(i) { d -> preview.wear(if (d == null) t else plain.dressed(d)) } }, slide = false, back = from)
            panelButtons.forEach { it.maxLines = 1; it.ellipsize = TextUtils.TruncateAt.MIDDLE }
            panelUp = back
        }
        lookups.execute {
            val all = OwnPicture.all(this)
            main.post {
                if (isDestroyed || panel.getChildAt(0) !== waiting) return@post // closed in the meantime
                if (all.isEmpty()) { showPanel(name, tr("There are no photos on this TV yet. Copy some to a USB stick, plug it into the TV and come back here."), listOf(tr("Close") to up), slide = false, back = from); panelUp = up; return@post }
                val folders = all.groupBy { it.folder }.toList().take(30)
                fun choose(start: Int) {
                    if (folders.size == 1) return pictures(all.take(MOST), ::leave)
                    showPanel(name, tr("Choose a folder"), folders.mapIndexed { i, (n, l) -> n.ifEmpty { tr("All") } + "   \u00B7   ${l.size}" to { pictures(l.take(MOST)) { choose(i) } } }, start = start, slide = false, back = from); panelUp = ::leave
                }
                choose(0)
            }
        }
    }
    /** The copies that were only looked at go again. */
    private fun tidyPictures() {
        val used = prefs.all.filterKeys { it.startsWith("look:") }.values.flatMap { Dress.of(it as? String).let { d -> listOf(d.tile, d.page) } }.toSet()
        if (!lookups.isShutdown) lookups.execute { OwnPicture.tidy(this, used) }
    }

    /** Dresses an app and shows it that way at once. */
    private fun wear(t: Tile, d: Dress): Tile {
        prefs.edit().apply { if (d == Dress.NONE) remove("look:" + t.packages.first()) else putString("look:" + t.packages.first(), d.text()) }.apply()
        val new = worn(undressed(t)); val i = tiles.indexOfFirst(t::same)
        if (i >= 0) { tiles[i] = new; bind(i); if (i == selected) select(i, animate = false) }
        paintArt(new, again = true); loadWalls(); tidyPictures()
        return new
    }

    private fun appInfo(pkg: String) = launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")), tr("Info not available"))

    private var panelReturn: () -> View? = { null }
    /** Where Back leads from a panel that was opened from another one. Set after showPanel. */
    internal var panelUp: (() -> Unit)? = null
    /** The lines of the open panel, so that a tick can change without building it again. */
    internal var panelButtons: List<TextView> = emptyList()

    /** Puts a switch at the end of a line of a panel, or turns the one that is there. */
    internal fun panelSwitch(line: TextView, on: Boolean) {
        val mark = SwitchMark(on, dp(42), dp(24)).apply { setBounds(0, 0, dp(42), dp(24)); paint(line.hasFocus()) }
        line.maxLines = 2; line.compoundDrawablePadding = dp(14); line.setCompoundDrawables(null, null, mark, null)
        line.contentDescription = "${line.text}, ${if (on) tr("On") else tr("Off")}"
    }

    /** The blurred page behind the panels, and when the last one closed: one that follows at once still has the same page behind it. */
    private var frost: Bitmap? = null
    private var closedAt = 0L

    /** The ground of a panel. The page is photographed once, small, before the panel is there; nothing is blurred while it moves. */
    private fun frosted(wide: Int): Frost {
        val glass = Glass.now; val f = Frost(dp(26).toFloat(), dp(1).toFloat(), glass)
        if (glass == Glass.SOLID) return f
        val page = window.decorView; val w = page.width.toFloat()
        fun wear(b: Bitmap) = f.put(b, w - dp(18) - dp(wide), dp(18).toFloat(), w)
        frost?.takeIf { panelOpen || SystemClock.uptimeMillis() - closedAt < 400 }?.let { wear(it); f.clear(1f); return f }
        if (w <= 0 || !front) return f
        val b = Bitmap.createBitmap(Glass.W, Glass.H, Bitmap.Config.ARGB_8888)
        try {
            android.view.PixelCopy.request(window, b, { result ->
                if (result == android.view.PixelCopy.SUCCESS && !isDestroyed) {
                    Glass.blur(b); frost = b; wear(b)
                    ValueAnimator.ofFloat(0f, 1f).apply { duration = 140; addUpdateListener { f.clear(it.animatedValue as Float) }; start() }
                }
            }, main)
        } catch (e: IllegalArgumentException) { } // no page on screen yet: it stays solid
        return f
    }

    /** Side panel with a few choices; back is what gets the focus when it closes. */
    internal fun showPanel(name: String, line: String, options: List<Pair<String, () -> Unit>>, start: Int = 0, body: View? = null, slide: Boolean = true, wide: Int = 372, on: (Int) -> Boolean? = { null }, about: List<String> = emptyList(), beside: View? = null, reached: (Int) -> Unit = { }, back: () -> View?) {
        // The heading stays; what is below it scrolls when there is more than fits.
        // about: a sentence for each choice, shown for the one that is selected. Its place is as high as the longest, so that nothing jumps.
        val told = text(14f, tone(190, 255, 255, 255)).apply { text = line; if (line.isEmpty() && about.isEmpty()) visibility = View.GONE; if (about.isNotEmpty()) minLines = if (Look.large) 4 else 3 }
        val sheet = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = frosted(wide); clipToOutline = true; setPadding(0, dp(30), 0, 0) }
        sheet.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), 0, dp(24), dp(4))
            addView(text(28f, weight = 600).apply { text = name; maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            addView(told, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        })
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), 0, dp(24), dp(24)) }
        if (body != null) column.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        // Only something to read: its button stays in sight at the foot, and the arrows move the text.
        val reading = body != null && options.size == 1 && body.getFocusables(View.FOCUS_DOWN).isEmpty()
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), 0, dp(24), dp(24)) }
        val buttons = options.mapIndexed { i, (label, action) ->
            val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
            text(16f, weight = 500).apply {
                text = label
                gravity = Gravity.CENTER_VERTICAL; background = bg; isFocusable = true; isClickable = true; setPadding(dp(18), 0, dp(18), 0)
                fun paint(f: Boolean) { bg.glass(f); setTextColor(if (f) tone(16, 17, 22) else INK); (compoundDrawables[2] as? SwitchMark)?.paint(f) }
                on(i)?.let { panelSwitch(this, it) }
                paint(false)
                setOnFocusChangeListener { _, f -> paint(f); if (f) { about.getOrNull(i)?.let { told.text = it }; reached(i) } }
                setOnClickListener { action() }
                (if (reading) foot else column).addView(this, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(if (reading) 10 else if (i == 0) 16 else 9) })
            }
        }
        panelReturn = back; panelUp = null; panelButtons = buttons; quick = emptyList()
        panel.removeAllViews()
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(44)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; addView(column)
        }
        sheet.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f)); if (reading) sheet.addView(foot)
        panel.addView(sheet, FrameLayout.LayoutParams(dp(wide), -1, Gravity.END).apply { setMargins(0, dp(18), dp(18), dp(18)) })
        // beside: something to look at while choosing, in the middle of what the panel leaves free.
        panel.setBackgroundColor(Color.argb(if (beside != null) 215 else 150, 0, 0, 0))
        if (beside != null) { val free = 960 - wide - 18; val w = free - 72; panel.addView(beside, FrameLayout.LayoutParams(dp(w), dp(w * 9 / 16), Gravity.CENTER_VERTICAL).apply { leftMargin = dp(36) }) }
        for (v in listOf(home as ViewGroup, allApps, filmPage, pages.box, setup.box)) v.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        panel.visibility = View.VISIBLE
        buttons[start.coerceIn(buttons.indices)].requestFocus()
        // Opened further down a long list: with some of it above and below.
        if (start > 3) buttons[start.coerceIn(buttons.indices)].let { b -> scroll.post { scroll.scrollTo(0, maxOf(0, b.top - scroll.height / 2)) } }
        if (reading) {
            val more = text(12f, tone(170, 255, 255, 255)).apply { text = tr("Read on with \u25B2 \u25BC"); gravity = Gravity.CENTER; visibility = View.GONE }
            foot.addView(more, 0, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            scroll.post { if (column.height > scroll.height) more.visibility = View.VISIBLE }
            buttons[0].setOnKeyListener { _, k, e -> (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN).also { if (it && e.action == KeyEvent.ACTION_DOWN) scroll.smoothScrollBy(0, dp(if (k == KeyEvent.KEYCODE_DPAD_UP) -150 else 150)) } }
        }
        if (!slide) return
        sheet.translationX = dp(390).toFloat()
        sheet.animate().translationX(0f).setDuration(200).setInterpolator(DecelerateInterpolator())
    }

    internal fun closePanel() {
        if (panel.visibility != View.VISIBLE) return
        // Below a page of its own the home screen stays out of reach.
        for (v in if (setup.open) listOf(setup.box) else if (pages.open) listOf(pages.box, setup.box) else listOf(home as ViewGroup, allApps, filmPage, pages.box, setup.box)) v.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        (panelReturn() ?: cards[selected].view).requestFocus()
        panel.visibility = View.GONE; panel.removeAllViews(); quick = emptyList(); panelUp = null; panelButtons = emptyList(); closedAt = SystemClock.uptimeMillis()
        if (followed) { followed = false; followedWall = true; syncGame(); showMatch(); pages.changed(); refreshMatches() }
        settingRows.forEach { it.second() }; if (setup.open) setup.refresh()
    }

    // ---------- Sport ----------

    /** Everything of what is followed that comes next, is on, or has just ended. */
    internal var matches: List<Match> = emptyList()
    private var matchesKnown = false
    /** The app that goes in front on a match day. */
    internal val matchApp get() = game?.app?.ifEmpty { null } ?: usualApp
    internal val usualApp get() = prefs.getString("match_app", "DAZN")!!
    /** The latest scores, by the key of the match. */
    internal val scores = HashMap<String, Score>()
    internal fun over(m: Match) = m.over || scores[m.key]?.live == false

    /** Something that does not tell its state by itself is on or about to begin. */
    private fun closeBy(m: Match) = m.event && System.currentTimeMillis().let { it in m.start - 5 * 60_000 until m.end } && !m.over

    /** After something was chosen or switched. Loads once the panel is closed. */
    internal var followed = false
    private var followedWall = false

    internal val follows by lazy { Follows(this) }
    private fun followedNow() = Following.list(this).filter { it.on }.let { l -> if (l.isEmpty()) tr("Choose") else if (l.size == 1) l[0].name else "${l.size}" }

    private fun chooseMatchApp(from: () -> View?) {
        val apps = orderedApps().map { it.name }
        showPanel(tr("App for sport"), tr("In front on match days"), apps.map { a -> (if (a == usualApp) "$a   ✓" else a) to {
            prefs.edit().putString("match_app", a).apply(); game = null; syncGame(); showMatch(); closePanel()
        } }, start = maxOf(0, apps.indexOf(usualApp)), back = from)
    }

    internal fun refreshMatches() {
        if (worker.isShutdown) return
        matchesAsked = SystemClock.elapsedRealtime()
        worker.execute {
            val now = System.currentTimeMillis()
            // Only for trying it out: a match that is on, or a real one that is over.
            fun duel(ago: Int, home: String, away: String, h: String, a: String, league: String, path: String = "soccer/all", id: String = "") = Match(now - ago * 60_000L, true, home, away, h.filter(Char::isDigit), a.filter(Char::isDigit), league, id, path,
                homeLogo = if (h.any(Char::isLetter)) "https://a.espncdn.com/i/teamlogos/$h.png" else "", awayLogo = if (a.any(Char::isLetter)) "https://a.espncdn.com/i/teamlogos/$a.png" else "")
            val shown = demo.orEmpty(); val found = Fan.merge(listOfNotNull(
                if ("live" in shown) duel(63, "Bologna", "Juventus", "107", "111", "Serie A") else null,
                if ("matchday" in shown) duel(-192, "Bologna", "Juventus", "107", "111", "Serie A") else null,
                if ("final" in shown) duel(130, "Fiorentina", "Bologna", "109", "107", "Serie A", id = "401874836") else null,
                if ("nba" in shown) duel(40, "Lakers", "Celtics", "nba/500/lal", "nba/500/bos", "NBA", "basketball/nba") else null,
                if ("race" in shown) Match(now + (if ("soon" in shown) 1 else 95) * 60_000, true, "", "", "", "", "Formula 1 · " + tr("Race"), "race", "racing/f1", "Monaco Grand Prix") else null,
                if ("tennis" in shown) Match(now - 50 * 60_000, true, "", "", "", "", "Wimbledon · " + tr("Final"), "tennis", "tennis/atp", "J. Sinner – C. Alcaraz", live = true, note = "6-4  3-2") else null) + Fan.collect(this))
            val pics = Fan.first(found, now, ::over)?.let { it.key to listOf(Football.badge(it, true), Football.badge(it, false)) }
            main.post { if (!isDestroyed) {
                val fresh = Fan.news(matches, found)
                found.forEach { m -> m.score?.let { if (!it.live || m.key !in scores) scores[m.key] = it } }; scores.keys.retainAll(found.map { it.key }.toSet())
                matches = found; if (!matchesKnown || followedWall) { matchesKnown = true; followedWall = false; loadWalls() }; syncGame(); showMatch(pics); refreshScore(); pages.arrived(); remind()
                fresh.forEach { (m, what) -> if (what == Fan.Kindling.START) starts(m) else ends(m, null) }
            } }
        }
    }

    private fun buildMatchStrip() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; visibility = View.GONE
        setPadding(dp(14), 0, dp(16), 0)
        val bg = GradientDrawable().apply { cornerRadius = dp(19).toFloat() }
        background = bg
        val teams = text(14f, weight = 600); val day = text(14f)
        fun badge() = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        addView(badge(), LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(teams, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8); rightMargin = dp(8) })
        addView(badge(), LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(day, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
        fun paint(f: Boolean) {
            // Stays dark when chosen, as the badges are made for dark backgrounds.
            bg.setColor(if (f) tone(44, 47, 58) else tone(150, 22, 25, 32)); bg.setStroke(dp(if (f) 2 else 1), if (f) INK else tone(48, 255, 255, 255))
        }
        paint(false)
        setOnFocusChangeListener { _, f -> paint(f) }
        setOnClickListener { pages.sport { matchStrip } }
        onKey(KeyEvent.KEYCODE_DPAD_LEFT) { (heroButton() ?: cards[selected].view).requestFocus() }
        onKey(KeyEvent.KEYCODE_DPAD_UP) { clockBox.requestFocus() }
        onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { }
        onKey(KeyEvent.KEYCODE_DPAD_DOWN) { cards[selected].view.requestFocus() }
    }

    private var scoreAsked = false
    internal fun hidesScore() = prefs.getBoolean("hide_score", false)
    private var minute = 0L

    /** The minutes before the start at which there is a reminder, 0 for none. */
    private val remindAt get() = prefs.getInt("remind", 0)
    private fun remind() {
        val now = System.currentTimeMillis()
        for (m in Fan.soon(matches, now, remindAt, reminded)) {
            if (cheers.size >= 4) return
            reminded.add(m.key)
            val t = orderedApps().firstOrNull { it.name == m.app.ifEmpty { usualApp } }?.takeIf { installed(it) != null }
            cheer(Football.countdown(m, now).orEmpty().replaceFirstChar { it.titlecase(Lang.locale) }, m.teams, m.league, m, true, t)
        }
    }

    private fun announceStarts() {
        val now = System.currentTimeMillis()
        remind()
        if (minute > 0 && now - minute < 5 * 60_000) Fan.starting(matches, minute, now).forEach(::starts)
        minute = now
    }

    /** Once a minute while something is on (the clock calls this) and the home screen is open. */
    private fun refreshScore() {
        val now = System.currentTimeMillis()
        val on = matches.filter { !it.event && now in it.start until it.end && !over(it) }.sortedBy { !it.own }.take(6)
        if (on.isEmpty() || scoreAsked || worker.isShutdown) return
        scoreAsked = true
        worker.execute {
            val found = on.mapNotNull { m -> (if (m.id.isEmpty()) demoScore(m) else Football.score(m))?.let { m to it } }
            main.post { scoreAsked = false; if (found.isNotEmpty() && !isDestroyed) {
                for ((m, s) in found) {
                    val before = scores.put(m.key, s); if (!m.alert || before == null) continue
                    if (before.live && !s.live) ends(m, s)
                    else if (m.group.goals && !hidesScore() && prefs.getBoolean("goal_alert", true)) Football.scored(before, s)?.let { home -> cheer(tr("Goal!"), s.teams(m), s.state, m, home) }
                }
                syncGame(); showMatch(); if (showsGame()) { writeTitle(); updateState() }
            } }
        }
    }

    private var demoGoal = 0
    private fun demoScore(m: Match) = if (m.group == Group.BASKETBALL) Score(88, 84, tr("%s of %s", 3, 4) + "  4:12", true) else if (demo?.contains("live") != true) null
        else if (demo?.contains("goal") == true && demoGoal++ == 0) Score(1, 1, "62'", true) else Score(1, 2, "63'", true)

    private fun starts(m: Match) { if (prefs.getBoolean("start_alert", true)) cheer(tr("It starts"), m.teams, m.league, m, true) }
    private fun ends(m: Match, s: Score?) {
        if (prefs.getBoolean("end_alert", true)) cheer(tr("Finished"), if (hidesScore()) m.teams else s?.teams(m) ?: m.teams, if (hidesScore() || s != null) m.league else m.note.ifEmpty { m.league }, m, s == null || s.home >= s.away)
    }

    /** Not an animation with a delay: those take no time at all on a TV with animations turned off. */
    private val endCheer: Runnable = Runnable { if (cheerButton?.hasFocus() == true) waitCheer() else hideCheer() }
    private fun waitCheer() { main.postDelayed(endCheer, 5000) }
    /** The button of a reminder, whether it was visited, and where the focus came from. */
    private var cheerButton: View? = null
    private var cheerSeen = false
    private var cheerFrom: View? = null

    private fun leaveCheer() {
        val b = cheerButton ?: return
        val to = cheerFrom?.takeIf { it.isAttachedToWindow && it.isShown }; cheerFrom = null
        if (b.hasFocus() && to?.requestFocus() != true) cards[selected].view.requestFocus()
        b.isFocusable = false
    }

    /** Up goes to the button of a reminder, once; every arrow and Back lead away again. */
    private fun cheerKey(e: KeyEvent): Boolean {
        val b = cheerButton ?: return false
        if (cheer.visibility != View.VISIBLE || e.action != KeyEvent.ACTION_DOWN) return false
        if (b.hasFocus()) return (e.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT || e.keyCode == KeyEvent.KEYCODE_BACK).also { if (it) leaveCheer() }
        if (e.keyCode != KeyEvent.KEYCODE_DPAD_UP || e.repeatCount > 0 || cheerSeen || moving || panelOpen || setup.open) return false
        cheerFrom = currentFocus; cheerSeen = true; b.isFocusable = true
        return b.requestFocus()
    }

    private fun hideCheer() { cheerButton = null; cheer.animate().alpha(0f).translationY(-dp(70).toFloat()).setDuration(300).withEndAction { cheer.visibility = View.GONE; cheers.removeFirstOrNull(); cheers.firstOrNull()?.invoke() } }
    /** What is on show and what waits behind it. */
    private val cheers = ArrayList<() -> Unit>()

    /** A message for eight seconds on top of the page; several come one after the other. */
    private fun cheer(word: String, name: String, small: String, m: Match, home: Boolean, app: Tile? = null) {
        if (cheers.size >= 4) return
        cheers.add { showCheer(word, name, small, m, home, app) }
        if (cheers.size == 1) cheers[0].invoke()
    }

    private fun showCheer(word: String, name: String, small: String, m: Match, home: Boolean, app: Tile?) {
        cheer.removeAllViews(); cheerButton = null; cheerSeen = false
        val badge = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; if (m.event) { setImageResource(R.drawable.ic_flag); setColorFilter(INK) } }
        cheer.addView(badge, LinearLayout.LayoutParams(dp(if (m.event) 24 else 34), dp(34)))
        cheer.addView(text(18f, GREEN, 700).apply { text = word }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
        cheer.addView(text(18f, weight = 600).apply { text = name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(if (app == null) 430 else 330) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
        cheer.addView(text(14f, tone(180, 255, 255, 255)).apply { text = small; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(if (app == null) 230 else 130) }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
        if (!m.event && !lookups.isShutdown) lookups.execute { val b = Football.badge(m, home); main.post { badge.setImageBitmap(b) } }
        cheer.contentDescription = "$word $name"
        if (app != null) {
            // Never takes the focus by itself: somebody may be about to press OK on something else. Up leads to it.
            val b = filmButton("▲  " + tr("Open %s", app.name), small = true) { leaveCheer(); main.removeCallbacks(endCheer); endCheer.run(); open(app) }
            b.isFocusable = false; b.gravity = Gravity.CENTER; cheerButton = b
            cheer.addView(b, LinearLayout.LayoutParams(-2, dp(38)).apply { leftMargin = dp(16) })
        }
        cheer.setPadding(dp(16), 0, dp(if (app == null) 24 else 12), 0)
        dropCheer(if (app == null) 8000 else 20_000)
    }

    private fun dropCheer(time: Long) {
        cheer.animate().cancel(); cheer.visibility = View.VISIBLE; cheer.alpha = 0f; cheer.translationY = -dp(70).toFloat()
        cheer.animate().alpha(1f).translationY(0f).setDuration(380).setInterpolator(DecelerateInterpolator()).withEndAction(null)
        main.removeCallbacks(endCheer); main.postDelayed(endCheer, time)
    }

    private var stripShown = false

    /** The match whose badges are in the line above the apps. */
    private var stripFor = ""

    /** pics: badges that are already here, with the match they belong to. The line may be about another one. */
    internal fun showMatch(pics: Pair<String, List<Bitmap?>>? = null) {
        val now = System.currentTimeMillis()
        // While one thing is the big picture, the line tells what else is on today.
        val big = game?.key?.takeIf { showsGame() }
        val m = if (!prefs.getBoolean("matches", true)) null else if (big == null) Fan.first(matches, now, ::over)
            else Fan.first(matches.filter { it.key != big && !over(it) && (it.start <= now || isToday(it.start)) }, now, ::over)
        stripShown = m != null
        if (m == null) {
            if (matchStrip.hasFocus()) cards[selected].view.requestFocus()
            matchStrip.visibility = View.GONE
            return
        }
        val badges = listOf(matchStrip.getChildAt(0) as ImageView, matchStrip.getChildAt(2) as ImageView)
        if (pics?.first == m.key) { stripFor = m.key; badges.zip(pics.second).forEach { (v, b) -> v.setImageBitmap(b) } }
        else if (stripFor != m.key && !lookups.isShutdown) {
            stripFor = m.key; badges.forEach { it.setImageDrawable(null) }
            lookups.execute { val l = listOf(Football.badge(m, true), Football.badge(m, false)); main.post { if (!isDestroyed && stripFor == m.key) badges.zip(l).forEach { (v, b) -> v.setImageBitmap(b) } } }
        }
        badges.forEach { it.visibility = if (m.event) View.GONE else View.VISIBLE }
        val result = result(m); val teams = result?.teams(m) ?: m.teams; val more = Fan.more(matches.filter { it.key != big }, m, now, ::over)
        (matchStrip.getChildAt(1) as TextView).text = teams
        val live = result?.live ?: Fan.playing(m, now, ::over)
        val day = listOf(result?.state ?: if (live) tr("Live") else m.day(now), if (m.event && !hidesScore()) m.note else "").filter { it.isNotEmpty() }.joinToString("  ")
        (matchStrip.getChildAt(3) as TextView).apply { text = (if (live) "●  $day" else day) + if (more > 0) "    " + tr("+%s today", more) else ""; setTextColor(if (live) tone(92, 224, 132) else tone(200, 255, 255, 255)) }
        matchStrip.contentDescription = "$teams, $day"
        placeStrip()
    }

    private fun isToday(at: Long) = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now()

    private fun placeStrip() {
        val show = stripShown
        if (!show && matchStrip.hasFocus()) cards[selected].view.requestFocus()
        matchStrip.visibility = if (show) View.VISIBLE else View.GONE
    }

    // ---------- Live picture of a console ----------

    /*
     * Only on request: the TV goes dark for about a second whenever a console's picture starts or ends, because it changes to its
     * game mode and back. So the connection is kept while someone moves around the home screen, hidden behind the other pictures.
     */
    private var live: android.media.tv.TvView? = null
    private var liveId: String? = null
    private var liveReady = false
    /** The live picture is what is on show, rather than one of the drawn ones. */
    private var liveSeen = false
    private var lastKey = 0L
    private var front = false
    /** Ended by hand or without a picture: does not start by itself again until the home screen is opened anew. */
    private var liveHeld = false
    private val goLive = Runnable { if (wantsLive()) startLive() }
    private fun wantsLive() = front && !liveHeld && liveId == null && watching < 0 && allApps.visibility != View.VISIBLE && prefs.getBoolean("live_auto", false) && tiles.getOrNull(selected)?.isConsole == true

    /** Only with the setting: starts when someone stays on the console for a moment. */
    private fun planLive() { main.removeCallbacks(goLive); if (wantsLive()) main.postDelayed(goLive, 1500) }

    private fun liveShows() = liveReady && watching < 0 && tiles.getOrNull(selected)?.takeIf { it.isConsole }?.let { consoleRow(it)?.id } == liveId

    private fun revealLive() {
        if (liveSeen) return
        liveSeen = true; motion.leave(500)
        heroFront.animate().cancel(); heroBack.visibility = View.INVISIBLE; main.post(replanDrift)
        liveShade.animate().cancel(); liveShade.visibility = View.VISIBLE; liveShade.alpha = 0f; liveShade.animate().alpha(1f).setDuration(500).withLayer()
        heroFront.animate().alpha(0f).setDuration(500)
    }

    private fun startLive() {
        val id = tiles[selected].takeIf { it.isConsole }?.let { consoleRow(it)?.id } ?: return
        stopLive()
        liveId = id
        fun arrived() { if (liveId == id && !liveReady) { liveReady = true; if (liveShows()) revealLive() } }
        fun failed() { if (liveId == id) { liveHeld = true; stopLive(); say(tr("No picture from the console")) } }
        liveBox.removeAllViews(); liveBox.visibility = View.VISIBLE
        updateState()
        if (demo != null) { // the emulator has no inputs: a bright picture stands in
            liveBox.addView(View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(120, 200, 255), Color.rgb(250, 240, 200), Color.rgb(90, 170, 80))) }, FrameLayout.LayoutParams(-1, -1))
            return arrived()
        }
        try {
            live = android.media.tv.TvView(this).apply {
                setCallback(object : android.media.tv.TvView.TvInputCallback() {
                    override fun onVideoAvailable(i: String) = arrived()
                    override fun onConnectionFailed(i: String) = failed()
                    override fun onDisconnected(i: String) = failed()
                    override fun onVideoUnavailable(i: String, reason: Int) { if (liveReady) failed() }
                })
                setStreamVolume(0f)
                liveBox.addView(this, FrameLayout.LayoutParams(-1, -1))
                tune(id, android.media.tv.TvContract.buildChannelUriForPassthroughInput(id))
            }
        } catch (e: RuntimeException) { return failed() }
        main.postDelayed({ if (liveId == id && !liveReady) failed() }, 8000)
    }

    private fun stopLive() {
        if (liveId == null) return
        liveId = null; liveReady = false
        // The TV (seen on a TCL 75C89L) keeps the volume of the live picture for the whole input: without this the console stays silent until a restart.
        try { live?.setStreamVolume(1f) } catch (e: RuntimeException) { }
        try { live?.reset() } catch (e: RuntimeException) { }
        live = null
        if (liveSeen) showHero(selected, animate = false)
        liveBox.removeAllViews(); liveBox.visibility = View.GONE
        updateState()
    }

    // ---------- Match day ----------

    /** Today's match, null on other days or when switched off. */
    private var game: Match? = null
    private var touched = false
    private val gameArt get() = game?.let { if (it.event) "match ${it.group}" else "match ${it.homeId} ${it.awayId} ${it.path}" }.orEmpty()
    private fun showsGame(i: Int = selected) = game != null && watching < 0 && tiles.getOrNull(i)?.name == matchApp
    internal fun result(m: Match) = scores[m.key].takeIf { !hidesScore() }
    private fun gamePicture(m: Match, k: Float = 1f) = if (m.event) Artwork.bigDay(m.group, k) else Artwork.match(Football.badge(m, true, true), Football.badge(m, false, true), k)

    private fun gameLine(m: Match): List<String> {
        val now = System.currentTimeMillis(); val r = result(m)
        return if (r != null) listOf(if (r.live) "●  ${r.state}" else r.state, m.teams)
            else if (Fan.playing(m, now, ::over)) listOfNotNull("●  " + tr("Live"), m.league, m.note.takeIf { it.isNotEmpty() && !hidesScore() })
            else listOfNotNull(m.day(now), m.league, if (over(m)) m.note.takeIf { it.isNotEmpty() && !hidesScore() } else Football.countdown(m, now))
    }

    /** Called every minute, as the day begins and ends without anyone touching the TV. */
    private fun syncGame() {
        if (moving) return
        val m = if (prefs.getBoolean("matches", true) && prefs.getBoolean("match_day", true)) Fan.today(matches, System.currentTimeMillis(), over = ::over) else null
        if (m?.key == game?.key && m?.app == game?.app) { game = m; if (showsGame()) { writeTitle(); updateState() }; return }
        game = m
        if (m != null && gameArt !in art && !lookups.isShutdown) { val name = gameArt; lookups.execute {
            val picture = Artwork.backdrop(gamePicture(m), photo = Look.light)
            main.post { if (!isDestroyed) { art[name] = picture; if (showsGame()) showHero(selected, animate = true) } }
        } }
        val hadFocus = cards.any { it.view.hasFocus() }
        rebuildTiles()
        if (hadFocus) {
            val at = tiles.indexOfFirst { it.name == matchApp }
            cards[if (m != null && !touched && at >= 0) at else selected].view.requestFocus()
        }
        if (watching < 0) showHero(selected, animate = false)
    }

    // ---------- Forecast ----------

    private fun openForecast() {
        val today = java.time.LocalDate.now()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (d in weather?.days(today).orEmpty().take(6)) list.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(text(16f, weight = 500).apply { text = d.name(today); maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(text(14f, tone(122, 186, 255), 500).apply { text = if (d.rain >= 20 || d.rain > 0 && Weather.wet(d.code)) "${d.rain}%" else ""; gravity = Gravity.END }, LinearLayout.LayoutParams(dp(44), -2))
            addView(ImageView(context).apply { setImageDrawable(WeatherIcon.Picture(d.code)); contentDescription = Weather.describe(d.code) }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { leftMargin = dp(12); rightMargin = dp(8) })
            addView(text(16f, weight = 600).apply { text = "${Weather.degrees(d.max)}°"; gravity = Gravity.END }, LinearLayout.LayoutParams(dp(38), -2))
            addView(text(16f, tone(160, 255, 255, 255)).apply { text = "${Weather.degrees(d.min)}°"; gravity = Gravity.END }, LinearLayout.LayoutParams(dp(38), -2))
        }, LinearLayout.LayoutParams(-1, dp(40)))
        val now = weather
        showPanel(tr("Weather"), if (now == null) tr("The weather is not available right now.") else "${Weather.spot(this).name}   ·   ${now.text}", listOf(tr("Close") to { closePanel() }, tr("Another place") to { choosePlace { clockBox } }), body = list) { clockBox }
    }

    // ---------- Quick settings ----------

    /** Bring the tiles of the open quick settings up to date. */
    private var quick: List<() -> Unit> = emptyList()

    /** What is changed most often, beside the page one is on. Stays open behind the TV's own pages, so Back leads here. */
    private fun openQuick(at: Int = -1) {
        val refresh = ArrayList<() -> Unit>()
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tiles = ArrayList<View>()
        /** on: shown lit, for things that are switched on. */
        fun tile(icon: Int, name: String, state: () -> String, on: () -> Boolean = { false }, click: () -> Unit) {
            val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
            val image = ImageView(this).apply { setImageResource(icon) }
            val title = text(14f, weight = 600).apply { text = name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; fit(dp(136)) }
            val small = text(12f).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            val v = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; background = bg; setPadding(dp(13), 0, dp(8), 0)
                addView(image, LinearLayout.LayoutParams(dp(22), dp(22)))
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(small, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(11) })
                setOnClickListener { click() }
            }
            fun paint() {
                val f = v.hasFocus(); val ink = if (f) tone(16, 17, 22) else INK
                bg.glass(f, lit = on())
                image.setColorFilter(ink); title.setTextColor(ink); small.setTextColor(if (f) tone(84, 87, 96) else tone(200, 255, 255, 255))
                val lit = on(); small.text = if (lit) "\u25CF  ${state()}" else state(); v.contentDescription = "$name, ${state()}"
                if (lit) small.setTextColor(if (f == Look.light) Color.rgb(92, 224, 132) else Color.rgb(16, 128, 58))
            }
            paint(); refresh.add(::paint)
            v.setOnFocusChangeListener { _, _ -> paint() }
            if (tiles.size % 2 == 0) grid.addView(LinearLayout(this), LinearLayout.LayoutParams(-1, dp(64)).apply { if (tiles.isNotEmpty()) topMargin = dp(9) })
            (grid.getChildAt(grid.childCount - 1) as LinearLayout).addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (tiles.size % 2 == 1) leftMargin = dp(9) })
            tiles.add(v)
        }
        fun page(action: String) = launch(Intent(action), tr("Screen not available"))
        val audio = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        tile(if (byCable) R.drawable.ic_cable else R.drawable.ic_wifi, if (byCable) tr("Network") else "Wi-Fi", { networkState() }) { page(Settings.ACTION_WIFI_SETTINGS) }
        tile(R.drawable.ic_bluetooth, "Bluetooth", { tr("Pair a device") }) { page("com.google.android.intent.action.CONNECT_INPUT") }
        tile(R.drawable.ic_tv, tr("Picture"), { tr("Mode, brightness") }) { page(Settings.ACTION_DISPLAY_SETTINGS) }
        tile(R.drawable.ic_sound, "Audio", {
            val stream = android.media.AudioManager.STREAM_MUSIC
            if (audio.isVolumeFixed) tr("Output, effects") else if (audio.isStreamMute(stream)) tr("Muted") else tr("Volume %s", audio.getStreamVolume(stream))
        }) { openVolume { openQuick(3) } }
        tile(R.drawable.ic_timer, tr("Sleep timer"), {
            SleepTimer.at(this).let { if (it > 0) tr("At %s", Clock.time(it)) else tr("Off") }
        }, { SleepTimer.at(this) > 0 }) { openTimer({ openQuick(4) }) { railEnd } }
        tile(R.drawable.ic_evening, tr("Evening light"), { if (prefs.getBoolean("evening", true)) tr("On|f") else tr("Off|f") }, { prefs.getBoolean("evening", true) }) {
            prefs.edit().putBoolean("evening", !prefs.getBoolean("evening", true)).apply(); updateClock(); quick.forEach { it() }
        }
        vpnApp()?.let { (pkg, name) -> appIntent(pkg)?.let { go ->
            tile(R.drawable.ic_shield, name, { if (vpnOn) tr("On|f") else tr("Off|vpn") }, { vpnOn }) { launch(go, tr("Cannot open %s", name)) }
        } }
        tile(R.drawable.ic_landscape, tr("Screensaver"), { tr("Show now") }) { startActivity(Intent(this, PreviewActivity::class.java)) }
        tile(R.drawable.ic_help, tr("Help"), { tr("The remote") }) { openHelp({ openQuick(tiles.lastIndex) }) { railEnd } }
        showPanel(tr("Quick settings"), "", listOf(tr("All settings") to { closePanel(); openSettings() }), body = grid, slide = at < 0, wide = 436) { railEnd }
        quick = refresh
        (tiles.getOrNull(at) ?: tiles.first()).requestFocus()
    }

    /** The volume as a bar. The TV's own pages for the sound come after it, as they hold much more than the volume. */
    private fun openVolume(up: () -> Unit) {
        val audio = getSystemService(AUDIO_SERVICE) as android.media.AudioManager; val stream = android.media.AudioManager.STREAM_MUSIC
        val settings = tr("Sound settings") to { closePanel(); launch(Intent(Settings.ACTION_SOUND_SETTINGS), tr("Screen not available")) }
        if (audio.isVolumeFixed) return showPanel("Audio", tr("The volume is set on the device that plays the sound."), listOf(settings), slide = false) { railEnd }.also { panelUp = up }
        val most = audio.getStreamMaxVolume(stream)
        val number = text(40f, weight = 300); val word = text(14f, tone(170, 255, 255, 255))
        val full = GradientDrawable().apply { cornerRadius = dp(5).toFloat() }; val rest = GradientDrawable().apply { cornerRadius = dp(5).toFloat() }
        val filled = View(this).apply { background = full }
        val track = FrameLayout(this).apply { background = rest; addView(filled, FrameLayout.LayoutParams(0, -1)) }
        val bg = GradientDrawable().apply { cornerRadius = dp(15).toFloat() }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg; isFocusable = true; isClickable = true; setPadding(dp(18), dp(16), dp(18), dp(20))
            addView(LinearLayout(context).apply { gravity = Gravity.BOTTOM; addView(number); addView(word, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12); bottomMargin = dp(7) }) })
            addView(track, LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(12) })
        }
        fun paint() {
            val now = audio.getStreamVolume(stream); val muted = audio.isStreamMute(stream)
            number.text = "$now"; word.text = if (muted) tr("Muted") else ""
            bar.contentDescription = if (muted) tr("Muted") else tr("Volume %s", now)
            bg.glass(false); if (bar.hasFocus()) bg.setStroke(dp(2), INK)
            full.setColor(if (muted) tone(120, 255, 255, 255) else INK); rest.setColor(tone(45, 255, 255, 255))
            track.post { filled.layoutParams = filled.layoutParams.apply { width = track.width * now / maxOf(1, most) } }
        }
        fun set(step: Int) {
            if (audio.isStreamMute(stream)) audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_UNMUTE, 0)
            audio.setStreamVolume(stream, (audio.getStreamVolume(stream) + step).coerceIn(0, most), 0); paint()
        }
        fun mute() { audio.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_TOGGLE_MUTE, 0); paint() }
        // OK on the bar mutes, as on the remote.
        bar.setOnClickListener { mute() }; bar.setOnFocusChangeListener { _, _ -> paint() }
        bar.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { set(-1) }; bar.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { set(1) }; bar.onKey(KeyEvent.KEYCODE_DPAD_UP) { }
        showPanel("Audio", tr("Change with ◀ ▶, OK for mute"), listOf(settings), body = bar, slide = false) { railEnd }; panelUp = up
        quick = arrayListOf(::paint)
        bar.requestFocus(); paint()
    }

    /** Whether the TV says that the internet can be reached. */
    internal val online get() = getSystemService(android.net.ConnectivityManager::class.java).let { net -> net.activeNetwork?.let(net::getNetworkCapabilities)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true }

    private val byCable get() = getSystemService(android.net.ConnectivityManager::class.java).let { net -> net.activeNetwork?.let(net::getNetworkCapabilities)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) == true }

    private fun networkState(): String {
        val net = getSystemService(android.net.ConnectivityManager::class.java)
        val c = net.activeNetwork?.let(net::getNetworkCapabilities) ?: return tr("Not connected")
        return when {
            !c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> tr("No internet")
            c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> tr("By cable")
            else -> tr("Connected")
        }
    }

    // ---------- Settings ----------

    /** The lines of the settings page and how each brings its value up to date. */
    private var settingRows: List<Pair<View, () -> Unit>> = emptyList()

    /** The group whose lines are on the right. */
    private var settingGroup: View? = null
    private var settingGroups: List<View> = emptyList()

    private fun forgetSettings() {
        (settingRows.map { it.first } + settingGroups).forEach { keyRules.remove(it) }
        settingRows = emptyList(); settingGroups = emptyList(); settingGroup = null
    }

    /** For somebody who wants to say what went wrong: to read, to take a photo of, or to fetch with tools/tv-report.sh. */
    private fun openReport(from: () -> View?): Unit = showPanel(tr("Problem report"), Report.troubles().let { n -> if (n == 0) tr("No problems in the last 7 days.") else tr("Problems in the last 7 days: %s", "$n") } + "\n\n" +
        tr("Something does not work? Take a photo of the report and add it to your message at %s. It holds times, technical words and the model of the TV, but no names, places, apps or titles.", "github.com/${Updates.PROJECT}"), listOf(
        tr("Read it") to {
            if (!lookups.isShutdown) lookups.execute { val all = Report.text(this); main.post { if (!isDestroyed && panelOpen) {
                showPanel(tr("Problem report"), "", listOf(tr("Close") to { closePanel() }), body = text(14f, tone(222, 255, 255, 255)).apply { text = all; setLineSpacing(dp(3).toFloat(), 1f) }, slide = false, wide = 620, back = from); panelUp = { openReport(from) }
            } } }
        },
        tr("Delete it") to { showPanel(tr("Delete the report?"), tr("What it says cannot be brought back."), listOf(tr("Delete it") to { Report.clear(); closePanel(); say(tr("The report is empty now")) }, tr("Cancel") to { closePanel() }), start = 1, slide = false, back = from) },
        tr("Close") to { closePanel() }), back = from)

    private fun openHelp(up: (() -> Unit)? = null, from: () -> View?) {
        showPanel(tr("Help"), tr("What the buttons of the remote do"), listOf(tr("Close") to { if (up != null) up() else closePanel() }), body = helpText(), slide = up == null, back = from); panelUp = up
    }

    /** What each button does, one under the other. */
    private fun helpText() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        listOf(
            tr("Hold OK on an app") to tr("Move it, change its picture, or take it off the home screen."),
            tr("Hold OK in Continue watching") to tr("Takes the title out of the row."),
            "\u25C0  " + tr("Left") to if (hasPorts) tr("From the first app: the menu with search, all apps, HDMI inputs and settings.") else tr("From the first app: the menu with search, all apps and settings."),
            "\u25BC  " + tr("Down") to tr("From the apps: Continue watching."),
            "\u25B2  " + tr("Up") to tr("From the apps: the next game and the buttons of a console. When a reminder shows: its button."),
            tr("Back") to tr("One step back, or closes what is open."),
            tr("Hold OK on a recent search") to tr("Forgets it."),
            tr("Home button") to tr("Comes back here, if \u201CAlways open La mia Home\u201D is on."),
        ).forEachIndexed { i, (name, what) ->
            addView(text(16f, weight = 600).apply { text = name }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (i == 0) 0 else 16) })
            addView(text(14f, tone(210, 255, 255, 255)).apply { text = what; setLineSpacing(dp(3).toFloat(), 1f) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        }
    }

    /** Groups on the left; the lines of the chosen one on the right. */
    private fun openSettings(at: Int = 0, row: Int = -1) {
        forgetSettings()
        val rows = ArrayList<Pair<View, () -> Unit>>(); val groups = ArrayList<View>(); val sheets = ArrayList<ScrollView>(); val linesOf = ArrayList<List<View>>()
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sheetBox = FrameLayout(this)
        lateinit var column: LinearLayout; lateinit var scroll: ScrollView; lateinit var inGroup: ArrayList<View>; lateinit var heading: View
        val fills = ArrayList<() -> Unit>()

        fun line(icon: Int, name: String, about: String, value: () -> String = { "" }, on: (() -> Boolean)? = null, shown: () -> Boolean = { true }, click: (View) -> Unit) {
            val group = heading; val mine = inGroup; val sheet = scroll
            val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
            val image = ImageView(this).apply { setImageResource(icon) }
            val title = text(16f, weight = 500).apply { text = name }
            val small = text(14f).apply { text = about; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; if (about.isEmpty()) visibility = View.GONE }
            val state = text(14f, weight = 500).apply { maxLines = 1 }
            // A switch for what is on or off, words for the rest.
            val track = GradientDrawable().apply { cornerRadius = dp(12).toFloat() }
            val knob = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) } }
            val switch = FrameLayout(this).apply { background = track; addView(knob, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER_VERTICAL).apply { leftMargin = dp(3) }) }
            var chosen = false
            fun paint(f: Boolean) {
                chosen = f
                val ink = if (f) tone(16, 17, 22) else INK
                bg.glass(f)
                image.setColorFilter(ink); title.setTextColor(ink)
                small.setTextColor(if (f) tone(84, 87, 96) else tone(160, 255, 255, 255)); state.setTextColor(if (f) tone(50, 53, 62) else tone(215, 255, 255, 255))
                track.setColor(if (on?.invoke() == true) Color.rgb(48, 190, 88) else if (f) tone(176, 179, 188) else tone(70, 255, 255, 255))
            }
            val view = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; background = bg; setPadding(dp(18), 0, dp(20), 0)
                addView(image, LinearLayout.LayoutParams(dp(23), dp(23)))
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(small, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(18); rightMargin = dp(14) })
                if (on != null) addView(switch, LinearLayout.LayoutParams(dp(42), dp(24))) else addView(state)
                setOnClickListener { click(it) }
            }
            val at = mine.size
            view.setOnFocusChangeListener { _, f -> paint(f); if (f) sheet.smoothScrollTo(0, if (at == 0) 0 else maxOf(0, view.top - dp(190))) }
            view.onKey(KeyEvent.KEYCODE_DPAD_UP) { mine.take(at).lastOrNull { it.visibility == View.VISIBLE }?.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { mine.drop(at + 1).firstOrNull { it.visibility == View.VISIBLE }?.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { group.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { }
            val refresh = {
                view.visibility = if (shown()) View.VISIBLE else View.GONE
                state.text = value(); paint(chosen)
                knob.animate().translationX(if (on?.invoke() == true) dp(18).toFloat() else 0f).setDuration(140)
                view.contentDescription = listOf(name, if (on == null) value() else if (on()) tr("On") else tr("Off")).filter { it.isNotEmpty() }.joinToString(", ")
            }
            refresh()
            rows.add(view to refresh); mine.add(view)
            column.addView(view, LinearLayout.LayoutParams(-1, dp(62)).apply { bottomMargin = dp(8) })
        }

        /** Its lines are made when it is opened, or a moment after the page is there: all at once would hold up the page. */
        fun group(icon: Int, name: String, lines: () -> Unit) {
            val lineBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(50)) }
            val sheet = ScrollView(this).apply {
                isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(30)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false
                clipToPadding = false; visibility = View.GONE; addView(lineBox) // only the open group is laid out
            }
            val mine = ArrayList<View>(); val at = groups.size; var filled = false
            val bg = GradientDrawable().apply { cornerRadius = dp(14).toFloat() }
            val image = ImageView(this).apply { setImageResource(icon) }
            val title = text(16f, weight = 500).apply {
                text = name; maxLines = 1
                // Long names, in larger lettering or another language, get a little smaller instead of a second line.
                val wide = paint.measureText(name); val room = dp(158); if (wide > room) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize * room / wide)
            }
            val view = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; background = bg; setPadding(dp(16), 0, dp(14), 0); contentDescription = name
                addView(image, LinearLayout.LayoutParams(dp(21), dp(21))); addView(title, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(14) })
            }
            fun paint() {
                val f = view.hasFocus(); val open = settingGroup === view
                bg.setColor(if (f) INK else if (open) tone(34, 255, 255, 255) else Color.TRANSPARENT)
                val ink = if (f) tone(16, 17, 22) else tone(if (open) 255 else 175, 255, 255, 255)
                image.setColorFilter(ink); title.setTextColor(ink)
            }
            fun fill() { if (!filled) { filled = true; column = lineBox; scroll = sheet; inGroup = mine; heading = view; lines() } }
            view.tag = ::paint
            view.setOnFocusChangeListener { _, f ->
                if (f && settingGroup !== view) {
                    fill()
                    settingGroup = view
                    sheets.forEach { if (it !== sheet) it.visibility = View.GONE }
                    sheet.visibility = View.VISIBLE; sheet.scrollTo(0, 0); sheet.alpha = 0f; sheet.animate().alpha(1f).setDuration(160)
                }
                @Suppress("UNCHECKED_CAST") groups.forEach { (it.tag as () -> Unit)() }
            }
            view.setOnClickListener { mine.firstOrNull()?.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { mine.firstOrNull()?.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { }
            view.onKey(KeyEvent.KEYCODE_DPAD_UP) { groups.getOrNull(at - 1)?.requestFocus() }
            view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { groups.getOrNull(at + 1)?.requestFocus() }
            paint()
            groups.add(view); linesOf.add(mine); sheets.add(sheet); fills.add(::fill)
            names.addView(view, LinearLayout.LayoutParams(-1, dp(45)).apply { bottomMargin = dp(5) })
            sheetBox.addView(sheet, FrameLayout.LayoutParams(-1, -1))
        }
        /** A small heading between the lines of a long group. */
        fun part(name: String) = column.addView(text(14f, tone(190, 255, 255, 255), 600).apply { text = name }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(if (column.childCount == 0) 2 else 14); bottomMargin = dp(10); leftMargin = dp(18) })
        fun toggle(key: String, usual: Boolean = true, then: () -> Unit) { prefs.edit().putBoolean(key, !prefs.getBoolean(key, usual)).apply(); then(); settingRows.forEach { it.second() } }
        fun switch(icon: Int, name: String, about: String, key: String, usual: Boolean = true, then: () -> Unit) = line(icon, name, about, on = { prefs.getBoolean(key, usual) }) { toggle(key, usual, then) }

        // What is wanted often comes first.
        group(R.drawable.ic_home, tr("Most used")) {
            Updates.waiting(this)?.let { v -> line(R.drawable.ic_home, tr("New version"), tr("How to get it"), { v }) { from -> showUpdate(v) { from } } }
            line(R.drawable.ic_home, tr("Always open La mia Home"), tr("With the Home button and when the TV starts"), on = { AutoHome.on(this) }) { v -> autoHome { v } }
            line(R.drawable.ic_tv, tr("Go to Google TV"), tr("The original home screen"), { tr("Open") }) {
                AutoHome.guest = true
                launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(AutoHome.GOOGLE_TV), tr("Google TV not available"))
            }
            line(R.drawable.ic_apps, tr("Choose apps"), tr("Hold OK on an app to add or remove it"), { tr("Open") }) { forgetSettings(); openAllApps() }
            line(R.drawable.ic_pin, tr("Place"), tr("For the weather and the light in the screensaver"), { Weather.spot(this).name }) { v -> choosePlace { v } }
            line(R.drawable.ic_star, tr("What I follow"), tr("Teams, leagues, drivers and players you follow"), { followedNow() }) { v -> follows.open { v } }
            line(R.drawable.ic_timer, tr("Sleep timer"), tr("Puts the TV in standby by itself"), {
                SleepTimer.at(this).let { if (it > 0) tr("At %s", Clock.time(it)) else tr("Off") }
            }) { v -> openTimer { v } }
            line(R.drawable.ic_settings, tr("TV settings"), tr("Picture, sound, Wi-Fi, account"), { tr("Open") }) { launch(Intent(Settings.ACTION_SETTINGS), tr("Settings not available")) }
        }
        group(R.drawable.ic_settings, tr("General")) {
            line(R.drawable.ic_globe, tr("Language"), tr("Texts, dates and film descriptions"), { Lang.NAMES[Lang.code].orEmpty() }) { v ->
                val now = Lang.chosen(this)
                val all = listOf("" to tr("Same as the TV")) + Lang.NAMES.toList()
                showPanel(tr("Language"), "", all.map { (code, name) -> (if (code == now) "$name   ✓" else name) to { closePanel(); if (code != now) { Lang.choose(this, code); reopenSettings = 1; recreate() } } }, start = all.indexOfFirst { it.first == now }) { v }
            }
            line(R.drawable.ic_keyboard, tr("Keyboard"), tr("The order of the letters in the search."), { Keys.layout.title }) { v ->
                val all = Keys.Layout.values().toList()
                showPanel(tr("Keyboard"), "", all.map { l -> l.title + (if (l.special.isEmpty()) "" else "   \u00B7   ${l.special}") + (if (l == Keys.layout) "   ✓" else "") to { setKeyboard(l); closePanel() } }, start = all.indexOf(Keys.layout)) { v }
            }
            line(R.drawable.ic_clock, tr("Time format"), tr("On the home screen, the screensaver and for matches"), { if (Clock.twelve) "8:45 PM" else "20:45" }) { v ->
                val now = Clock.chosen(this); val all = listOf<Pair<Boolean?, String>>(null to tr("Same as the TV"), false to tr("24 hours") + "  ·  20:45", true to "AM / PM  ·  8:45 PM")
                showPanel(tr("Time format"), "", all.map { (value, name) -> name + (if (value == now) "   ✓" else "") to { Clock.choose(this, value); updateClock(); showMatch(); closePanel() } }, start = all.indexOfFirst { it.first == now }) { v }
            }
            line(R.drawable.ic_thermometer, tr("Temperature"), tr("Celsius or Fahrenheit"), { if (Weather.fahrenheit) "°F" else "°C" }) { swapDegrees() }
            line(R.drawable.ic_shield, "VPN", tr("The app you use for it"), { if (prefs.getString("vpn_app", "") == VpnApps.NONE) tr("None") else vpnApp()?.second ?: tr("Choose") }) { v -> chooseVpn { v } }
            line(R.drawable.ic_steps, tr("Setup"), tr("Go through the questions of the first start again"), { tr("Open") }) { closeAllApps(); setup.start() }
        }
        group(R.drawable.ic_contrast, tr("Appearance")) {
            line(R.drawable.ic_sun, tr("Light look"), tr("A bright page instead of the dark one"), on = { Look.light }) { prefs.edit().putBoolean("light", !Look.light).apply(); reopenSettings = 2; reopenRow = 0; recreate() }
            line(R.drawable.ic_letters, tr("Bigger text"), tr("Easier to read from far away"), on = { Look.large }) { prefs.edit().putBoolean("large_text", !Look.large).apply(); reopenSettings = 2; reopenRow = 1; recreate() }
            line(R.drawable.ic_photo, tr("App pictures"), tr("What lies behind the apps"), { Artwork.pictures.title }) { v ->
                val all = Pictures.values().toList(); val preview = Preview(this)
                showPanel(tr("App pictures"), "", all.map { p -> p.title + (if (p == Artwork.pictures) "   \u2713" else "") to { choosePictures(p); closePanel() } },
                    start = Artwork.pictures.ordinal, about = all.map { it.about }, beside = preview, reached = { preview.show(all[it]) }) { v }
            }
            line(R.drawable.ic_clock, tr("Clock style"), tr("On the home screen"), { ClockFace.now.title }) { v ->
                val all = ClockFace.values().toList(); val preview = Preview(this).apply { show(Artwork.pictures) }
                showPanel(tr("Clock style"), "", all.map { f -> f.title + (if (f == ClockFace.now) "   \u2713" else "") to { chooseClock(f); closePanel() } },
                    start = ClockFace.now.ordinal, about = all.map { it.about }, beside = preview, reached = { preview.clock = all[it] }) { v }
            }
            line(R.drawable.ic_layers, tr("Glass effect"), tr("How much shines through the menus"), { Glass.now.title }) { v ->
                val all = Glass.values().toList(); val preview = Preview(this).apply { show(Artwork.pictures); menu = Glass.now }
                showPanel(tr("Glass effect"), "", all.map { g -> g.title + (if (g == Glass.now) "   \u2713" else "") to { Glass.choose(this, g); closePanel() } },
                    start = Glass.now.ordinal, about = all.map { it.about }, beside = preview, reached = { preview.menu = all[it] }) { v }
            }
            switch(R.drawable.ic_motion, tr("Animated background"), tr("The picture behind the apps moves gently"), "animated", false) { planDrift() }
            if (!Look.light) switch(R.drawable.ic_contrast, tr("Dark background for logos"), tr("For logos on white, like Netflix and YouTube"), "dark_tiles") { synchronized(darkPictures) { darkPictures.clear(); fronts.clear() }; tiles.indices.forEach(::bind) }
            switch(R.drawable.ic_evening, tr("Evening light"), tr("Warmer and darker colours in the evening"), "evening") { updateClock() }
            fun hours(name: String, about: String, key: String, usual: Int, all: List<Int>) = line(R.drawable.ic_clock, name, about, { Clock.hour(prefs.getInt(key, usual)) }, shown = { prefs.getBoolean("evening", true) }) { v ->
                showPanel(name, about, all.map { h -> Clock.hour(h) + (if (h == prefs.getInt(key, usual)) "   \u2713" else "") to { prefs.edit().putInt(key, h).apply(); closePanel(); updateClock() } }, start = maxOf(0, all.indexOf(prefs.getInt(key, usual)))) { v }
            }
            hours(tr("Evening light from"), tr("It comes slowly, over an hour and a half"), "evening_from", 20, (16..23).toList())
            hours(tr("Evening light until"), tr("It fades away in the hour before"), "evening_to", 7, (4..11).toList())
        }
        group(R.drawable.ic_landscape, tr("Screensaver")) {
            /** One choice out of a few, with a tick at the present one. */
            fun <T> choose(icon: Int, name: String, about: String, all: List<T>, now: () -> T, label: (T) -> String, shown: () -> Boolean = { true }, set: (T) -> Unit) = line(icon, name, about, { label(now()) }, shown = shown) { v ->
                showPanel(name, about, all.map { x -> label(x) + (if (x == now()) "   ✓" else "") to { closePanel(); set(x) } }, start = maxOf(0, all.indexOf(now()))) { v }
            }
            line(R.drawable.ic_tv, tr("Show now"), tr("Any button ends it"), { tr("Open") }) { startActivity(Intent(this, PreviewActivity::class.java)) }
            line(R.drawable.ic_check, tr("Comes by itself"), tr("When nobody has pressed anything for a while"), on = { screensaverOn() }) { v ->
                showPanel(tr("Comes by itself"), if (screensaverOn()) tr("La mia Home is the screensaver of this TV. To choose another one, or to turn it off, open the settings of the TV.") else tr("Another screensaver is set on this TV, or none. On the next page choose \u201CScreensaver\u201D and then \u201CLa mia Home\u201D."),
                    listOf(tr("Open the TV settings") to { closePanel(); if (Intent(Settings.ACTION_DREAM_SETTINGS).resolveActivity(packageManager) != null) launch(Intent(Settings.ACTION_DREAM_SETTINGS), tr("Screen not available")) else launch(Intent(Settings.ACTION_SETTINGS), tr("Settings not available")) }, tr("Cancel") to { closePanel() })) { v }
            }
            line(R.drawable.ic_landscape, tr("What it shows"), tr("Landscapes, pictures, films or photos"), { Saver.kindName(Saver.kind(this)) }) { v -> chooseSaver { v } }
            choose(R.drawable.ic_photo, tr("Theme"), tr("For the online photos"), OnlinePhotos.THEMES.keys.toList(), { Saver.theme(this) }, OnlinePhotos::themeName, { Saver.kind(this) == Saver.ONLINE }) { Saver.set(this, "saver_theme", it); Saver.set(this, "saver", Saver.ONLINE) }
            line(R.drawable.ic_photo, tr("On the wall"), tr("What the pictures come from"), { Saver.themes(this).let { l -> if (l.size == Theme.values().size) tr("All") else l.joinToString(", ") { it.title } } }, shown = { Saver.kind(this) == Saver.WALL }) { v -> chooseWalls { v } }
            line(R.drawable.ic_folder, tr("Folder"), tr("For my photos: on this TV or on a USB stick"), { Saver.folder(this).ifEmpty { tr("All") } }, shown = { Saver.kind(this) == Saver.OWN }) { v -> chooseFolder { v } }
            choose(R.drawable.ic_hourglass, tr("New picture after"), tr("How long each picture stays"), Saver.MINUTES, { Saver.minutes(this) }, { if (it == 1) tr("1 minute") else tr("%s minutes", it) }) { prefs.edit().putInt("saver_minutes", it).apply() }
            switch(R.drawable.ic_motion, tr("Animated pictures"), tr("When off, each picture stands still"), "saver_moving", Saver.lively()) { }
            line(R.drawable.ic_clock, tr("Clock size"), tr("Large, small in the corner, or none"), { Saver.styleName(Saver.style(this)) }) { v ->
                val all = ClockStyle.values().toList(); val now = Saver.style(this); val preview = SaverPreview(this).apply { show(Saver.kind(this@MainActivity)) }
                showPanel(tr("Clock size"), "", all.map { x -> Saver.styleName(x) + (if (x == now) "   \u2713" else "") to { closePanel(); Saver.set(this, "saver_clock", x.name); settingRows.forEach { it.second() } } }, start = now.ordinal, beside = preview, reached = { preview.clock(all[it]) }) { v }
            }
            line(R.drawable.ic_clock, tr("Clock style"), tr("On the screensaver"), { Saver.face(this)?.saverTitle ?: tr("Same as Home") }, shown = { Saver.style(this) != ClockStyle.NONE }) { v ->
                val all = listOf<ClockFace?>(null) + ClockFace.values(); val now = Saver.face(this); val preview = SaverPreview(this).apply { show(Saver.kind(this@MainActivity)) }
                showPanel(tr("Clock style"), "", all.map { f -> (f?.saverTitle ?: tr("Same as Home")) + (if (f == now) "   \u2713" else "") to { Saver.setFace(this, f); closePanel() } }, start = all.indexOf(now),
                    about = all.map { it?.saverAbout ?: tr("When you change the clock on the home screen, this one changes too.") }, beside = preview, reached = { preview.face(all[it] ?: ClockFace.now) }) { v }
            }
            switch(R.drawable.ic_cloud, tr("Weather for the next days"), tr("Below the clock"), "saver_forecast") { }
            switch(R.drawable.ic_ball, "Sport", tr("The next game or the live score, by the clock"), "saver_sport", false) { }
            switch(R.drawable.ic_flag, tr("Match day"), tr("In place of the pictures, from three hours before the game"), "saver_match") { }
        }
        group(R.drawable.ic_gamepad, if (hasPorts) tr("Consoles and HDMI") else tr("Consoles")) {
            if (hasPorts) part(tr("What is connected"))
            allPorts().forEach { r ->
                line(if (consoleOn(r) != null) R.drawable.ic_gamepad else R.drawable.ic_hdmi, r.port, "", {
                    portName(r) ?: if (r.connected == true) tr("On") else tr("Empty")
                }) { v -> choosePort(r) { v } }
            }
            part(tr("News and new games"))
            val known = CONSOLES.filter { it.news }; fun wanted(t: Tile) = readsAbout(t)
            known.forEach { t -> line(R.drawable.ic_gamepad, t.name, "", { tr("Open") }, shown = { wanted(t) }) { v -> pages.console(t) { v } } }
            line(R.drawable.ic_check, tr("Your consoles"), tr("Which ones you want to read about here"), { known.filter(::wanted).let { l -> if (l.size > 2) "${l.size}" else l.joinToString(", ") { it.name }.ifEmpty { tr("Off") } } }) { v ->
                showPanel(tr("Your consoles"), tr("Which ones you want to read about here"), known.mapIndexed { i, t ->
                    t.name to { prefs.edit().putBoolean("news:" + t.name, !wanted(t)).apply(); if (wanted(t)) paintArt(t); panelButtons.getOrNull(i)?.let { panelSwitch(it, wanted(t)) }; settingRows.forEach { it.second() } }
                } + (tr("Done") to { closePanel() }), on = { i -> known.getOrNull(i)?.let(::wanted) }) { v }
            }
            if (hasPorts) part(tr("More"))
            if (hasPorts) switch(R.drawable.ic_input, tr("Show all inputs"), tr("In the menu, also the empty ones"), "all_ports", false) { fillPorts() }
            if (hasPorts) switch(R.drawable.ic_gamepad, tr("Live console by itself"), tr("Without pressing the button; the TV goes black for a moment"), "live_auto", false) { liveHeld = false; if (!prefs.getBoolean("live_auto", false)) stopLive() }
        }
        group(R.drawable.ic_film, tr("Films and series")) {
            line(R.drawable.ic_play, tr("Continue watching"), tr("The row below the apps. Hold OK on a title to remove it"), on = { WatchNext.allowed(this) && prefs.getBoolean("watch", true) }) { v ->
                if (!WatchNext.allowed(this)) explainPrograms { v } else toggle("watch") { refreshPrograms() }
            }
            switch(R.drawable.ic_tv, tr("New episodes"), tr("A mark on the series you are watching"), "episodes") { markEpisodes() }
            line(R.drawable.ic_key, tr("Film details (TMDB key)"), tr("For film pages, large pictures and where to watch"), { if (Where.hasOwnKey) tr("Yours") else if (Where.hasKey) tr("Built in") else tr("Add") }) { v -> chooseKey { v } }
            line(R.drawable.ic_pin, tr("Country"), if (Where.ready) tr("To know where films and series are") else tr("Still needs the free TMDB key"), { Where.countryName(country()) }) { v ->
                val all = Where.COUNTRIES.sortedBy(Where::countryName)
                showPanel(tr("Country"), tr("To know where films and series are"), all.map { c -> "${Where.flag(c)}  ${Where.countryName(c)}" + (if (c == country()) "   ✓" else "") to { prefs.edit().putString("country", c).apply(); closePanel(); if (Artwork.pictures == Pictures.FILMS) repaint() } },
                    start = maxOf(0, all.indexOf(country()))) { v }
            }
        }
        group(R.drawable.ic_ball, "Sport") {
            part(tr("General"))
            line(R.drawable.ic_star, tr("What I follow"), tr("Teams, leagues, drivers and players you follow"), { followedNow() }) { v -> follows.open { v } }
            line(R.drawable.ic_ball, tr("Sport page"), tr("Today, what comes next, results and tables"), { tr("Open") }) { v -> pages.sport { v } }
            switch(R.drawable.ic_calendar, tr("Calendar"), tr("A button on the sport page: the next seven days"), "calendar") { }
            line(R.drawable.ic_eye, tr("Scores and results"), tr("Turn it off if you watch later"), on = { !hidesScore() }) { toggle("hide_score", false) { showMatch(); select(selected, animate = false) } }
            part(tr("Where it shows"))
            switch(R.drawable.ic_home, tr("On the home screen"), tr("What is on or comes next, above the apps"), "matches") { syncGame(); showMatch() }
            switch(R.drawable.ic_flag, tr("Match day look"), tr("Home in black and white, a countdown and your app in front"), "match_day") { syncGame(); showMatch() }
            line(R.drawable.ic_apps, tr("App for sport"), tr("In front on match days"), { usualApp }) { v -> chooseMatchApp { v } }
            part(tr("Messages"))
            line(R.drawable.ic_bell, tr("Reminder"), tr("Before the start, with a button for the app"), { if (remindAt == 0) tr("Off") else tr("%s min before", remindAt) }) { v ->
                val all = listOf(0, 5, 15, 30, 60)
                showPanel(tr("Reminder"), tr("Before the start, with a button for the app"), all.map { n -> (if (n == 0) tr("Off") else tr("%s min before", n)) + (if (n == remindAt) "   ✓" else "") to { prefs.edit().putInt("remind", n).apply(); closePanel(); remind() } }, start = maxOf(0, all.indexOf(remindAt))) { v }
            }
            switch(R.drawable.ic_play, tr("Alert: it starts"), tr("A short message while the home screen is open"), "start_alert") { }
            switch(R.drawable.ic_ball, tr("Alert: goal"), tr("Football and ice hockey"), "goal_alert") { }
            switch(R.drawable.ic_check, tr("Alert: result"), tr("When a game, a race or a match is over"), "end_alert") { }
        }
        group(R.drawable.ic_info, tr("About")) {
            line(R.drawable.ic_help, tr("Help"), tr("What the buttons of the remote do"), { tr("Open") }) { v ->
                openHelp { v }
            }
            line(R.drawable.ic_info, tr("Data sources"), tr("Who provides films, matches and weather"), { tr("Open") }) { v ->
                showPanel(tr("Data sources"), "", listOf(tr("Close") to { closePanel() }), body = text(14f, tone(210, 255, 255, 255)).apply { setLineSpacing(dp(4).toFloat(), 1f)
                    text = tr("Films and series: Cinemeta, Wikidata, TMDB. Where to watch: JustWatch.\nThis product uses the TMDB API but is not endorsed or certified by TMDB.\n\nSport: ESPN\nConsoles: PlayStation.Blog, Wikidata, Nintendo of Europe\nWeather: Open-Meteo.com\nAlbum covers: Apple Music charts\nPhotos of the screensaver: Wikimedia Commons") }) { v }
            }
            line(R.drawable.ic_info, tr("Problem report"), tr("What went wrong on this TV. It is never sent anywhere"), { tr("Open") }) { v -> openReport { v } }
            switch(R.drawable.ic_refresh, tr("Look for new versions"), tr("Once a day, at GitHub. Nothing is installed by itself."), "updates") { railEnd.showDot(Updates.waiting(this) != null); lookForUpdate() }
            line(R.drawable.ic_home, "La mia Home", tr("Version installed on this TV"), { BuildConfig.VERSION_NAME }) { }
        }
        settingRows = rows; settingGroups = groups

        val page = FrameLayout(this)
        page.addView(text(40f, weight = 600).apply { text = tr("Settings") }, FrameLayout.LayoutParams(-2, -2).apply { leftMargin = dp(104); topMargin = dp(34) })
        page.addView(names, FrameLayout.LayoutParams(dp(224), -2).apply { leftMargin = dp(92); topMargin = dp(116) })
        page.addView(sheetBox, FrameLayout.LayoutParams(-1, -1).apply { leftMargin = dp(348); rightMargin = dp(48); topMargin = dp(116) })
        allApps.removeAllViews()
        allApps.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; setImageBitmap(Artwork.ambient(Color.rgb(86, 98, 150))); colorFilter = Look.filter }, FrameLayout.LayoutParams(-1, -1))
        allApps.addView(page, FrameLayout.LayoutParams(-1, -1))
        allApps.visibility = View.VISIBLE; home.visibility = View.INVISIBLE
        page.alpha = 0f; page.animate().alpha(1f).setDuration(220)
        (groups.getOrNull(at) ?: groups.first()).requestFocus()
        linesOf.getOrNull(at)?.getOrNull(row)?.requestFocus()
        fun rest(n: Int) { if (settingGroups === groups && n < fills.size) { fills[n](); main.postDelayed({ rest(n + 1) }, 40) } }
        main.postDelayed({ rest(0) }, 300)
    }

    private fun chooseSaver(from: () -> View?) {
        val all = Saver.KINDS; val now = Saver.kind(this); val preview = SaverPreview(this)
        showPanel(tr("What it shows"), "", all.map { k -> Saver.kindName(k) + (if (k == now) "   ✓" else "") to {
            if (k == Saver.OWN) chooseFolder(from) else if (k == Saver.FILMS && !Where.hasKey) chooseKey(from) else { Saver.set(this, "saver", k); closePanel() }
        } }, start = all.indexOf(now), beside = preview, reached = { preview.show(all[it]) }, about = all.map(::aboutSaver), back = from)
    }
    internal fun aboutSaver(kind: String) = when (kind) {
            Saver.SOLID -> tr("Landscapes in 3D, in the light and weather outside. Still in development.")
            Saver.WALL -> tr("Films, games, teams, album covers or flags glide over the whole screen.")
            Saver.FILMS -> tr("One film or series at a time, with its name and where to watch it.") + if (Where.hasKey) "" else " " + tr("Needs the free TMDB key.")
            Saver.NORTH -> tr("Soft light that moves. Its colours follow the time of day.")
            Saver.ONLINE -> tr("Online photos come from Wikimedia Commons, the picture library of Wikipedia.")
            Saver.OWN -> tr("Your photos on this TV or on a USB stick.")
            else -> tr("Drawn landscapes, in the light and weather outside.")
    }

    /** Several can be on at once; one always stays. */
    private fun chooseWalls(from: () -> View?) = showPanel(tr("On the wall"), if (Where.hasKey) tr("The theme changes with every picture.") else tr("Walls of films need the free TMDB key. You add it in the settings, under Films and series."), Theme.values().map { t -> t.title to {
        val now = Saver.themes(this); val new = if (t in now) now - t else now + t
        if (new.isNotEmpty()) { Saver.set(this, "saver_walls", new.joinToString(",") { it.name }); panelButtons.getOrNull(t.ordinal)?.let { panelSwitch(it, t in new) }; settingRows.forEach { it.second() } } else say(tr("One has to stay on"))
    } } + (tr("Done") to { closePanel() }), on = { i -> Theme.values().getOrNull(i)?.let { it in Saver.themes(this) } }, back = from)

    /** What to do once the permission for the photos was given. */
    private var afterPhotos: (() -> Unit)? = null

    private fun chooseFolder(from: () -> View?) {
        if (!OwnPhotos.allowed(this)) return showPanel(tr("My photos"), tr("The TV asks for permission to see the photos on it and on a USB stick. They are only shown here and never sent anywhere."), listOf(
            tr("Continue") to { closePanel(); afterPhotos = { chooseFolder(from) }; requestPermissions(arrayOf(OwnPhotos.PERMISSION), 3) },
            tr("Cancel") to { closePanel() },
        ), slide = false, back = from)
        showPanel(tr("My photos"), tr("One moment…"), listOf(tr("Cancel") to { closePanel() }), slide = false, back = from)
        val waiting = panel.getChildAt(0)
        lookups.execute {
            val photos = OwnPhotos.all(this)
            main.post {
                if (isDestroyed || panel.getChildAt(0) !== waiting) return@post // closed in the meantime
                if (photos.isEmpty()) return@post showPanel(tr("My photos"), tr("There are no photos on this TV yet. Copy some to a USB stick, plug it into the TV and come back here."), listOf(tr("Close") to { closePanel() }), slide = false, back = from)
                val folders = listOf("" to photos.size) + photos.filter { it.second.isNotEmpty() }.groupBy { it.second }.map { it.key to it.value.size }.sortedByDescending { it.second }.take(30)
                val now = Saver.folder(this)
                showPanel(tr("My photos"), tr("Choose a folder"), folders.map { (name, n) -> name.ifEmpty { tr("All") } + "   ·   $n" + (if (name == now) "   ✓" else "") to {
                    Saver.set(this, "saver_folder", name); Saver.set(this, "saver", Saver.OWN); closePanel()
                } }, start = maxOf(0, folders.indexOfFirst { it.first == now }), slide = false, back = from)
            }
        }
    }

    private fun screensaverOn() = Settings.Secure.getString(contentResolver, "screensaver_components").orEmpty().startsWith("$packageName/")

    private fun autoHome(from: () -> View?) {
        if (AutoHome.on(this)) return showPanel(tr("Always open La mia Home"), tr("It is on now."), listOf(
            tr("Leave it on") to { closePanel() },
            tr("Turn off") to { AutoHome.off(); closePanel(); main.postDelayed({ settingRows.forEach { it.second() } }, 600) },
        ), back = from)
        showPanel(tr("Always open La mia Home"), tr("On the next screen scroll to the bottom, open \u201CLa mia Home\u201D and turn it on. Google TV stays on the TV and you can go back from here.") + "\n\n" + tr("Android will warn you that an app with this permission could see what you type. This one cannot: it does not ask for the content of the screen and only notices when Google TV opens."), listOf(
            tr("Continue") to { closePanel(); launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), tr("Screen not available")) },
            tr("Cancel") to { closePanel() },
        ), back = from)
    }

    private fun showUpdate(version: String, from: () -> View?) = showPanel(tr("New version"), tr("Version %s is ready. You find it at %s. Install it the way you installed this one; your settings stay.", version, "github.com/${Updates.PROJECT}"), listOf(tr("Close") to { closePanel() }), back = from)

    /** Asks for the user's own free key for TMDB, tries it out and keeps it on the TV. */
    internal fun chooseKey(from: () -> View?) {
        val typing = keyboard(); val field = typingLine(tr("Key"), InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, EditorInfo.IME_ACTION_DONE).apply { textSize = Look.size(16f) }
        fun use(k: String) { Where.setKey(this, k); popular = emptyList(); popularAt = 0; closePanel(); loadWalls() }
        fun answer(line: String) = showPanel(tr("Film details (TMDB key)"), line, listOf(tr("Try again") to { chooseKey(from) }, tr("Cancel") to { closePanel() }), slide = false, back = from)
        fun save() {
            val k = field.text.toString().trim(); if (k.isEmpty()) { field.requestFocus(); return }
            typing.hideSoftInputFromWindow(field.windowToken, 0)
            if (!Where.looksLikeKey(k)) return answer(tr("This does not look like a key. It has 32 characters, or is a long text without spaces."))
            showPanel(tr("Film details (TMDB key)"), tr("One moment…"), listOf(tr("Cancel") to { closePanel() }), slide = false, back = from)
            val waiting = panel.getChildAt(0)
            lookups.execute { val ok = Where.works(k); main.post {
                if (isDestroyed || panel.getChildAt(0) !== waiting) return@post // closed in the meantime
                when (ok) { true -> { use(k); say(tr("The key works")) }; false -> answer(tr("TMDB does not accept this key.")); null -> answer(tr("No connection to the internet")) }
            } }
        }
        field.setOnEditorActionListener { _, _, _ -> save(); true }
        field.setOnClickListener { typing.showSoftInput(field, 0) }
        showPanel(tr("Film details (TMDB key)"), tr("It is free: make an account at themoviedb.org, then Settings, API. Easiest to enter with the keyboard of the Google TV app on your phone. It stays on this TV and is only sent to TMDB."),
            listOfNotNull(tr("Save") to ::save, if (Where.hasOwnKey) tr("Remove the key") to { use("") } else null, tr("Cancel") to { closePanel() }), body = field, back = from)
        field.requestFocus()
    }

    // ---------- Sleep timer ----------

    private fun openTimer(up: (() -> Unit)? = null, from: () -> View?) {
        if (!SleepTimer.allowed(this)) return showPanel(tr("Sleep timer"), tr("Turning off the TV needs your permission. It is only for this, and you can withdraw it here at any time.") + "\n\n" + tr("The next page is from Android and speaks of a \u201Cdevice admin app\u201D. Choose the button to activate it, not \u201CUninstall app\u201D."), listOf(
            tr("Continue") to { closePanel()
                // Not as a task of its own: Android refuses this screen then.
                try { startActivity(SleepTimer.ask(this)) } catch (e: Exception) { say(tr("Permission not available on this TV")) }
            },
            tr("Cancel") to { if (up != null) up() else closePanel() },
        ), slide = up == null, back = from).also { panelUp = up }
        val at = SleepTimer.at(this)
        val minutes = (if (demo != null) listOf(2) else emptyList()) + listOf(30, 60, 90, 120)
        val choices = minutes.map { m -> tr("%s minutes", m) to { SleepTimer.start(this, m); updateClock(); closePanel(); say(tr("The TV turns off in %s minutes", m)) } }
        showPanel(tr("Sleep timer"), if (at > 0) tr("The TV turns off at %s", Clock.time(at)) else tr("When should the TV turn off?"), listOfNotNull(
            if (at > 0) tr("Cancel the timer") to { SleepTimer.cancel(this); updateClock(); closePanel() } else null) + choices +
            (tr("Withdraw the permission") to { SleepTimer.disallow(this); updateClock(); closePanel() }), slide = up == null, back = from); panelUp = up
    }

    // ---------- VPN ----------

    private var vpnOn = false
    private fun appIntent(pkg: String) = packageManager.getLeanbackLaunchIntentForPackage(pkg) ?: packageManager.getLaunchIntentForPackage(pkg)
    /** Package and name of the VPN app in use. */
    private fun vpnApp() = VpnApps.pick(prefs.getString("vpn_app", "")!!) { appIntent(it) != null }

    /** Where to watch; without a VPN the other countries are of no use. */
    private fun offerOf(id: String, land: String) = Where.offer(id, land)?.let { if (prefs.getString("vpn_app", "") == VpnApps.NONE) it.copy(abroad = emptyMap()) else it }

    private fun chooseVpn(from: () -> View?) {
        val now = prefs.getString("vpn_app", "")!!
        val found = VpnApps.pick("") { appIntent(it) != null }?.second ?: tr("none found")
        val all = listOf("" to tr("The one that is installed") + ":  " + found) + VpnApps.ALL.toList() + (VpnApps.NONE to tr("I do not use a VPN"))
        showPanel("VPN", tr("For the button in the quick settings, and for films that are only in other countries."), all.map { (pkg, name) -> name + (if (pkg == now) "   ✓" else "") to {
            prefs.edit().putString("vpn_app", pkg).apply(); closePanel()
            if (pkg in VpnApps.ALL && appIntent(pkg) == null) launch(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")), tr("Play Store not available"))
        } }, start = maxOf(0, all.indexOfFirst { it.first == now }), back = from)
    }

    // ---------- Place of the weather ----------

    /** Asks for the name of a city with the TV's own keyboard, then which of the places with that name it is. */
    internal fun choosePlace(words: String = "", from: () -> View?) = typeName(tr("Place"), tr("For the weather and the light in the screensaver. Only the position of the city is sent to Open-Meteo, never yours."), tr("Name of the city"), words, from,
        find = { Weather.find(it)?.map { s -> listOf(s.name, s.region).filter(String::isNotEmpty).joinToString("  \u00B7  ") to { setPlace(s, land = setup.open); closePanel() } } },
        none = tr("No place with this name"), some = tr("Which one is it?"))

    /** A panel to type a name into, and then what was found. find: blocking, null without an answer. up: where Back leads. */
    internal fun typeName(title: String, about: String, prompt: String, words: String = "", from: () -> View?, find: (String) -> List<Pair<String, () -> Unit>>?, none: String, some: String, slide: Boolean = true, up: (() -> Unit)? = null, on: (Int) -> Boolean? = { null }) {
        val typing = keyboard(); val field = typingLine(prompt, InputType.TYPE_TEXT_FLAG_CAP_WORDS, EditorInfo.IME_ACTION_SEARCH, words)
        val leave = { if (up != null) up() else closePanel() }
        fun look() {
            val name = field.text.toString().trim(); if (name.length < 2) { field.requestFocus(); return }
            typing.hideSoftInputFromWindow(field.windowToken, 0)
            showPanel(title, tr("One moment…"), listOf(tr("Cancel") to leave), slide = false, back = from); panelUp = up
            val waiting = panel.getChildAt(0)
            lookups.execute { val found = find(name); main.post {
                if (isDestroyed || panel.getChildAt(0) !== waiting) return@post // closed in the meantime
                val again = tr("Search again") to { typeName(title, about, prompt, name, from, find, none, some, false, up, on) }
                showPanel(title, if (found == null) tr("No connection to the internet") else if (found.isEmpty()) none else some, found.orEmpty() + again + listOfNotNull(if (up != null) tr("Done") to { closePanel() } else null), slide = false, on = { i -> if (i < found.orEmpty().size) on(i) else null }, back = from)
                panelUp = up
            } }
        }
        field.setOnEditorActionListener { _, _, _ -> look(); true }
        field.setOnClickListener { typing.showSoftInput(field, 0) }
        showPanel(title, about, listOf(tr("Search") to ::look, tr("Cancel") to leave), body = field, slide = slide, back = from)
        panelUp = up
        field.requestFocus(); field.post { typing.showSoftInput(field, 0) }
    }
    private val vpn by lazy { Vpn(this) { on -> vpnOn = on; vpnSign.visibility = if (on) View.VISIBLE else View.GONE; updateState(); quick.forEach { it() } } }

    private fun buildVpnSign() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; visibility = View.GONE; contentDescription = tr("VPN on")
        val green = tone(92, 224, 132)
        addView(ImageView(context).apply { setImageResource(R.drawable.ic_shield); setColorFilter(green) }, LinearLayout.LayoutParams(dp(15), dp(15)))
        addView(text(14f, green, 500).apply { text = tr("VPN on") }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(5) })
    }

    // ---------- Moving a card (hold OK) ----------

    private fun startMove() {
        if (tiles[selected].isConsole) return say(tr("A console that is on always stays first"))
        if (game != null && tiles[selected].name == matchApp) return say(tr("%s stays in front today, because of sport", matchApp))
        moving = true
        tell(tr("Move with ◀ ▶, then press OK"))
        outline(cards[selected], true)
    }

    private fun endMove() {
        moving = false
        tell(rowName())
        outline(cards[selected], true)
        val names = tiles.filter { !it.isConsole }.map { it.name }.toMutableList()
        // On a match day this app is only in front for the day: its own place is kept.
        val usual = prefs.getString("order", "")!!.split("|").ifEmpty { null }?.indexOf(matchApp)?.takeIf { it >= 0 } ?: APPS.indexOfFirst { it.name == matchApp }
        if (game != null && names.remove(matchApp)) names.add(usual.coerceIn(0, names.size), matchApp)
        prefs.edit().putString("order", names.joinToString("|")).apply()
    }

    private fun moveBy(step: Int) {
        val from = selected; val to = from + step
        if (to !in tiles.indices || tiles[to].isConsole || (game != null && tiles[to].name == matchApp)) return
        Collections.swap(tiles, from, to)
        for (i in listOf(from, to)) {
            bind(i)
        }
        cards[to].view.requestFocus()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        touched = true; lastKey = SystemClock.elapsedRealtime()
        if (quick.isNotEmpty() && e.keyCode in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)) main.postDelayed({ quick.forEach { it() } }, 120)
        if (cheerKey(e)) return true
        if (typed(e)) return true
        if (moving && e.action == KeyEvent.ACTION_DOWN) when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { moveBy(-1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { moveBy(1); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (e.repeatCount == 0) endMove(); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    // ---------- All apps ----------

    /** One app on the "All apps" page: tile is set for those that are also on the home screen. */
    private class Entry(val name: String, val info: ResolveInfo?, val tile: Tile?)

    private fun allEntries(): Pair<List<Entry>, List<Entry>> {
        val found = LinkedHashMap<String, ResolveInfo>()
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER))
            for (r in packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0))
                if (r.activityInfo.packageName != packageName) found.putIfAbsent(r.activityInfo.packageName, r)
        val home = orderedApps()
        val mine = home.mapNotNull { t ->
            val r = t.packages.firstNotNullOfOrNull(found::get)
            if (r == null && demo?.contains("apps") != true) null else Entry(t.name, r, t)
        }
        val taken = mine.flatMap { it.tile!!.packages }
        val rest = found.values.filter { it.activityInfo.packageName !in taken }.map { r -> Entry(r.loadLabel(packageManager).toString(), r, APPS.firstOrNull { r.activityInfo.packageName in it.packages }?.let(::worn)) }
        return mine to rest.sortedBy { it.name.lowercase() }
    }

    /** focus: package of the app to start on. */
    private fun openAllApps(focus: String? = null) {
        allAppCards.forEach { keyRules.remove(it.view) }
        val (mine, all) = allEntries()
        val (tcl, others) = all.partition { it.info?.activityInfo?.packageName?.startsWith(TCL) == true }
        val rest = others + tcl
        val glowBack = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        val glowFront = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        var shown = 0
        fun light(c: Int) {
            if (c == shown) return
            shown = c
            glowFront.animate().cancel()
            glowBack.setImageDrawable(glowFront.drawable); glowBack.alpha = glowFront.alpha
            glowFront.setImageBitmap(Artwork.ambient(c)); glowFront.colorFilter = Look.filter; glowBack.colorFilter = Look.filter; glowFront.alpha = 0f
            glowFront.animate().alpha(1f).setDuration(500)
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; setPadding(dp(104), dp(8), 0, dp(70)) }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(46)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false
            clipToPadding = false; addView(column)
        }
        val rows = ArrayList<List<Card>>()
        fun section(name: String, entries: List<Entry>) {
            if (entries.isEmpty()) return
            column.addView(text(14f, tone(190, 255, 255, 255), 500).apply { text = name }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(if (rows.isEmpty()) 4 else 22); bottomMargin = dp(14) })
            for (part in entries.chunked(4)) {
                val line = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
                rows.add(part.map { e ->
                    lateinit var c: Card
                    c = newCard(click = { openEntry(e) }) {
                        light(c.view.tag as? Int ?: Color.rgb(90, 100, 130))
                        scroll.post { scroll.smoothScrollTo(0, if (rows.firstOrNull()?.contains(c) == true) 0 else maxOf(0, line.top - dp(150))) }
                    }
                    bindEntry(c, e)
                    c.view.setOnLongClickListener { entryMenu(e, c, onHome = e in mine); true }
                    line.addView(c.cell, LinearLayout.LayoutParams(dp(CARD_W), dp(CARD_H)).apply { rightMargin = dp(16) })
                    c
                })
                column.addView(line, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(16) })
            }
        }
        section(LABEL, mine); section(tr("Other apps"), others); section(tr("TCL apps"), tcl)
        rows.forEachIndexed { y, line -> line.forEachIndexed { x, c ->
            fun go(to: Card?) { to?.view?.requestFocus() }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { go(line.getOrNull(x - 1)) }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { go(line.getOrNull(x + 1)) }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_UP) { rows.getOrNull(y - 1)?.let { go(it[minOf(x, it.lastIndex)]) } }
            c.view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { rows.getOrNull(y + 1)?.let { go(it[minOf(x, it.lastIndex)]) } }
        } }
        allAppCards = rows.flatten()

        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(this).apply { gravity = Gravity.BOTTOM; setPadding(dp(104), dp(34), 0, dp(12)) }
        head.addView(text(40f, weight = 600).apply { text = tr("All apps") })
        head.addView(text(16f, tone(150, 255, 255, 255)).apply { text = tr("%s installed", mine.size + rest.size) + "   \u00B7   " + tr("Hold OK on an app: add, move, change, remove") }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(16); bottomMargin = dp(7) })
        page.addView(head)
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        allApps.removeAllViews()
        for (v in listOf(glowBack, glowFront, page)) allApps.addView(v, FrameLayout.LayoutParams(-1, -1))
        allApps.visibility = View.VISIBLE; home.visibility = View.INVISIBLE
        page.alpha = 0f; page.translationY = dp(26).toFloat()
        page.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator())
        (allAppCards.getOrNull((mine + rest).indexOfFirst { focus != null && it.info?.activityInfo?.packageName == focus }) ?: allAppCards.firstOrNull())?.view?.requestFocus()
    }

    /** Opened by holding OK on an app: this is where the home screen is put together. */
    private fun entryMenu(e: Entry, c: Card, onHome: Boolean) {
        val pkg = e.info?.activityInfo?.packageName
        val tile = e.tile ?: pkg?.let(::ownTile) ?: return
        showPanel(e.name, if (onHome) tr("On Home") else tr("Not on Home"), listOfNotNull(
            if (onHome) tr("Move") to { closePanel(); closeAllApps(); val i = tiles.indexOfFirst { it.name == tile.name }; if (i >= 0) { select(i, animate = false); cards[i].view.requestFocus(); main.post { if (cards.getOrNull(i)?.view?.hasFocus() == true) startMove() } } } else null,
            if (onHome) tr("Change picture") to { dressApp(tile, { c.view }) { closePanel(); openAllApps(pkg) } } else null,
            (if (onHome) tr("Remove from Home") else tr("Add to Home")) to { closePanel(); if (setOnHome(tile, !onHome, tell = !onHome)) { openAllApps(pkg); if (onHome) removed(tile, { currentFocus }) { openAllApps(pkg) } } },
            pkg?.let { tr("App info") to { closePanel(); appInfo(it) } },
        )) { c.view }
    }

    /** Logo or banner fills the tile; an app that only has an icon gets it beside its name, on the colour of the icon. */
    private fun bindEntry(c: Card, e: Entry) {
        c.view.contentDescription = e.name
        outline(c, false)
        fun tint(accent: Int) { c.view.tag = accent; c.glow.setColorFilter(Artwork.mix(accent, Color.WHITE, .12f)) }
        val t = e.tile
        if (t != null && (t.dress.front != Front.AUTO || (t.dress.shade != null && logoId(t) == 0))) {
            tint(t.accent); val f = faceOn(t)
            c.face.setColor(f.colour); c.logo.setImageDrawable(f.picture); c.word.apply { text = f.word; textSize = Look.size(wordSize(f.word)); setTextColor(Cut.readable(t.ink, f.colour)) }
            return
        }
        if (t != null && logoId(t) != 0) {
            tint(t.accent); c.face.setColor(faceOf(t))
            c.logo.setImageDrawable(logoOf(t)); c.logo.scaleType = ImageView.ScaleType.FIT_CENTER; c.logo.setPadding(dp(24), dp(20), dp(24), dp(20))
            return
        }
        tint(t?.accent ?: Color.rgb(90, 100, 130)); c.face.setColor(tone(26, 28, 36))
        // Its name stands there until the picture has arrived.
        c.word.apply { setTextColor(INK); textSize = Look.size(16f); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(14), 0, dp(14), 0); text = e.name }
        val info = e.info?.activityInfo ?: return
        worker.execute {
            val banner = info.loadBanner(packageManager)?.let { bannerOf(info.packageName, it) }
            val icon = if (banner == null) info.loadIcon(packageManager) else null
            val colour = Artwork.mainColour(banner ?: icon!!)
            val made = icon?.let { tileFront.iconAndName(Icon.of(it, 216), e.name, 0, Artwork.mix(colour, Color.rgb(16, 18, 24), .66f), darkTiles()) }
            main.post {
                c.word.text = ""
                if (t == null) tint(colour)
                c.logo.setImageDrawable(banner ?: BitmapDrawable(resources, made!!.picture)); made?.let { c.face.setColor(it.colour) }
            }
        }
    }

    private fun openEntry(e: Entry) {
        val a = e.info?.activityInfo ?: return
        launch(Intent(Intent.ACTION_MAIN).setClassName(a.packageName, a.name), tr("Cannot open %s", e.name))
    }

    private fun closeAllApps() {
        allAppCards.forEach { keyRules.remove(it.view) }; allAppCards = emptyList()
        forgetSettings()
        (searchKeys.flatten() + hintViews).forEach { keyRules.remove(it) }; searchKeys = emptyList(); hintViews = emptyList(); filmsChanged = { }
        searchField?.let { keyRules.remove(it); keyboard().hideSoftInputFromWindow(it.windowToken, 0) }; searchField = null
        home.visibility = View.VISIBLE; allApps.visibility = View.GONE; allApps.removeAllViews()
        cards[selected].view.requestFocus()
        planLive()
    }

    // ---------- Search ----------

    private var searchField: EditText? = null
    private var searchKeys: List<List<View>> = emptyList()
    private var hintViews: List<View> = emptyList()

    /** From the results back to the keyboard. */
    private fun toKeys() { (searchKeys.lastOrNull()?.getOrNull(1) ?: searchField)?.requestFocus() }

    /** Letters from a real keyboard work while the drawn one is in use. */
    private fun typed(e: KeyEvent): Boolean {
        val f = searchField ?: return false
        if (f.hasFocus() || panel.visibility == View.VISIBLE || pages.open || filmPage.visibility == View.VISIBLE || e.action != KeyEvent.ACTION_DOWN) return false
        val c = e.unicodeChar
        val key = when { e.keyCode == KeyEvent.KEYCODE_DEL -> Keys.BACK; e.keyCode == KeyEvent.KEYCODE_SPACE -> Keys.SPACE; c > 32 && !Character.isISOControl(c) -> String(Character.toChars(c)); else -> return false }
        Keys.type(f.text.toString(), key)?.let { f.setText(it); f.setSelection(f.length()) }
        return true
    }

    private fun recent() = prefs.getString("recent", "")!!.split("\n").filter { it.isNotBlank() }
    private fun remember(words: String) { val w = words.trim(); if (w.length >= 2) prefs.edit().putString("recent", (listOf(w) + recent().filter { !it.equals(w, true) }).take(6).joinToString("\n")).apply() }

    /** Popular films and series that are in one's own apps, by the heading above them. */
    private var popular: List<Pair<String, List<Film>>> = emptyList()
    private var popularAt = 0L
    /** Titles many people look for, to finish what is being typed. */
    private var knownTitles: List<String> = emptyList()
    private var popularLand = ""
    /** The most recent ones; older ones are loaded again when needed. */
    private val posters = android.util.LruCache<String, Bitmap>(40)
    /** What was said aloud, until its film is found and chosen. */
    private var spoken: String? = null

    private fun keyboard() = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager

    /** Words go in at the top; below are matching apps, things being watched, and the apps to search in. */
    private fun openSearch() {
        allAppCards.forEach { keyRules.remove(it.view) }; allAppCards = emptyList()
        val entries = allEntries().let { it.first + it.second }
        fun box(f: Boolean) = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat(); setColor(tone(if (f) 46 else 26, 255, 255, 255)); setStroke(dp(if (f) 2 else 1), if (f) INK else tone(48, 255, 255, 255))
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(104), 0, dp(48), dp(14)) }
        val padHeight = 4 * 38 + 3 * 6 + 14 + 42
        var keysShown = true
        /** Makes room for the results while they are in use. */
        fun showKeys(yes: Boolean) {
            if (yes == keysShown) return
            keysShown = yes
            if (yes) (body.getChildAt(1) as? ScrollView)?.smoothScrollTo(0, 0)
            body.animate().translationY(if (yes) 0f else -dp(padHeight).toFloat()).setDuration(220).setInterpolator(DecelerateInterpolator())
            pad.animate().alpha(if (yes) 1f else 0f).setDuration(if (yes) 220 else 90)
        }
        val field = EditText(this).apply {
            textSize = 24f; typeface = outfit(500); setTextColor(INK)
            hint = tr("Films, series, videos or apps"); setHintTextColor(tone(120, 255, 255, 255))
            showSoftInputOnFocus = false // OK opens the keyboard of the TV, for typing with the phone
            isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(22), 0, dp(22), 0); background = box(false); contentDescription = tr("Search")
            setOnFocusChangeListener { _, f -> background = box(f); if (f) showKeys(true) }
        }
        searchField = field
        val mic = ImageView(this).apply {
            setImageResource(R.drawable.ic_mic); setColorFilter(INK); setPadding(dp(17), dp(17), dp(17), dp(17)); isFocusable = true; isClickable = true
            background = box(false); contentDescription = tr("Search by voice")
            setOnFocusChangeListener { _, f -> background = box(f); if (f) showKeys(true) }
            setOnClickListener { listen() }
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; setPadding(dp(104), dp(8), 0, dp(70)) }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(40)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false
            clipToPadding = false; addView(column)
        }
        // Suggestions above the keyboard: kinds of films to begin with, then titles that finish what is being typed.
        val hints = LinearLayout(this)
        val hintBox = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; addView(hints) }
        var hintNames: List<String> = emptyList()
        /** The kind of films that is shown instead of the usual page, and what was found. */
        var idea: String? = null; var ideaFilms: List<Pair<String, List<Film>>> = emptyList()
        var fresh: () -> Unit = { }

        var films: List<Film> = emptyList()
        /** What there is to say about the last question: nothing found, or no answer. */
        var note = ""; var failed = false; var retry: () -> Unit = { }
        fun show(words: String) {
            val at = allAppCards.firstOrNull { it.view.hasFocus() }?.view?.contentDescription
            if (at != null) toKeys()
            allAppCards.forEach { keyRules.remove(it.view) }
            column.removeAllViews()
            val rows = ArrayList<List<Card>>()
            fun <T> section(name: String, items: List<T>, click: (T) -> Unit, under: ((T) -> String)? = null, w: Int = CARD_W, h: Int = CARD_H, second: ((T, TextView) -> Unit)? = null, fill: (Card, T) -> Unit) {
                if (items.isEmpty()) return
                val top = rows.isEmpty()
                val head = text(14f, tone(190, 255, 255, 255), 500).apply { text = name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(700); if (name.isEmpty()) visibility = View.GONE }
                column.addView(head, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(if (top) 4 else 18); bottomMargin = dp(14) })
                val line = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
                rows.add(items.take(if (w < 150) 6 else 4).map { x ->
                    val c = newCard(w, h, if (h < 60) 12 else HALO, click = { remember(field.text.toString()); click(x) }) { showKeys(false); scroll.post { scroll.smoothScrollTo(0, if (top) 0 else maxOf(0, line.top - dp(110))) } }
                    fill(c, x)
                    line.addView(LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false
                        addView(c.cell, LinearLayout.LayoutParams(-1, dp(h)))
                        if (under != null) addView(text(14f, tone(215, 255, 255, 255)).apply { text = under(x); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(11) })
                        if (second != null) addView(text(12f, tone(150, 255, 255, 255)).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; second(x, this) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
                    }, LinearLayout.LayoutParams(dp(w), -2).apply { rightMargin = dp(16) })
                    c
                })
                column.addView(line, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(10) })
            }
            if (note.isNotEmpty()) column.addView(text(16f, weight = 500).apply { text = note; maxLines = 2; maxWidth = dp(780); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4); bottomMargin = dp(16) })
            if (failed) section("", listOf(tr("Try again")), { retry() }, w = 124, h = 46) { c, name ->
                c.view.contentDescription = name; c.face.setColor(tone(30, 32, 40)); outline(c, false); c.glow.setColorFilter(Color.rgb(150, 160, 200))
                c.word.apply { setTextColor(INK); textSize = Look.size(14f); text = name }
            }
            if (words.isBlank() && idea == null) section(tr("Recent searches"), recent().take(5).let { if (it.isEmpty()) it else it + FORGET }, {
                if (it == FORGET) { prefs.edit().remove("recent").apply(); toKeys(); show("") }
                else { field.setText(it); field.setSelection(it.length); allAppCards.firstOrNull()?.view?.requestFocus() }
            }, w = 124, h = 46) { c, r ->
                if (r != FORGET) c.view.setOnLongClickListener { prefs.edit().putString("recent", (recent() - r).joinToString("\n")).apply(); toKeys(); show(""); true }
                c.view.contentDescription = r; c.face.setColor(tone(30, 32, 40)); outline(c, false); c.glow.setColorFilter(Color.rgb(150, 160, 200))
                c.word.apply { setTextColor(INK); textSize = Look.size(14f); ellipsize = TextUtils.TruncateAt.END; setPadding(dp(10), 0, dp(10), 0); text = r }
            }
            section("App", entries.filter { Search.matches(it.name, words) }, { openEntry(it) }) { c, e -> bindEntry(c, e) }
            section(WATCH_LABEL, programs.indices.filter { Search.matches(programs[it].title, words) }, { resume(it) }, { programs[it].title }) { c, i ->
                val p = programs[i]
                c.view.contentDescription = p.title; c.face.setColor(tone(30, 32, 40)); outline(c, false)
                c.glow.setColorFilter(Artwork.mix(tileOf(p)?.accent ?: Color.rgb(90, 100, 130), Color.WHITE, .12f))
                c.logo.setImageDrawable(programCards.getOrNull(i)?.picture?.drawable)
            }
            for ((heading, list) in if (words.isBlank() && idea != null) ideaFilms else if (words.isBlank()) myList().chunked(6).mapIndexed { n, part -> (if (n == 0) tr("My list") else "") to part } + popular else listOf(tr("Films and series") to films)) section(heading, list, { filmMenu(it) }, { it.title }, 124, 184, if (Where.ready) { f, t -> offerLine(f, t) } else null) { c, f ->
                c.view.contentDescription = f.title; c.face.setColor(tone(30, 32, 40)); outline(c, false)
                c.glow.setColorFilter(Color.rgb(150, 160, 200)); c.logo.setImageBitmap(posters.get(f.id))
                // Its name stands in for a missing poster.
                c.word.apply { setTextColor(INK); textSize = Look.size(14f); maxLines = 4; setPadding(dp(10), 0, dp(10), 0); text = if (posters.get(f.id) != null) "" else f.title }
                if (posters.get(f.id) == null && !lookups.isShutdown) lookups.execute {
                    val b = WatchNext.poster(this, f.poster)
                    main.post { if (b != null) { posters.put(f.id, b); c.logo.setImageBitmap(b); c.word.text = "" } }
                }
            }
            if (words.isNotBlank()) section(tr("Search \u201C%s\u201D in", words.trim()), Search.apps.mapNotNull { a -> entries.firstOrNull { it.info?.activityInfo?.packageName == a } },
                { e -> searchIn(e.info!!.activityInfo.packageName, e.name, words) }) { c, e ->
                bindEntry(c, e); c.view.contentDescription = tr("Search in %s", e.name)
            }
            rows.forEachIndexed { y, line -> line.forEachIndexed { x, c ->
                fun go(to: Card?) { to?.view?.requestFocus() }
                c.view.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { go(line.getOrNull(x - 1)) }
                c.view.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { go(line.getOrNull(x + 1)) }
                c.view.onKey(KeyEvent.KEYCODE_DPAD_UP) { if (y == 0) toKeys() else rows[y - 1].let { go(it[minOf(x, it.lastIndex)]) } }
                c.view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { rows.getOrNull(y + 1)?.let { go(it[minOf(x, it.lastIndex)]) } }
            } }
            allAppCards = rows.flatten()
            scroll.scrollTo(0, 0)
            if (at != null) allAppCards.firstOrNull { it.view.contentDescription == at }?.view?.requestFocus()
        }
        fun choose(i: Films.Idea) {
            idea = i.name; ideaFilms = emptyList(); show("")
            val land = country()
            if (!lookups.isShutdown) lookups.execute {
                val mine = Service.values().filter(::has)
                val found = listOf(tr("%s: series", i.name) to Films.of(i, true, land, mine), tr("%s: films", i.name) to Films.of(i, false, land, mine)).filter { it.second.isNotEmpty() }
                main.post { if (searchField === field && idea == i.name && field.text.isBlank()) {
                    if (found.isEmpty()) { idea = null; show(""); say(if (online) tr("Nothing found") else tr("No internet")) } else { ideaFilms = found; show(""); if (hints.hasFocus()) allAppCards.firstOrNull()?.view?.requestFocus() }
                } }
            }
        }
        fun suggest() {
            val words = field.text.toString(); val ideas = if (words.isBlank() && Where.hasKey) Films.ideas else emptyList()
            val names = if (words.isBlank()) ideas.map { it.name } else Search.endings(words, recent() + programs.map { it.title } + myList().map { it.title } + entries.map { it.name } + knownTitles + films.map { it.title })
            if (names == hintNames) return
            if (hints.hasFocus()) searchKeys[0][0].requestFocus()
            hintViews.forEach { keyRules.remove(it) }; hintNames = names; hints.removeAllViews()
            hintViews = names.mapIndexed { i, name -> text(14f, weight = 500).apply {
                val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
                fun paint(f: Boolean) { bg.setColor(if (f) INK else Color.TRANSPARENT); bg.setStroke(dp(1), tone(if (f) 0 else 64, 255, 255, 255)); setTextColor(if (f) tone(16, 17, 22) else tone(225, 255, 255, 255)) }
                text = name; contentDescription = name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(260); gravity = Gravity.CENTER; background = bg; isFocusable = true; isClickable = true; setPadding(dp(14), 0, dp(14), 0); paint(false)
                setOnFocusChangeListener { _, f -> paint(f); if (f) showKeys(true) }
                setOnClickListener { if (ideas.isNotEmpty()) choose(ideas[i]) else { spoken = name; remember(name); field.setText(name); field.setSelection(name.length) } }
                onKey(KeyEvent.KEYCODE_DPAD_LEFT) { hintViews.getOrNull(i - 1)?.requestFocus() }; onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { hintViews.getOrNull(i + 1)?.requestFocus() }
                onKey(KeyEvent.KEYCODE_DPAD_UP) { field.requestFocus() }; onKey(KeyEvent.KEYCODE_DPAD_DOWN) { searchKeys[0][minOf(i, searchKeys[0].lastIndex)].requestFocus() }
                hints.addView(this, LinearLayout.LayoutParams(-2, dp(32)).apply { if (i > 0) leftMargin = dp(8) })
            } }
            hintBox.scrollTo(0, 0)
        }
        fresh = { suggest() }
        filmsChanged = { if (searchField === field && field.text.isBlank() && idea == null) show("") }
        // Asks half a second after the last letter.
        val ask = Runnable {
            val words = field.text.toString()
            // Without internet it says so at once; the question is asked all the same.
            if (words.trim().length >= 2 && films.isEmpty() && !online) { note = tr("No internet. Films and series cannot be searched right now."); failed = true; show(words) }
            if (words.trim().length >= 2 && !lookups.isShutdown) lookups.execute {
                if (searchField === field && field.text.toString() == words) {
                    val found = Films.find(words)
                    main.post { if (searchField === field && field.text.toString() == words) {
                        films = Search.exactFirst(found.orEmpty(), words) { it.title }; failed = found == null
                        note = if (found == null) (if (online) tr("The film search does not answer right now. Try again in a moment.") else tr("No internet. Films and series cannot be searched right now."))
                            else if (found.isEmpty()) tr("No films or series found for \u201C%s\u201D. Check the spelling, or search in an app.", words.trim()) else ""
                        show(words); suggest()
                        if (spoken == words) { spoken = null; (allAppCards.firstOrNull { it.view.contentDescription == films.firstOrNull()?.title } ?: allAppCards.firstOrNull())?.view?.requestFocus() }
                    } }
                }
            }
        }
        retry = { toKeys(); ask.run() }
        fun toResults() { scroll.scrollTo(0, 0); allAppCards.firstOrNull()?.let { keyboard().hideSoftInputFromWindow(field.windowToken, 0); it.view.requestFocus() } }

        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { }
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { }
            override fun afterTextChanged(s: android.text.Editable) { films = emptyList(); note = ""; failed = false; idea = null; show(s.toString()); fresh(); main.removeCallbacks(ask); main.postDelayed(ask, 500) }
        })
        field.setOnEditorActionListener { _, _, e -> if (e == null || e.action == KeyEvent.ACTION_DOWN) toResults(); true }
        field.setOnClickListener { keyboard().showSoftInput(field, 0) }
        field.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { mic.requestFocus() }
        field.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { (hintViews.firstOrNull() ?: searchKeys[0][0]).requestFocus() }
        field.onKey(KeyEvent.KEYCODE_DPAD_UP) { }
        mic.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { field.requestFocus() }
        mic.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { (hintViews.lastOrNull() ?: searchKeys[0].last()).requestFocus() }
        mic.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { }
        mic.onKey(KeyEvent.KEYCODE_DPAD_UP) { }

        pad.addView(hintBox, LinearLayout.LayoutParams(-1, dp(32)).apply { bottomMargin = dp(10) })
        var more = false
        searchKeys = Keys.rows(false).mapIndexed { y, row ->
            val line = LinearLayout(this)
            val views = row.indices.map { x ->
                val bg = GradientDrawable().apply { cornerRadius = dp(10).toFloat() }
                text(if (y < 3) 18f else 14f, weight = 500).apply {
                    text = row[x]; contentDescription = row[x]; gravity = Gravity.CENTER; isFocusable = true; isClickable = true; background = bg
                    fun paint(f: Boolean) { bg.setColor(if (f) INK else tone(24, 255, 255, 255)); setTextColor(if (f) tone(16, 17, 22) else INK) }
                    paint(false)
                    setOnFocusChangeListener { _, f -> paint(f); if (f) showKeys(true) }
                    setOnClickListener {
                        val key = Keys.rows(more)[y][x]
                        when (key) {
                            Keys.MORE, Keys.LETTERS -> { more = !more; Keys.rows(more).forEachIndexed { r, keys -> keys.forEachIndexed { i, k -> (searchKeys[r][i] as TextView).apply { text = k; contentDescription = k } } } }
                            Keys.DONE -> toResults()
                            else -> Keys.type(field.text.toString(), key)?.let { field.setText(it); field.setSelection(field.length()) }
                        }
                    }
                    onKey(KeyEvent.KEYCODE_DPAD_LEFT) { searchKeys[y].getOrNull(x - 1)?.requestFocus() }
                    onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { searchKeys[y].getOrNull(x + 1)?.requestFocus() }
                    onKey(KeyEvent.KEYCODE_DPAD_UP) { if (y > 0) searchKeys[y - 1][Keys.across(y, x, y - 1)].requestFocus() else (hintViews.getOrNull(minOf(x, hintViews.lastIndex)) ?: if (x >= 10) mic else field).requestFocus() }
                    onKey(KeyEvent.KEYCODE_DPAD_DOWN) { if (y < 3) searchKeys[y + 1][Keys.across(y, x, y + 1)].requestFocus() else toResults() }
                }
            }
            // Equal columns, and wide keys that also cover the gaps between them.
            val unit = (960 - 104 - 48 - 6 * (Keys.COLUMNS - 1)) / Keys.COLUMNS.toFloat()
            views.forEachIndexed { x, v -> val n = Keys.spans(y)[x]; line.addView(v, LinearLayout.LayoutParams(dp(unit * n + 6 * (n - 1)), dp(38)).apply { if (x > 0) leftMargin = dp(6) }) }
            pad.addView(line, LinearLayout.LayoutParams(-1, dp(38)).apply { if (y > 0) topMargin = dp(6) })
            views
        }

        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(LinearLayout(this).apply {
            setPadding(dp(104), dp(40), dp(48), dp(20))
            addView(field, LinearLayout.LayoutParams(0, dp(60), 1f)); addView(mic, LinearLayout.LayoutParams(dp(60), dp(60)).apply { leftMargin = dp(12) })
        })
        body.addView(pad, LinearLayout.LayoutParams(-1, dp(padHeight)))
        body.addView(scroll, LinearLayout.LayoutParams(-1, dp(420)))
        // Cut off below the search box, so the results slide away under it.
        page.addView(FrameLayout(this).apply { addView(body, FrameLayout.LayoutParams(-1, dp(padHeight + 420))) }, LinearLayout.LayoutParams(-1, 0, 1f))
        allApps.removeAllViews()
        allApps.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY; setImageBitmap(Artwork.ambient(Color.rgb(86, 98, 150))); colorFilter = Look.filter }, FrameLayout.LayoutParams(-1, -1))
        allApps.addView(page, FrameLayout.LayoutParams(-1, -1))
        allApps.visibility = View.VISIBLE; home.visibility = View.INVISIBLE
        searchKeys[1][4].requestFocus()
        show(""); suggest()
        val land = country()
        if ((popular.isEmpty() || land != popularLand || SystemClock.elapsedRealtime() - popularAt > 6 * 3_600_000L) && !lookups.isShutdown) lookups.execute {
            val mine = Service.values().filter(::has)
            val p = (listOf(tr("Popular films in your apps") to Films.popular(false, land, mine), tr("Popular series in your apps") to Films.popular(true, land, mine)).filter { it.second.isNotEmpty() })
                .ifEmpty { listOf(tr("Popular this week") to Films.popular()).filter { it.second.isNotEmpty() } }
                .let { list -> programs.firstOrNull()?.let { now -> Films.like(now.title, now.season != null || now.episode != null).ifEmpty { null }?.let { listOf(tr("Because you watch %s", now.title) to it) } }.orEmpty() + list }
            val week = Films.popular().map { it.title }
            main.post { knownTitles = (p.flatMap { it.second }.map { it.title } + week).distinct(); if (p.isNotEmpty()) { popular = p; popularAt = SystemClock.elapsedRealtime(); popularLand = land; if (searchField === field && field.text.isBlank()) show("") } }
        }
    }

    private fun searchIn(pkg: String, name: String, words: String) = launch(Intent(Intent.ACTION_VIEW, Search.link(pkg, words)).setPackage(pkg), tr("Cannot search in %s", name))

    private fun country() = prefs.getString("country", BuildConfig.COUNTRY)!!

    /** The service that has it, below its poster. */
    private fun offerLine(f: Film, t: TextView) {
        val land = country()
        t.text = "…"
        if (!lookups.isShutdown) lookups.execute {
            val o = offerOf(f.id, land)
            main.post { t.text = o?.line.orEmpty()
                // Green: here. Yellow: only in another country.
                if (o?.services?.isNotEmpty() == true) t.setTextColor(GREEN) else if (o?.abroad?.isNotEmpty() == true) t.setTextColor(YELLOW) }
        }
    }

    private var filmOpen: Film? = null

    /** Where this film can be watched, with the way straight to it where there is one. */
    private fun filmMenu(f: Film) {
        if (Where.hasKey && "/" in f.id) return openFilm(f)
        val from = allAppCards.firstOrNull { it.view.hasFocus() }
        filmOpen = f
        showPanel(f.title, "${f.detail}\n" + tr("Checking where to watch it…"), listOf(tr("Close") to { closePanel() })) { from?.view }
        val land = country()
        if (!lookups.isShutdown) lookups.execute {
            val offer = offerOf(f.id, land); val links = Where.links(f.id)
            main.post { if (!isDestroyed && filmOpen === f && panel.visibility == View.VISIBLE) showOffer(f, offer, links, land) { from?.view } }
        }
    }

    private fun has(s: Service) = try { packageManager.getApplicationInfo(s.pkg, 0); true } catch (e: Exception) { false }

    /** The buttons that lead to a film: its own page in an app, else that app's search, else just the app. */
    private fun ways(name: String, offer: Offer?, links: Links): List<Pair<String, () -> Unit>> {
        /** sure: it is known to be there. */
        fun way(s: Service, sure: Boolean): Pair<String, () -> Unit>? {
            if (!has(s)) return if (sure) tr("Install %s", s.label) to { closePanel(); launch(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${s.pkg}")), tr("Play Store not available")) } else null
            val page = links.of(s)
            return when {
                page != null -> (if (sure) tr("Open in %s", s.label) else tr("Try in %s", s.label)) to { closePanel()
                    launch(Intent(Intent.ACTION_VIEW, Uri.parse(page)).setPackage(s.pkg).putExtra("source", "30"), tr("Cannot open %s", s.label)) }
                s.pkg in Search.apps -> tr("Search in %s", s.label) to { closePanel(); searchIn(s.pkg, s.label, name) }
                sure -> tr("Open %s", s.label) to { closePanel(); packageManager.getLeanbackLaunchIntentForPackage(s.pkg)?.let { launch(it, tr("Cannot open %s", s.label)) }; Unit }
                else -> null
            }
        }
        if (offer == null) return Service.values().mapNotNull { way(it, false) }
        if (offer.services.isNotEmpty()) return offer.services.mapNotNull { way(it, true) }
        if (offer.abroad.isEmpty()) return emptyList()
        val vpn = vpnApp()?.let { (pkg, name) -> appIntent(pkg)?.let { i -> (if (vpnOn) tr("%s (on)", name) else tr("Open %s", name)) to { closePanel(); launch(i, tr("Cannot open %s", name)) } } }
        return listOfNotNull(vpn) + offer.abroad.keys.filter(::has).take(2).mapNotNull { way(it, true) }
    }

    private fun youTube(name: String): Pair<String, () -> Unit> = tr("Search on YouTube") to { closePanel(); searchIn(YOUTUBE, "YouTube", name) }

    /** Without a key: a small panel with places to try. */
    private fun showOffer(f: Film, offer: Offer?, links: Links, land: String, from: () -> View?) {
        val name = offer?.title?.ifEmpty { null } ?: f.title
        val about = if (offer == null) tr("Not sure which service has it. You can try here:") else if (offer.services.isNotEmpty()) tr("Included in %s", offer.services.joinToString(", ") { it.label }) else tr("Not included in your apps (%s)", Where.countryName(land))
        showPanel(name, "${f.detail}\n$about", ways(name, offer, links) + listOf(youTube(name), tr("Close") to { closePanel() }), slide = false, back = from)
    }

    // ---------- Page of a film ----------

    /** The cards on the page of a film, whose key rules have to go with them. */
    private var filmViews: List<View> = emptyList()
    /** The films that led to this one, so that Back goes through them. */
    private val filmTrail = ArrayList<Film>()

    private fun myList() = Films.fromText(prefs.getString("my_list", "[]")!!)

    /**
     * Poster on the left; what it is about and where it can be watched beside it; rating and people on the right; similar titles below.
     * Fills up as the answers come in.
     */
    private fun openFilm(f: Film) {
        filmOpen = f; filmViews.forEach { keyRules.remove(it) }; filmViews = emptyList()
        val land = country()
        val picture = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        fun shade(o: GradientDrawable.Orientation, vararg alphas: Int) = View(this).apply { background = GradientDrawable(o, alphas.map { tone(if (Look.light && it > 0) it + (255 - it) / 4 else it, 8, 9, 12) }.toIntArray()) }
        val sheet = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; setPadding(dp(104), dp(44), dp(44), dp(40)) }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; clipChildren = false; addView(sheet) }
        val top = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
        sheet.addView(top, LinearLayout.LayoutParams(-1, -2))

        // Left: the poster
        val poster = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(tone(30, 32, 40)) }; clipToOutline = true
            setImageBitmap(posters.get(f.id))
        }
        top.addView(poster, LinearLayout.LayoutParams(dp(208), dp(312)))

        // Middle: what it is, and the buttons in line with the foot of the poster
        val middle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; minimumHeight = dp(312) }
        top.addView(middle, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(28); rightMargin = dp(20) })
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun add(v: View, gap: Int) = column.addView(v, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(gap) })
        val kinds = Chips().apply { show(listOf(if (f.series) tr("Series") else tr("Film"))) }
        val facts = text(14f, tone(210, 255, 255, 255), 450).apply { text = f.year; maxLines = 1 }
        val about = text(14f, tone(222, 255, 255, 255)).apply { maxLines = if (Look.large) 3 else 4; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(dp(4).toFloat(), 1f); visibility = View.GONE }
        val status = text(14f, tone(190, 255, 255, 255), 600).apply { text = tr("Checking where to watch it…"); maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        val places = text(14f, tone(200, 255, 255, 255)).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(dp(3).toFloat(), 1f); visibility = View.GONE }
        val buttons = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
        column.addView(kinds)
        val head = text(titleSize(f.title), weight = 600).apply { text = f.title; letterSpacing = -.02f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        add(head, 10)
        add(facts, 6); add(about, 12); add(status, 12); add(places, 5)
        middle.addView(column, LinearLayout.LayoutParams(-1, -2))
        middle.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f)) // long texts make the page longer instead of running into the buttons
        middle.addView(buttons, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })

        // Right: rating and people
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top.addView(right, LinearLayout.LayoutParams(dp(196), -2))
        val rating = text(40f, weight = 700).apply { letterSpacing = -.03f }; val votes = text(14f, tone(180, 255, 255, 255))
        val score = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.INVISIBLE
            addView(LinearLayout(context).apply { gravity = Gravity.BOTTOM; addView(rating); addView(text(18f, tone(170, 255, 255, 255)).apply { text = "/10" }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(2); bottomMargin = dp(5) }) }); addView(votes) }
        right.addView(score, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(12) })
        val people = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.INVISIBLE; setPadding(dp(14), dp(12), dp(12), dp(4))
            background = glassCard(18) }
        right.addView(people, LinearLayout.LayoutParams(-1, -2))
        val more = filmButton(tr("Full cast"), small = true) { }.apply { visibility = View.INVISIBLE; gravity = Gravity.CENTER }
        right.addView(more, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(8) })

        // Below: similar titles
        val heading = text(18f, weight = 600).apply { text = if (f.series) tr("Similar series") else tr("Similar films"); visibility = View.INVISIBLE }
        val line = LinearLayout(this).apply { clipChildren = false; clipToPadding = false }
        sheet.addView(heading, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(28) }); sheet.addView(line, LinearLayout.LayoutParams(-2, dp(232)).apply { topMargin = dp(16) })
        val cards = ArrayList<Card>()

        /** What stands beside what: buttons, then the cast; the similar titles below. */
        fun toButton() { (buttons.getChildAt(0) ?: more).requestFocus() }
        fun wire() {
            filmViews.forEach { keyRules.remove(it) }
            val row = (0 until buttons.childCount).map(buttons::getChildAt) + listOf(more).filter { it.visibility == View.VISIBLE }
            row.forEachIndexed { i, v ->
                v.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { row.getOrNull(i - 1)?.requestFocus() }; v.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { row.getOrNull(i + 1)?.requestFocus() }
                v.onKey(KeyEvent.KEYCODE_DPAD_UP) { }; v.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { cards.firstOrNull()?.view?.requestFocus() }
            }
            cards.forEachIndexed { i, c ->
                c.view.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { cards.getOrNull(i - 1)?.view?.requestFocus() }; c.view.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { cards.getOrNull(i + 1)?.view?.requestFocus() }
                c.view.onKey(KeyEvent.KEYCODE_DPAD_UP) { toButton() }; c.view.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { }
            }
            filmViews = row + cards.map { it.view }
        }
        fun listed() = myList().any { it.id == f.id }
        fun fill(ways: List<Pair<String, () -> Unit>>, busy: Boolean = false) {
            // Whoever is already looking further down stays there.
            val take = filmPage.visibility == View.VISIBLE && panel.visibility != View.VISIBLE && (buttons.hasFocus() || !filmPage.hasFocus())
            val at = (0 until buttons.childCount).firstOrNull { buttons.getChildAt(it).hasFocus() && buttons.getChildAt(it).tag == "list" }
            buttons.removeAllViews()
            val room = dp(960 - 148 - 208 - 48 - 196); var used = 0
            fun put(v: View) { v.measure(0, 0); if (buttons.childCount > 0 && used + v.measuredWidth > room) return; used += v.measuredWidth + dp(8); buttons.addView(v, LinearLayout.LayoutParams(-2, -2).apply { if (buttons.childCount > 0) leftMargin = dp(8) }) }
            lateinit var mine: TextView
            var brief = false // only the sign, when the others need the room
            fun name() { mine.text = (if (listed()) "✓" else "+") + if (brief) "" else "  " + tr("My list"); mine.contentDescription = (if (listed()) "✓ " else "") + tr("My list") }
            mine = filmButton("") { val l = myList(); prefs.edit().putString("my_list", Films.toText(if (listed()) l.filter { it.id != f.id } else (listOf(f) + l).take(40))).apply(); name() }.apply { tag = "list" }; name()
            val all = if (busy) ways.take(1) else ways; val each = all.map { (label, go) -> filmButton(label, go = go) }
            brief = (each.take(3) + mine).sumOf { it.measure(0, 0); it.measuredWidth + dp(8) } > room; name()
            put(each[0]); if (!brief) put(mine); each.drop(1).forEach(::put); if (brief) { val last = buttons.getChildAt(buttons.childCount - 1); mine.measure(0, 0); if (buttons.childCount > 1 && used + mine.measuredWidth > room) { buttons.removeView(last); used -= last.measuredWidth + dp(8) }; put(mine) }
            wire()
            if (take) (if (at != null) mine else buttons.getChildAt(0)).requestFocus()
        }
        filmPage.removeAllViews()
        filmPage.addView(picture, FrameLayout.LayoutParams(-1, -1))
        filmPage.addView(shade(GradientDrawable.Orientation.LEFT_RIGHT, 215, 190, 125, 110, 185), FrameLayout.LayoutParams(-1, -1))
        filmPage.addView(shade(GradientDrawable.Orientation.BOTTOM_TOP, 250, 200, 70, 30), FrameLayout.LayoutParams(-1, -1))
        filmPage.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        sheet.addView(text(12f, tone(120, 255, 255, 255)).apply { text = tr("Data: TMDB, JustWatch") }, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.END })
        filmPage.visibility = View.VISIBLE; allApps.visibility = View.INVISIBLE
        fill(listOf(tr("One moment…") to { }), busy = true)
        top.alpha = 0f; top.translationY = dp(18).toFloat()
        top.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator())

        var details: Films.Details? = null; var offer: Offer? = null; var links = Links(); var open = 2
        // The pages in the apps come from a slow place: waited for only a moment, added later if they still come.
        var linksIn = false; var shown = false
        /** Runs in the background, then done on the page if it is still this film's. */
        fun <T> ask(question: () -> T, done: (T) -> Unit) { if (!filmWork.isShutdown) filmWork.execute {
            val answer = question()
            main.post { if (!isDestroyed && filmOpen === f && filmPage.indexOfChild(scroll) >= 0) done(answer) }
        } }
        fun arrived() {
            if (open > 0 || !linksIn || filmOpen !== f) return
            shown = true
            val o = offer; val here = Where.countryName(land)
            status.text = when {
                o == null -> tr("Not sure which service has it")
                o.services.isNotEmpty() -> tr("Included in %s", o.services.joinToString(", ") { it.label })
                o.abroad.isNotEmpty() -> tr("Not in your apps in %s, but with the VPN", here)
                else -> tr("Not in your apps")
            }
            if (o != null) status.setTextColor(if (o.services.isNotEmpty()) GREEN else if (o.abroad.isNotEmpty()) YELLOW else INK)
            if (o != null) places.text = (o.abroad.entries.take(2).map { (s, at) -> val start = if (o.services.isEmpty()) "" else tr("With the VPN, "); (3 downTo 1).map { n -> "$start${s.label}:  ${Where.countryList(at, n)}" }.let { all -> all.firstOrNull { places.paint.measureText(it) < dp(345) } ?: all.last() } } + listOfNotNull(
                o.others.ifEmpty { null }?.let { tr("Also in: %s", it.take(3).joinToString(", ")) },
                o.paid.ifEmpty { null }?.let { tr("To rent or buy: %s", it.take(3).joinToString(", ")) })).take(2).joinToString("\n")
            places.visibility = if (places.text.isEmpty()) View.GONE else View.VISIBLE; if (places.text.isNotEmpty()) about.maxLines = if (head.lineCount > 1 || Look.large) 2 else 3
            val trailer = details?.trailer?.let { key -> "Trailer" to { launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")).setPackage(YOUTUBE), tr("Cannot open %s", "YouTube")) } }
            fill(ways(f.title, o, links) + (trailer ?: youTube(f.title)))
        }
        fun person(p: Films.Person) = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            val face = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tone(60, 255, 255, 255)) }; clipToOutline = true }
            addView(face, LinearLayout.LayoutParams(dp(25), dp(25)))
            addView(text(14f, weight = 500).apply { text = p.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = dp(9) })
            // The face sits in the upper part of these portraits.
            if (p.face != null) ask({ WatchNext.poster(context, p.face, 100, toDraw = true)?.let { b -> Bitmap.createBitmap(b, 0, minOf(b.height / 12, maxOf(0, b.height - b.width)), b.width, minOf(b.width, b.height)) } }) { b -> if (b != null) face.setImageBitmap(b) }
        }
        ask({ Films.details(f.id, land) }) { d ->
            details = d
            if (d != null) {
                kinds.show(d.kinds.ifEmpty { listOf(if (f.series) tr("Series") else tr("Film")) })
                facts.text = listOfNotNull(if (f.series) tr("Series") else null, d.land.takeIf { it.length == 2 }?.let(Where::countryName), f.year.ifEmpty { null }, d.age.ifEmpty { null }, d.length).joinToString("  ·  ")
                about.text = d.about; about.visibility = if (d.about.isEmpty()) View.GONE else View.VISIBLE
                if (d.rating > 0) {
                    rating.text = String.format(Lang.locale, "%.1f", d.rating); rating.setTextColor(if (d.rating >= 7) GREEN else if (d.rating >= 5) YELLOW else tone(255, 120, 110)); votes.text = tr("%s ratings", Films.short(d.votes)); score.visibility = View.VISIBLE
                } else score.visibility = View.GONE
                fun title(name: String, gap: Int) = people.addView(text(12f, tone(170, 255, 255, 255), 600).apply { text = name.uppercase(Lang.locale); letterSpacing = .06f }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(gap); bottomMargin = dp(6) })
                val makers = d.makers.take(1)
                if (makers.isNotEmpty()) { title(if (f.series) tr("Created by") else tr("Director"), 0); makers.forEach { people.addView(person(it), LinearLayout.LayoutParams(-1, dp(25))) } }
                if (d.cast.isNotEmpty()) { title(tr("Cast"), if (makers.isEmpty()) 0 else 11); d.cast.take(if (makers.isEmpty()) 5 else 3).forEach { people.addView(person(it), LinearLayout.LayoutParams(-1, dp(25)).apply { bottomMargin = dp(6) }) } }
                if (people.childCount > 0) people.visibility = View.VISIBLE
                if (d.cast.size > 3) {
                    more.visibility = View.VISIBLE
                    more.setOnClickListener { showPanel(tr("Cast"), f.title, listOf(tr("Close") to { closePanel() }), body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL
                        d.cast.take(8).forEach { p -> addView(text(14f, weight = 500).apply { text = p.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }); addView(text(12f, tone(160, 255, 255, 255)).apply { text = p.role; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(7) }) } }) { more } }
                }
                if (d.similar.isNotEmpty()) {
                    heading.visibility = View.VISIBLE
                    d.similar.forEach { x ->
                        val c = newCard(FILM_W, FILM_H, click = { filmTrail.add(f); openFilm(x) }) { v -> scroll.post { if (v.hasFocus()) scroll.smoothScrollTo(0, sheet.height) } } // not when it only passes by
                        c.view.contentDescription = x.title; c.face.setColor(tone(30, 32, 40)); outline(c, false); c.glow.setColorFilter(Color.rgb(150, 160, 200)); c.logo.setImageBitmap(posters.get(x.id))
                        c.word.apply { setTextColor(INK); textSize = Look.size(14f); maxLines = 4; setPadding(dp(10), 0, dp(10), 0); text = if (posters.get(x.id) != null) "" else x.title }
                        if (posters.get(x.id) == null) ask({ WatchNext.poster(this, x.poster) }) { b -> if (b != null) { posters.put(x.id, b); c.logo.setImageBitmap(b); c.word.text = "" } }
                        line.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false
                            addView(c.cell, LinearLayout.LayoutParams(-1, dp(FILM_H)))
                            addView(text(14f, tone(215, 255, 255, 255)).apply { text = x.title; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
                        }, LinearLayout.LayoutParams(dp(FILM_W), -2).apply { if (cards.isNotEmpty()) leftMargin = dp(13) })
                        cards.add(c)
                    }
                }
                wire()
            }
            ask({ (d?.backdrop ?: f.poster).let { WatchNext.poster(this, it, 1920) } }) { b -> if (b != null) { picture.setImageBitmap(b); picture.animate().alpha(1f).setDuration(450) } }
            open--; arrived()
        }
        // The search shows small posters; here it is larger.
        ask({ WatchNext.poster(this, f.poster.replace("/w342/", "/w500/"), 500) }) { b -> if (b != null) poster.setImageBitmap(b) }
        ask({ offerOf(f.id, land) }) { offer = it; open--; arrived() }
        ask({ Where.links(f.id) }) { links = it; linksIn = true; if (!shown || (it != Links() && buttons.getChildAt(0)?.hasFocus() == true)) arrived() }
        main.postDelayed({ if (!linksIn && !isDestroyed) { linksIn = true; arrived() } }, 2500)
    }

    /** A long word gets a little smaller instead of being cut. */
    internal fun TextView.fit(room: Int) { val wide = paint.measureText(text.toString()); if (wide > room) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize * maxOf(.78f, room / wide)) }

    internal fun filmButton(label: String, small: Boolean = false, go: () -> Unit) = text(14f, weight = 500).apply {
        text = label; layoutParams = LinearLayout.LayoutParams(-2, -2); isFocusable = true; isClickable = true; maxLines = 1; if (small) setPadding(dp(16), 0, dp(16), 0) else setPadding(dp(18), dp(11), dp(18), dp(11))
        val bg = GradientDrawable().apply { cornerRadius = dp(24).toFloat() }
        background = bg
        fun paint(f: Boolean) {
            bg.glass(f)
            setTextColor(if (f) tone(16, 17, 22) else INK)
        }
        paint(false)
        setOnClickListener { go() }
        setOnFocusChangeListener { v, f ->
            paint(f); v.animate().scaleX(if (f) 1.05f else 1f).scaleY(if (f) 1.05f else 1f).setDuration(140)
            if (f) (filmPage.getChildAt(3) as? ScrollView)?.smoothScrollTo(0, 0)
        }
    }

    /** Back: to the film that led here, if there was one. all: straight to the search. */
    private fun closeFilm(all: Boolean = false) {
        if (filmPage.visibility != View.VISIBLE) return
        if (all) filmTrail.firstOrNull()?.let { filmOpen = it } else filmTrail.removeLastOrNull()?.let { return openFilm(it) }
        filmTrail.clear(); filmViews.forEach { keyRules.remove(it) }; filmViews = emptyList()
        val name = filmOpen?.title; filmOpen = null
        allApps.visibility = View.VISIBLE
        filmsChanged()
        val from = allAppCards.firstOrNull { it.view.contentDescription == name }?.view
        if (from != null) from.requestFocus() else toKeys()
        filmPage.visibility = View.GONE; filmPage.removeAllViews()
    }

    /** Set by the search page: shows one's own list again after it may have changed. */
    private var filmsChanged: () -> Unit = { }

    /** Google's own voice input; it hands back what it understood. */
    @Suppress("DEPRECATION")
    private fun listen() = try {
        startActivityForResult(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).setPackage("com.google.android.katniss")
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 2)
    } catch (e: Exception) { say(tr("Voice search not available")) }

    @Deprecated("Fine for a single screen")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val words = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        if (code == 2 && result == RESULT_OK && allApps.visibility == View.VISIBLE) searchField?.let { spoken = words; it.setText(words); it.setSelection(it.length()) }
    }
}
