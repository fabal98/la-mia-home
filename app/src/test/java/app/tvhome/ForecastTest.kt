package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ForecastTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private val json = """{"daily":{"time":["2026-12-23","2026-12-24","2026-12-25"],"weather_code":[3,71,null],"temperature_2m_max":[5.6,1.2,3],"temperature_2m_min":[-0.4,-3.6,1],"precipitation_probability_max":[10,80,0]}}"""
    private val today = LocalDate.of(2026, 12, 23)
    @Test fun days() = assertEquals(listOf(Day(today, 3, 6, 0, 10), Day(today.plusDays(1), 71, 1, -4, 80)), Weather.days(json))
    @Test fun names() { val d = Weather.days(json); assertEquals("Oggi", d[0].name(today)); assertEquals("Domani", d[1].name(today)); assertEquals("Mercoledì 23", d[0].name(today.minusDays(4))); assertEquals("gio", d[1].short) }
    @Test fun pastDaysGo() = assertEquals(1, Now(1, 1, 1, Weather.days(json)).days(today.plusDays(1)).size)
    @Test fun none() = assertTrue(Weather.days("{}").isEmpty())
}
