package app.tvhome

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The sports, in the order in which they can be chosen. */
enum class Group {
    FOOTBALL, MOTOR, TENNIS, BASKETBALL, GRIDIRON, HOCKEY, BASEBALL, RUGBY, AUSSIE, GOLF, FIGHT;
    val title get() = when (this) {
        FOOTBALL -> tr("Football"); MOTOR -> tr("Motorsport"); TENNIS -> tr("Tennis"); BASKETBALL -> tr("Basketball"); GRIDIRON -> tr("American football"); HOCKEY -> tr("Ice hockey")
        BASEBALL -> tr("Baseball"); RUGBY -> "Rugby"; AUSSIE -> tr("Australian football"); GOLF -> "Golf"; FIGHT -> "UFC"
    }
    /** How long a game stays on show from its start, in hours: with extra time, and with the result for a while. */
    val hours get() = when (this) { FOOTBALL, MOTOR, RUGBY, BASKETBALL -> 3; HOCKEY, AUSSIE -> 4; GRIDIRON, BASEBALL, TENNIS, FIGHT, GOLF -> 5 }
    /** Worth a message each time somebody scores. */
    val goals get() = this == FOOTBALL || this == HOCKEY
}

/** Games between teams, or something that is made up of races, matches or bouts of single people. */
enum class Kind { TEAMS, RACE, TENNIS, GOLF, FIGHT }

/** also: competitions in which the same teams play too, under the same numbers. */
class League(val path: String, private val plain: String, val group: Group, val kind: Kind = Kind.TEAMS, val also: List<String> = emptyList()) {
    val name get() = when (path) {
        "tennis/atp" -> tr("Tennis, men"); "tennis/wta" -> tr("Tennis, women"); "soccer/uefa.nations" -> tr("National teams, Europe"); "soccer/fifa.world" -> tr("National teams, World Cup")
        else -> plain
    }
}

object Leagues {
    private const val CUP = "rugby/271937"; private val NATIONS = listOf("rugby/180659", "rugby/164205", "rugby/244293", "rugby/289234")
    val ALL = Football.CHOICE.map { (id, name) -> League("soccer/$id", name, Group.FOOTBALL) } + listOf(
        League("soccer/uefa.champions", "Champions League", Group.FOOTBALL), League("soccer/uefa.europa", "Europa League", Group.FOOTBALL), League("soccer/uefa.europa.conf", "Conference League", Group.FOOTBALL),
        League("soccer/uefa.nations", "", Group.FOOTBALL), League("soccer/fifa.world", "", Group.FOOTBALL),
        League("soccer/uefa.wchampions", "Women's Champions League", Group.FOOTBALL), League("soccer/eng.w.1", "Women's Super League", Group.FOOTBALL), League("soccer/esp.w.1", "Liga F", Group.FOOTBALL),
        League("soccer/fra.w.1", "Premi\u00E8re Ligue (F)", Group.FOOTBALL), League("soccer/usa.nwsl", "NWSL", Group.FOOTBALL), League("soccer/fifa.wwc", "Women's World Cup", Group.FOOTBALL),
        League("soccer/eng.2", "Championship", Group.FOOTBALL), League("soccer/ita.2", "Serie B", Group.FOOTBALL), League("soccer/ger.2", "2. Bundesliga", Group.FOOTBALL), League("soccer/aut.1", "Bundesliga (AT)", Group.FOOTBALL),
        League("soccer/gre.1", "Super League (GR)", Group.FOOTBALL), League("soccer/den.1", "Superliga (DK)", Group.FOOTBALL), League("soccer/ksa.1", "Saudi Pro League", Group.FOOTBALL), League("soccer/mex.1", "Liga MX", Group.FOOTBALL), League("soccer/arg.1", "Liga Profesional", Group.FOOTBALL),
        League("racing/f1", "Formula 1", Group.MOTOR, Kind.RACE), League("racing/irl", "IndyCar", Group.MOTOR, Kind.RACE), League("racing/nascar-premier", "NASCAR Cup", Group.MOTOR, Kind.RACE),
        League("tennis/atp", "", Group.TENNIS, Kind.TENNIS), League("tennis/wta", "", Group.TENNIS, Kind.TENNIS),
        League("basketball/nba", "NBA", Group.BASKETBALL), League("basketball/wnba", "WNBA", Group.BASKETBALL),
        League("football/nfl", "NFL", Group.GRIDIRON), League("hockey/nhl", "NHL", Group.HOCKEY), League("baseball/mlb", "MLB", Group.BASEBALL),
        League("rugby/180659", "Six Nations", Group.RUGBY, also = NATIONS), League("rugby/164205", "Rugby World Cup", Group.RUGBY, also = NATIONS), League("rugby/244293", "The Rugby Championship", Group.RUGBY, also = NATIONS), League("rugby/289234", "Test Matches", Group.RUGBY, also = NATIONS), League(CUP, "Champions Cup", Group.RUGBY),
        League("rugby/270557", "United Rugby Championship", Group.RUGBY, also = listOf(CUP)), League("rugby/267979", "Premiership", Group.RUGBY, also = listOf(CUP)), League("rugby/270559", "Top 14", Group.RUGBY, also = listOf(CUP)),
        League("rugby/242041", "Super Rugby Pacific", Group.RUGBY), League("rugby-league/3", "NRL", Group.RUGBY),
        League("australian-football/afl", "AFL", Group.AUSSIE),
        League("golf/pga", "PGA Tour", Group.GOLF, Kind.GOLF), League("golf/eur", "DP World Tour", Group.GOLF, Kind.GOLF), League("golf/lpga", "LPGA Tour", Group.GOLF, Kind.GOLF),
        League("mma/ufc", "UFC", Group.FIGHT, Kind.FIGHT))
    private val byPath = ALL.associateBy { it.path }
    fun of(path: String) = byPath[path]
}

/**
 * Something that somebody follows: a whole league when id is empty, else a team or a person.
 * on: whether it counts at all right now. home, day, alert: where it shows up. app: opens it, empty for the usual app for sport.
 */
data class Follow(val league: String, val id: String, val name: String, val on: Boolean = true, val home: Boolean = true, val day: Boolean = true, val alert: Boolean = true, val app: String = "") {
    val whole get() = id.isEmpty()
    fun same(o: Follow) = league == o.league && id == o.id

    companion object {
        /** A league with games every evening keeps quiet unless it is told otherwise. */
        fun league(l: League) = Follow(l.path, "", l.name, day = l.kind != Kind.TEAMS, alert = l.kind == Kind.RACE || l.kind == Kind.FIGHT)
    }
}

/** What is followed. Kept with the other settings, so that it is part of a backup. */
object Following {
    fun write(l: List<Follow>) = JSONArray(l.map { JSONObject().put("league", it.league).put("id", it.id).put("name", it.name).put("on", it.on).put("home", it.home).put("day", it.day).put("alert", it.alert).put("app", it.app) }).toString()
    fun read(s: String): List<Follow> = try { JSONArray(s).let { l -> (0 until l.length()).mapNotNull(l::optJSONObject) }.filter { Leagues.of(it.optString("league")) != null }.map {
        Follow(it.optString("league"), it.optString("id"), it.optString("name"), it.optBoolean("on", true), it.optBoolean("home", true), it.optBoolean("day", true), it.optBoolean("alert", true), it.optString("app"))
    }.distinctBy { it.league to it.id } } catch (e: Exception) { emptyList() }

    /** The numbers of those that are followed in this competition. The same number is somebody else in another sport. */
    fun within(all: List<Follow>, path: String): Set<String> = all.filter { f -> !f.whole && (f.league == path || f.league.startsWith("soccer/") && path.startsWith("soccer/") || Leagues.of(f.league)?.also.orEmpty().contains(path)) }.map { it.id }.toSet()

    /** From the versions that knew one football team and six sports. */
    fun before(team: Pair<String, String>?, sports: String): List<Follow> {
        val old = mapOf("F1" to "racing/f1", "ATP" to "tennis/atp", "WTA" to "tennis/wta", "NBA" to "basketball/nba", "NFL" to "football/nfl", "NHL" to "hockey/nhl")
        // The league does not matter for a football team: its matches come from all competitions.
        return listOfNotNull(team?.let { Follow("soccer/ita.1", it.first, it.second) }) + sports.split(",").mapNotNull { old[it] }.mapNotNull(Leagues::of).map(Follow::league)
    }

    private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    fun list(c: Context): List<Follow> = store(c).getString("follow", null)?.let(::read) ?: before(Football.team(c), store(c).getString("sports", "")!!)
    fun save(c: Context, l: List<Follow>) = store(c).edit().putString("follow", write(l)).apply()
    fun has(c: Context, f: Follow) = list(c).any { it.same(f) }
    /** Follows it, or no longer. */
    fun toggle(c: Context, f: Follow) { val l = list(c); save(c, if (l.any { it.same(f) }) l.filterNot { it.same(f) } else l + f) }
    fun change(c: Context, f: Follow) = save(c, list(c).map { if (it.same(f)) f else it })
}

/** Something to choose from: a team, a driver, a player. */
data class Star(val id: String, val name: String)

/** Everything that is followed, brought together: what comes next, what is on, and what is worth a message. */
object Fan {
    /** Blocking. What can be followed one by one in a league: teams first, then people. Empty when offline. */
    fun choice(l: League): List<Pair<String, List<Star>>> = try { when (l.kind) {
        Kind.TEAMS -> listOf(tr("Teams") to Sports.teams(l))
        Kind.RACE -> Sports.tables(l).let { t -> listOfNotNull(t.getOrNull(0)?.let { tr("Drivers") to it.rows.map { r -> Star(r.id, r.name) } }, t.getOrNull(1)?.let { tr("Teams") to it.rows.map { r -> Star(r.id, r.name) } }) }
        Kind.TENNIS -> listOf(tr("Players") to Sports.ranking(l))
        Kind.GOLF -> if (l.path == "golf/lpga") emptyList() else listOf(tr("Players") to GOLFERS)
        Kind.FIGHT -> listOf(tr("Fighters") to Sports.fighters(l))
    }.filter { it.second.isNotEmpty() } } catch (e: Exception) { emptyList() }

    /** Blocking. Everything of what is followed, in order of time. */
    fun collect(c: Context, all: List<Follow> = Following.list(c)): List<Match> = merge(perLeague(all.filter { it.on }) { l, f ->
        try { find(c, l, f) } catch (e: Exception) { emptyList() }.map { it.copy(home = f.home, day = f.day && it.big, alert = f.alert, own = !f.whole, app = f.app) }
    })

    /** Several leagues at once, but within a league one after the other, so that nothing is asked for twice. The order of the list stays. */
    private fun perLeague(all: List<Follow>, load: (League, Follow) -> List<Match>): List<Match> =
        all.withIndex().groupBy { it.value.league }.entries.toList().atOnce(background(3)) { (path, follows) ->
            val l = Leagues.of(path); if (l == null) emptyList() else follows.map { (i, f) -> i to load(l, f) }
        }.flatten().sortedBy { it.first }.flatMap { it.second }

    private fun find(c: Context, l: League, f: Follow): List<Match> = when {
        l.kind == Kind.TEAMS -> if (f.whole) Sports.next(l)?.games.orEmpty().filter { !it.over }.take(12) else if (l.group == Group.FOOTBALL) Football.next(c, f.id) else Sports.team(l, f.id)
        else -> Sports.events(l).take(if (l.kind == Kind.TENNIS && f.whole) 1 else 8).flatMap { of(it, f) }.take(8)
    }

    /** What an event means for somebody who follows the league, or one person in it. */
    fun of(e: Event, f: Follow): List<Match> {
        val l = e.league; val now = System.currentTimeMillis(); val hour = 3_600_000L
        fun match(p: Part, title: String, line: String, end: Long, note: String, big: Boolean) = Match(p.start, true, "", "", "", "", line, "${e.id}/${p.name}", l.path, title, end = end, live = p.live, over = p.over, note = note, big = big)
        return when (l.kind) {
            Kind.RACE -> e.parts.filter { it.key }.map { p ->
                val place = p.people.indexOf(f.id).let { if (it < 0) "" else "${f.name}: P${it + 1}" }
                match(p, e.name, if (e.parts.size > 1) "${l.name} · ${p.name}" else l.name, p.start + (if (p.race) 3 * hour else 3 * hour / 2), if (f.whole || place.isEmpty()) p.result else place, p.race)
            }
            Kind.TENNIS -> if (!f.whole) e.parts.filter { f.id in it.people && !it.over || f.id in it.people && it.start > now - 12 * hour }.sortedBy { it.start }.map { p -> match(p, p.name, listOf(e.name, p.round).filter { it.isNotEmpty() }.joinToString(" · "), p.start + 5 * hour, p.result, true) }
                else {
                    val final = e.parts.filter { it.key }.map { p -> match(p, p.name, "${e.name} · ${p.round}", p.start + 5 * hour, p.result, true) }
                    val p = e.next(now)
                    if (final.isNotEmpty()) final else listOf(Match(p?.start ?: e.start, p != null, "", "", "", "", l.name, e.id, l.path, e.name, end = e.end, live = p?.live == true, big = false))
                }
            Kind.GOLF -> {
                val at = e.table.firstOrNull()?.rows?.indexOfFirst { it.id == f.id } ?: -1; val row = e.table.firstOrNull()?.rows?.getOrNull(if (f.whole) 0 else at)
                // Whether a player takes part is known once the list of players is out.
                if (!f.whole && row == null) emptyList() else listOf(Match(e.start, false, "", "", "", "", l.name, e.id, l.path, e.name, end = e.end, live = e.parts.any { it.live }, over = e.parts.all { it.over },
                    note = if (row == null || row.value.isEmpty()) "" else if (f.whole) "${row.name} ${row.value}" else "${f.name}: P${row.rank}, ${row.value}", big = now > e.end - 24 * hour))
            }
            Kind.FIGHT -> if (f.whole) e.parts.lastOrNull()?.let { main -> listOf(Match(e.start, true, "", "", "", "", main.name, e.id, l.path, e.name, end = e.end, live = e.parts.any { it.live }, over = e.parts.all { it.over }, note = main.result)) }.orEmpty()
                else e.parts.filter { f.id in it.people }.map { p -> match(p, p.name, e.name, p.start + 2 * hour, p.result, true) }
            Kind.TEAMS -> emptyList()
        }
    }

    /** The same game may be there for a team and for its league: it then shows up wherever one of them does. */
    fun merge(l: List<Match>) = l.groupBy { it.key }.map { (_, same) -> same.reduce { a, b -> a.copy(home = a.home || b.home, day = a.day || b.day, alert = a.alert || b.alert, own = a.own || b.own, live = a.live || b.live, over = a.over || b.over, score = a.score ?: b.score,
        app = if (a.own || b.app.isEmpty()) a.app.ifEmpty { b.app } else b.app, note = if (a.note == b.note || b.note.isEmpty()) a.note else if (a.note.isEmpty()) b.note else if (a.own && b.own) "${a.note} · ${b.note}" else if (a.own) a.note else b.note) } }.sortedBy { it.start }

    fun playing(m: Match, now: Long, over: (Match) -> Boolean) = !over(m) && (m.live || m.timeKnown && !m.long && now in m.start until m.end)

    /** What belongs on the home screen: first what is being played, one's own before a whole league; then one's own of the next three days; then whatever comes first. */
    fun first(l: List<Match>, now: Long, over: (Match) -> Boolean): Match? = l.filter { it.home && it.end > now && (it.own || !over(it)) }.minWithOrNull(compareBy<Match> { m ->
        if (playing(m, now, over)) (if (m.own) 0 else 1) else if (m.own && m.start - now < 72 * 3_600_000L) 2 else 3
    }.thenBy { it.start })

    /** The game that makes this a big day, from midnight until it is over. */
    fun today(l: List<Match>, now: Long, zone: ZoneId = ZoneId.systemDefault(), over: (Match) -> Boolean = { it.over }): Match? {
        fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return l.filter { it.day && now < it.end && (now >= it.start || day(it.start) == day(now)) }.minWithOrNull(compareBy<Match> { if (playing(it, now, over)) 0 else if (!over(it)) 1 else 2 }.thenBy { !it.own }.thenBy { it.start })
    }

    /** How many other things are on today. */
    fun more(l: List<Match>, m: Match?, now: Long, over: (Match) -> Boolean, zone: ZoneId = ZoneId.systemDefault()): Int {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return l.count { it.home && it.key != m?.key && !over(it) && it.end > now && (it.start <= now || Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == today) }
    }

    enum class Kindling { START, END }
    /** What has begun or ended between two looks. Games with a fixed time begin by the clock; a tennis match when it is reported. */
    fun news(old: List<Match>, new: List<Match>): List<Pair<Match, Kindling>> = new.filter { it.alert && it.event }.mapNotNull { m ->
        val b = old.firstOrNull { it.key == m.key } ?: return@mapNotNull null
        if (!b.over && m.over) m to Kindling.END else if (Leagues.of(m.path)?.kind == Kind.TENNIS && !m.long && !b.live && m.live) m to Kindling.START else null
    }
    /** What begins by the clock between two moments. */
    fun starting(l: List<Match>, from: Long, to: Long) = l.filter { it.alert && it.timeKnown && !it.over && Leagues.of(it.path)?.kind != Kind.TENNIS && it.start in from + 1..to }

    /** What begins within so many minutes and was not announced yet. */
    fun soon(l: List<Match>, now: Long, minutes: Int, told: Set<String>) = if (minutes <= 0) emptyList() else l.filter { it.alert && it.timeKnown && !it.long && !it.over && !it.live && it.start - now in 1..minutes * 60_000L && it.key !in told }

    /** Blocking. Everything of the next seven days, also the games that are too far away for the home screen. */
    fun week(c: Context): List<Match> {
        val all = Following.list(c).filter { it.on }
        return merge(collect(c, all) + perLeague(all) { l, f ->
            if (l.kind != Kind.TEAMS || !f.whole && l.group == Group.FOOTBALL) emptyList()
            else Sports.week(l).filter { f.whole || it.homeId == f.id || it.awayId == f.id }.map { it.copy(home = f.home, day = f.day, alert = f.alert, own = !f.whole, app = f.app) }
        })
    }

    /** The next seven days that have something, each with what is on. What goes on for days is there on every one of them. */
    fun days(l: List<Match>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, List<Match>>> {
        fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val today = day(now)
        return (0L..6L).map(today::plusDays).map { d -> d to l.filter { m -> if (m.long) d in day(m.start)..day(m.end - 1) else day(m.start) == d || d == today && m.start < now && now < m.end && !m.over }.sortedBy { it.start } }.filter { it.second.isNotEmpty() }
    }

    /** ESPN has no list of the best golfers: these did well in the large tournaments of 2026. */
    private val GOLFERS by lazy { "10046:Bryson DeChambeau;4419142:Akshay Bhatia;4513:Keegan Bradley;5054388:Jacob Bridgeman;9938:Sam Burns;6007:Patrick Cantlay;11119:Wyndham Clark;9126:Corey Conners;9037:Matt Fitzpatrick;5539:Tommy Fleetwood;4251:Ryan Fox;5076021:Ryan Gerard;4690755:Chris Gotterup;4404992:Ben Griffin;1225:Brian Harman;5553:Tyrrell Hatton;5409:Russell Henley;4425899:Daniel Hillier;4858572:Ryo Hisatsune;8973:Max Homa;4364873:Viktor Hovland;11382:Sungjae Im;3448:Dustin Johnson;7081:Si Woo Kim;4602673:Tom Kim;10364:Kurt Kitayama;6798:Brooks Koepka;5716:Francesco Laporta;4410932:Min Woo Lee;9221:Haotong Li;4587:Shane Lowry;11378:Robert MacIntyre;5860:Hideki Matsuyama;3470:Rory McIlroy;9530:Maverick McNealy;10839:Adrian Meronk;10592:Collin Morikawa;4858859:Rasmus Neergaard-Petersen;11099:Joaqu\u00EDn Niemann;3832:Alex Noren;4382434:Niklas N\u00F8rgaard;11340:Victor Perez;4895429:David Puig;9780:Jon Rahm;10906:Aaron Rai;5579:Patrick Reed;4348470:Kristoffer Reitan;569:Justin Rose;10140:Xander Schauffele;9478:Scottie Scheffler;388:Adam Scott;10166:J.J. Spaun;5467:Jordan Spieth;8961:Sepp Straka;3792:Nick Taylor;10980:Sahith Theegala;4848:Justin Thomas;10548:Matt Wallace;3550:Gary Woodland;4425906:Cameron Young;4375972:Ludvig \u00C5berg"
        .split(";").map { Star(it.substringBefore(":"), it.substringAfter(":")) } }
}
