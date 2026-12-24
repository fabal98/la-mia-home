package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class EpisodesTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private fun at(s: String) = Instant.parse(s).toEpochMilli()
    private val now = at("2026-12-23T18:00:00Z")
    private val json = """{"meta":{"videos":[{"season":0,"released":"2026-12-23T00:00:00.000Z"},{"season":1,"released":"2025-01-01T00:00:00.000Z"},{"season":2,"released":"2026-12-20T08:00:00.000Z"},{"season":2,"released":"2026-12-27T08:00:00.000Z"},{"season":2}]}}"""
    private fun p(season: String?, seen: String, type: Int = 0) = Program("x", "T", season, "3", type = type, seen = at(seen))

    @Test fun dates() = assertEquals(Airing(2, at("2026-12-20T08:00:00Z"), at("2026-12-27T08:00:00Z")), Episodes.parse(json, now))
    @Test fun newSinceLastWatched() = assertEquals(Episodes.NEW, Episodes.sign(p("2", "2026-12-14T20:00:00Z"), Episodes.parse(json, now), now))
    @Test fun alreadyWatchedShowsTheNextDate() = assertEquals("Nuovo ep. dom 27 dic", Episodes.sign(p("2", "2026-12-21T20:00:00Z"), Episodes.parse(json, now), now, ZoneId.of("Europe/Paris")))
    @Test fun earlierSeasonIsQuiet() = assertNull(Episodes.sign(p("1", "2026-12-14T20:00:00Z"), Episodes.parse(json, now), now))
    @Test fun theAppKnowsBest() = assertEquals(Episodes.NEW, Episodes.sign(p("1", "2026-12-14T20:00:00Z", 2), null, now))
    @Test fun nothingKnown() = assertNull(Episodes.sign(p(null, "2026-12-14T20:00:00Z"), Airing(), now))
}
