package app.tvhome

import android.view.View

/** The panels in which somebody chooses what to follow, and where each of it shows up. Back leads one panel up. */
internal class Follows(private val a: MainActivity) {
    private val tick = "   ✓"

    /** The list of everything that is followed. */
    fun open(start: Int = 0, slide: Boolean = true, from: () -> View?) {
        val l = Following.list(a)
        a.showPanel(tr("My sport"), if (l.isEmpty()) tr("Follow as many teams, leagues, drivers and players as you like.") else tr("Choose one to turn parts of it on or off."),
            listOf("+  " + tr("Add") to { groups(from) }) + l.map { f -> label(f) to { one(f, from) } } + (tr("Done") to { a.closePanel() }), start = start, slide = slide, back = from)
    }

    private fun label(f: Follow): String {
        val l = Leagues.of(f.league); val women = l != null && (".w" in l.path || l.path == "soccer/usa.nwsl")
        return f.name + if (!f.on) "   ·  " + tr("Paused") else if (f.whole || l == null) "" else "   ·  " + if (women) l.name else l.group.title
    }

    /** One of them, with its switches. */
    private fun one(f: Follow, from: () -> View?, start: Int = 0) {
        val l = Leagues.of(f.league); val at = Following.list(a).indexOfFirst { it.same(f) } + 1
        fun mark(name: String, yes: Boolean) = name + if (yes) tick else ""
        fun set(new: Follow, i: Int) { Following.change(a, new); a.followed = true; one(new, from, i) }
        val options = ArrayList<Pair<String, () -> Unit>>()
        options.add(mark(tr("Following"), f.on) to { set(f.copy(on = !f.on), 0) })
        if (f.on) {
            options.add(mark(tr("On the home screen"), f.home) to { set(f.copy(home = !f.home), 1) })
            options.add(mark(tr("Big days"), f.day) to { set(f.copy(day = !f.day), 2) })
            options.add(mark(tr("Alerts"), f.alert) to { set(f.copy(alert = !f.alert), 3) })
            options.add(tr("App") + ":  " + f.app.ifEmpty { a.usualApp } to { app(f, from) })
        }
        options.add(tr("Remove") to { Following.toggle(a, f); a.followed = true; open(maxOf(0, at - 1), false, from) })
        a.showPanel(f.name, if (l == null || f.whole) l?.group?.title.orEmpty() else if (l.group == Group.FOOTBALL) tr("All competitions") else l.name, options, start = start, slide = false, back = from)
        a.panelUp = { open(at, false, from) }
    }

    private fun app(f: Follow, from: () -> View?) {
        val apps = listOf("") + a.orderedApps().map { it.name }
        a.showPanel(tr("App"), tr("In front on a big day"), apps.map { x -> x.ifEmpty { tr("The usual one") + ":  " + a.usualApp } + (if (x == f.app) tick else "") to { val new = f.copy(app = x); Following.change(a, new); a.followed = true; one(new, from, 4) } },
            start = maxOf(0, apps.indexOf(f.app)), slide = false, back = from)
        a.panelUp = { one(f, from, 4) }
    }

    /** All sports. */
    fun groups(from: () -> View?, start: Int = 0) {
        a.showPanel(tr("Add"), tr("Which sport?"), Group.values().map { g -> g.title to { group(g, { groups(from, g.ordinal) }, from) } }, start = start, slide = false, back = from)
        a.panelUp = { open(0, false, from) }
    }

    /** The leagues of a sport. up: null when this is the first panel. */
    fun group(g: Group, up: (() -> Unit)?, from: () -> View?) = group(g, up, 0, from)
    private fun group(g: Group, up: (() -> Unit)?, start: Int, from: () -> View?) {
        val all = Leagues.ALL.filter { it.group == g }
        if (all.size == 1) return league(all[0], up, from)
        val l = Following.list(a)
        a.showPanel(g.title, tr("Choose a league first"), all.map { x -> x.name + (l.count { it.league == x.path }.let { if (it == 0) "" else "   ·  $it" }) to { league(x, { group(g, up, all.indexOf(x), from) }, from) } } + (tr("Done") to { a.closePanel() }), start = start, slide = up == null && start == 0, back = from)
        a.panelUp = up
    }

    /** The league itself, and everybody in it. Several can be ticked one after the other. */
    private fun league(l: League, up: (() -> Unit)?, from: () -> View?) {
        a.showPanel(l.name, tr("One moment…"), listOf(tr("Cancel") to { (up ?: a::closePanel)() }), slide = up == null, back = from); a.panelUp = up
        val waiting = a.panelButtons
        a.lookups.execute {
            val parts = Fan.choice(l)
            a.main.post {
                if (a.isDestroyed || a.panelButtons !== waiting) return@post // closed in the meantime
                list(l, parts, up, from)
            }
        }
    }

    private fun list(l: League, parts: List<Pair<String, List<Star>>>, up: (() -> Unit)?, from: () -> View?, start: Int = 0) {
        val whole = Follow.league(l); val now = Following.list(a)
        val options = ArrayList<Pair<String, () -> Unit>>()
        fun add(f: Follow, name: String) {
            val i = options.size
            // A football team is the same in all its leagues.
            fun mine(all: List<Follow>) = all.firstOrNull { it.same(f) || !f.whole && l.group == Group.FOOTBALL && it.id == f.id && it.league.startsWith("soccer/") }
            options.add(name + (if (mine(now) != null) tick else "") to { Following.toggle(a, mine(Following.list(a)) ?: f); a.followed = true; a.panelButtons.getOrNull(i)?.text = name + if (mine(Following.list(a)) != null) tick else "" })
        }
        add(whole, tr("Everything: %s", l.name))
        // Drivers and teams, or a single long list right here.
        if (parts.size == 1) parts[0].second.forEach { add(Follow(l.path, it.id, it.name), it.name) }
        else parts.forEachIndexed { i, (name, stars) -> options.add("$name  ›" to { list(l, listOf(name to stars), { list(l, parts, up, from, i + 1) }, from) }) }
        options.add(tr("Done") to { a.closePanel() })
        val about = if (parts.isEmpty() && l.path != "golf/lpga") tr("The list is not available right now. You can follow everything.") else if (l.kind == Kind.FIGHT) tr("Tick as many as you like. Fighters are listed once they have a date.") else tr("Tick as many as you like.")
        a.showPanel(l.name, about, options, start = start, slide = false, back = from); a.panelUp = up
    }
}
