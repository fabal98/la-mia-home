package app.tvhome

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * The first start: language, place, keyboard, apps, what is connected, the key for films, the pictures of the apps, the clock, the screensaver and sport. Every step can be left as it is, and the whole can be skipped.
 * On the left what it is about and how to go on, on the right the choices.
 */
internal class Setup(private val a: MainActivity) {
    /** One line on the right. Exactly one of value and on is shown. */
    class Choice(val name: String, val about: String, val value: () -> String = { "" }, val on: (() -> Boolean)? = null, val click: () -> Unit)
    private class Step(val title: String, val about: String, val start: Int = 0, val choices: List<Choice>, val small: Small? = null)
    /** A small TV above the choices. about: a sentence for each. reached: shows one of them; reset: shows again what is chosen now. */
    private class Small(val view: View, val about: List<String>, val reached: (Int) -> Unit, val reset: () -> Unit)

    val box = FrameLayout(a).apply { visibility = View.GONE }
    val open get() = box.visibility == View.VISIBLE
    private var at = 0
    /** The steps in their order. A box without inputs is not asked about them, nor anybody about the key when one is built in. */
    private var pages = (0..7).toList()
    /** The town that was entered on the computer before the app was built, else that of the TV's time zone, once it is known. */
    private var guess: Spot? = if (BuildConfig.PLACE_KNOWN) Spot(BuildConfig.PLACE, BuildConfig.LATITUDE, BuildConfig.LONGITUDE, land = BuildConfig.COUNTRY) else null
    private var views: List<View> = emptyList()
    private var refresh: List<() -> Unit> = emptyList()
    private lateinit var next: View
    private lateinit var skip: View

    private fun dp(v: Int) = a.dp(v)

    private fun step(n: Int): Step = when (n) {
        0 -> Lang.NAMES.toList().let { all -> Step(tr("Welcome"), tr("A few questions, and the home screen is yours. Which language do you prefer?"), all.indexOfFirst { it.first == Lang.code },
            all.map { (code, name) -> Choice(name, "", { if (code == Lang.code) "✓" else "" }) { if (code == Lang.code) go(1) else a.setupLanguage(code) } }) }
        1 -> Step(tr("Where is the TV?"), tr("For the weather, the light in the screensaver and where films are available. Only the position of the town is sent to Open-Meteo, never yours."), choices = listOfNotNull(
            guess?.let { s -> Choice(s.name, if (BuildConfig.PLACE_KNOWN) tr("As entered on the computer") else tr("The town of the TV's time zone"), { if (Weather.chosen(a) && Weather.spot(a).name == s.name) "✓" else "" }) { a.setPlace(s, land = true); go(at + 1) } },
            Choice(tr("Another place"), tr("Type the name of a town"), { if (Weather.chosen(a) && Weather.spot(a).name != guess?.name) Weather.spot(a).name else "" }) { val before = Weather.spot(a); a.choosePlace { if (Weather.spot(a) != before) next else focused() } },
            Choice(tr("Temperature"), tr("Celsius or Fahrenheit"), { if (Weather.fahrenheit) "°F" else "°C" }) { a.swapDegrees() }))
        2 -> Keys.Layout.values().toList().let { all -> Step(tr("Keyboard"), tr("The order of the letters in the search."), all.indexOf(Keys.layout),
            all.map { l -> Choice(l.title, l.rows[0].take(6).uppercase().toList().joinToString(" ") + " \u2026" + l.special.let { if (it.isEmpty()) "" else "    $it" }, { if (l == Keys.layout) "✓" else "" }) { a.setKeyboard(l); go(at + 1) } }) }
        3 -> Step(tr("Your apps"), tr("Turn on what should be on the home screen. You can move the apps later by holding OK."), choices = a.setupApps())
        PORTS -> Step(tr("HDMI inputs"), tr("What is connected to the TV? A console gets a tile of its own while it is on. Leave open what you do not know."), choices = a.setupPorts { focused() })
        KEY -> Step(tr("Film details"), tr("With a free key from TMDB you get film pages, posters, and where a film can be watched. No key yet? Just continue: you can add it at any time."), choices = listOf(
            Choice(tr("Enter the key"), tr("Also shows how to get one"), { if (Where.hasOwnKey) "✓" else "" }) { a.chooseKey { focused() } }))
        // The 3D pictures are not finished: only for those who have them already.
        4 -> Pictures.values().filter { it != Pictures.SOLID || it == Artwork.pictures }.let { all -> Step(tr("App pictures"), tr("Choose what you see behind your apps. The small TV shows how it looks."), all.indexOf(Artwork.pictures),
            all.map { p -> Choice(p.title, "", { if (p == Artwork.pictures) "✓" else "" }) { a.choosePictures(p); go(at + 1) } }, Preview(a).let { v -> Small(v, all.map { it.about }, { v.show(all[it]) }, { v.show(Artwork.pictures) }) }) }
        5 -> ClockFace.values().toList().let { all -> Step(tr("Clock style"), tr("Choose how the time is shown. The small TV shows how it looks."), all.indexOf(ClockFace.now),
            all.map { f -> Choice(f.title, "", { if (f == ClockFace.now) "✓" else "" }) { a.chooseClock(f); go(at + 1) } }, Preview(a).let { v -> Small(v, all.map { it.about }, { v.clock = all[it] }, { v.show(Artwork.pictures); v.clock = ClockFace.now }) }) }
        // Those that work at once: the others need a key or a folder, or are not finished.
        6 -> Saver.KINDS.filter { it == Saver.kind(a) || it != Saver.SOLID && it != Saver.OWN && (it != Saver.FILMS || Where.hasKey) }.let { all -> Step(tr("Screensaver"), tr("Choose what the TV shows when nobody uses it. You turn it on in the settings, under Screensaver."), all.indexOf(Saver.kind(a)),
            all.map { k -> Choice(Saver.kindName(k), "", { if (k == Saver.kind(a)) "✓" else "" }) { Saver.set(a, "saver", k); go(at + 1) } }, SaverPreview(a).let { v -> Small(v, all.map(a::aboutSaver), { v.show(all[it]) }, { v.show(Saver.kind(a)) }) }) }
        else -> Step(tr("Your sport"), tr("Follow as many teams, leagues, drivers and players as you like. You see what comes next, scores and results. No sport? Just finish."), choices = Group.values().map { g ->
            Choice(g.title, "", { Following.list(a).filter { Leagues.of(it.league)?.group == g }.let { l -> if (l.size == 1) l[0].name else if (l.isEmpty()) "" else "${l.size}" } }) { a.follows.group(g, null) { focused() } } })
    }
    private fun focused() = views.getOrNull(line)
    private var line = 0

    fun start(from: Int = 0) {
        for (v in listOf(a.home as ViewGroup, a.allApps)) v.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        a.home.visibility = View.INVISIBLE; box.visibility = View.VISIBLE
        go(from)
        if (!BuildConfig.PLACE_KNOWN && !a.lookups.isShutdown) a.lookups.execute { val s = Weather.town(); a.main.post { if (!a.isDestroyed && s != null) {
            guess = s
            // Not while somebody is in the middle of it.
            if (open && at == 1 && !a.panelOpen) { val row = views.indexOfFirst { it.hasFocus() }; go(1); if (row < 0) next.requestFocus() }
        } } }
    }

    private fun clear() { (views + listOfNotNull(if (::next.isInitialized) next else null, if (::skip.isInitialized) skip else null)).forEach { a.keyRules.remove(it) } }

    private fun go(n: Int) {
        // The TV may tell of its inputs a moment after the start: asked anew as long as that step is still to come.
        if (n <= 4) pages = listOfNotNull(0, 1, 2, 3, if (a.hasPorts) PORTS else null, if (Where.hasKey && !Where.hasOwnKey) null else KEY, 4, 5, 6, 7)
        if (n >= pages.size) return finish()
        clear(); at = n; val s = step(pages[n]); line = maxOf(0, s.start)
        val left = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        left.addView(a.text(14f, tone(170, 255, 255, 255), 500).apply { text = "${n + 1} / ${pages.size}" })
        left.addView(a.text(40f, weight = 600).apply { text = s.title; maxLines = 2 }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val preview = s.small
        // With a preview the sentence changes with what is selected, in a place that is always as high.
        val told = a.text(16f, tone(205, 255, 255, 255)).apply { text = s.about; setLineSpacing(dp(4).toFloat(), 1f); if (preview != null) minLines = if (Look.large) 4 else 3 }
        left.addView(told, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        next = button(if (n == pages.size - 1) tr("Finish") else tr("Continue"), reached = { if (preview != null) { preview.reset(); told.text = s.about } }) { go(at + 1) }
        skip = button(tr("Skip the setup"), quiet = true) { a.showPanel(tr("Skip the setup?"), tr("You find the questions again in the settings, under General."), listOf(tr("Go on with the questions") to { a.closePanel() }, tr("Skip the setup") to { a.closePanel(); finish() })) { next } }
        left.addView(next, LinearLayout.LayoutParams(dp(250), dp(54)).apply { topMargin = dp(30) })
        if (n < pages.size - 1) left.addView(skip, LinearLayout.LayoutParams(dp(250), dp(44)).apply { topMargin = dp(26) })
        val note = a.text(14f, tone(160, 255, 255, 255)).apply { text = tr("You can change all of this later in the settings.") }

        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; if (preview == null) setPadding(0, dp(48), 0, dp(48)) else setPadding(0, dp(6), 0, dp(12)) }
        val scroll = ScrollView(a).apply { isVerticalScrollBarEnabled = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(40)); overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; addView(column) }
        val made = s.choices.mapIndexed { i, c -> row(c, i, scroll, if (preview == null) 190 else 100) { if (preview != null) { preview.reached(i); told.text = preview.about[i] } }
            .also { column.addView(it.first, LinearLayout.LayoutParams(-1, dp(if (preview == null) 62 else 46)).apply { bottomMargin = dp(if (preview == null) 8 else 6) }) } }
        views = made.map { it.first }; refresh = made.map { it.second }

        next.onKeys(right = { views.getOrNull(line)?.requestFocus() }, down = { if (skip.parent != null) skip.requestFocus() })
        skip.onKeys(right = { views.getOrNull(line)?.requestFocus() }, up = { next.requestFocus() })
        box.removeAllViews(); box.setBackgroundColor(tone(8, 9, 12))
        box.addView(ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_XY; setImageBitmap(Artwork.ambient(Color.rgb(86, 98, 150))); colorFilter = Look.filter }, FrameLayout.LayoutParams(-1, -1))
        box.addView(left, FrameLayout.LayoutParams(dp(350), -2, Gravity.CENTER_VERTICAL).apply { leftMargin = dp(64) })
        box.addView(note, FrameLayout.LayoutParams(dp(350), -2, Gravity.BOTTOM).apply { leftMargin = dp(64); bottomMargin = dp(30) })
        box.addView(scroll, FrameLayout.LayoutParams(-1, -1).apply { leftMargin = dp(478); rightMargin = dp(48); if (preview != null) topMargin = dp(36 + 244 + 8) })
        preview?.let { box.addView(it.view, FrameLayout.LayoutParams(dp(434), dp(244)).apply { leftMargin = dp(478); topMargin = dp(36) }) }
        for (v in listOfNotNull(left, scroll, preview?.view)) { v.alpha = 0f; v.animate().alpha(1f).setDuration(220).setInterpolator(DecelerateInterpolator()) }
        // "Continue" has the focus, so that OK alone leads through; the choices are one step to the right.
        next.requestFocus()
    }

    private fun View.onKeys(up: () -> Unit = { }, down: () -> Unit = { }, left: () -> Unit = { }, right: () -> Unit = { }) = with(a) {
        onKey(KeyEvent.KEYCODE_DPAD_UP, up); onKey(KeyEvent.KEYCODE_DPAD_DOWN, down); onKey(KeyEvent.KEYCODE_DPAD_LEFT, left); onKey(KeyEvent.KEYCODE_DPAD_RIGHT, right)
    }

    private fun button(name: String, quiet: Boolean = false, reached: () -> Unit = { }, click: () -> Unit): View {
        val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
        return a.text(if (quiet) 14f else 16f, weight = 500).apply {
            fun paint(f: Boolean) { if (quiet && !f) { bg.setColor(Color.TRANSPARENT); bg.setStroke(0, 0) } else with(a) { bg.glass(f) }; setTextColor(if (f) tone(16, 17, 22) else if (quiet) tone(190, 255, 255, 255) else INK) }
            text = name; maxLines = 1; with(a) { fit(dp(210)) }; gravity = Gravity.CENTER_VERTICAL; background = bg; isFocusable = true; isClickable = true; setPadding(dp(20), 0, dp(20), 0); paint(false)
            setOnFocusChangeListener { _, f -> paint(f); if (f) reached() }; setOnClickListener { click() }
        }
    }

    private fun row(c: Choice, i: Int, scroll: ScrollView, above: Int, reached: () -> Unit): Pair<View, () -> Unit> {
        val bg = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
        val title = a.text(16f, weight = 500).apply { text = c.name; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        val small = a.text(14f).apply { text = c.about; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; if (c.about.isEmpty()) visibility = View.GONE }
        val state = a.text(16f, weight = 500).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(150) }
        val track = GradientDrawable().apply { cornerRadius = dp(12).toFloat() }
        val knob = View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) } }
        val switch = FrameLayout(a).apply { background = track; addView(knob, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER_VERTICAL).apply { leftMargin = dp(3) }) }
        val view = LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL; isFocusable = true; isClickable = true; background = bg; setPadding(dp(20), 0, dp(20), 0)
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(small, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(14) })
            if (c.on != null) addView(switch, LinearLayout.LayoutParams(dp(42), dp(24))) else addView(state)
        }
        fun paint() {
            val f = view.hasFocus(); val ink = if (f) tone(16, 17, 22) else INK; val yes = c.on?.invoke() == true
            with(a) { bg.glass(f) }; title.setTextColor(ink); state.setTextColor(ink); small.setTextColor(if (f) tone(84, 87, 96) else tone(160, 255, 255, 255))
            state.text = c.value(); track.setColor(if (yes) Color.rgb(48, 190, 88) else if (f) tone(176, 179, 188) else tone(70, 255, 255, 255)); knob.translationX = if (yes) dp(18).toFloat() else 0f
            view.contentDescription = listOf(c.name, if (c.on == null) c.value() else if (yes) tr("On") else tr("Off")).filter { it.isNotEmpty() }.joinToString(", ")
        }
        view.setOnFocusChangeListener { _, f -> paint(); if (f) { line = i; scroll.smoothScrollTo(0, if (i == 0) 0 else maxOf(0, view.top - dp(above))); reached() } }
        view.setOnClickListener { c.click(); if (open) refresh() }
        view.onKeys(up = { views.getOrNull(i - 1)?.requestFocus() }, down = { views.getOrNull(i + 1)?.requestFocus() }, left = { next.requestFocus() })
        paint()
        return view to ::paint
    }

    fun refresh() = refresh.forEach { it() }

    fun back() { if (at > 0) go(at - 1) else skip.requestFocus() }

    private fun finish() {
        clear(); views = emptyList(); refresh = emptyList()
        box.visibility = View.GONE; box.removeAllViews()
        for (v in listOf(a.home as ViewGroup, a.allApps)) v.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        a.setupDone(guess)
    }

    private companion object { const val PORTS = 8; const val KEY = 9 }
}
