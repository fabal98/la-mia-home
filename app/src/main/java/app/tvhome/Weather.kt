package app.tvhome

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class Fall { NONE, RAIN, SNOW }

/** The weather as the landscapes show it. cloud, fog and strength (of rain or snow) go from 0 to 1. */
data class Mood(val cloud: Float = 0f, val fog: Float = 0f, val fall: Fall = Fall.NONE, val strength: Float = 0f, val storm: Boolean = false) {
    companion object {
        /** From the WMO weather code and the share of the sky that is covered, in percent. */
        fun of(code: Int, cover: Int): Mood {
            val cloud = cover / 100f
            return when (code) {
                45, 48 -> Mood(maxOf(cloud, .5f), 1f)
                in 51..57 -> Mood(maxOf(cloud, .7f), .25f, Fall.RAIN, .25f)
                61, 66, 80 -> Mood(maxOf(cloud, .7f), .15f, Fall.RAIN, .5f)
                63, 81 -> Mood(maxOf(cloud, .85f), .15f, Fall.RAIN, .75f)
                65, 67, 82 -> Mood(1f, .2f, Fall.RAIN, 1f)
                71, 77, 85 -> Mood(maxOf(cloud, .6f), .15f, Fall.SNOW, .45f)
                73 -> Mood(maxOf(cloud, .8f), .2f, Fall.SNOW, .7f)
                75, 86 -> Mood(1f, .3f, Fall.SNOW, 1f)
                in 95..99 -> Mood(1f, .15f, Fall.RAIN, 1f, storm = true)
                else -> Mood(cloud)
            }
        }
    }
}

/** One day of the forecast; rain is the chance of it in percent. */
data class Day(val date: LocalDate, val code: Int, val max: Int, val min: Int, val rain: Int) {
    fun name(today: LocalDate): String = when (date) { today -> tr("Today"); today.plusDays(1) -> tr("Tomorrow"); else -> date.format(DateTimeFormatter.ofPattern(Lang.date("EEEE d"), Lang.locale)).replaceFirstChar(Char::uppercase) }
    val short: String get() = date.format(DateTimeFormatter.ofPattern("EEE", Lang.locale))
}

class Now(val degrees: Int, val code: Int, val cover: Int, private val forecast: List<Day> = emptyList()) {
    /** From today on. */
    fun days(today: LocalDate = LocalDate.now()) = forecast.filter { it.date >= today }
    val text get() = "${Weather.degrees(degrees)}°${if (Weather.fahrenheit) "F" else "C"}, ${Weather.describe(code)}"
    val mood get() = Mood.of(code, cover)
}

/** A place on the map; region tells apart places of the same name. */
data class Spot(val name: String, val latitude: Double, val longitude: Double, val region: String = "", val land: String = "", val zone: String = "")

/** Current weather from open-meteo.com (free, no account). Only the city's position is sent. */
object Weather {
    private fun address(s: Spot) =
        "https://api.open-meteo.com/v1/forecast?latitude=${s.latitude}&longitude=${s.longitude}&current=temperature_2m,weather_code,cloud_cover" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=7&timezone=auto"
    private const val FRESH = 2 * 3_600_000L

    private fun store(c: Context) = c.getSharedPreferences("weather", Context.MODE_PRIVATE)

    /** The place chosen on the TV, else the one the app was built with. */
    fun spot(c: Context): Spot = store(c).let { s -> val name = s.getString("place", null); val la = s.getString("latitude", null)?.toDoubleOrNull(); val lo = s.getString("longitude", null)?.toDoubleOrNull()
        if (name != null && la != null && lo != null) Spot(name, la, lo) else Spot(BuildConfig.PLACE, BuildConfig.LATITUDE, BuildConfig.LONGITUDE) }
    fun chosen(c: Context) = store(c).contains("place")
    fun choose(c: Context, s: Spot) = store(c).edit().putString("place", s.name).putString("latitude", s.latitude.toString()).putString("longitude", s.longitude.toString()).remove("at").apply()

    /** Temperatures are kept in Celsius and only written differently. */
    @Volatile var fahrenheit = false
    fun loadUnit(c: Context) { fahrenheit = c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("fahrenheit", false) }
    fun degrees(celsius: Int) = if (fahrenheit) (celsius * 9 / 5.0 + 32).roundToInt() else celsius

    fun parseSpots(json: String): List<Spot> {
        val l = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until l.length()).map(l::getJSONObject).map { Spot(it.getString("name"), it.getDouble("latitude"), it.getDouble("longitude"), listOf(it.optString("admin1"), it.optString("country")).filter(String::isNotEmpty).distinct().joinToString(", "), it.optString("country_code"), it.optString("timezone")) }
    }

    /** The town a time zone is named after: "America/New_York" is New York. */
    fun townOf(zone: String) = if ("/" !in zone || zone.startsWith("Etc/")) null else zone.substringAfterLast("/").replace('_', ' ')
    /** Blocking. Where the TV may stand, from its time zone alone. */
    fun town(zone: String = java.util.TimeZone.getDefault().id): Spot? = townOf(zone)?.let(::find)?.firstOrNull { it.zone == zone }

    /** Blocking. Places with this name; null when offline. */
    fun find(words: String): List<Spot>? = try {
        val con = URL("https://geocoding-api.open-meteo.com/v1/search?count=6&language=${Lang.code}&name=" + java.net.URLEncoder.encode(words.trim(), "UTF-8")).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 8000
        parseSpots(try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() })
    } catch (e: Exception) { null }

    /** Blocking: call off the main thread. Returns null when offline. */
    fun load(c: Context): Now? = try {
        val spot = spot(c); val con = URL(address(spot)).openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 8000
        val all = try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }
        val now = JSONObject(all).getJSONObject("current")
        if (spot != spot(c)) null else Now(now.getDouble("temperature_2m").roundToInt(), now.getInt("weather_code"), now.optInt("cloud_cover"), days(all)).also {
            store(c).edit().putString("days", JSONObject(all).optJSONObject("daily")?.let { d -> JSONObject().put("daily", d).toString() }).putInt("degrees", it.degrees).putInt("code", it.code).putInt("cover", it.cover).putLong("at", System.currentTimeMillis()).apply()
        }
    } catch (e: Exception) { null }

    /** What was last loaded, unless it is too old to be true. */
    fun last(c: Context): Now? = store(c).run {
        if (System.currentTimeMillis() - getLong("at", 0) > FRESH) null else Now(getInt("degrees", 0), getInt("code", 0), getInt("cover", 0), days(getString("days", null) ?: "{}"))
    }

    /** Days with a gap in their numbers are left out. */
    fun days(json: String): List<Day> {
        val d = JSONObject(json).optJSONObject("daily") ?: return emptyList()
        val dates = d.getJSONArray("time")
        return (0 until dates.length()).mapNotNull { i ->
            try {
                fun n(key: String) = d.getJSONArray(key).getDouble(i).roundToInt()
                val rain = d.optJSONArray("precipitation_probability_max")?.takeUnless { it.isNull(i) }?.optInt(i)
                // A drop somewhere in the model, but no chance of rain: that is a cloudy day.
                val code = n("weather_code").let { if (rain == 0 && wet(it)) 3 else it }
                Day(LocalDate.parse(dates.getString(i)), code, n("temperature_2m_max"), n("temperature_2m_min"), rain ?: 0)
            } catch (e: Exception) { null }
        }
    }

    /** Rain, snow or a storm. */
    fun wet(code: Int) = code >= 51
    fun describe(code: Int) = when (code) {
        0 -> tr("clear")
        1, 2 -> tr("partly cloudy")
        3 -> tr("cloudy")
        45, 48 -> tr("fog")
        in 51..57 -> tr("drizzle")
        in 61..67, in 80..82 -> tr("rain")
        in 71..77, 85, 86 -> tr("snow")
        in 95..99 -> tr("thunderstorm")
        else -> tr("changeable")
    }
}
