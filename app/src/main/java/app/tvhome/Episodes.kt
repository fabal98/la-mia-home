package app.tvhome

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The newest episode that is out and the next one that is dated. 0 where there is none. */
data class Airing(val season: Int = 0, val last: Long = 0, val next: Long = 0)

/** Finds out whether a series in "Continua a guardare" has a new episode, from the dates in the Cinemeta catalogue. The title is sent. */
object Episodes {
    val NEW get() = tr("New episode")
    fun soon(day: String) = tr("New ep. %s", day)
    private const val WEEK = 7 * 86_400_000L
    private const val FRESH = 12 * 3_600_000L

    fun parse(json: String, now: Long): Airing {
        val l = JSONObject(json).optJSONObject("meta")?.optJSONArray("videos") ?: return Airing()
        val all = (0 until l.length()).map(l::getJSONObject).filter { it.optInt("season") > 0 }.mapNotNull { v ->
            try { OffsetDateTime.parse(v.optString("released")).toInstant().toEpochMilli() to v.optInt("season") } catch (e: Exception) { null }
        }
        val out = all.filter { it.first <= now }.maxByOrNull { it.first }
        val next = all.filter { it.first > now }.minByOrNull { it.first }
        return Airing(out?.second ?: next?.second ?: 0, out?.first ?: 0, next?.first ?: 0)
    }

    /**
     * NEW for an episode of the last seven days that came out after the series was last watched, the date of one that comes
     * within a week, else null. Someone in an earlier season is told nothing.
     */
    fun sign(p: Program, a: Airing?, now: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        if (p.type == 2) return NEW
        if (a == null || (p.season != null && p.season.toIntOrNull() != a.season)) return null
        if (a.last > 0 && now - a.last < WEEK && p.seen < a.last) return NEW
        if (a.next > now && a.next - now < WEEK) return soon(Instant.ofEpochMilli(a.next).atZone(zone).format(DateTimeFormatter.ofPattern(Lang.date("EEE d MMM"), Lang.locale)))
        return null
    }

    /** Blocking. Asks at most twice a day for each series. */
    fun of(c: Context, p: Program): Airing? {
        if (p.season == null && p.episode == null) return null
        val store = c.getSharedPreferences("episodes", Context.MODE_PRIVATE); val now = System.currentTimeMillis()
        store.getString(p.title, null)?.split("|")?.mapNotNull { it.toLongOrNull() }?.let { if (it.size == 4 && now - it[0] < FRESH) return Airing(it[1].toInt(), it[2], it[3]) }
        return try {
            val found = Films.series(p.title).firstOrNull { Search.rank(it.title, p.title) == 0 }
            val a = if (found == null) Airing() else parse(get("https://v3-cinemeta.strem.io/meta/series/${found.id.filter(Char::isLetterOrDigit)}.json"), now)
            if (store.all.size > 80) store.edit().clear().apply()
            store.edit().putString(p.title, "$now|${a.season}|${a.last}|${a.next}").apply()
            a
        } catch (e: Exception) { null }
    }

    private fun get(address: String) = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 10000
        try { inputStream.bufferedReader().readText() } finally { disconnect() }
    }
}
