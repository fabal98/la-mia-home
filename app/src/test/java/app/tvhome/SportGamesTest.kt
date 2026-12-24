package app.tvhome

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SportGamesTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun file(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun ms(s: String) = Instant.parse(s).toEpochMilli()
    @org.junit.Before fun english() { Lang.code = "en"; Clock.twelve = false }
    @org.junit.After fun after() { Clock.twelve = false; Weather.fahrenheit = false }

    @Test fun match() {
        val i = MatchInfo.parse(file("match.json"))
        assertEquals("Stadio Benito Stirpe, Frosinone", i.ground); assertEquals("Giovanni Ayroldi", i.referee)
        assertEquals(listOf(Moment("22'", "Bremer", home = false)), i.moments)
        assertEquals("4-2-3-1", i.home!!.formation); assertEquals(11, i.home!!.first.size); assertEquals(11, i.away!!.first.size)
        assertEquals("Possession", i.stats[0].name); assertEquals("37%", i.stats[0].home); assertEquals(20, i.table.size)
        val part = MatchInfo.part(i.table, "4057", "111", 9)
        assertTrue(part.size <= 9); assertTrue(part.any { it.id == "111" }); assertTrue(part.any { it.id == "4057" })
        assertEquals(MatchInfo(), MatchInfo.parse("{}"))
    }
    @Test fun goals() {
        fun s(h: Int, a: Int) = Score(h, a, "", true)
        assertNull(Football.scored(null, s(1, 0))); assertEquals(true, Football.scored(s(0, 0), s(1, 0))); assertEquals(false, Football.scored(s(1, 0), s(1, 1)))
        assertNull(Football.scored(s(1, 1), s(1, 0))); assertNull(Football.scored(s(1, 1), s(1, 1)))
    }
    private val f1 = Leagues.of("racing/f1")!!; private val atp = Leagues.of("tennis/atp")!!
    @Test fun race() {
        val e = Sports.parseRaces(file("f1.json"), f1, ms("2027-01-10T10:00:00Z")).first()
        assertEquals("Gulf Air Bahrain Grand Prix", e.name); assertEquals(listOf("Practice 1", "Sprint qualifying", "Sprint", "Qualifying", "Race"), e.parts.map { it.name })
        assertEquals("Practice 1", e.next(ms("2027-01-10T10:00:00Z"))!!.name); assertFalse(e.live(ms("2027-01-10T10:00:00Z")))
        assertTrue(Sports.parseRaces(file("f1.json"), f1, ms("2027-03-20T10:00:00Z")).isEmpty()); assertTrue(Sports.parseRaces("{}", f1, 0).isEmpty())
        assertEquals("Sun 14 Mar, 16:00", Sports.day(e.parts.last().start, ms("2027-01-10T10:00:00Z"), zone))
    }
    @Test fun tennisAndGames() {
        val t = """{"events":[{"name":"Big Open presented by X","date":"2027-01-17T05:00Z","endDate":"2027-02-01T04:59Z","major":true,"groupings":[{"grouping":{"slug":"mens-singles"},"competitions":[
            {"date":"2027-01-18T05:00Z","status":{"type":{"state":"post"}},"competitors":[{"order":1,"athlete":{"shortName":"A. One"},"linescores":[{"value":6.0},{"value":7.0}]},{"order":2,"athlete":{"shortName":"B. Two"},"linescores":[{"value":4.0},{"value":6.0}]}]},
            {"date":"2027-01-18T07:00Z","status":{"type":{"state":"in"}},"competitors":[{"order":2,"athlete":{"shortName":"D. Four"},"linescores":[]},{"order":1,"athlete":{"shortName":"C. Three"},"linescores":[]}]}]}]}]}"""
        val e = Sports.parseTennis(t, atp, ms("2027-01-18T08:00:00Z")).first()
        assertEquals("Big Open", e.name); assertEquals("C. Three – D. Four", e.parts[0].name); assertTrue(e.live(ms("2027-01-18T08:00:00Z"))); assertEquals("6-4  7-6", e.parts[1].result)
        assertTrue(Sports.parseTennis(t, atp, ms("2027-03-01T08:00:00Z")).isEmpty())
        val g = """{"events":[{"date":"2026-12-25T17:00Z","status":{"type":{"state":"pre"}},"competitions":[{"competitors":[{"homeAway":"home","score":"0","team":{"shortDisplayName":"Knicks","displayName":"New York Knicks"}},{"homeAway":"away","score":"0","team":{"displayName":"Bulls"}}]}]}]}"""
        val n = Sports.parseGames(g, Leagues.of("basketball/nba")!!, ms("2026-12-24T17:00:00Z"))!!
        assertEquals("Knicks – Bulls", n.name); assertNull(n.games[0].score); assertEquals("Tomorrow, 18:00", n.games[0].day(ms("2026-12-24T17:00:00Z"), zone))
    }
    @Test fun news() {
        val l = Games.parseNews("""<?xml version="1.0"?><rss xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><title>x</title><item><title>Games &#8211; for December</title><pubDate>Tue, 22 Dec 2026 16:00:12 +0000</pubDate>
            <category><![CDATA[PlayStation Plus]]></category><description><![CDATA[Hi &amp; welcome [&#8230;]]]></description><content:encoded><![CDATA[<iframe src="https://www.youtube.com/embed/abcdefghijk"></iframe><p><img src="https://example.org/a.jpg?w=1&amp;h=2" alt=""></p>]]></content:encoded></item>
            <item><title>Two</title><pubDate>Mon, 21 Dec 2026 16:00:12 +0000</pubDate><description>Text.</description><content:encoded><![CDATA[<iframe src="https://www.youtube.com/embed/abcdefghijk"></iframe>]]></content:encoded></item></channel></rss>""")
        assertEquals("Games – for December", l[0].title); assertTrue(l[0].plus); assertEquals("https://example.org/a.jpg?w=1&h=2", l[0].picture); assertEquals("Hi & welcome…", l[0].about)
        assertFalse(l[1].plus); assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", l[1].picture)
    }
    @Test fun newGames() {
        val n = Games.parseNintendo("""{"response":{"docs":[{"title":"Layton","dates_released_dts":["2026-12-09T00:00:00Z"],"publisher":"LEVEL5","price_regular_f":64.99,"pretty_game_categories_txt":["Puzzle"],"image_url_sq_s":"https://a.b/c"},{"title":"broken"},{"title":"Metroid","dates_released_dts":["2027-01-28T00:00:00Z"]}]}}""")
        assertEquals(listOf("LEVEL5", "Puzzle", "64.99 €"), n[0].facts); assertEquals("https://a.b/c", n[0].picture)
        val (out, soon) = Games.split(n, LocalDate.parse("2026-12-24")); assertEquals(listOf("Layton"), out.map { it.title }); assertEquals(listOf("Metroid"), soon.map { it.title })
        val w = Games.parseWikidata("""{"results":{"bindings":[{"gLabel":{"value":"Q123"},"day":{"value":"2027-01-26T00:00:00Z"}},{"gLabel":{"value":"Fable"},"gDescription":{"value":"video game"},"day":{"value":"2027-02-26T00:00:00Z"}}]}}""")
        assertEquals(1, w.size); assertEquals("Video game", w[0].about)
    }
    @Test fun clockAndPlace() {
        val at = ms("2026-12-24T19:45:00Z"); assertEquals("20:45", Clock.time(at, zone)); assertEquals("7:00", Clock.hour(7))
        Clock.twelve = true; assertEquals("8:45 PM", Clock.time(at, zone)); assertEquals("8 PM", Clock.hour(20)); assertEquals("12 AM", Clock.hour(0)); assertEquals("12 PM", Clock.hour(12))
        assertEquals(6, Weather.degrees(6)); Weather.fahrenheit = true; assertEquals(43, Weather.degrees(6)); assertEquals(14, Weather.degrees(-10))
        val s = Weather.parseSpots("""{"results":[{"name":"Paris","latitude":48.85,"longitude":2.35,"admin1":"Île-de-France","country":"France"}]}"""); assertEquals(Spot("Paris", 48.85, 2.35, "Île-de-France, France"), s[0]); assertTrue(Weather.parseSpots("{}").isEmpty())
    }
    @Test fun vpn() {
        assertEquals("NordVPN", VpnApps.pick("") { it == "com.nordvpn.android" }?.second); assertNull(VpnApps.pick("") { false }); assertNull(VpnApps.pick(VpnApps.NONE) { true }); assertEquals("Surfshark", VpnApps.pick("com.surfshark.vpnclient.android") { false }?.second)
    }

    @Test fun findsByName() {
        val l = Sports.parseNamed("""{"items":[
            {"id":"111","type":"team","displayName":"Juventus","sport":"soccer","league":"ita.1","defaultLeagueSlug":"ita.1"},
            {"id":"18465","type":"team","displayName":"Juventus U20","sport":"soccer","league":"bra.saopaulo_youth_cup","defaultLeagueSlug":"bra.saopaulo_youth_cup"},
            {"id":"9","type":"player","displayName":"Somebody","sport":"soccer","league":"ita.1","defaultLeagueSlug":"ita.1"},
            {"id":"3623","type":"player","displayName":"Jannik Sinner","sport":"tennis","league":"atp","defaultLeagueSlug":"atp"}]}""")
        assertEquals(listOf("soccer/ita.1/111", "tennis/atp/3623"), l.map { "${it.first.path}/${it.second.id}" })
        assertEquals(0, Sports.parseNamed("{}").size)
    }
}
