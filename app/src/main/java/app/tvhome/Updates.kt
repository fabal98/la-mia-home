package app.tvhome

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Looks once a day whether GitHub has a newer version. It only says so: nothing is ever downloaded or installed. */
object Updates {
    /** Change this in a version of your own. */
    const val PROJECT = "fabal98/la-mia-home"
    private const val DAY = 24 * 3_600_000L

    private fun store(c: Context) = c.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun on(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean("updates", true)

    /** The newer version, or null. */
    fun waiting(c: Context) = if (!on(c)) null else store(c).getString("version", "")!!.takeIf { newer(it, BuildConfig.VERSION_NAME) }

    fun due(c: Context, now: Long = System.currentTimeMillis()) = on(c) && now - store(c).getLong("at", 0) !in 0 until DAY

    /** "0.12" is newer than "0.9". Anything that is not a version is never newer. */
    fun newer(there: String, here: String): Boolean {
        fun parts(s: String): List<Int>? = s.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: return null }
        val a = parts(there) ?: return false; val b = parts(here) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) { val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }; if (x != y) return x > y }
        return false
    }

    fun parse(json: String) = JSONObject(json).optString("tag_name").removePrefix("v")

    /** Blocking. Without a connection it is tried again the next time. */
    fun look(c: Context) {
        try {
            val con = URL("https://api.github.com/repos/$PROJECT/releases/latest").openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 8000
            con.setRequestProperty("Accept", "application/vnd.github+json"); con.setRequestProperty("User-Agent", "tv-home-screen")
            // 404: nothing has been released yet.
            val version = try { when (con.responseCode) { 200 -> parse(con.inputStream.bufferedReader().readText()); 404 -> ""; else -> return } } finally { con.disconnect() }
            store(c).edit().putString("version", version).putLong("at", System.currentTimeMillis()).apply()
        } catch (e: Exception) { }
    }
}
