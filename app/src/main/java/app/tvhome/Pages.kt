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
        setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); addView(body, FrameLayout.LayoutParams(-1, -1)); layoutParams = LinearLayout.LayoutParams(dp(w), dp(h))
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

    private fun badge(id: String, into: ImageView) = ask({ Football.badge(id, true) }) { b -> if (b != null) into.setImageBitmap(b) }

    // ---------- Sport ----------

    private var events: List<Event> = emptyList()
    private var info: Pair<String, MatchInfo>? = null
    private val live get() = tone(92, 224, 132)

    fun chosenSports() = a.prefs.getString("sports", "")!!.split(",").mapNotNull { n -> Sport.values().firstOrNull { it.name == n } }
    fun follow(s: Sport) { val l = chosenSports(); a.prefs.edit().putString("sports", (if (s in l) l - s else Sport.values().filter { it in l || it == s }).joinToString(",") { it.name }).apply() }

    /** The page of one match with everything else in sport below it. Without a match it starts with the other sports. */
    fun sport(match: Match? = null, back: () -> View?) {
        val chosen = match ?: a.matches.firstOrNull { it.start + Football.LASTS > System.currentTimeMillis() }
        val picture = Artwork.ambient(Color.rgb(70, 110, 96))
        info = info?.takeIf { it.first == chosen?.id }
        start(back) { page(picture, turned = true) { fillSport(chosen) } }
        fun load() {
            if (chosen != null) ask({ Football.info(chosen) }) { i -> if (i != null && info != chosen.id to i) { info = chosen.id to i; build() } }
            val all = chosenSports(); ask({ all.mapNotNull(Sports::next) }) { l -> if (l != events) { events = l; build() } }
        }
        load(); renew = { build(); if (chosen == null || System.currentTimeMillis() > chosen.start - 3_600_000L) load() }
    }

    private fun fillSport(m: Match?) {
        val now = System.currentTimeMillis(); val know = info?.takeIf { it.first == m?.id }?.second
        val hidden = a.hidesScore(); val began = m != null && now >= m.start
        if (m == null) {
            add(text(42f, weight = 600).apply { text = "Sport"; letterSpacing = -.02f })
            add(many(15f, if (Football.team(a) == null) tr("Choose your football team to see its matches here, and other sports below.") else tr("No match in the next days."), 2, quiet), 10)
            add(buttons(listOf(tr("Choose a team") to { a.chooseLeague { at(tr("Choose a team")) } }, tr("Choose sports") to { chooseSports(tr("Choose sports")) })), 20)
        } else {
            val score = a.score?.takeIf { it.first == m.start && !hidden }?.second
            val top = LinearLayout(a).apply { clipChildren = false; clipToPadding = false }
            val left = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
            left.put(a.Chips().apply { show(listOfNotNull(m.league.ifEmpty { null }, score?.let { if (it.live) "●  ${it.state}" else it.state } ?: m.day(now), if (score == null && m.start - now < 24 * 3_600_000L) Football.countdown(m, now) else null)) }, w = -2)
            // Badge, score or time, badge
            left.put(LinearLayout(a).apply {
                gravity = Gravity.CENTER_VERTICAL
                fun side(id: String, name: String, form: String) = column {
                    gravity = Gravity.CENTER_HORIZONTAL
                    val b = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = name }; put(b, w = dp(92), h = dp(92)); badge(id, b)
                    put(one(17f, name, weight = 600).apply { gravity = Gravity.CENTER }, 10)
                    if (form.isNotEmpty() && !began) put(LinearLayout(a).apply { gravity = Gravity.CENTER; form.takeLast(5).forEach { r -> addView(View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (r == 'W') live else if (r == 'D') tone(130, 255, 255, 255) else tone(255, 120, 110)) } }, LinearLayout.LayoutParams(dp(7), dp(7)).apply { leftMargin = dp(3); rightMargin = dp(3) }) } }, 9)
                }
                addView(side(m.homeId, m.home, know?.homeForm.orEmpty()), LinearLayout.LayoutParams(dp(150), -2))
                addView(text(if (score != null) 58f else 40f, weight = if (score != null) 600 else 300).apply { gravity = Gravity.CENTER; maxLines = 1; letterSpacing = -.02f; text = if (score != null) "${score.home} – ${score.away}" else if (m.timeKnown && !began) Clock.time(m.start) else "–" }, LinearLayout.LayoutParams(dp(172), -2))
                addView(side(m.awayId, m.away, know?.awayForm.orEmpty()), LinearLayout.LayoutParams(dp(150), -2))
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
            val app = a.orderedApps().firstOrNull { it.name == a.matchApp }
            left.put(buttons(listOfNotNull(
                app?.let { (if (a.installed(it) != null) tr("Open %s", it.name) else tr("Install %s", it.name)) to { a.open(it) } },
                (if (hidden) tr("Show the score") else tr("Hide the score")) to { a.prefs.edit().putBoolean("hide_score", !hidden).apply(); a.showMatch(); build(); rows[0].getOrNull(1)?.requestFocus(); Unit },
                tr("Choose sports") to { chooseSports(tr("Choose sports")) })), 20, w = -2)
            top.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
            val table = MatchInfo.part(know?.table.orEmpty(), m.homeId, m.awayId, 9)
            if (table.isNotEmpty()) top.addView(column {
                background = a.glassCard(18); setPadding(dp(8), dp(14), dp(8), dp(10)); put(small(tr("Table")).apply { setPadding(dp(10), 0, 0, dp(6)) })
                table.forEach { s -> put(LinearLayout(a).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(10), 0); val mine = s.id == m.homeId || s.id == m.awayId
                    if (mine) background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(tone(34, 255, 255, 255)) }
                    val ink = if (mine) INK else quiet; val w = if (mine) 600 else 400
                    addView(one(13f, "${s.rank}", ink, w), LinearLayout.LayoutParams(dp(24), -2)); addView(one(13.5f, s.team, ink, w), LinearLayout.LayoutParams(0, -2, 1f)); addView(one(13.5f, "${s.points}", ink, w).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(dp(30), -2))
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
            for ((name, squad) in listOf(m.home to know?.home, m.away to know?.away)) if (squad != null) cards.add(card(tr("Line-up %s", name), 232, 276, column {
                put(small(name + if (squad.formation.isEmpty()) "" else "  ·  ${squad.formation}")); put(View(a), h = dp(4))
                squad.first.take(11).forEach { p -> put(LinearLayout(a).apply { addView(one(12.5f, p.number, quiet, 500), LinearLayout.LayoutParams(dp(28), -2)); addView(one(13.5f, p.name, weight = 500), LinearLayout.LayoutParams(0, -2, 1f)) }, h = dp(20)) }
            }) { })
            row(tr("The match"), cards)
        }
        row(tr("Next matches"), a.matches.filter { it != m && it.start > now }.take(5).map { x -> card(x.teams, 250, 104, column {
            put(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
                for (id in listOf(x.homeId, x.awayId)) { val b = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; addView(b, LinearLayout.LayoutParams(dp(24), dp(24)).apply { rightMargin = dp(8) }); badge(id, b) }
                addView(one(11.5f, x.league, quiet), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(4) }) })
            put(one(15f, x.teams, weight = 600), 9); put(one(12.5f, x.day(now), quiet), 4)
        }, 14) { val before = m; sport(x) { null }; from = { a.matchStrip.takeIf { it.visibility == View.VISIBLE } }; up = { sport(before, from) } } })
        row(tr("Other sports"), events.map { e -> card(e.sport.title, 270, 124, column {
            put(small(e.sport.title)); put(many(15.5f, e.name, 2, weight = 600), 8); val p = e.next(now)
            put(one(12.5f, if (p == null) Sports.day(e.start, now) else (if (e.sport == Sport.F1) "${p.name}: " else "") + p.time(now), if (p?.live == true) live else quiet, 500), 6)
        }, 14) { details(e) } } + card(tr("Choose sports") + " ", 150, 124, column { gravity = Gravity.CENTER; put(one(28f, "+", weight = 300).apply { gravity = Gravity.CENTER }); put(many(13f, tr("Choose sports"), 2, quiet).apply { gravity = Gravity.CENTER }, 4) }, 14) { chooseSports(tr("Choose sports") + " ") })
        add(text(10.5f, tone(120, 255, 255, 255)).apply { text = tr("Data: %s", "ESPN") }, 24)
    }

    /** Where Back leads from a page that was opened from another one. */
    private var up: (() -> Unit)? = null
    fun back() { val go = up; up = null; if (go != null) go() else close() }
    fun leave() { up = null; close() }

    private fun details(e: Event) {
        val now = System.currentTimeMillis(); val hidden = a.hidesScore()
        val list = column {
            e.parts.take(8).forEach { p ->
                put(one(15f, p.name, weight = 600))
                val result = if (hidden) "" else p.result
                put(one(12.5f, (if (p.over && result.isNotEmpty()) result else p.time(now) + if (result.isEmpty()) "" else "   ·   $result"), if (p.live) live else quiet), 3); put(View(a), h = dp(12))
            }
            if (e.table.isNotEmpty() && !hidden) { put(small(tr("Standings")), 8); e.table.forEachIndexed { i, (name, points) -> put(LinearLayout(a).apply { addView(one(13.5f, "${i + 1}", quiet), LinearLayout.LayoutParams(dp(24), -2)); addView(one(14f, name, weight = 500), LinearLayout.LayoutParams(0, -2, 1f)); addView(one(14f, points, quiet)) }, 8) } }
        }
        a.showPanel(e.sport.title, e.name, listOf(tr("Close") to { a.closePanel() }), body = list) { at(e.sport.title) }
    }

    fun chooseSports(name: String, start: Int = 0, slide: Boolean = true, then: () -> View? = { at(name) }) {
        val l = chosenSports()
        a.showPanel(tr("Other sports"), tr("Choose what you want to follow."), Sport.values().mapIndexed { i, s -> s.title + (if (s in l) "   ✓" else "") to { follow(s); chooseSports(name, i, false, then) } } + (tr("Done") to { a.closePanel(); if (open) { val all = chosenSports(); ask({ all.mapNotNull(Sports::next) }) { events = it; build() } }; a.refreshMatches() }), start = start, slide = slide, back = then)
    }

    // ---------- Consoles ----------

    /** What is new for a console: news and games, as far as its maker makes them public. */
    fun console(t: Tile, back: () -> View?) {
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
