package app.tvhome

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A streaming service with an app on this TV. word is how its name begins in the lists of TMDB, number the one it has there. */
enum class Service(val label: String, val pkg: String, private val word: String, val number: Int) {
    NETFLIX("Netflix", "com.netflix.ninja", "Netflix", 8),
    DISNEY("Disney+", "com.disney.disneyplus", "Disney Plus", 337),
    PRIME("Prime Video", "com.amazon.amazonvideo.livingroom", "Amazon Prime Video", 119),
    CRUNCHYROLL("Crunchyroll", "com.crunchyroll.crunchyroid", "Crunchyroll", 283);

    companion object {
        /** "Crunchyroll Amazon Channel" and the like are extra subscriptions, not the service itself. */
        fun of(name: String) = if (name.contains("Channel", true)) null else values().firstOrNull { name.startsWith(it.word, true) }
    }
}

/** Where a film or series can be seen in one country. abroad has the services that do not have it here, with the countries where they do. */
data class Offer(val title: String, val services: List<Service>, val others: List<String>, val paid: List<String>, val abroad: Map<Service, List<String>> = emptyMap()) {
    /** Short, for the line below a poster. */
    val line get() = when {
        services.isNotEmpty() -> services.joinToString(", ") { it.label }
        abroad.isNotEmpty() -> abroad.entries.first().let { (s, at) -> "${s.label} ${Where.flag(at.first())}" + if (at.size > 1) " +${at.size - 1}" else "" }
        others.isNotEmpty() -> others.first()
        paid.isNotEmpty() -> tr("To rent or buy")
        else -> tr("Not streaming")
    }
}

/** Page of a title inside an app. */
data class Links(val netflix: String? = null, val crunchyroll: String? = null) {
    fun of(s: Service) = when (s) { Service.NETFLIX -> netflix; Service.CRUNCHYROLL -> crunchyroll; else -> null }
}

/**
 * Which service has a title: from TMDB, whose data on this comes from JustWatch. It needs a free key of one's own, typed in under Settings or built in with tmdb-key.txt.
 * The pages inside the apps come from Wikidata and need none. Only the number of the film is sent.
 */
object Where {
    val COUNTRIES = listOf("AT", "AU", "BE", "BR", "CA", "CH", "DE", "DK", "ES", "FI", "FR", "GB", "IE", "IT", "LU", "MX", "NL", "NO", "NZ", "PL", "PT", "SE", "US")
    /** Emulator only: an invented answer. */
    var sample: String? = null
    /** Typed in on the TV. It has a store of its own, which no backup reads. */
    @Volatile private var own = ""
    private val key get() = own.ifEmpty { BuildConfig.TMDB_KEY }
    val hasKey get() = key.isNotEmpty()
    val hasOwnKey get() = own.isNotEmpty()
    val ready get() = hasKey || sample != null
    private fun store(c: android.content.Context) = c.getSharedPreferences("keys", android.content.Context.MODE_PRIVATE)
    fun load(c: android.content.Context) { own = store(c).getString("tmdb", "")!! }
    /** Empty takes it away again. */
    fun setKey(c: android.content.Context, k: String) { own = k; store(c).edit().putString("tmdb", k).apply(); synchronized(offers) { offers.clear() } }
    fun looksLikeKey(k: String) = Regex("[A-Za-z0-9._-]{20,400}").matches(k)
    /** Blocking. Whether TMDB takes this key; null when it cannot be asked. */
    fun works(k: String): Boolean? = try {
        val con = URL("https://api.themoviedb.org/3/configuration" + if (long(k)) "" else "?api_key=$k").openConnection() as HttpURLConnection
        con.connectTimeout = 8000; con.readTimeout = 10000; if (long(k)) con.setRequestProperty("Authorization", "Bearer $k")
        try { when (con.responseCode) { 200 -> true; 401 -> false; else -> null } } finally { con.disconnect() }
    } catch (e: Exception) { null }
    private fun long(k: String) = k.length > 40
    private val offers = HashMap<String, Offer>()
    private val links = HashMap<String, Links>()
    /** Named first, as they are close by or have large catalogues. */
    private val FIRST = listOf("FR", "IT", "LU", "BE", "DE", "CH", "ES", "GB", "US", "CA", "JP")
    fun countryName(code: String): String = java.util.Locale("", code).getDisplayCountry(Lang.locale)

    /** The flag of a country, which is written with its two letters. */
    fun flag(code: String) = if (code.length != 2) code else code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    /** "Italia, Germania, Giappone e altri 12", each with its flag */
    fun countryList(codes: List<String>, most: Int = 4) = codes.take(most).joinToString(", ") { flag(it) + " " + countryName(it) } + if (codes.size > most) " " + tr("and %s more", codes.size - most) else ""
    private val IMDB = Regex("tt\\d{5,12}")
    private val TMDB = Regex("(movie|tv)/\\d{1,9}")

    /** TMDB's number and Italian title for an IMDb number. */
    fun parseFind(json: String): Triple<String, String, String>? {
        val o = JSONObject(json)
        for ((list, kind, name) in listOf(Triple("movie_results", "movie", "title"), Triple("tv_results", "tv", "name")))
            o.optJSONArray(list)?.optJSONObject(0)?.let { return Triple(kind, it.getInt("id").toString(), it.optString(name)) }
        return null
    }

    fun parseOffer(json: String, country: String, title: String): Offer {
        val all = JSONObject(json).optJSONObject("results") ?: JSONObject()
        fun names(land: String, vararg kinds: String) = kinds.flatMap { k -> all.optJSONObject(land)?.optJSONArray(k)?.let { l -> (0 until l.length()).map { l.getJSONObject(it).optString("provider_name") } }.orEmpty() }.filter { it.isNotEmpty() }.distinct()
        fun included(land: String) = names(land, "flatrate", "free", "ads")
        val here = included(country); val mine = here.mapNotNull(Service::of).distinct()
        val lands = all.keys().asSequence().filter { it != country }.sortedBy { c -> FIRST.indexOf(c).let { if (it < 0) "9" + countryName(c) else "0%02d".format(it) } }.map { it to included(it).mapNotNull(Service::of) }.toList()
        val abroad = Service.values().filter { it !in mine }.associateWith { s -> lands.filter { s in it.second }.map { it.first } }.filterValues { it.isNotEmpty() }
        return Offer(title, mine, here.filter { Service.of(it) == null && !it.contains("Amazon Channel") }, names(country, "rent", "buy"), abroad)
    }

    fun parseLinks(json: String): Links {
        val rows = JSONObject(json).getJSONObject("results").getJSONArray("bindings")
        fun first(name: String, shape: Regex) = (0 until rows.length()).firstNotNullOfOrNull { rows.getJSONObject(it).optJSONObject(name)?.optString("value")?.takeIf(shape::matches) }
        return Links(first("nf", Regex("\\d{5,12}"))?.let { "https://www.netflix.com/title/$it" }, first("cr", Regex("[A-Z0-9]{6,16}"))?.let { "https://www.crunchyroll.com/series/$it" })
    }

    /** Blocking. Null when there is no key, no connection, or TMDB does not know the title. */
    fun offer(id: String, country: String): Offer? {
        if (!ready || !(IMDB.matches(id) || TMDB.matches(id))) return null
        sample?.let { return parseOffer(it, country, "") }
        synchronized(offers) { offers["$id $country"] }?.let { return it }
        return try {
            val (kind, number, title) = if (TMDB.matches(id)) Triple(id.substringBefore("/"), id.substringAfter("/"), "") else parseFind(tmdb("find/$id", "external_source=imdb_id&language=${Lang.tmdb}")) ?: return null
            parseOffer(tmdb("$kind/$number/watch/providers", ""), country, title).also { synchronized(offers) { offers["$id $country"] = it } }
        } catch (e: Exception) { null }
    }

    /** Blocking. Empty when Wikidata knows no page or cannot be reached. */
    fun links(id: String): Links {
        // Property and number of the title in Wikidata.
        val (property, number) = if (IMDB.matches(id)) "P345" to id else if (TMDB.matches(id)) (if (id.startsWith("tv")) "P4983" else "P4947") to id.substringAfter("/") else return Links()
        synchronized(links) { links[id] }?.let { return it }
        return try {
            val q = "SELECT ?nf ?cr WHERE { ?i wdt:$property \"$number\". OPTIONAL{?i wdt:P1874 ?nf} OPTIONAL{?i wdt:P11330 ?cr} } LIMIT 5"
            parseLinks(get("https://query.wikidata.org/sparql?format=json&query=" + URLEncoder.encode(q, "UTF-8"))).also { synchronized(links) { links[id] = it } }
        } catch (e: Exception) { Links() }
    }

    /** TMDB gives out short keys, which go into the address, and long ones, which go into a header. */
    fun tmdb(path: String, more: String): String {
        val key = key; val long = long(key)
        return get("https://api.themoviedb.org/3/$path?" + listOf(more, if (long) "" else "api_key=$key").filter { it.isNotEmpty() }.joinToString("&"), if (long) key else null)
    }

    private fun get(address: String, token: String? = null) = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 10000
        setRequestProperty("User-Agent", "tv-home-screen/0.3"); setRequestProperty("Accept", "application/json")
        if (token != null) setRequestProperty("Authorization", "Bearer $token")
        try { inputStream.bufferedReader().readText() } finally { disconnect() }
    }
}
