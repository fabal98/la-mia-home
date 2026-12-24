package app.tvhome

import android.view.View

/** The panels in which somebody chooses what to follow, and where each of it shows up. Back leads one panel up. */
internal class Follows(private val a: MainActivity) {
    private val tick = "   ✓"

    /** What was taken away since the panels were opened, with its switches, so that it can come back as it was. */
    private val gone = LinkedHashMap<String, Follow>()
    private fun key(f: Follow) = f.league + "/" + f.id
    private fun drop(f: Follow) { gone.remove(key(f)); gone[key(f)] = f; Following.toggle(a, f); a.followed = true }
    private fun take(f: Follow) { Following.toggle(a, gone.remove(key(f)) ?: f); a.followed = true }

    /** The list of everything that is followed. undo: the one that was just removed. */
    fun open(start: Int = 0, slide: Boolean = true, undo: Follow? = null, from: () -> View?) {
        if (slide) gone.clear()
        val l = Following.list(a)
        a.showPanel(tr("What I follow"), if (l.isEmpty()) tr("Follow as many teams, leagues, drivers and players as you like.") else tr("Choose one to turn parts of it on or off."),
            listOfNotNull(undo?.let { u -> tr("Undo: bring back %s", u.name) to { take(u); open(Following.list(a).size, false, from = from) } }, "+  " + tr("Add") to { groups(from) }) + l.map { f -> label(f) to { one(f, from) } } + (tr("Done") to { a.closePanel() }), start = start, slide = slide, back = from)
    }

    private fun label(f: Follow): String {
        val l = Leagues.of(f.league); val women = l != null && (".w" in l.path || l.path == "soccer/usa.nwsl")
        return f.name + if (!f.on) "   ·  " + tr("Paused") else if (f.whole || l == null) "" else "   ·  " + if (women) l.name else l.group.title
    }

    /** One of them, with its switches. */
    private fun one(f: Follow, from: () -> View?, start: Int = 0) {
        val l = Leagues.of(f.league); val at = Following.list(a).indexOfFirst { it.same(f) } + 1
        val switches = ArrayList<Boolean>()
        fun mark(name: String, yes: Boolean) = name.also { switches.add(yes) }
        fun set(new: Follow, i: Int) { Following.change(a, new); a.followed = true; one(new, from, i) }
        val options = ArrayList<Pair<String, () -> Unit>>()
        options.add(mark(tr("Pause"), !f.on) to { set(f.copy(on = !f.on), 0) })
        if (f.on) {
            options.add(mark(tr("On the home screen"), f.home) to { set(f.copy(home = !f.home), 1) })
            options.add(mark(tr("Match day look"), f.day) to { set(f.copy(day = !f.day), 2) })
            options.add(mark(tr("Alerts"), f.alert) to { set(f.copy(alert = !f.alert), 3) })
            options.add(tr("App") + ":  " + f.app.ifEmpty { a.usualApp } to { app(f, from) })
        }
        options.add(tr("Remove") to { drop(f); open(0, false, f, from) })
        val where = if (l == null || f.whole) l?.group?.title.orEmpty() else if (l.group == Group.FOOTBALL) tr("All competitions") else l.name
        a.showPanel(f.name, listOf(where, if (f.on) tr("Pause keeps it in the list, Remove takes it out.") else tr("Paused: nothing of it is shown.")).filter { it.isNotEmpty() }.joinToString("\n"), options, start = start, slide = false, on = switches::getOrNull, back = from)
        a.panelUp = { open(at, false, from = from) }
    }

    private fun app(f: Follow, from: () -> View?) {
        val apps = listOf("") + a.orderedApps().map { it.name }
        a.showPanel(tr("App"), tr("In front on match days"), apps.map { x -> x.ifEmpty { tr("The usual one") + ":  " + a.usualApp } + (if (x == f.app) tick else "") to { val new = f.copy(app = x); Following.change(a, new); a.followed = true; one(new, from, 4) } },
            start = maxOf(0, apps.indexOf(f.app)), slide = false, back = from)
        a.panelUp = { one(f, from, 4) }
    }

    /** All sports. */
    fun groups(from: () -> View?, start: Int = 0) {
        a.showPanel(tr("Add"), tr("Which sport?"), listOf(tr("Find by name") to { byName(from) }) + Group.values().map { g -> g.title to { group(g, { groups(from, g.ordinal + 1) }, from) } }, start = start, slide = false, back = from)
        a.panelUp = { open(0, false, from = from) }
    }

    /** The short way: type a name instead of going through sport and league. */
    private fun byName(from: () -> View?) {
        var found: List<Follow> = emptyList()
        // A football team is the same in all its leagues.
        fun mine(f: Follow) = Following.list(a).firstOrNull { it.same(f) || f.league.startsWith("soccer/") && it.league.startsWith("soccer/") && it.id == f.id }
        a.typeName(tr("Find by name"), tr("A team, a driver or a player. The name is sent to ESPN."), tr("Name"), from = from,
            find = { words -> (try { Sports.named(words) } catch (e: Exception) { null })?.take(12)?.let { l ->
                found = l.map { (league, s) -> Follow(league.path, s.id, s.name) }
                l.mapIndexed { i, (league, s) -> "${s.name}   \u00B7  ${league.name}" to { val f = found[i]; val old = mine(f); if (old != null) drop(old) else take(f); a.panelButtons.getOrNull(i)?.let { b -> a.panelSwitch(b, old == null) }; Unit } }
            } },
            none = tr("Nobody with this name can be followed."), some = tr("Turn on as many as you like."), slide = false, up = { groups(from) }, on = { i -> found.getOrNull(i)?.let { mine(it) != null } })
    }

    /** The leagues of a sport. up: null when this is the first panel. */
    fun group(g: Group, up: (() -> Unit)?, from: () -> View?) = group(g, up, 0, from)
    private fun group(g: Group, up: (() -> Unit)?, start: Int, from: () -> View?) {
        val all = Leagues.ALL.filter { it.group == g }
        if (all.size == 1) return league(all[0], up, from)
        val l = Following.list(a)
        a.showPanel(g.title, if (all.all { it.kind == Kind.TEAMS }) tr("Choose a league first") else tr("Choose one first"), all.map { x -> x.name + (l.count { it.league == x.path }.let { if (it == 0) "" else "   ·  " + tr("%s followed", it) }) to { league(x, { group(g, up, all.indexOf(x), from) }, from) } } + (tr("Done") to { a.closePanel() }), start = start, slide = up == null && start == 0, back = from)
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

    private fun list(l: League, parts: List<Pair<String, List<Star>>>, up: (() -> Unit)?, from: () -> View?, start: Int = -1) {
        val whole = Follow.league(l); val now = Following.list(a)
        val options = ArrayList<Pair<String, () -> Unit>>(); val switches = ArrayList<Boolean?>()
        fun add(f: Follow, name: String) {
            val i = options.size
            // A football team is the same in all its leagues.
            fun mine(all: List<Follow>) = all.firstOrNull { it.same(f) || !f.whole && l.group == Group.FOOTBALL && it.id == f.id && it.league.startsWith("soccer/") }
            switches.add(mine(now) != null)
            options.add(name to { val old = mine(Following.list(a)); if (old != null) drop(old) else take(f); a.panelButtons.getOrNull(i)?.let { a.panelSwitch(it, old == null) } })
        }
        add(whole, tr("Everything: %s", l.name))
        // Drivers and teams, or a single long list right here.
        if (parts.size == 1) parts[0].second.forEach { add(Follow(l.path, it.id, it.name), it.name) }
        else parts.forEachIndexed { i, (name, stars) -> switches.add(null); options.add("$name  ›" to { list(l, listOf(name to stars), { list(l, parts, up, from, i + 1) }, from) }) }
        options.add(tr("Done") to { a.closePanel() })
        val about = if (parts.isEmpty() && l.path != "golf/lpga") tr("The list is not available right now. You can follow everything.") else if (l.kind == Kind.FIGHT) tr("Turn on as many as you like. Fighters are listed once they have a date.") else tr("Turn on as many as you like.")
        // Never starts on "Everything": one press too many would follow the whole league.
        a.showPanel(l.name, about, options, start = if (start >= 0) start else (1..switches.lastIndex).firstOrNull { switches[it] == true } ?: 1, slide = false, on = switches::getOrNull, back = from); a.panelUp = up
    }
}
