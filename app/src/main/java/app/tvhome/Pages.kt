package app.tvhome

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.LocalDate

/** Where the texts begin, from the left edge of the screen. */
private const val MARGIN = 104

/**
 * The pages for sport and for the consoles, in the look of the page of a film: facts and a large title on top, buttons, and rows of cards below.
 * A page is built again whenever something new arrives; the place one was at is kept by the name of the card.
 */
internal class Pages(private val a: MainActivity) {
    val box = FrameLayout(a).apply { visibility = View.GONE; clipChildren = false }
    val open get() = box.visibility == View.VISIBLE
    private var from: () -> View? = { null }
    private var build: () -> Unit = { }
    private var renew: () -> Unit = { }
    /** Changes with every page, so that answers for an old one are dropped. */
    private var number = 0
    private val rows = ArrayList<List<View>>()
    private lateinit var scroll: ScrollView
    private lateinit var sheet: LinearLayout
    private val pictures = android.util.LruCache<String, Bitmap>(40)
    fun forget() = pictures.evictAll()

    private fun dp(v: Int) = a.dp(v)
    private fun text(size: Float, color: Int = INK, weight: Int = 400) = a.text(size, color, weight)
    private val quiet get() = tone(185, 255, 255, 255)

    private fun <T> ask(question: () -> T, done: (T) -> Unit) { val mine = number; if (!a.lookups.isShutdown) a.lookups.execute { val x = question(); a.main.post { if (!a.isDestroyed && open && mine == number) done(x) } } }

    private fun start(back: () -> View?, make: () -> Unit) {
        number++; from = back; build = make; renew = { }
        a.home.visibility = View.INVISIBLE; for (v in listOf(a.home as ViewGroup, a.allApps)) v.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        box.setBackgroundColor(tone(8, 9, 12)); box.removeAllViews(); rows.clear(); box.visibility = View.VISIBLE
        make(); rows.firstOrNull()?.firstOrNull()?.requestFocus()
        sheet.alpha = 0f; sheet.translationY = dp(18).toFloat()
        sheet.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator())
    }

    fun close() {
        if (!open) return
        number++
        rows.flatten().forEach { a.keyRules.remove(it) }; rows.clear()
        for (v in listOf(a.home as ViewGroup, a.allApps)) v.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (a.allApps.visibility != View.VISIBLE) a.home.visibility = View.VISIBLE
        (from() ?: a.cards[a.selected].view).requestFocus()
        box.visibility = View.GONE; box.removeAllViews()
    }

    /** Every minute. */
    fun tick() { if (open) renew() }

    /** Focus for the time after a side panel: the card with this name, else the first. */
    private fun at(name: CharSequence?): View? = rows.flatten().firstOrNull { it.contentDescription == name } ?: rows.firstOrNull()?.firstOrNull()

    /** Empties the page, lets `fill` put it together, and goes back to where one was. */
    private fun page(picture: Bitmap?, turned: Boolean = false, fill: () -> Unit) {
        val name = rows.flatten().firstOrNull { it.hasFocus() }?.contentDescription; val again = box.childCount > 0; val y = if (again) scroll.scrollY else 0
        rows.flatten().forEach { a.keyRules.remove(it) }; rows.clear()
        sheet = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; setPadding(dp(MARGIN), dp(44), dp(44), dp(40)) }
        scroll = ScrollView(a).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; clipChildren = false; addView(sheet) }
        fill()
        // The new page goes over the old one before that is taken away, so that the focus never falls through to nothing.
        val old = (0 until box.childCount).map(box::getChildAt)
        if (picture != null) box.addView(ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(picture); if (turned) colorFilter = Look.filter }, FrameLayout.LayoutParams(-1, -1))
        box.addView(View(a).apply { background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, listOf(250, 215, 120, 70).map { tone(if (Look.light) it + (255 - it) / 4 else it, 8, 9, 12) }.toIntArray()) }, FrameLayout.LayoutParams(-1, -1))
        box.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        wire()
        if (again) { if (a.panel.visibility != View.VISIBLE) at(name)?.requestFocus(); scroll.post { scroll.scrollTo(0, y) } }
        old.forEach(box::removeView)
    }

    private fun wire() {
        fun middle(v: View): Int { val p = IntArray(2); v.getLocationInWindow(p); return p[0] + v.width / 2 }
        rows.forEachIndexed { r, row -> row.forEachIndexed { i, v -> with(a) {
            v.onKey(KeyEvent.KEYCODE_DPAD_LEFT) { row.getOrNull(i - 1)?.requestFocus() }
            v.onKey(KeyEvent.KEYCODE_DPAD_RIGHT) { row.getOrNull(i + 1)?.requestFocus() }
            v.onKey(KeyEvent.KEYCODE_DPAD_UP) { rows.getOrNull(r - 1)?.let { l -> (if (r == 1) l.firstOrNull() else l.minByOrNull { Math.abs(middle(it) - middle(v)) })?.requestFocus() } }
            v.onKey(KeyEvent.KEYCODE_DPAD_DOWN) { rows.getOrNull(r + 1)?.let { l -> (if (r == 0) l.firstOrNull() else l.minByOrNull { Math.abs(middle(it) - middle(v)) })?.requestFocus() } }
        } } }
    }

    // ---------- Pieces ----------

    private fun add(v: View, gap: Int = 0, w: Int = -2, h: Int = -2) = sheet.addView(v, LinearLayout.LayoutParams(w, h).apply { topMargin = dp(gap) })

    private fun buttons(all: List<Pair<String, () -> Unit>>): LinearLayout {
        val line = LinearLayout(a).apply { clipChildren = false; clipToPadding = false }
        rows.add(all.mapIndexed { i, (name, go) -> a.filmButton(name, go = go).apply {
            contentDescription = name; line.addView(this, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) leftMargin = dp(8) })
            val paint = onFocusChangeListener
            setOnFocusChangeListener { v, f -> paint.onFocusChange(v, f); if (f) scroll.smoothScrollTo(0, 0) }
        } })
        return line
    }

    /** A sheet of glass that can be reached with the arrows. */
    private fun card(name: String, w: Int, h: Int, body: View, pad: Int = 16, click: () -> Unit) = FrameLayout(a).apply {
        val bg = a.glassCard(18); background = bg; clipToOutline = true; isFocusable = true; isClickable = true; contentDescription = name
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); addView(body, FrameLayout.LayoutParams(-1, -1)); layoutParams = LinearLayout.LayoutParams((dp(w) * (1 + (Look.room - 1) / 2)).toInt(), (dp(h) * Look.room).toInt())
        setOnClickListener { click() }
        setOnFocusChangeListener { v, f ->
            bg.setStroke(dp(if (f) 2 else 1), if (f) INK else tone(48, 255, 255, 255))
            v.animate().scaleX(if (f) 1.03f else 1f).scaleY(if (f) 1.03f else 1f).setDuration(140); v.translationZ = if (f) 1f else 0f
            if (f) show(v)
        }
    }

    /** Brings the row of a card, with its heading, to the upper part of the screen. */
    private fun show(v: View) { val mine = scroll; mine.post {
        if (!v.hasFocus()) return@post
        val r = android.graphics.Rect(0, 0, v.width, v.height); mine.offsetDescendantRectToMyCoords(v, r)
        mine.smoothScrollTo(0, maxOf(0, minOf(r.top - dp(80), r.bottom - mine.height + dp(60)).let { if (v.height > mine.height / 2) r.top - dp(80) else it }))
    } }

    /** Runs to both edges of the screen. What was passed fades out in the margin on the left; a chosen card never lies there. */
    private inner class Row(line: View) : HorizontalScrollView(a) {
        init { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFocusable = false; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(dp(MARGIN)); addView(line) }
        override fun getRightFadingEdgeStrength() = super.getRightFadingEdgeStrength() * .3f
    }

    private fun row(heading: String, all: List<View>) {
        if (all.isEmpty()) return
        add(text(17f, weight = 600).apply { text = heading }, 30)
        val line = LinearLayout(a).apply { clipChildren = false; clipToPadding = false; setPadding(dp(MARGIN), dp(12), dp(44), dp(8)) }
        all.forEachIndexed { i, v -> line.addView(v, (v.layoutParams as LinearLayout.LayoutParams).apply { if (i > 0) leftMargin = dp(13) }) }
        sheet.addView(Row(line), LinearLayout.LayoutParams(-1, -2).apply { leftMargin = -dp(MARGIN); rightMargin = -dp(44) })
        rows.add(all)
    }

    private fun column(fill: LinearLayout.() -> Unit) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; fill() }
    private fun LinearLayout.put(v: View, gap: Int = 0, w: Int = -1, h: Int = -2) = addView(v, LinearLayout.LayoutParams(w, h).apply { topMargin = dp(gap) })
    private fun small(name: String) = text(10.5f, tone(170, 255, 255, 255), 600).apply { text = name.uppercase(Lang.locale); letterSpacing = .06f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private fun one(size: Float, words: String, color: Int = INK, weight: Int = 400) = text(size, color, weight).apply { text = words; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private fun many(size: Float, words: String, lines: Int, color: Int = INK, weight: Int = 400) = text(size, color, weight).apply { text = words; maxLines = lines; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(dp(2).toFloat(), 1f) }

    private fun picture(address: String, width: Int, into: ImageView) {
        if (address.isEmpty()) return
        pictures.get(address)?.let { return into.setImageBitmap(it) }
        ask({ WatchNext.poster(a, address, width) }) { b -> if (b != null) { pictures.put(address, b); into.setImageBitmap(b) } }
    }

    private fun badge(m: Match, home: Boolean, into: ImageView) = ask({ Football.badge(m, home, true) }) { b -> if (b != null) into.setImageBitmap(b) }

    // ---------- Sport ----------

    private var info: Pair<String, MatchInfo>? = null
    /** What is known about the leagues, for the pages that show them. */
    private val events = HashMap<String, List<Event>>()
    private val tables = HashMap<String, List<Table>>()
    private val live get() = tone(92, 224, 132)
    /** The pages one came from, each with the card one was at. */
    private val ups = ArrayList<() -> Unit>()
    fun back() { val go = ups.removeLastOrNull(); if (go != null) go() else close() }
    fun leave() { ups.clear(); close() }

    /** Opens a page on top of this one. */
    private fun deeper(again: () -> Unit, next: () -> Unit) {
        val name = rows.flatten().firstOrNull { it.hasFocus() }?.contentDescription; val y = scroll.scrollY
        ups.add { again(); at(name)?.requestFocus(); val mine = scroll; mine.post { mine.scrollTo(0, y) } }
        next()
    }

    private var sportOpen = false
    /** New matches or a new choice: the open page shows them. */
    fun arrived() { if (open && sportOpen) build() }
    fun changed() { if (open && sportOpen) renew() }

    private fun startSport(back: () -> View?, colour: Int = Color.rgb(70, 110, 96), load: () -> Unit, fill: () -> Unit) {
        val picture = Artwork.ambient(colour); sportOpen = true
        start(back) { page(picture, turned = true) { fill(); add(text(10.5f, tone(120, 255, 255, 255)).apply { text = tr("Data: %s", "ESPN") }, 24) } }
        load(); renew = { build(); load() }
    }

    private fun isToday(m: Match, now: Long) = m.start <= now || java.time.Instant.ofEpochMilli(m.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == LocalDate.now()

    /** Everything that is followed: today, what comes next, and the leagues behind it. */
    fun sport(back: () -> View?) {
        startSport(back, load = { }) {
            val now = System.currentTimeMillis(); val l = Following.list(a).filter { it.on }; val mine = a.matches.filter { it.end > now }
            val (today, later) = mine.partition { isToday(it, now) }
            add(text(42f, weight = 600).apply { text = tr("My sport"); letterSpacing = -.02f })
            add(many(15f, when { l.isEmpty() -> tr("Follow teams, leagues, drivers and players. Their games, results and tables are then here."); mine.isEmpty() -> tr("Nothing is planned in the next days."); today.isEmpty() -> tr("Nothing today."); else -> l.map { it.name }.distinct().let { it.take(6).joinToString("   ·   ") + if (it.size > 6) "   +${it.size - 6}" else "" } }, 2, quiet), 10)
            val again = { sport(from) }
            add(buttons(listOfNotNull(if (a.prefs.getBoolean("calendar", true) && l.isNotEmpty()) tr("Calendar") to { deeper(again) { week(from) } } else null, tr("What I follow") to { a.follows.open { at(tr("What I follow")) } }, hideButton())), 20)
            row(tr("Today"), today.sortedBy { if (Fan.playing(it, now, a::over)) 0 else if (!a.over(it)) 1 else 2 }.take(14).map { gameCard(it, again) })
            // Of a whole league only the next few, or one's own team would be hard to find.
            row(tr("Coming next"), (later.filter { it.own }.take(12) + later.filter { !it.own }.groupBy { it.path }.values.flatMap { it.take(3) }).sortedBy { it.start }.map { gameCard(it, again) })
            // A football team plays where its matches are, not only in the league in which it was chosen.
            row(tr("Results and tables"), l.flatMap { f -> val own = Leagues.of(f.league); if (f.whole || own?.group != Group.FOOTBALL) listOfNotNull(own) else a.matches.filter { it.homeId == f.id || it.awayId == f.id }.mapNotNull { Leagues.of(it.path) }.distinct().ifEmpty { listOfNotNull(own) } }.distinctBy { it.path }.map { x -> card(x.name, 190, 92, column { put(small(x.group.title)); put(many(15.5f, x.name, 2, weight = 600), 7) }, 14) { deeper(again) { league(x, from) } } })
        }
    }

    private var planned: List<Match>? = null

    /** The next seven days, one row for each. */
    private fun week(back: () -> View?) {
        startSport(back, load = { ask({ Fan.week(a) }) { l -> if (planned != l) { planned = l; build() } } }) {
            val now = System.currentTimeMillis(); val l = planned; val days = Fan.days(l ?: a.matches, now); val today = LocalDate.now()
            add(text(42f, weight = 600).apply { text = tr("Calendar"); letterSpacing = -.02f })
            add(many(15f, if (l == null) tr("One moment…") else if (days.isEmpty()) tr("Nothing is planned in the next days.") else tr("The next seven days of everything you follow."), 2, quiet), 10)
            add(buttons(listOf(tr("What I follow") to { a.follows.open { at(tr("What I follow")) } }, hideButton())), 20)
            for ((d, games) in days) {
                val name = when (d) { today -> tr("Today"); today.plusDays(1) -> tr("Tomorrow"); else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", Lang.locale)).replaceFirstChar { it.titlecase(Lang.locale) } }
                row(name, games.sortedBy { !it.own }.take(24).sortedBy { it.start }.map { m -> gameCard(m, { week(from) }, plain = true) })
            }
        }
    }

    private fun hideButton() = (if (a.hidesScore()) tr("Show results") else tr("Hide results")) to {
        val i = rows[0].indexOfFirst { it.hasFocus() }; a.prefs.edit().putBoolean("hide_score", !a.hidesScore()).apply(); a.showMatch(); build(); rows[0].getOrNull(i)?.requestFocus(); Unit }

    private fun state(m: Match, now: Long): Pair<String, Boolean> {
        val s = a.result(m) ?: m.score.takeIf { !a.hidesScore() }; val on = Fan.playing(m, now, a::over)
        return (if (s != null) s.state else if (on) tr("Live") else if (a.over(m)) tr("Finished") else m.day(now)) to on
    }

    /** plain: only the time, where the day stands above. */
    private fun gameCard(m: Match, again: () -> Unit, plain: Boolean = false): View {
        val now = System.currentTimeMillis(); val s = a.result(m) ?: m.score.takeIf { !a.hidesScore() }; val (all, on) = state(m, now); val words = if (plain && m.timeKnown && !m.long && all == m.day(now) && now < m.start) Clock.time(m.start) else all
        return card(m.teams, 262, 116, column {
            put(small(m.league))
            if (m.event) { put(many(15.5f, m.title, 2, weight = 600), 8); if (m.note.isNotEmpty() && !a.hidesScore()) put(one(12.5f, m.note, quiet), 3) }
            else for (home in listOf(true, false)) put(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
                val b = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; addView(b, LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(9) }); badge(m, home, b)
                addView(one(15f, if (home) m.host else m.guest, weight = 600), LinearLayout.LayoutParams(0, -2, 1f)); if (s != null) addView(one(15f, "${if (home) s.home else s.away}", weight = 600)) }, if (home) 8 else 3)
            put(one(12.5f, if (on) "●  $words" else words, if (on) live else quiet, 500), 5)
        }, 13) { deeper(again) { match(m, from) } }
    }

    /** One game, race or bout. */
    fun match(first: Match, back: () -> View?) {
        val l = Leagues.of(first.path)
        fun now() = a.matches.firstOrNull { it.key == first.key } ?: first
        info = info?.takeIf { it.first == first.id }
        startSport(back, load = {
            if (first.group == Group.FOOTBALL) ask({ Football.info(first) }) { i -> if (i != null && info != first.id to i) { info = first.id to i; build() } }
            else if (l != null) { if (first.event) know(l) else ask({ Sports.tables(l) }) { t -> if (tables.put(l.path, t) != t) build() } }
            // A game that is only opened here is not asked for by the home screen.
            if (!first.event && first.id.isNotEmpty() && System.currentTimeMillis() > first.start && !a.over(first)) ask({ Football.score(first) }) { s -> if (s != null && a.scores.put(first.key, s) != s) build() }
        }) { if (first.event) fillEvent(now()) else fillSport(now()) }
    }

    private fun know(l: League) { ask({ Sports.events(l) }) { e -> if (events.put(l.path, e) != e) build() } }

    private fun appButton(m: Match) = a.orderedApps().firstOrNull { it.name == m.app.ifEmpty { a.usualApp } }?.let { (if (a.installed(it) != null) tr("Open %s", it.name) else tr("Install %s", it.name)) to { a.open(it) } }
    private fun leagueButton(m: Match) = Leagues.of(m.path)?.let { l -> tr("Results and tables") to { deeper({ match(m, from) }) { league(l, from) } } }

    /** A race weekend, a tournament or an evening of fights. */
    private fun fillEvent(m: Match) {
        val now = System.currentTimeMillis(); val hidden = a.hidesScore(); val l = Leagues.of(m.path); val (words, on) = state(m, now)
        val e = events[m.path].orEmpty().firstOrNull { it.id.isNotEmpty() && (m.id == it.id || m.id.startsWith(it.id + "/")) }
        add(a.Chips().apply { show(listOfNotNull(m.league, if (on) "●  $words" else words, if (m.start - now < 24 * 3_600_000L) Football.countdown(m, now) else null)) })
        add(many(if (m.title.length > 26) 34f else 42f, m.title, 2, weight = 600).apply { letterSpacing = -.02f; maxWidth = dp(700) }, 14)
        if (m.note.isNotEmpty() && !hidden) add(one(17f, m.note, quiet, 500), 8)
        add(buttons(listOfNotNull(appButton(m), hideButton(), leagueButton(m))), 20)
        if (e != null) parts(e, now, if (l?.kind == Kind.FIGHT) tr("Fights") else if (l?.kind == Kind.TENNIS) tr("Matches|t") else tr("The weekend"))
        if (!hidden) (if (l?.kind == Kind.GOLF) e?.table else e?.table ?: tables[m.path])?.let(::tableRows)
    }

    private fun parts(e: Event, now: Long, heading: String) {
        if (e.league.kind == Kind.GOLF) return
        val mine = Following.list(a).filter { it.league == e.league.path }.map { it.id }.toSet()
        row(heading, (if (e.league.kind == Kind.FIGHT) e.parts.reversed() else e.parts.sortedBy { p -> if (p.people.any { it in mine } && !p.over) 0 else 1 }).take(16).map { p -> card("${p.name}, ${Sports.day(p.start, now)}", 236, 104, column {
            put(small(p.round.ifEmpty { if (e.league.kind == Kind.RACE) e.league.name else e.name })); put(one(15.5f, p.name, weight = 600), 8)
            put(one(12.5f, if (p.over) (if (a.hidesScore() || p.result.isEmpty()) tr("Finished") else p.result) else (if (p.live) "●  " else "") + p.time(now) + if (p.live && p.result.isNotEmpty() && !a.hidesScore()) "   ${p.result}" else "", if (p.live) live else quiet, 500), 6)
        }, 14) { } })
    }

    /** Tables as cards next to each other, ten lines on each. */
    private fun tableRows(all: List<Table>) {
        val mine = Following.list(a).map { it.id }.toSet()
        row(all.singleOrNull()?.name?.takeIf { it == tr("World ranking") } ?: tr("Table"), all.filter { it.rows.isNotEmpty() }.flatMap { t -> t.rows.take(40).chunked(10).mapIndexed { n, part -> card("${t.name} $n", 268, 318, column {
            put(small(if (n == 0 && all.size > 1) t.name else "")); put(View(a), h = dp(4))
            part.forEach { s -> put(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; val me = s.id in mine; val w = if (me) 600 else 400; val ink = if (me) INK else quiet
                if (me) background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(tone(34, 255, 255, 255)) }; setPadding(dp(8), 0, dp(8), 0)
                addView(one(12.5f, "${s.rank}", ink, w), LinearLayout.LayoutParams(dp(26), -2)); addView(one(13.5f, s.name, ink, w), LinearLayout.LayoutParams(0, -2, 1f)); addView(one(13.5f, s.value, ink, w), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) }) }, h = dp(27)) }
        }, 12) { } } })
    }

    /** What a league plays next, what it has played, and its table. */
    private fun league(l: League, back: () -> View?) {
        startSport(back, load = { know(l); ask({ Sports.tables(l) }) { t -> if (tables.put(l.path, t) != t) build() } }) {
            val now = System.currentTimeMillis(); val known = events[l.path]; val e = known?.firstOrNull(); val again = { league(l, from) }
            add(a.Chips().apply { show(listOf(l.group.title)) })
            add(text(42f, weight = 600).apply { text = l.name; letterSpacing = -.02f }, 12)
            if (known == null) add(text(14f, quiet).apply { text = tr("One moment…") }, 8) else if (e == null && tables[l.path].isNullOrEmpty()) add(text(14f, quiet).apply { text = tr("Nothing is planned in the next days.") }, 8)
            val whole = Follow.league(l); val follows = Following.has(a, whole)
            add(buttons(listOf((if (follows) tr("Following") + "   ✓" else tr("Follow everything")) to { Following.toggle(a, whole); a.refreshMatches(); build(); rows[0].firstOrNull()?.requestFocus(); Unit }, hideButton())), 20)
            if (e != null) {
                row(tr("Coming next"), e.games.filter { !it.over }.take(14).map { gameCard(it, again) })
                // Something with several days or parts: the first one is open, the others follow as cards.
                val opened = e.parts.isNotEmpty() && l.kind != Kind.GOLF
                if (opened) parts(e, now, "${e.name}   ·   ${Sports.day(e.start, now)}")
                if (l.kind != Kind.TEAMS) row(if (opened) tr("Later") else tr("Coming next"), known.drop(if (opened) 1 else 0).take(8).map { x -> val m = Match(x.start, l.kind != Kind.GOLF && l.kind != Kind.TENNIS, "", "", "", "", l.name, x.id, l.path, x.name, end = x.end); gameCard(m, again) })
                if (!a.hidesScore()) row(tr("Results"), e.games.filter { it.over }.take(14).map { gameCard(it, again) })
            }
            if (!a.hidesScore()) (tables[l.path].orEmpty().ifEmpty { e?.table.orEmpty() }).let(::tableRows)
        }
    }

    private fun fillSport(m: Match) {
        val now = System.currentTimeMillis(); val know = info?.takeIf { it.first == m.id }?.second
        val hidden = a.hidesScore(); val began = now >= m.start
        val score = a.result(m) ?: m.score.takeIf { !hidden }
        val top = LinearLayout(a).apply { clipChildren = false; clipToPadding = false }
        val left = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        left.put(a.Chips().apply { show(listOfNotNull(m.league.ifEmpty { null }, score?.let { if (it.live) "●  ${it.state}" else it.state } ?: m.day(now), if (score == null && m.start - now < 24 * 3_600_000L) Football.countdown(m, now) else null)) }, w = -2)
        // Badge, score or time, badge
        left.put(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            fun side(home: Boolean, name: String, form: String) = column {
                gravity = Gravity.CENTER_HORIZONTAL
                val b = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = name }; put(b, w = dp(92), h = dp(92)); badge(m, home, b)
                put(one(17f, name, weight = 600).apply { gravity = Gravity.CENTER }, 10)
                if (form.isNotEmpty() && !began) put(LinearLayout(a).apply { gravity = Gravity.CENTER; form.takeLast(5).forEach { r -> addView(View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (r == 'W') live else if (r == 'D') tone(130, 255, 255, 255) else tone(255, 120, 110)) } }, LinearLayout.LayoutParams(dp(7), dp(7)).apply { leftMargin = dp(3); rightMargin = dp(3) }) } }, 9)
            }
            addView(side(true, m.host, know?.homeForm.orEmpty()), LinearLayout.LayoutParams(dp(150), -2))
            addView(text(if (score != null) 58f else 40f, weight = if (score != null) 600 else 300).apply { gravity = Gravity.CENTER; maxLines = 1; letterSpacing = -.02f; text = if (score != null) "${score.home} – ${score.away}" else if (m.timeKnown && !began) Clock.time(m.start) else "–" }, LinearLayout.LayoutParams(dp(172), -2))
            addView(side(false, m.guest, know?.awayForm.orEmpty()), LinearLayout.LayoutParams(dp(150), -2))
        }, 18, w = -2)
        // Who scored: each side below its badge
        val moments = know?.moments.orEmpty().takeIf { !hidden }.orEmpty()
        if (moments.isNotEmpty()) left.put(LinearLayout(a).apply {
            for (home in listOf(true, false)) addView(column { moments.filter { it.home == home }.takeLast(4).forEach { x ->
                put(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL or if (home) Gravity.START else Gravity.END
                    addView(one(13f, x.minute, quiet, 500), LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
                    if (x.red) addView(View(a).apply { background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(Color.rgb(228, 52, 48)) } }, LinearLayout.LayoutParams(dp(9), dp(12)).apply { rightMargin = dp(7) })
                    addView(one(13.5f, x.who + if (x.note.isEmpty()) "" else " (${x.note})", weight = 500)) }, 4) } }, LinearLayout.LayoutParams(dp(236), -2))
        }, 8, w = -2)
        val place = listOf(know?.ground.orEmpty(), know?.referee.orEmpty().let { if (it.isEmpty()) "" else tr("Referee: %s", it) }).filter { it.isNotEmpty() }.joinToString("   ·   ")
        if (place.isNotEmpty()) left.put(one(13f, place, quiet), 14)
        left.put(buttons(listOfNotNull(appButton(m), hideButton(), leagueButton(m))), 20, w = -2)
        top.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        val table = MatchInfo.part(know?.table ?: if (hidden) emptyList() else tables[m.path].orEmpty().firstOrNull { t -> t.rows.any { it.id == m.homeId || it.id == m.awayId } }?.rows.orEmpty().map { Standing(it.rank, it.name, it.id, 0, it.value) }, m.homeId, m.awayId, 9)
        if (table.isNotEmpty()) top.addView(column {
            background = a.glassCard(18); setPadding(dp(8), dp(14), dp(8), dp(10)); put(small(tr("Table")).apply { setPadding(dp(10), 0, 0, dp(6)) })
            table.forEach { s -> put(LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), 0); val mine = s.id == m.homeId || s.id == m.awayId
                if (mine) background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(tone(34, 255, 255, 255)) }
                val ink = if (mine) INK else quiet; val w = if (mine) 600 else 400
                addView(one(13f, "${s.rank}", ink, w), LinearLayout.LayoutParams(dp(24), -2)); addView(one(13.5f, s.team, ink, w), LinearLayout.LayoutParams(0, -2, 1f)); addView(one(13.5f, "${s.points}", ink, w).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
            }, h = dp(28)) }
        }, LinearLayout.LayoutParams(dp(236), -2))
        add(top, w = -1)

        val cards = ArrayList<View>()
        if (know != null && !hidden && know.stats.isNotEmpty()) cards.add(card(tr("Statistics"), 316, 276, column {
            put(small(tr("Statistics")))
            know.stats.forEach { s ->
                put(LinearLayout(a).apply { addView(one(13.5f, s.home, weight = 600), LinearLayout.LayoutParams(dp(50), -2)); addView(one(12.5f, s.name, quiet).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f)); addView(one(13.5f, s.away, weight = 600).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(dp(50), -2)) }, 11)
                put(LinearLayout(a).apply { val x = s.share.coerceIn(.03f, .97f)
                    addView(View(a).apply { background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(INK) } }, LinearLayout.LayoutParams(0, -1, x)); addView(View(a), LinearLayout.LayoutParams(dp(3), -1))
                    addView(View(a).apply { background = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(tone(90, 255, 255, 255)) } }, LinearLayout.LayoutParams(0, -1, 1 - x)) }, 5, h = dp(4))
            }
        }) { })
        for ((name, squad) in listOf(m.host to know?.home, m.guest to know?.away)) if (squad != null) cards.add(card(tr("Line-up %s", name), 232, 276, column {
            put(small(name + if (squad.formation.isEmpty()) "" else "  ·  ${squad.formation}")); put(View(a), h = dp(4))
            squad.first.take(11).forEach { p -> put(LinearLayout(a).apply { addView(one(12.5f, p.number, quiet, 500), LinearLayout.LayoutParams(dp(28), -2)); addView(one(13.5f, p.name, weight = 500), LinearLayout.LayoutParams(0, -2, 1f)) }, h = dp(20)) }
        }) { })
        row(tr("The match"), cards)
    }

    // ---------- Consoles ----------

    /** What is new for a console: news and games, as far as its maker makes them public. */
    fun console(t: Tile, back: () -> View?) {
        sportOpen = false
        val sony = t.scene == Scene.CONSOLE
        var news: Pair<List<News>, List<News>>? = null; var games: List<NewGame>? = null; var waiting = if (sony) 2 else 1
        start(back) { page(a.art[t.name]) {
            val on = a.consoleRow(t)
            add(a.Chips().apply { show(if (on != null) listOf(on.port) else listOf(tr("Off|f"))) })
            add(text(a.titleSize(t.name), weight = 600).apply { text = t.name; letterSpacing = -.02f }, 12)
            add(many(15f, if (sony) tr("News, the games of PlayStation Plus, and what comes out next.") else tr("What is just out and what comes next."), 2, quiet).apply { maxWidth = dp(430) }, 8)
            add(buttons(listOfNotNull(if (on != null) tr("Go to the console") to { a.open(t) } else null, tr("Back") to { back() })), 20)
            if (waiting > 0) add(text(14f, quiet).apply { text = tr("One moment…") }, 30) else if (news == null && games.isNullOrEmpty()) add(text(14f, quiet).apply { text = tr("Nothing to show right now. Is the TV connected to the internet?") }, 30)
            news?.let { (all, plus) ->
                row("PlayStation Plus", plus.map(::newsCard)); row(tr("News|n"), all.map(::newsCard))
            }
            games?.let { l -> val (out, soon) = Games.split(l, LocalDate.now()); row(tr("Just out"), out.map(::gameCard)); row(tr("Coming soon"), soon.map(::gameCard)) }
            if (waiting < 2) add(text(10.5f, tone(120, 255, 255, 255)).apply { text = tr("Data: %s", if (sony) "PlayStation.Blog, Wikidata" else "Nintendo of Europe") }, 24)
        } }
        if (sony) ask({ if (a.demo?.contains("games") == true) Games.demoNews() else Games.playStationNews(a) }) { news = it; waiting--; build() }
        ask({ if (a.demo?.contains("games") == true) Games.demoGames() else if (sony) Games.playStationGames(a) else Games.nintendoGames(a) }) { games = it; waiting--; build() }
    }

    /** A picture with its name below, or only the name when there is no picture. */
    private fun shot(name: String, below: String, address: String, click: () -> Unit): View {
        if (address.isEmpty()) return card(name, 230, 122, column { put(small(below)); put(many(15.5f, name, 3, weight = 600), 8) }, 14, click)
        val image = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(tone(30, 32, 40)) }; picture(address, 480, image)
        return card(name, 244, 218, column { put(image, h = dp(137)); put(small(below).apply { setPadding(dp(14), 0, dp(14), 0) }, 10); put(many(14f, name, 2, weight = 600).apply { setPadding(dp(14), 0, dp(14), 0) }, 5) }, 0, click)
    }

    private fun story(name: String, line: String, about: String, address: String) = a.showPanel(name, line, listOf(tr("Close") to { a.closePanel() }), body = column {
        if (address.isNotEmpty()) { val image = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(tone(30, 32, 40)) }; clipToOutline = true }; put(image, h = dp(182)); picture(address, 480, image) }
        if (about.isNotEmpty()) put(many(14.5f, about, 9, tone(222, 255, 255, 255)).apply { setLineSpacing(dp(4).toFloat(), 1f) }, 14)
    }) { at(name) }

    private fun newsCard(n: News) = shot(n.title, Games.day(n.at), n.picture) { story(n.title, "PlayStation.Blog   ·   ${Games.day(n.at)}", n.about, n.picture) }
    private fun gameCard(g: NewGame) = shot(g.title, Games.day(g.date), g.picture) { story(g.title, (listOf(Games.day(g.date)) + g.facts).joinToString("   ·   "), g.about, g.picture) }
}
