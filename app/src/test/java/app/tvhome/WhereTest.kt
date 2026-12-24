package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class WhereTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private val providers = """{"id":1,"results":{"FR":{"link":"x","flatrate":[{"provider_id":8,"provider_name":"Netflix"},{"provider_id":1796,"provider_name":"Netflix Standard with Ads"},{"provider_id":1968,"provider_name":"Crunchyroll Amazon Channel"},{"provider_id":381,"provider_name":"Canal+"}],"rent":[{"provider_id":10,"provider_name":"Amazon Video"}],"buy":[{"provider_id":10,"provider_name":"Amazon Video"}]},"IT":{"rent":[{"provider_name":"Apple TV"}]}}}"""

    @Test fun servicesOfTheCountry() {
        val o = Where.parseOffer(providers, "FR", "Titolo")
        assertEquals(listOf(Service.NETFLIX), o.services)
        assertEquals(listOf("Canal+"), o.others)
        assertEquals(listOf("Amazon Video"), o.paid)
        assertEquals("Netflix", o.line)
    }
    @Test fun paidOrNothing() {
        assertEquals("Netflix \uD83C\uDDEB\uD83C\uDDF7", Where.parseOffer(providers, "IT", "").line)
        assertEquals("Non in streaming", Where.parseOffer("{}", "LU", "").line)
        assertEquals("A pagamento", Where.parseOffer("""{"results":{"IT":{"buy":[{"provider_name":"Apple TV"}]}}}""", "IT", "").line)
    }
    @Test fun names() {
        assertEquals(Service.PRIME, Service.of("Amazon Prime Video with Ads")); assertEquals(Service.DISNEY, Service.of("Disney Plus"))
        assertNull(Service.of("Amazon Video")); assertEquals(Service.CRUNCHYROLL, Service.of("Crunchyroll"))
    }
    @Test fun findsFilmOrSeries() {
        assertEquals(Triple("tv", "119051", "Mercoledì"), Where.parseFind("""{"movie_results":[],"tv_results":[{"id":119051,"name":"Mercoledì"}]}"""))
        assertNull(Where.parseFind("""{"movie_results":[],"tv_results":[]}"""))
    }
    @Test fun pagesAreCheckedForTheirShape() {
        val l = Where.parseLinks("""{"results":{"bindings":[{"nf":{"value":"80135674"},"cr":{"value":"G6NQ5DWZ6"}}]}}""")
        assertEquals("https://www.netflix.com/title/80135674", l.netflix); assertEquals("https://www.crunchyroll.com/series/G6NQ5DWZ6", l.crunchyroll)
        assertEquals(Links(), Where.parseLinks("""{"results":{"bindings":[{"nf":{"value":"../evil"}}]}}"""))
    }
    @Test fun otherCountries() {
        val n = """{"flatrate":[{"provider_name":"Netflix"}]}"""
        val o = Where.parseOffer("""{"results":{"PL":$n,"JP":$n,"IT":$n,"DE":{"rent":[{"provider_name":"Netflix"}]},"AR":$n}}""", "FR", "")
        assertEquals(mapOf(Service.NETFLIX to listOf("IT", "JP", "AR", "PL")), o.abroad)
        assertEquals("Netflix \uD83C\uDDEE\uD83C\uDDF9 +3", o.line); assertEquals("\uD83C\uDDEE\uD83C\uDDF9 Italia, \uD83C\uDDEF\uD83C\uDDF5 Giappone e altri 2", Where.countryList(o.abroad.getValue(Service.NETFLIX), 2))
        assertTrue(Where.parseOffer("""{"results":{"FR":$n,"IT":$n}}""", "FR", "").abroad.isEmpty()) // here is enough
    }
}
