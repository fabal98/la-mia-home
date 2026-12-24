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

enum class Sport(val path: String) { F1("racing/f1"), ATP("tennis/atp"), WTA("tennis/wta"), NBA("basketball/nba"), NFL("football/nfl"), NHL("hockey/nhl");
    val title get() = when (this) { F1 -> "Formula 1"; ATP -> tr("Tennis, men"); WTA -> tr("Tennis, women"); else -> name }
}

/** One line on the page of an event: a session, a match or a game. result is a score, which can be hidden. */
data class Part(val name: String, val start: Long, val live: Boolean, val over: Boolean, val result: String = "") {
    fun time(now: Long, zone: ZoneId = ZoneId.systemDefault()) = if (live) tr("Live") else Sports.day(start, now, zone)
}

/** What comes next in a sport: a race weekend, a tournament, or the games of the coming days. */
data class Event(val sport: Sport, val name: String, val start: Long, val end: Long, val parts: List<Part>, val table: List<Pair<String, String>> = emptyList()) {
    fun live(now: Long) = parts.any { it.live } || now in start until end && sport == Sport.F1 && next(now)?.let { now >= it.start } == true
    fun next(now: Long) = parts.firstOrNull { it.live } ?: parts.firstOrNull { !it.over && it.start + 2 * 3_600_000L > now }
}

/** Sports besides football, from ESPN's public lists. Nothing about the user is sent. */
object Sports {
    private const val DAY = 86_400_000L

    fun day(start: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(start).atZone(zone)
        val name = when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())) { 0L -> tr("Today"); 1L -> tr("Tomorrow"); else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM", Lang.locale)) }
        return "$name, ${Clock.time(start, zone)}"
    }

    private fun ms(s: String) = OffsetDateTime.parse(s).toInstant().toEpochMilli()
    private fun state(o: JSONObject) = o.optJSONObject("status")?.optJSONObject("type")

    /** The race weekend that is on or comes next. */
    fun parseRaces(json: String, now: Long): Event? = JSONObject(json).optJSONArray("events").items().mapNotNull { e ->
        try {
            val parts = e.getJSONArray("competitions").items().map { c ->
                val short = c.optJSONObject("type")?.optString("abbreviation").orEmpty(); val s = state(c)
                val name = when (short) { "FP1", "FP2", "FP3" -> tr("Practice %s", short.last()); "Qual" -> tr("Qualifying"); "SS" -> tr("Sprint qualifying"); "SR" -> "Sprint"; "Race" -> tr("Race"); else -> short }
                val first = c.optJSONArray("competitors").items().filter { it.optInt("order") in 1..3 }.sortedBy { it.optInt("order") }.mapNotNull { it.optJSONObject("athlete")?.optString("shortName") }
                val over = s?.optBoolean("completed") == true
                Part(name, ms(c.getString("date")), s?.optString("state") == "in", over, if (over) first.joinToString(" · ") else "")
            }.sortedBy { it.start }
            Event(Sport.F1, e.getString("name"), parts.first().start, parts.last().start + 3 * 3_600_000L, parts)
        } catch (x: Exception) { null }
    }.filter { it.end > now }.minByOrNull { it.start }

    /** Drivers and their points. */
    fun parseDrivers(json: String): List<Pair<String, String>> = JSONObject(json).optJSONArray("children").items().firstOrNull()?.optJSONObject("standings")?.optJSONArray("entries").items().mapNotNull { e ->
        val points = e.optJSONArray("stats").items().firstOrNull { it.optString("name") == "championshipPts" }?.optString("displayValue") ?: return@mapNotNull null
        (e.optJSONObject("athlete")?.optString("displayName") ?: return@mapNotNull null) to points
    }

    /** The tournament that is on, the largest of several, or the next one, with what is played in the singles. */
    fun parseTennis(json: String, sport: Sport, now: Long): Event? {
        val singles = if (sport == Sport.ATP) "mens-singles" else "womens-singles"
        val all = JSONObject(json).optJSONArray("events").items().mapNotNull { e ->
            try {
                val games = e.optJSONArray("groupings").items().filter { it.optJSONObject("grouping")?.optString("slug") == singles }.flatMap { it.optJSONArray("competitions").items() }.mapNotNull { c ->
                    val two = c.optJSONArray("competitors").items().sortedBy { it.optInt("order") }
                    val names = two.map { it.optJSONObject("athlete")?.optString("shortName").orEmpty() }
                    if (names.size != 2 || names.any { it.isEmpty() || it == "TBD" }) return@mapNotNull null
                    val s = state(c); val sets = two.map { t -> t.optJSONArray("linescores").items().map { it.optDouble("value", 0.0).toInt() } }
                    Part(names.joinToString(" – "), ms(c.getString("date")), s?.optString("state") == "in", s?.optString("state") == "post", sets[0].zip(sets[1]).joinToString("  ") { (x, y) -> "$x-$y" })
                }.sortedBy { it.start }
                // Live first, then what comes, then the latest results.
                val parts = games.filter { it.live } + games.filter { !it.live && !it.over } + games.filter { it.over }.reversed()
                Event(sport, e.getString("name").substringBefore(" presented by"), ms(e.getString("date")), ms(e.getString("endDate")), parts.take(12)) to e.optBoolean("major")
            } catch (x: Exception) { null }
        }.filter { it.first.end > now }
        return (all.filter { it.first.start <= now }.maxByOrNull { (if (it.second) 1000 else 0) + it.first.parts.size } ?: all.minByOrNull { it.first.start })?.first
    }

    /** The games of a league in the coming days. */
    fun parseGames(json: String, sport: Sport, now: Long): Event? {
        val games = JSONObject(json).optJSONArray("events").items().mapNotNull { e ->
            try {
                val two = e.getJSONArray("competitions").getJSONObject(0).getJSONArray("competitors").items(); val s = state(e)
                fun side(where: String) = two.first { it.getString("homeAway") == where }
                fun name(where: String) = side(where).getJSONObject("team").let { t -> t.optString("shortDisplayName").ifEmpty { t.getString("displayName") } }
                val live = s?.optString("state") == "in"; val over = s?.optString("state") == "post"
                Part("${name("home")} – ${name("away")}", ms(e.getString("date")), live, over, if (live || over) "${side("home").optString("score")} – ${side("away").optString("score")}" else "")
            } catch (x: Exception) { null }
        }.filter { it.live || it.start > now - DAY }.sortedBy { it.start }
        val parts = games.filter { it.live } + games.filter { !it.live && !it.over } + games.filter { it.over }.reversed()
        val first = parts.firstOrNull { !it.over } ?: return null
        return Event(sport, first.name, first.start, first.start + 3 * 3_600_000L, parts.take(12))
    }

    private fun ask(address: String): String {
        val con = URL(address).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 12000
        return try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
    }

    private val kept = HashMap<Sport, Pair<Long, Event?>>()

    /** Blocking. Asks at most every ten minutes, each minute while something is live; keeps the last answer when offline. */
    fun next(sport: Sport): Event? {
        val now = System.currentTimeMillis(); val before = synchronized(kept) { kept[sport] }
        if (before != null && now - before.first < (if (before.second?.live(now) == true) 50_000 else 600_000)) return before.second
        val fresh = try {
            val list = "https://site.api.espn.com/apis/site/v2/sports/${sport.path}/scoreboard?limit=200&dates="
            val today = LocalDate.now(ZoneOffset.UTC); val f = DateTimeFormatter.BASIC_ISO_DATE
            when (sport) {
                Sport.F1 -> (parseRaces(ask(list + today.year), now) ?: parseRaces(ask(list + (today.year + 1)), now))?.let { e ->
                    e.copy(table = try { parseDrivers(ask("https://site.api.espn.com/apis/v2/sports/racing/f1/standings")).take(8) } catch (x: Exception) { emptyList() }) }
                // Only today first, since a whole month of tennis is much to load.
                Sport.ATP, Sport.WTA -> parseTennis(ask(list + today.format(f)), sport, now)?.takeIf { it.start <= now } ?: parseTennis(ask("$list${today.format(f)}-${today.plusDays(30).format(f)}"), sport, now)
                // The present round first, then day by day: these leagues do not answer for several days at once.
                else -> parseGames(ask(list.substringBefore("?")), sport, now) ?: (0L..3L).asSequence().mapNotNull { parseGames(ask(list + today.plusDays(it).format(f)), sport, now) }.firstOrNull()
            }
        } catch (e: Exception) { return before?.second }
        synchronized(kept) { kept[sport] = now to fresh }
        return fresh
    }
}
