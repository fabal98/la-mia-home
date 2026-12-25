package app.tvhome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * A game between two teams, in any sport. With a title it is something else: a race, a tournament, a bout.
 * note: what there is to say about the result, which can be hidden. big: can make a day a match day.
 * The last five say what it is there for; see Follow.
 */
data class Match(val start: Long, val timeKnown: Boolean, val host: String, val guest: String, val homeId: String, val awayId: String, val league: String, val id: String = "",
    val path: String = "soccer/all", val title: String = "", val homeLogo: String = "", val awayLogo: String = "", val end: Long = start + Football.LASTS, val live: Boolean = false, val over: Boolean = false, val note: String = "", val score: Score? = null, val big: Boolean = true,
    val home: Boolean = true, val day: Boolean = true, val alert: Boolean = true, val own: Boolean = true, val app: String = "") {
    val event get() = title.isNotEmpty()
    val teams get() = title.ifEmpty { "$host – $guest" }
    val key get() = id.ifEmpty { "$start $homeId" }
    /** Goes on for days. */
    val long get() = end - start > 20 * 3_600_000L
    val group get() = Leagues.of(path)?.group ?: Group.FOOTBALL

    /** "Oggi, 20:45", "Domani, 18:30", "dom 3 gen, 20:45", or "In progress" for two hours from the start. */
    fun day(now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(start).atZone(zone)
        if (over) return tr("Finished")
        if (live || timeKnown && !long && now in start until end) return tr("In progress")
        val name = when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())) {
            0L -> tr("Today")
            1L -> tr("Tomorrow")
            else -> at.format(DateTimeFormatter.ofPattern(Lang.date("EEE d MMM"), Lang.locale))
        }
        return if (timeKnown) "$name, ${Clock.time(start, zone)}" else name
    }
}

/** The state of play; state is the minute, "Half time" or "Full time". */
data class Score(val home: Int, val away: Int, val state: String, val live: Boolean) {
    fun teams(m: Match) = "${m.host}  $home – $away  ${m.guest}"
}

/** The next matches of football teams in all competitions, from ESPN's public fixture list. Nothing about the user is sent. */
object Football {
    /** How long a match stays on show: also with extra time, and with the result for a while. */
    const val LASTS = 3 * 3_600_000L
    private const val API = "https://site.api.espn.com/apis/site/v2/sports/soccer"
    /** The leagues whose teams can be chosen, with ESPN's names for them. */
    val CHOICE = linkedMapOf("ita.1" to "Serie A", "eng.1" to "Premier League", "esp.1" to "LaLiga", "ger.1" to "Bundesliga", "fra.1" to "Ligue 1",
        "por.1" to "Primeira Liga", "ned.1" to "Eredivisie", "bel.1" to "Pro League", "sco.1" to "Scottish Premiership", "tur.1" to "S\u00FCper Lig", "usa.1" to "MLS", "bra.1" to "Brasileir\u00E3o")
    private const val FRESH = 6 * 3_600_000L
    private val NAMES = mapOf("Internazionale" to "Inter", "AC Milan" to "Milan", "AS Roma" to "Roma", "Hellas Verona" to "Verona")
    private val LEAGUES = mapOf("Italian Serie A" to "Serie A", "Italian Coppa Italia" to "Coppa Italia", "Coppa Italia" to "Coppa Italia",
        "UEFA Champions League" to "Champions League", "UEFA Europa League" to "Europa League", "UEFA Conference League" to "Conference League",
        "English Premier League" to "Premier League")

    /** The name as it is usual at home. */
    fun name(espn: String) = NAMES[espn] ?: espn

    /** Blocking. Null without a connection. */
    fun info(m: Match): MatchInfo? = if (m.id.isEmpty()) null else try { MatchInfo.parse(ask("$API/all/summary?event=${m.id}")) } catch (e: Exception) { null }

    /** Which side has scored since: true for the home team. Null when nobody has. A goal taken back is none. */
    fun scored(before: Score?, now: Score): Boolean? = if (before == null) null else if (now.home > before.home) true else if (now.away > before.away) false else null

    private fun store(c: Context) = c.getSharedPreferences("football", Context.MODE_PRIVATE)

    /** The number the team has at ESPN and its name; null when no team was chosen. */
    fun team(c: Context): Pair<String, String>? = store(c).let { s -> (s.getString("team", BuildConfig.TEAM)!! to s.getString("team_name", BuildConfig.TEAM_NAME)!!).takeIf { it.first.isNotEmpty() } }
    fun choose(c: Context, team: Pair<String, String>?) = store(c).edit().putString("team", team?.first.orEmpty()).putString("team_name", team?.second.orEmpty()).apply()

    fun parseTeams(json: String): List<Pair<String, String>> {
        val l = JSONObject(json).getJSONArray("sports").getJSONObject(0).getJSONArray("leagues").getJSONObject(0).getJSONArray("teams")
        return (0 until l.length()).map { l.getJSONObject(it).getJSONObject("team") }.map { t -> t.getString("id").filter(Char::isDigit) to t.getString("displayName").let { NAMES[it] ?: it } }.sortedBy { it.second }
    }

    private fun ask(address: String): String {
        val con = URL(address).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 8000; con.setRequestProperty("User-Agent", "tv-home-screen/0.3")
        return try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
    }

    /** The address of a badge, for dark backgrounds where there is one: see badge(). */
    fun logo(team: JSONObject) = (team.optJSONArray("logos")?.optJSONObject(0)?.optString("href") ?: team.optString("logo")).replace("/scoreboard/", "/")

    fun parse(json: String): List<Match> {
        val events = JSONObject(json).optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).mapNotNull { i ->
            try {
                val e = events.getJSONObject(i); val c = e.getJSONArray("competitions").getJSONObject(0)
                val sides = c.getJSONArray("competitors")
                fun side(where: String) = (0 until sides.length()).map(sides::getJSONObject).first { it.getString("homeAway") == where }.getJSONObject("team")
                fun name(t: JSONObject) = t.getString("displayName").let { NAMES[it] ?: it }
                fun id(t: JSONObject) = t.getString("id").filter(Char::isDigit)
                val league = e.optJSONObject("league")?.optString("name").orEmpty()
                val h = side("home"); val a = side("away")
                Match(OffsetDateTime.parse(e.getString("date")).toInstant().toEpochMilli(), c.optBoolean("timeValid", true), name(h), name(a), id(h), id(a), LEAGUES[league] ?: Leagues.of("soccer/" + e.optJSONObject("league")?.optString("slug").orEmpty())?.name ?: league, e.optString("id").filter(Char::isDigit), "soccer/" + e.optJSONObject("league")?.optString("slug").orEmpty().ifEmpty { "all" }, homeLogo = logo(h), awayLogo = logo(a))
            } catch (x: Exception) { null }
        }.sortedBy { it.start }
    }

    private fun write(l: List<Match>) = JSONArray(l.map { JSONArray(listOf(it.start, it.timeKnown, it.host, it.guest, it.homeId, it.awayId, it.league, it.id, it.homeLogo, it.awayLogo, it.path)) }).toString()
    private fun read(s: String) = JSONArray(s).let { l -> (0 until l.length()).map { l.getJSONArray(it) }.map { Match(it.getLong(0), it.getBoolean(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getString(7), it.optString(10).ifEmpty { "soccer/all" }, homeLogo = it.optString(8), awayLogo = it.optString(9)) } }

    /** Blocking. Asks for the list at most every six hours and keeps the last one when offline. */
    fun next(c: Context, id: String): List<Match> {
        val now = System.currentTimeMillis()
        var known = try { read(store(c).getString("list $id", "[]")!!) } catch (e: Exception) { emptyList() }
        if (now - store(c).getLong("at $id", 0) > FRESH) try {
            val fresh = parse(ask("$API/all/teams/$id/schedule?fixture=true"))
            // A match that is being played may already have left the list.
            known = (known.filter { now in it.start until it.start + LASTS } + fresh).distinctBy { it.start }
            store(c).edit().putString("list $id", write(known)).putLong("at $id", now).apply()
        } catch (e: Exception) { }
        return known.filter { it.start + LASTS > now }.take(6)
    }

    /** Null before the start. */
    fun parseScore(json: String, group: Group = Group.FOOTBALL): Score? = scoreOf(JSONObject(json), group)
    fun scoreOf(e: JSONObject, group: Group): Score? {
        val c = e.getJSONArray("competitions").getJSONObject(0)
        val status = e.optJSONObject("status") ?: c.getJSONObject("status"); val type = status.getJSONObject("type")
        val sides = c.getJSONArray("competitors")
        fun points(where: String) = (0 until sides.length()).map(sides::getJSONObject).first { it.getString("homeAway") == where }.optString("score").toIntOrNull()
        val live = type.getString("state") == "in"
        if (!live && !type.optBoolean("completed")) return null
        val clock = status.optString("displayClock"); val part = status.optInt("period")
        val text = when {
            !live -> if (group == Group.FOOTBALL || group == Group.RUGBY) tr("Full time") else tr("Finished")
            type.getString("name") == "STATUS_HALFTIME" -> tr("Half time")
            group == Group.BASEBALL -> if (part > 0) tr("Inning %s", part) else tr("In progress")
            group == Group.BASKETBALL || group == Group.GRIDIRON || group == Group.AUSSIE || group == Group.HOCKEY -> if (part == 0) tr("In progress") else {
                val last = if (group == Group.HOCKEY) 3 else 4
                (if (part > last) tr("Overtime") else tr("%s of %s", part, last)) + if (clock.isEmpty() || clock == "0:00" || clock == "0.0") "" else "  $clock"
            }
            // 90'+5' becomes 90+5'
            else -> clock.replace("'", "").ifEmpty { null }?.let { "$it'" } ?: tr("In progress")
        }
        return Score(points("home") ?: return null, points("away") ?: return null, text, live)
    }

    /** Blocking. Null when there is no score yet or no connection. */
    fun score(m: Match): Score? = if (m.id.isEmpty() || m.event) null else try { parseScore(ask("https://site.api.espn.com/apis/site/v2/sports/${if (m.group == Group.FOOTBALL) "soccer/all" else m.path}/scoreboard/${m.id}"), m.group) } catch (e: Exception) { null }

    /** "in 3 h 12 min"; null once it has begun, when the time is not fixed, and while it is days away: then the date says more. */
    fun countdown(m: Match, now: Long): String? {
        if (!m.timeKnown || m.long || now >= m.start || m.start - now > 36 * 3_600_000L) return null
        val min = (m.start - now + 59_999) / 60_000
        return tr("in %s", listOfNotNull(if (min >= 60) "${min / 60} h" else null, if (min % 60 > 0) "${min % 60} min" else null).joinToString(" "))
    }

    /** A whole league has many: only the last ones stay, at most 12 MB. */
    private val badges = object : android.util.LruCache<String, Bitmap>(12 shl 20) { override fun sizeOf(key: String, b: Bitmap) = b.byteCount }

    /** The version of a badge that suits the page first, then the other one. */
    fun versions(address: String, light: Boolean) = listOf(address.replace("/500/", "/500-dark/"), address).sortedBy { (it == address) != light }.distinct()
    private fun address(id: String) = "https://a.espncdn.com/i/teamlogos/soccer/500/$id.png"

    /** Blocking. Badges for the wall behind DAZN: the teams that are followed and those they meet, then others of their league. */
    fun wall(c: Context, matches: List<Match>): List<String> {
        val own = matches.filter { !it.event && it.app in listOf("", "DAZN") }.flatMap { m -> listOf(m.homeLogo to m.homeId, m.awayLogo to m.awayId) }.mapNotNull { (logo, id) -> logo.ifEmpty { if (id.isEmpty()) null else address(id) } }.distinct()
        val followed = Following.list(c).filter { it.on && it.league.startsWith("soccer/") }
        val mine = followed.filter { !it.whole }.map { address(it.id) }
        if (own.size >= 20) return (mine + own).distinct().take(35)
        val league = followed.map { it.league }.firstOrNull() ?: "soccer/uefa.champions"
        val others = try { Sports.teams(Leagues.of(league)!!).map { address(it.id) } } catch (e: Exception) { emptyList() }
        return (mine + own + others).distinct().take(30)
    }

    /** Blocking. The badge of one side, in its version for dark backgrounds if there is one. Null for races and the like. */
    fun badge(m: Match, home: Boolean, large: Boolean = false, light: Boolean = Look.light): Bitmap? = badge((if (home) m.homeLogo else m.awayLogo).ifEmpty { (if (home) m.homeId else m.awayId).let { if (it.isEmpty() || m.event) "" else "https://a.espncdn.com/i/teamlogos/soccer/500/$it.png" } }, large, light)
    private fun badge(address: String, large: Boolean, light: Boolean): Bitmap? = if (address.isEmpty()) null else synchronized(badges) { badges.get("$address $large $light") } ?: versions(address, light).firstNotNullOfOrNull { a ->
        try {
            val con = URL(a).openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 8000; con.setRequestProperty("User-Agent", "tv-home-screen/0.3")
            try { con.inputStream.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = if (large) 1 else 4 }) } } finally { con.disconnect() }
        } catch (e: Exception) { null }
    }?.also { synchronized(badges) { badges.put("$address $large $light", it) } }
}
