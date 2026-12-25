package app.tvhome

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private fun JSONArray?.items(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

/**
 * One line on the page of an event: a session, a match or a bout. result can be hidden. people: their numbers, the first one first.
 * key: worth its place on the home screen (a race or qualifying, a final). race: the one it is all about.
 */
data class Part(val name: String, val start: Long, val live: Boolean, val over: Boolean, val result: String = "", val people: List<String> = emptyList(), val names: List<String> = emptyList(), val round: String = "", val key: Boolean = false, val race: Boolean = false) {
    fun time(now: Long, zone: ZoneId = ZoneId.systemDefault()) = if (live) tr("Live") else Sports.day(start, now, zone)
}

data class Line(val rank: Int, val id: String, val name: String, val value: String)
data class Table(val name: String, val rows: List<Line>)

/** What comes next in a sport: a race weekend, a tournament, or the games of the coming days. */
data class Event(val league: League, val name: String, val start: Long, val end: Long, val parts: List<Part>, val table: List<Table> = emptyList(), val games: List<Match> = emptyList(), val id: String = "") {
    fun live(now: Long) = games.any { it.live } || parts.any { it.live } || now in start until end && league.kind == Kind.RACE && next(now)?.let { now >= it.start } == true
    fun next(now: Long) = parts.firstOrNull { it.live } ?: parts.firstOrNull { !it.over && it.start + 2 * 3_600_000L > now }
}

/** All sports, from ESPN's public lists. Nothing about the user is sent. */
object Sports {
    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L
    private const val API = "https://site.api.espn.com/apis/site/v2/sports"

    fun day(start: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(start).atZone(zone)
        val name = when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())) { 0L -> tr("Today"); 1L -> tr("Tomorrow"); else -> at.format(DateTimeFormatter.ofPattern(Lang.date("EEE d MMM"), Lang.locale)) }
        return "$name, ${Clock.time(start, zone)}"
    }

    private fun ms(s: String) = OffsetDateTime.parse(s).toInstant().toEpochMilli()
    private fun state(o: JSONObject) = o.optJSONObject("status")?.optJSONObject("type")
    private fun JSONObject.short() = optJSONObject("athlete")?.let { it.optString("shortName").ifEmpty { it.optString("displayName") } }.orEmpty()
    private fun events(json: String) = JSONObject(json).optJSONArray("events").items()

    /** The race weekends that are on or come next. */
    fun parseRaces(json: String, l: League, now: Long): List<Event> = events(json).mapNotNull { e ->
        try {
            val parts = e.getJSONArray("competitions").items().map { c ->
                val short = c.optJSONObject("type")?.optString("abbreviation").orEmpty(); val s = state(c)
                val name = when (short) { "FP1", "FP2", "FP3" -> tr("Practice %s", short.last()); "Qual" -> tr("Qualifying"); "SS" -> tr("Sprint qualifying"); "SR" -> "Sprint"; "Race", "" -> tr("Race"); else -> short }
                val order = c.optJSONArray("competitors").items().filter { it.optInt("order") > 0 }.sortedBy { it.optInt("order") }
                val over = s?.optBoolean("completed") == true; val live = s?.optString("state") == "in"; val race = short == "Race" || short.isEmpty()
                Part(name, ms(c.getString("date")), live, over, if (over || live) order.take(3).joinToString(" · ") { it.short() } else "", if (over || live) order.map { it.optString("id") } else emptyList(), key = race || short == "Qual" || short == "SR", race = race)
            }.sortedBy { it.start }
            Event(l, e.getString("name"), parts.first().start, parts.last().start + 3 * HOUR, parts, id = e.optString("id"))
        } catch (x: Exception) { null }
    }.filter { it.end > now }.sortedBy { it.start }

    /** The tournaments that are on, the largest first, or else the next one, with what is played in the singles. */
    fun parseTennis(json: String, l: League, now: Long): List<Event> {
        val singles = if (l.path == "tennis/atp") "mens-singles" else "womens-singles"
        val all = events(json).mapNotNull { e ->
            try {
                val games = e.optJSONArray("groupings").items().filter { it.optJSONObject("grouping")?.optString("slug") == singles }.flatMap { it.optJSONArray("competitions").items() }.mapNotNull { c ->
                    val two = c.optJSONArray("competitors").items().sortedBy { it.optInt("order") }
                    val names = two.map { it.short() }
                    if (names.size != 2 || names.any { it.isEmpty() || it == "TBD" }) return@mapNotNull null
                    val s = state(c); val sets = two.map { t -> t.optJSONArray("linescores").items().map { it.optDouble("value", 0.0).toInt() } }; val round = c.optJSONObject("round")?.optString("displayName").orEmpty()
                    Part(names.joinToString(" – "), ms(c.getString("date")), s?.optString("state") == "in", s?.optString("state") == "post", sets[0].zip(sets[1]).joinToString("  ") { (x, y) -> "$x-$y" }, two.map { it.optString("id") }, names,
                        if (round == "Final") tr("Final") else "", key = round == "Final", race = round == "Final")
                }.sortedBy { it.start }
                // Live first, then what comes, then the latest results.
                val parts = games.filter { it.live } + games.filter { !it.live && !it.over } + games.filter { it.over }.reversed()
                Event(l, e.getString("name").substringBefore(" presented by"), ms(e.getString("date")), ms(e.getString("endDate")), parts, id = e.optString("id")) to e.optBoolean("major")
            } catch (x: Exception) { null }
        }.filter { it.first.end > now }
        val on = all.filter { it.first.start <= now }.sortedByDescending { (if (it.second) 1000 else 0) + it.first.parts.size }
        return on.map { it.first }.ifEmpty { all.sortedBy { it.first.start }.take(1).map { it.first } }
    }

    fun parseGolf(json: String, l: League, now: Long): List<Event> = events(json).mapNotNull { e ->
        try {
            val c = e.optJSONArray("competitions").items().firstOrNull(); val s = state(e) ?: c?.let(::state); val start = ms(e.getString("date")); val end = ms(e.optString("endDate").ifEmpty { e.getString("date") }) + 22 * HOUR
            val live = s?.optString("state") == "in"; val over = s?.optString("state") == "post"
            val order = c?.optJSONArray("competitors").items().sortedBy { it.optInt("order", 999) }; var rank = 0; var last = ""
            // Players with the same score share a place.
            val rows = order.mapIndexed { i, p -> val v = p.optString("score"); if (v != last || i == 0) { rank = i + 1; last = v }; Line(rank, p.optString("id"), p.optJSONObject("athlete")?.optString("displayName").orEmpty(), if (live || over) v else "") }
            Event(l, e.getString("name").substringBefore(" presented by"), start, end, listOf(Part(e.getString("name"), start, live, over)), if (rows.isEmpty()) emptyList() else listOf(Table(tr("Standings"), rows)), id = e.optString("id"))
        } catch (x: Exception) { null }
    }.filter { it.end > now }.sortedBy { it.start }

    /** The evenings with their bouts; the main one is the last. */
    fun parseFights(json: String, l: League, now: Long): List<Event> = events(json).mapNotNull { e ->
        try {
            val parts = e.getJSONArray("competitions").items().mapNotNull { c ->
                val two = c.optJSONArray("competitors").items().sortedBy { it.optInt("order") }; if (two.size != 2) return@mapNotNull null
                val s = state(c); val over = s?.optString("state") == "post"
                Part(two.joinToString(" – ") { it.short() }, ms(c.getString("date")), s?.optString("state") == "in", over, if (over) two.firstOrNull { it.optBoolean("winner") }?.let { tr("%s wins", it.short()) }.orEmpty() else "", two.map { it.optString("id") },
                    two.map { it.optJSONObject("athlete")?.optString("displayName").orEmpty() }, c.optJSONObject("type")?.optString("abbreviation").orEmpty())
            }
            Event(l, e.getString("name"), ms(e.getString("date")), parts.maxOf { it.start } + 3 * HOUR, parts, id = e.optString("id"))
        } catch (x: Exception) { null }
    }.filter { it.end > now }.sortedBy { it.start }

    /** One game between two teams. Null when something important is missing. */
    fun game(e: JSONObject, l: League): Match? = try {
        val c = e.getJSONArray("competitions").getJSONObject(0); val two = c.getJSONArray("competitors").items()
        fun side(where: String) = two.first { it.getString("homeAway") == where }.getJSONObject("team")
        fun name(t: JSONObject) = if (l.group == Group.FOOTBALL) Football.name(t.getString("displayName")) else t.optString("shortDisplayName").ifEmpty { t.getString("displayName") }
        val h = side("home"); val a = side("away"); val s = state(e) ?: state(c); val start = ms(e.getString("date"))
        Match(start, c.optBoolean("timeValid", true), name(h), name(a), h.optString("id"), a.optString("id"), l.name, e.optString("id").filter(Char::isDigit), l.path, "", Football.logo(h), Football.logo(a), start + l.group.hours * HOUR,
            s?.optString("state") == "in", s?.optString("state") == "post", score = try { Football.scoreOf(e, l.group) } catch (x: Exception) { null })
    } catch (x: Exception) { null }

    /** The games of a league: live ones, the coming ones, then the latest results. Null when nothing comes any more. */
    fun parseGames(json: String, l: League, now: Long): Event? {
        val games = events(json).mapNotNull { game(it, l) }.filter { it.live || it.start > now - 4 * DAY }.sortedBy { it.start }
        val list = games.filter { it.live } + games.filter { !it.live && !it.over && it.end > now } + games.filter { it.over }.reversed()
        val first = list.firstOrNull { !it.over } ?: return null
        return Event(l, first.teams, first.start, first.end, emptyList(), games = list)
    }

    /** Only the results. */
    private fun results(json: String, l: League) = events(json).mapNotNull { game(it, l) }.filter { it.over }.sortedByDescending { it.start }

    /** The days on which a league plays, from today on. Empty when it does not say. */
    fun parseDays(json: String, today: LocalDate): List<LocalDate> = JSONObject(json).optJSONArray("leagues").items().firstOrNull()?.optJSONArray("calendar")?.let { a -> (0 until a.length()).mapNotNull { a.opt(it) as? String } }.orEmpty()
        .mapNotNull { try { LocalDate.parse(it.take(10)) } catch (x: Exception) { null } }.filter { it >= today }.sorted()

    /** The next game of a team. */
    fun parseTeam(json: String, l: League): List<Match> = JSONObject(json).optJSONObject("team")?.optJSONArray("nextEvent").items().mapNotNull { game(it, l) }

    /** Won and lost games where that is what counts, points elsewhere. */
    fun parseTables(json: String, l: League): List<Table> {
        fun row(e: JSONObject): Pair<JSONObject, Map<String, String>>? = (e.optJSONObject("team") ?: e.optJSONObject("athlete"))?.let { who -> who to e.optJSONArray("stats").items().associate { it.optString("name") to it.optString("displayValue") } }
        val wins = l.group == Group.BASKETBALL || l.group == Group.GRIDIRON || l.group == Group.BASEBALL
        fun dig(o: JSONObject): List<Table> {
            val rows = o.optJSONObject("standings")?.optJSONArray("entries").items().mapNotNull(::row)
            val here = if (rows.isEmpty()) emptyList() else {
                fun n(m: Map<String, String>, key: String) = m[key]?.replace(",", "")?.toDoubleOrNull()
                val sorted = if (l.group == Group.HOCKEY) rows.sortedByDescending { n(it.second, "points") } else rows.sortedBy { (_, m) -> n(m, "rank") ?: n(m, "playoffSeed") ?: 999.0 }
                listOf(Table(if (l.kind != Kind.RACE) o.optString("name") else if (rows[0].first.has("color")) tr("Teams") else tr("Drivers"), sorted.mapIndexed { i, (who, m) ->
                    val id = who.optString("id"); val people = l.kind == Kind.RACE
                    Line(i + 1, if (people && who.has("color")) "t$id" else id, if (people || l.group == Group.FOOTBALL) Football.name(who.optString("displayName")) else who.optString("shortDisplayName").ifEmpty { who.optString("displayName") },
                        if (wins) m["overall"].orEmpty() else m["championshipPts"] ?: m["points"].orEmpty())
                }))
            }
            return here + o.optJSONArray("children").items().flatMap(::dig)
        }
        return dig(JSONObject(json))
    }

    /** The players and their points. */
    fun parseRanking(json: String): List<Pair<Star, String>> = JSONObject(json).optJSONArray("rankings").items().firstOrNull()?.optJSONArray("ranks").items().mapNotNull { r -> r.optJSONObject("athlete")?.let { Star(it.optString("id"), it.optString("displayName")) to r.optInt("points").let { p -> if (p > 0) "$p" else "" } } }.filter { it.first.id.isNotEmpty() }

    private fun ask(address: String): String {
        val con = URL(address).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 12000; con.setRequestProperty("User-Agent", "tv-home-screen/0.3")
        return try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
    }

    /** Whether the last question got no answer, so that "nothing is planned" is only said when it is known. */
    @Volatile var failed = false
        private set

    private class Kept(val at: Long, val value: Any?)
    private val kept = HashMap<String, Kept>()

    /** Blocking. The last answer as long as it is fresh, and also when there is no new one. */
    @Suppress("UNCHECKED_CAST")
    private fun <T> keep(key: String, fresh: (T) -> Long, none: T, load: (T?) -> T): T {
        val now = System.currentTimeMillis(); val old = synchronized(kept) { kept[key] }
        if (old != null && now - old.at < fresh(old.value as T)) return old.value
        val value = try { load(old?.value as T?) } catch (e: Exception) { failed = true; return old?.value as T? ?: none }
        failed = false
        synchronized(kept) { kept[key] = Kept(now, value) }
        return value
    }

    /** How long an answer stays good: a minute while a game is on, longer for the large lists, hours when nothing is near. */
    private fun fresh(l: League, live: Boolean, next: Long?): Long {
        val now = System.currentTimeMillis(); val minute = 60_000L
        return when {
            live -> when (l.kind) { Kind.TEAMS -> 50_000L; Kind.GOLF -> 10 * minute; else -> 3 * minute }
            next == null -> 3 * HOUR
            next - now < 2 * minute -> if (l.kind == Kind.TEAMS) minute else 3 * minute
            next - now < DAY -> minOf(10 * minute, next - now)
            else -> 3 * HOUR
        }
    }

    /** Blocking. The events that are on or come next; empty without a connection. */
    fun events(l: League): List<Event> = keep(l.path, { all: List<Event> -> val now = System.currentTimeMillis()
        fresh(l, all.any { it.live(now) }, all.flatMap { e -> e.games.filter { !it.over }.map { it.start } + e.parts.filter { !it.over }.map { it.start } }.minOrNull()) }, emptyList()) { load(l, System.currentTimeMillis()) }
    fun next(l: League): Event? = events(l).firstOrNull()

    private fun load(l: League, now: Long): List<Event> {
        val board = "$API/${l.path}/scoreboard"; val list = "$board?limit=200&dates="
        val today = LocalDate.now(ZoneOffset.UTC); val f = DateTimeFormatter.BASIC_ISO_DATE
        return when (l.kind) {
            // The present weekend first: a whole year is much to load.
            Kind.RACE -> parseRaces(ask(board), l, now).ifEmpty { parseRaces(ask(list + today.year), l, now) }.ifEmpty { parseRaces(ask(list + (today.year + 1)), l, now) }.take(3).map { it.copy(table = tables(l)) }
            // Only today first, since a whole month of tennis is much to load.
            Kind.TENNIS -> parseTennis(ask(list + today.format(f)), l, now).filter { it.start <= now }.ifEmpty { parseTennis(ask("$list${today.format(f)}-${today.plusDays(30).format(f)}"), l, now) }
            Kind.GOLF -> parseGolf(ask(board), l, now).filter { it.start <= now + DAY }.ifEmpty { parseGolf(ask("$list${today.format(f)}-${today.plusDays(60).format(f)}"), l, now) }.take(3)
            Kind.FIGHT -> parseFights(ask("$list${today.minusDays(1).format(f)}-${today.plusDays(90).format(f)}"), l, now)
            Kind.TEAMS -> {
                // The present round first; then the next day in the calendar, or month by month: these leagues do not answer for several days at once.
                val first = ask(board); val past = results(first, l)
                val e = parseGames(first, l, now) ?: days(parseDays(first, today)) { parseGames(ask(list + it.format(f)), l, now) }
                    ?: (0L..3L).asSequence().mapNotNull { try { parseGames(ask("$board?limit=80&dates=" + today.plusMonths(it).format(DateTimeFormatter.ofPattern("yyyyMM"))), l, now) } catch (x: java.io.IOException) { null } }.firstOrNull()
                // A break is no reason to forget the last results.
                listOfNotNull(e?.let { it.copy(games = it.games + (past - it.games.toSet()).take(12)) } ?: if (past.isEmpty()) null else Event(l, l.name, past[0].start, past[0].end, emptyList(), games = past.take(12)))
            }
        }
    }

    /** Blocking. All games of a league from yesterday to a week from now. Asked for day by day, as there is no answer for several at once. */
    fun week(l: League): List<Match> {
        val today = LocalDate.now(ZoneOffset.UTC); val board = "$API/${l.path}/scoreboard"
        val known = keep("days ${l.path}", { _: List<LocalDate> -> DAY }, emptyList()) { parseDays(ask(board), today.minusDays(1)) }
        // A day is one in America: the games of its evening are on the next day here.
        return (-1L..7L).map(today::plusDays).filter { known.isEmpty() || it in known }.flatMap { d ->
            keep("day ${l.path} $d", { g: List<Match> -> val now = System.currentTimeMillis(); if (g.any { !it.over && it.start < now + 10 * 60_000L }) 60_000L else 3 * HOUR }, emptyList()) { events(ask("$board?limit=200&dates=" + d.format(DateTimeFormatter.BASIC_ISO_DATE))).mapNotNull { game(it, l) } }
        }.distinctBy { it.key }
    }

    /** The first days of the calendar with games, until there are enough for a page. */
    private fun days(all: List<LocalDate>, load: (LocalDate) -> Event?): Event? {
        var found: Event? = null
        for (d in all.take(4)) { val e = load(d) ?: continue; found = found?.copy(games = (found.games + e.games).distinctBy { it.key }) ?: e; if (found.games.size >= 6) break }
        return found
    }

    /** Blocking. The next game of a team, in all competitions that are known for it. */
    fun team(l: League, id: String): List<Match> = keep("team ${l.path} $id", { all: List<Match> -> fresh(l, false, all.firstOrNull()?.start).coerceAtLeast(10 * 60_000L) }, emptyList()) { old ->
        val now = System.currentTimeMillis(); val own = parseTeam(ask("$API/${l.path}/teams/$id"), l)
        val more = l.also.filter { it != l.path }.mapNotNull(Leagues::of).flatMap { try { parseTeam(ask("$API/${it.path}/teams/$id"), it) } catch (x: Exception) { emptyList() } }
        // A game that is being played may already have given way to the next one.
        (old.orEmpty().filter { now in it.start until it.end } + own + more).distinctBy { it.key }.filter { it.end > now }.sortedBy { it.start }.mapNotNull { m ->
            // In rugby this list has the same team on both sides; the game itself knows better.
            if (m.homeId != m.awayId) m else try { game(JSONObject(ask("$API/${m.path}/scoreboard/${m.id}")), Leagues.of(m.path) ?: l)?.takeIf { it.homeId != it.awayId } } catch (x: Exception) { null }
        }
    }

    /** Blocking. */
    fun tables(l: League): List<Table> = keep("table ${l.path}", { t: List<Table> -> if (t.isEmpty()) DAY else HOUR }, emptyList()) {
        if (l.kind == Kind.TENNIS) parseRanking(ask("$API/${l.path}/rankings")).take(20).let { r -> if (r.isEmpty()) emptyList() else listOf(Table(tr("World ranking"), r.mapIndexed { i, (s, points) -> Line(i + 1, s.id, s.name, points) })) }
        else if (l.kind == Kind.TEAMS || l.kind == Kind.RACE) parseTables(ask("https://site.api.espn.com/apis/v2/sports/${l.path}/standings"), l) else emptyList()
    }
    /** Blocking. Teams, drivers and players with this name, in the leagues that can be followed. Fails without a connection. */
    fun named(words: String): List<Pair<League, Star>> = parseNamed(ask("https://site.web.api.espn.com/apis/common/v3/search?limit=30&type=team,player&query=" + java.net.URLEncoder.encode(words.trim(), "UTF-8")))
    fun parseNamed(json: String): List<Pair<League, Star>> = JSONObject(json).optJSONArray("items").items().mapNotNull { x ->
        val l = Leagues.of("${x.optString("sport")}/${x.optString("defaultLeagueSlug").ifEmpty { x.optString("league") }}") ?: return@mapNotNull null
        // In a league of teams nobody follows a single player, and the other way round.
        if ((x.optString("type") == "team") != (l.kind == Kind.TEAMS) || x.optString("id").isEmpty()) null else l to Star(x.optString("id"), Football.name(x.optString("displayName")))
    }.distinctBy { it.first.path to it.second.id }

    /** Blocking. */
    fun teams(l: League): List<Star> = Football.parseTeams(ask("$API/${l.path}/teams?limit=400")).map { Star(it.first, it.second) }
    fun ranking(l: League): List<Star> = parseRanking(ask("$API/${l.path}/rankings")).take(100).map { it.first }
    /** Everybody with a bout in the next months. */
    fun fighters(l: League): List<Star> = events(l).flatMap { it.parts }.flatMap { p -> p.people.zip(p.names) }.distinctBy { it.first }.filter { it.second.isNotEmpty() }.sortedBy { it.second }.map { Star(it.first, it.second) }
}
