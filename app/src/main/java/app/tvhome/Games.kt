package app.tvhome

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.Instant

/** A post of the PlayStation Blog. plus: about the games of PlayStation Plus. */
data class News(val title: String, val at: Long, val about: String, val picture: String, val plus: Boolean)
/** A game that is just out or comes soon. facts: publisher, kinds, age and price, as far as they are known. */
data class NewGame(val title: String, val date: LocalDate, val about: String, val picture: String, val facts: List<String>)

/**
 * What is new for the consoles. PlayStation: the feed of the PlayStation Blog, and release dates from Wikidata, which also knows those for the Xbox.
 * Nintendo: the public list of games of Nintendo of Europe. Nothing about the user or their account is sent or known.
 */
object Games {
    private const val HOUR = 3_600_000L

    /** &amp; and &#8211; that are left in a text, and tags. */
    fun plain(s: String) = s.replace(Regex("<[^>]+>"), "").replace(Regex("&#(\\d+);")) { String(Character.toChars(it.groupValues[1].toInt())) }
        .replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&").replace(Regex("\\s+"), " ").trim()

    fun parseNews(xml: String): List<News> {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml.trimStart())))
        val items = doc.getElementsByTagName("item")
        return (0 until items.length).map { items.item(it) as org.w3c.dom.Element }.mapNotNull { e ->
            fun all(tag: String) = e.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it).textContent } }
            try {
                val body = all("content:encoded").firstOrNull().orEmpty()
                val photo = Regex("<img[^>]+src=\"(https://[^\"]+\\.(?:jpe?g|png|webp)[^\"]*)\"").findAll(body).map { it.groupValues[1].replace("&amp;", "&") }.firstOrNull { "ytimg" !in it }
                val video = Regex("(?:ytimg\\.com/vi/|youtube(?:-nocookie)?\\.com/embed/|youtu\\.be/)([\\w-]{11})").find(body)?.groupValues?.get(1)
                News(plain(all("title").first()), ZonedDateTime.parse(all("pubDate").first(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli(),
                    plain(all("description").firstOrNull().orEmpty()).removeSuffix("[…]").trim().let { if (it.isEmpty() || it.last() in ".!?…") it else "$it…" },
                    photo ?: video?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }.orEmpty(), all("category").any { it.contains("PlayStation Plus", true) || it.contains("PS Plus", true) || it.contains("PS-Plus", true) })
            } catch (x: Exception) { null }
        }
    }

    fun parseNintendo(json: String, sign: String = "€"): List<NewGame> {
        val l = JSONObject(json).getJSONObject("response").getJSONArray("docs")
        return (0 until l.length()).map(l::getJSONObject).mapNotNull { g ->
            try {
                val price = g.optDouble("price_regular_f", 0.0)
                NewGame(plain(g.getString("title")), LocalDate.parse(g.getJSONArray("dates_released_dts").getString(0).take(10)), plain(g.optString("product_catalog_description_s").ifEmpty { g.optString("excerpt") }),
                    listOf("image_url_h16x9_s", "image_url_h2x1_s", "image_url_sq_s").map(g::optString).firstOrNull { it.startsWith("https://") }.orEmpty(),
                    listOf(g.optString("publisher"), g.optJSONArray("pretty_game_categories_txt")?.let { c -> (0 until minOf(2, c.length())).joinToString(", ") { c.getString(it) } }.orEmpty(), g.optString("pretty_agerating_s"),
                        if (price > 0) String.format(Lang.locale, "%.2f %s", price, sign) else "").filter { it.isNotEmpty() })
            } catch (x: Exception) { null }
        }.distinctBy { it.title }
    }

    fun parseWikidata(json: String): List<NewGame> {
        val l = JSONObject(json).getJSONObject("results").getJSONArray("bindings")
        fun JSONObject.v(key: String) = optJSONObject(key)?.optString("value").orEmpty()
        return (0 until l.length()).map(l::getJSONObject).mapNotNull { g ->
            val name = g.v("gLabel")
            // Without a name in this language the number of the entry comes instead.
            if (name.isEmpty() || name.matches(Regex("Q\\d+"))) null else NewGame(name, LocalDate.parse(g.v("day").take(10)), g.v("gDescription").replaceFirstChar(Char::uppercase), "", emptyList())
        }.distinctBy { it.title }
    }

    /** Just out (the best known first, as they came), and coming soon (the next first). */
    fun split(l: List<NewGame>, today: LocalDate): Pair<List<NewGame>, List<NewGame>> = l.filter { it.date <= today }.take(10) to l.filter { it.date > today }.sortedBy { it.date }.take(12)

    /** Blocking. The answer to an address, kept for some hours; an old one is better than none. */
    private fun ask(c: Context, address: String, fresh: Long, accept: String? = null): String? {
        val file = File(File(c.cacheDir, "games").apply { mkdirs() }, address.hashCode().toString(16))
        if (file.length() > 0 && System.currentTimeMillis() - file.lastModified() < fresh) return file.readText()
        return try {
            val con = URL(address).openConnection() as HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 25000; accept?.let { con.setRequestProperty("Accept", it) }; con.setRequestProperty("User-Agent", "tv-home-screen/${BuildConfig.VERSION_NAME}")
            (try { con.inputStream.bufferedReader().readText() } finally { con.disconnect() }).also(file::writeText)
        } catch (e: Exception) { if (file.length() > 0) file.readText() else null }
    }

    private const val PLUS = "plus_news"

    /** Blocking. All posts, and those about PlayStation Plus, which are remembered as the feed only holds the last ten posts. Null when offline. */
    fun playStationNews(c: Context): Pair<List<News>, List<News>>? = try {
        val land = Lang.code.takeIf { it in listOf("de", "es", "fr", "it") }
        val all = parseNews(ask(c, "https://blog.${if (land == null) "" else "$land."}playstation.com/feed/", 2 * HOUR)!!)
        val store = c.getSharedPreferences("games", Context.MODE_PRIVATE); val key = "$PLUS ${land ?: "en"}"
        val old = JSONArray(store.getString(key, "[]")).let { l -> (0 until l.length()).map(l::getJSONObject).map { News(it.getString("title"), it.getLong("at"), it.getString("about"), it.getString("picture"), true) } }
        val plus = (all.filter { it.plus } + old).distinctBy { it.title }.filter { it.at > System.currentTimeMillis() - 60 * 24 * HOUR }.take(6)
        store.edit().putString(key, JSONArray(plus.map { JSONObject().put("title", it.title).put("at", it.at).put("about", it.about).put("picture", it.picture) }).toString()).apply()
        all.filter { !it.plus } to plus
    } catch (e: Exception) { null }

    /** Small enough for a TV, where the address lets one choose. */
    fun sized(picture: String) = if ("playstation.com/tachyon/" in picture) picture.substringBefore('?') + "?w=960" else picture

    /** The pictures in each post, a few of each. */
    fun parsePictures(xml: String): List<List<String>> = xml.split("<item>").drop(1).map { post ->
        Regex("<img[^>]*?\\ssrc=\"(https://[^\"]+\\.(?:jpe?g|png|webp)[^\"]*)\"").findAll(post).map { sized(it.groupValues[1].replace("&amp;", "&")) }.filter { "ytimg" !in it }.distinctBy { it.substringBefore('?').replace("-scaled.", ".") }.take(4).toList()
    }.filter { it.isNotEmpty() }

    /** Blocking. Pictures of the last posts of the PlayStation Blog, to choose one of each. */
    fun playStationPictures(c: Context): List<List<String>> {
        val land = Lang.code.takeIf { it in listOf("de", "es", "fr", "it") }
        return listOf("", "?paged=2", "?paged=3").flatMap { page -> try { parsePictures(ask(c, "https://blog.${if (land == null) "" else "$land."}playstation.com/feed/$page", 2 * HOUR)!!) } catch (e: Exception) { emptyList() } }.distinct()
    }

    /** Blocking. New games for this console. Null when offline. */
    fun of(c: Context, t: Tile): List<NewGame>? = when (t.name) {
        "Switch 2" -> nintendoGames(c); "Switch" -> nintendoGames(c, "(nintendoswitch* AND NOT system_type:nintendoswitch2*)")
        "Xbox" -> knownGames(c, "Q98973368"); "PlayStation 4" -> knownGames(c, "Q5014725"); else -> knownGames(c, "Q63184502")
    }
    fun source(t: Tile) = when (t.scene) { Scene.CONSOLE -> "PlayStation.Blog, Wikidata"; Scene.HANDHELD -> "Nintendo of Europe"; else -> "Wikidata" }

    /** Blocking. Known games with a fixed day for a console, by its number in Wikidata, the best known ones. Null when offline. */
    private fun knownGames(c: Context, console: String): List<NewGame>? = try {
        val today = LocalDate.now().withDayOfMonth(1)
        val q = """SELECT ?g ?gLabel ?gDescription (MIN(?d) AS ?day) (SAMPLE(?s) AS ?known) WHERE { ?g wdt:P400 wd:$console; p:P577/psv:P577 [ wikibase:timeValue ?d; wikibase:timePrecision 11 ]; wikibase:sitelinks ?s.
FILTER(?d > "${today.minusMonths(1)}T00:00:00Z"^^xsd:dateTime && ?d < "${today.plusMonths(5)}T00:00:00Z"^^xsd:dateTime) SERVICE wikibase:label { bd:serviceParam wikibase:language "${Lang.code},en,mul". } } GROUP BY ?g ?gLabel ?gDescription ORDER BY DESC(?known) LIMIT 30"""
        parseWikidata(ask(c, "https://query.wikidata.org/sparql?query=" + URLEncoder.encode(q, "UTF-8"), 24 * HOUR, "application/sparql-results+json")!!)
    } catch (e: Exception) { null }

    /** Blocking. The best known games for the Switch 2, or another system, around today. Null when offline. */
    fun nintendoGames(c: Context, system: String = "nintendoswitch2*"): List<NewGame>? = try {
        val today = LocalDate.now()
        val days = "[${today.minusDays(40)}T00:00:00Z TO ${today.plusDays(120)}T00:00:00Z]"
        parseNintendo(ask(c, "https://searching.nintendo-europe.com/${Lang.code}/select?q=*&fq=" + URLEncoder.encode("type:GAME AND system_type:$system AND dates_released_dts:$days", "UTF-8") +
            "&sort=popularity%20asc&rows=24&wt=json", 12 * HOUR)!!, if (Lang.code == "en") "£" else "€")
    } catch (e: Exception) { null }

    /** Invented, with this project's own pictures: for screenshots of a debug build. */
    fun demoNews() = listOf("Tin Robot adds a photo mode and two new worlds" to "starry", "How the harbour of Low Tide was drawn" to "screens", "Five quiet games for a winter evening" to "vinyl", "Night Lanterns: a first look at the forest" to "anime")
        .mapIndexed { i, (t, p) -> News(t, System.currentTimeMillis() - i * 86_400_000L, "", demoPicture(p), false) }.let { all -> all to listOf(News("Three games to keep in January", all[0].at, "", demoPicture("play"), true), News("Last days for the games of December", all[1].at, "", demoPicture("equalizer"), true)) }
    fun demoGames() = listOf("Tin Robot" to "handheld", "Low Tide" to "screens", "Paper League" to "football", "Night Lanterns" to "anime", "Slow Orbit" to "starry", "Side B" to "vinyl")
        .mapIndexed { i, (t, p) -> NewGame(t, LocalDate.now().plusDays(listOf(-12L, -6, -2, 9, 20, 34)[i]), "", demoPicture(p), emptyList()) }
    private fun demoPicture(name: String) = "android.resource://app.tvhome/drawable/scene_$name"

    fun day(at: Long): String = day(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate())
    fun day(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern(Lang.date(if (d.year == LocalDate.now().year) "d MMMM" else "d MMM yyyy"), Lang.locale))
}
