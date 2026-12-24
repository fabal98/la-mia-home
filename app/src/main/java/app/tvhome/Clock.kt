package app.tvhome

import android.content.Context
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** How times are written: 20:45, or 8:45 PM. */
object Clock {
    @Volatile var twelve = false
    private fun store(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)

    /** Null when it follows the TV. */
    fun chosen(c: Context): Boolean? = store(c).let { if (it.contains("twelve")) it.getBoolean("twelve", false) else null }
    fun choose(c: Context, value: Boolean?) { store(c).edit().apply { if (value == null) remove("twelve") else putBoolean("twelve", value) }.apply(); load(c) }
    fun load(c: Context) { twelve = chosen(c) ?: !android.text.format.DateFormat.is24HourFormat(c) }

    fun time(at: Date, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(at.time).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern(if (twelve) "h:mm a" else "HH:mm", if (twelve) Locale.US else Lang.locale))
    fun time(ms: Long, zone: ZoneId = ZoneId.systemDefault()) = time(Date(ms), zone)
    /** For the large clocks: without AM or PM. */
    fun big(at: Date): String = SimpleDateFormat(if (twelve) "h:mm" else "HH:mm", Lang.locale).format(at)
    /** "AM" or "PM", null with 24 hours. */
    fun half(at: Date): String? = if (!twelve) null else if (Calendar.getInstance().apply { time = at }.get(Calendar.HOUR_OF_DAY) < 12) "AM" else "PM"
    fun hour(h: Int) = if (!twelve) "$h:00" else "${(h + 11) % 12 + 1} ${if (h < 12) "AM" else "PM"}"
}
