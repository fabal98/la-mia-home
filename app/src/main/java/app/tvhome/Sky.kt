package app.tvhome

import kotlin.math.*

/** Where the sun and moon are, worked out from the date alone. Accurate to about a degree. */
object Sky {
    private fun days(ms: Long) = ms / 86_400_000.0 + 2440587.5 - 2451545.0

    /** Height of the sun above the horizon, in degrees. Negative after sunset. */
    fun sunHeight(ms: Long, latitude: Double = BuildConfig.LATITUDE, longitude: Double = BuildConfig.LONGITUDE): Double {
        val d = days(ms)
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val l = Math.toRadians(280.459 + 0.98564736 * d + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439)
        val declination = asin(sin(e) * sin(l))
        val ascension = atan2(cos(e) * sin(l), cos(l))
        val hour = Math.toRadians((280.46062 + 360.98564737 * d + longitude) % 360) - ascension
        val lat = Math.toRadians(latitude)
        return Math.toDegrees(asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hour)))
    }

    /** 0 new moon, 0.5 full moon, towards 1 waning. */
    fun moonPhase(ms: Long): Double = ((days(ms) - 5.098) / 29.530589).let { it - floor(it) }
}
