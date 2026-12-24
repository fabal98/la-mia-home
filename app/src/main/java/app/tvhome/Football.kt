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

data class Match(val start: Long, val timeKnown: Boolean, val home: String, val away: String, val homeId: String, val awayId: String, val league: String, val id: String = "") {
    val teams get() = "$home – $away"

    /** "Oggi, 20:45", "Domani, 18:30", "dom 3 gen, 20:45", or "In progress" for two hours from the start. */
    fun day(now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(start).atZone(zone)
        if (timeKnown && now in start until start + Football.LASTS) return tr("In progress")
        val name = when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), at.toLocalDate())) {
            0L -> tr("Today")
            1L -> tr("Tomorrow")
            else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM", Lang.locale))
        }
        return if (timeKnown) "$name, ${Clock.time(start, zone)}" else name
    }
}

/** The state of play; state is the minute, "Half time" or "Full time". */
data class Score(val home: Int, val away: Int, val state: String, val live: Boolean) {
    fun teams(m: Match) = "${m.home}  $home – $away  ${m.away}"
}

/** One team's next matches in all competitions, from ESPN's public fixture list. Nothing about the user is sent. */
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
        "UEFA Champions League" to "Champions League", "UEFA Europa League" to "Europa League", "UEFA Conference League" to "Conference League")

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
        con.connectTimeout = 8000; con.readTimeout = 8000
        return try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
    }

    /** Blocking. This season's teams of a league in CHOICE; empty when offline. */
    fun teams(league: String): List<Pair<String, String>> = try { parseTeams(ask("$API/$league/teams")) } catch (e: Exception) { emptyList() }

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
                Match(OffsetDateTime.parse(e.getString("date")).toInstant().toEpochMilli(), c.optBoolean("timeValid", true), name(h), name(a), id(h), id(a), LEAGUES[league] ?: league, e.optString("id").filter(Char::isDigit))
            } catch (x: Exception) { null }
        }.sortedBy { it.start }
    }

    private fun write(l: List<Match>) = JSONArray(l.map { JSONArray(listOf(it.start, it.timeKnown, it.home, it.away, it.homeId, it.awayId, it.league, it.id)) }).toString()
    private fun read(s: String) = JSONArray(s).let { l -> (0 until l.length()).map { l.getJSONArray(it) }.map { Match(it.getLong(0), it.getBoolean(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getString(7)) } }

    /** Blocking. Asks for the list at most every six hours and keeps the last one when offline. */
    fun next(c: Context): List<Match> {
        val now = System.currentTimeMillis(); val (id, _) = team(c) ?: return emptyList()
        var known = try { read(store(c).getString("list $id", "[]")!!) } catch (e: Exception) { emptyList() }
        if (now - store(c).getLong("at $id", 0) > FRESH) try {
            val fresh = parse(ask("$API/all/teams/$id/schedule?fixture=true"))
            // A match that is being played may already have left the list.
            known = (known.filter { now in it.start until it.start + LASTS } + fresh).distinctBy { it.start }
            store(c).edit().putString("list $id", write(known)).putLong("at $id", now).apply()
        } catch (e: Exception) { }
        return known.filter { it.start + LASTS > now }.take(6)
    }

    /** Null before the kick-off. */
    fun parseScore(json: String): Score? {
        val e = JSONObject(json); val c = e.getJSONArray("competitions").getJSONObject(0)
        val status = e.optJSONObject("status") ?: c.getJSONObject("status"); val type = status.getJSONObject("type")
        val sides = c.getJSONArray("competitors")
        fun goals(where: String) = (0 until sides.length()).map(sides::getJSONObject).first { it.getString("homeAway") == where }.optString("score").toIntOrNull()
        val live = type.getString("state") == "in"
        if (!live && !type.optBoolean("completed")) return null
        val text = when {
            !live -> tr("Full time")
            type.getString("name") == "STATUS_HALFTIME" -> tr("Half time")
            // 90'+5' becomes 90+5'
            else -> status.optString("displayClock").replace("'", "").ifEmpty { null }?.let { "$it'" } ?: tr("In progress")
        }
        return Score(goals("home") ?: return null, goals("away") ?: return null, text, live)
    }

    /** Blocking. Null when there is no score yet or no connection. */
    fun score(m: Match): Score? = if (m.id.isEmpty()) null else try {
        val con = URL("https://site.api.espn.com/apis/site/v2/sports/soccer/all/scoreboard/${m.id}").openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 8000
        try { parseScore(con.inputStream.bufferedReader().readText()) } finally { con.disconnect() }
    } catch (e: Exception) { null }

    /** The match that makes this a match day: from midnight until it is over. */
    fun today(l: List<Match>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Match? = l.firstOrNull { m ->
        now < m.start + LASTS && (now >= m.start || Instant.ofEpochMilli(m.start).atZone(zone).toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    }

    /** "tra 3 h 12 min", null once it has begun or when the time is not fixed. */
    fun countdown(m: Match, now: Long): String? {
        if (!m.timeKnown || now >= m.start) return null
        val min = (m.start - now + 59_999) / 60_000
        return tr("in %s", listOfNotNull(if (min >= 60) "${min / 60} h" else null, if (min % 60 > 0) "${min % 60} min" else null).joinToString(" "))
    }

    private val badges = HashMap<String, Bitmap>()

    /** Blocking. The club's badge in its version for dark backgrounds. */
    fun badge(id: String, large: Boolean = false): Bitmap? = synchronized(badges) { badges["$id $large ${Look.light}"] } ?: listOf("500-dark", "500").sortedBy { (it == "500") != Look.light }.firstNotNullOfOrNull { size ->
        try {
            val con = URL("https://a.espncdn.com/i/teamlogos/soccer/$size/$id.png").openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 8000
            try { con.inputStream.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = if (large) 1 else 4 }) } } finally { con.disconnect() }
        } catch (e: Exception) { null }
    }?.also { synchronized(badges) { badges["$id $large ${Look.light}"] = it } }
}
