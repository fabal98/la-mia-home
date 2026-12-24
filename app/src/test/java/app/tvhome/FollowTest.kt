package app.tvhome

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FollowTest {
    private val zone = ZoneId.of("Europe/Rome")
    private fun ms(s: String) = Instant.parse(s).toEpochMilli()
    private val never: (Match) -> Boolean = { it.over }
    private fun game(at: String, id: String, own: Boolean = true, path: String = "basketball/nba") = Match(ms(at), true, "A", "B", "1", "2", "NBA", id, path, own = own)
    @Before fun english() { Lang.code = "en"; Clock.twelve = false }

    @Test fun keepsWhatIsFollowed() {
        val l = listOf(Follow("soccer/ita.1", "111", "Juventus"), Follow("racing/f1", "t3", "Ferrari", alert = false, app = "Sky"), Follow.league(Leagues.of("basketball/nba")!!).copy(on = false))
        assertEquals(l, Following.read(Following.write(l)))
        assertTrue(Following.read("nonsense").isEmpty()); assertTrue(Following.read("""[{"league":"sport/unknown","id":"1"}]""").isEmpty())
    }
    @Test fun takesOverTheOldChoice() {
        val l = Following.before("111" to "Juventus", "F1,NBA")
        assertEquals(listOf("Juventus", "Formula 1", "NBA"), l.map { it.name }); assertTrue(l[0].day && l[0].alert && l[1].day); assertFalse(l[2].day || l[2].alert)
        assertTrue(Following.before(null, "").isEmpty())
    }
    @Test fun leaguesAreUnique() { assertEquals(Leagues.ALL.size, Leagues.ALL.map { it.path }.toSet().size); Leagues.ALL.forEach { l -> assertTrue(l.path, l.name.isNotEmpty()); l.also.forEach { assertNotNull(it, Leagues.of(it)) } } }

    @Test fun whatComesFirst() {
        val now = ms("2027-01-03T12:00:00Z")
        val leagueLive = game("2027-01-03T11:00:00Z", "1", own = false); val ownLive = game("2027-01-03T11:30:00Z", "2"); val leagueSoon = game("2027-01-03T13:00:00Z", "3", own = false); val ownTonight = game("2027-01-03T20:00:00Z", "4"); val ownLater = game("2027-01-08T20:00:00Z", "5")
        assertEquals("2", Fan.first(listOf(leagueLive, ownLive, ownTonight), now, never)!!.id); assertEquals("1", Fan.first(listOf(leagueLive, ownTonight), now, never)!!.id)
        assertEquals("4", Fan.first(listOf(leagueSoon, ownTonight), now, never)!!.id); assertEquals("3", Fan.first(listOf(leagueSoon, ownLater), now, never)!!.id)
        assertNull(Fan.first(listOf(ownLive.copy(home = false)), now, never)); assertNull(Fan.first(listOf(ownLive), now + 9 * 3_600_000L, never))
        assertEquals(1, Fan.more(listOf(leagueSoon, ownTonight, ownLater), ownTonight, now, never, zone))
    }
    @Test fun bigDay() {
        val now = ms("2027-01-03T12:00:00Z"); val a = game("2027-01-03T10:00:00Z", "1"); val b = game("2027-01-03T20:00:00Z", "2")
        assertEquals("1", Fan.today(listOf(a, b), now, zone)!!.id); assertEquals("2", Fan.today(listOf(a.copy(over = true), b), now, zone)!!.id); assertEquals("1", Fan.today(listOf(a, b.copy(day = false)), now, zone)!!.id)
        assertNull(Fan.today(listOf(game("2027-01-04T20:00:00Z", "3")), now, zone))
    }
    @Test fun sameGameOnlyOnce() {
        val a = game("2027-01-03T10:00:00Z", "1"); val l = Fan.merge(listOf(a.copy(own = false, day = false, alert = false), a.copy(home = false, app = "Sky")))
        assertEquals(1, l.size); assertTrue(l[0].home && l[0].day && l[0].alert && l[0].own); assertEquals("Sky", l[0].app)
    }
    @Test fun messages() {
        val t = Match(1000, true, "", "", "", "", "", "9", "tennis/atp", "X – Y")
        assertEquals(listOf(Fan.Kindling.START), Fan.news(listOf(t), listOf(t.copy(live = true))).map { it.second }); assertEquals(listOf(Fan.Kindling.END), Fan.news(listOf(t.copy(live = true)), listOf(t.copy(over = true))).map { it.second })
        assertTrue(Fan.news(emptyList(), listOf(t.copy(over = true))).isEmpty()); assertTrue(Fan.news(listOf(t), listOf(t.copy(live = true, alert = false))).isEmpty())
        val g = game("2027-01-03T10:00:00Z", "1"); assertEquals(1, Fan.starting(listOf(g), g.start - 60_000, g.start).size); assertTrue(Fan.starting(listOf(g), g.start, g.start + 60_000).isEmpty()); assertTrue(Fan.starting(listOf(t), 0, 2000).isEmpty())
    }
    @Test fun scoresOfOtherSports() {
        fun s(state: String, name: String, period: Int, clock: String, g: Group) = Football.parseScore("""{"status":{"displayClock":"$clock","period":$period,"type":{"state":"$state","name":"$name","completed":${state == "post"}}},"competitions":[{"competitors":[{"homeAway":"home","score":"88"},{"homeAway":"away","score":"84"}]}]}""", g)
        assertEquals("3 of 4  4:12", s("in", "X", 3, "4:12", Group.BASKETBALL)!!.state); assertEquals("Overtime  2:00", s("in", "X", 4, "2:00", Group.HOCKEY)!!.state); assertEquals("Inning 7", s("in", "X", 7, "0:00", Group.BASEBALL)!!.state)
        assertEquals("55'", s("in", "X", 2, "55'", Group.RUGBY)!!.state); assertNull(s("pre", "X", 0, "0.0", Group.GRIDIRON)); assertFalse(s("post", "STATUS_FINAL", 4, "0:00", Group.GRIDIRON)!!.live)
    }
    @Test fun people() {
        val race = Sports.parseRaces("""{"events":[{"id":"7","name":"GP","competitions":[{"date":"2027-01-03T14:00Z","type":{"abbreviation":"Race"},"status":{"type":{"completed":true,"state":"post"}},"competitors":[{"id":"20","order":2,"athlete":{"shortName":"B"}},{"id":"10","order":1,"athlete":{"shortName":"A"}}]}]}]}""", Leagues.of("racing/f1")!!, ms("2027-01-03T15:00:00Z"))[0]
        assertEquals("B b: P2", Fan.of(race, Follow("racing/f1", "20", "B b"))[0].note); assertEquals("A · B", Fan.of(race, Follow("racing/f1", "", "Formula 1"))[0].note); assertTrue(Fan.of(race, Follow("racing/f1", "", "F"))[0].over)
        val golf = Sports.parseGolf("""{"events":[{"id":"5","name":"Open","date":"2027-01-01T05:00Z","endDate":"2027-01-04T05:00Z","status":{"type":{"state":"in"}},"competitions":[{"competitors":[{"id":"1","order":1,"score":"-9","athlete":{"displayName":"One"}},{"id":"2","order":2,"score":"-7","athlete":{"displayName":"Two"}},{"id":"3","order":3,"score":"-7","athlete":{"displayName":"Three"}}]}]}]}""", Leagues.of("golf/pga")!!, ms("2027-01-03T15:00:00Z"))[0]
        assertEquals("Three: P2, -7", Fan.of(golf, Follow("golf/pga", "3", "Three"))[0].note); assertTrue(Fan.of(golf, Follow("golf/pga", "8", "Nobody")).isEmpty())
        val fight = Sports.parseFights("""{"events":[{"id":"3","name":"UFC 1","date":"2027-01-16T22:00Z","competitions":[{"date":"2027-01-16T23:00Z","competitors":[{"id":"1","order":1,"athlete":{"shortName":"A"}},{"id":"2","order":2,"athlete":{"shortName":"B"}}]},{"date":"2027-01-17T01:00Z","competitors":[{"id":"3","order":1,"athlete":{"shortName":"C"}},{"id":"4","order":2,"athlete":{"shortName":"D"}}]}]}]}""", Leagues.of("mma/ufc")!!, ms("2027-01-10T15:00:00Z"))[0]
        assertEquals("C – D", Fan.of(fight, Follow("mma/ufc", "", "UFC"))[0].league); assertEquals("A – B", Fan.of(fight, Follow("mma/ufc", "2", "B"))[0].title)
    }
    @Test fun tablesAndDays() {
        val t = Sports.parseTables("""{"children":[{"name":"East","standings":{"entries":[{"team":{"id":"2","shortDisplayName":"Two"},"stats":[{"name":"playoffSeed","displayValue":"2"},{"name":"overall","displayValue":"5-9"}]},{"team":{"id":"1","shortDisplayName":"One"},"stats":[{"name":"playoffSeed","displayValue":"1"},{"name":"overall","displayValue":"9-5"}]}]}}]}""", Leagues.of("basketball/nba")!!)
        assertEquals(listOf(Line(1, "1", "One", "9-5"), Line(2, "2", "Two", "5-9")), t[0].rows); assertTrue(Sports.parseTables("{}", Leagues.of("basketball/nba")!!).isEmpty())
        assertEquals(listOf(LocalDate.parse("2027-01-05")), Sports.parseDays("""{"leagues":[{"calendar":["2027-01-01T07:00Z","2027-01-05T07:00Z"]}]}""", LocalDate.parse("2027-01-03"))); assertTrue(Sports.parseDays("""{"leagues":[{"calendar":[{"label":"x"}]}]}""", LocalDate.parse("2027-01-03")).isEmpty())
    }

    @Test fun remindsOnceBeforeTheStart() {
        val now = ms("2027-01-03T19:30:00Z"); val g = game("2027-01-03T19:45:00Z", "1"); val later = game("2027-01-03T21:00:00Z", "2"); val quiet = g.copy(id = "3", alert = false); val open = g.copy(id = "4", timeKnown = false)
        val l = listOf(g, later, quiet, open)
        assertEquals(listOf("1"), Fan.soon(l, now, 15, emptySet()).map { it.id }); assertTrue(Fan.soon(l, now, 15, setOf("1")).isEmpty()); assertTrue(Fan.soon(l, now, 0, emptySet()).isEmpty()); assertTrue(Fan.soon(l, now, 5, emptySet()).isEmpty())
        // Coming back to the home screen later still helps, but not once it has begun.
        assertEquals(1, Fan.soon(l, ms("2027-01-03T19:40:00Z"), 15, emptySet()).size); assertTrue(Fan.soon(l, ms("2027-01-03T19:45:00Z"), 15, emptySet()).isEmpty())
    }
    @Test fun sevenDaysOfTheCalendar() {
        val now = ms("2027-01-03T12:00:00Z"); val open = Match(ms("2027-01-02T08:00:00Z"), false, "", "", "", "", "PGA Tour", "g", "golf/pga", "Open", end = ms("2027-01-05T20:00:00Z"))
        val d = Fan.days(listOf(open, game("2027-01-03T23:30:00Z", "1"), game("2027-01-03T19:00:00Z", "2"), game("2027-01-09T19:00:00Z", "3"), game("2027-01-10T19:00:00Z", "4"), game("2027-01-02T19:00:00Z", "5")), now, zone)
        // Half past midnight in Rome belongs to the next day.
        assertEquals(listOf("2027-01-03" to "g2", "2027-01-04" to "g1", "2027-01-05" to "g", "2027-01-09" to "3"), d.map { (day, l) -> "$day" to l.joinToString("") { it.id } })
    }
    @Test fun largerLettering() {
        try { Look.large = true; assertEquals(18f, Look.size(15f), .01f); assertEquals(42f, Look.size(42f), .01f); assertTrue((10..60).zipWithNext().all { (a, b) -> Look.size(a.toFloat()) < Look.size(b.toFloat()) }) } finally { Look.large = false }
        assertEquals(15f, Look.size(15f), .01f)
    }
}
