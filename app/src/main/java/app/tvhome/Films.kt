package app.tvhome

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Film(val id: String, val title: String, val year: String, val series: Boolean, val poster: String) {
    val detail get() = listOfNotNull(if (series) tr("Series") else tr("Film"), year.ifEmpty { null }).joinToString("   ·   ")
}

/** Films and series by title, from the public Cinemeta catalogue. Only the words typed are sent. It knows Italian titles but answers in English. */
object Films {
    /** The largest size of TMDB's pictures that a Full HD page can show. */
    private const val LARGE = "w1920_and_h1080_bestv2"

    private const val MAX = 6

    fun parse(json: String, series: Boolean): List<Film> {
        val l = JSONObject(json).optJSONArray("metas") ?: return emptyList()
        return (0 until l.length()).map(l::getJSONObject).mapNotNull { m ->
            val poster = m.optString("poster"); val name = m.optString("name")
            if (name.isEmpty() || !poster.startsWith("https://")) null
            else Film(m.optString("id"), name, m.optString("releaseInfo").trimEnd('–', '-'), series, poster)
        }
    }

    /** Takes turns between films and series, but the closest titles come first. */
    fun mix(films: List<Film>, series: List<Film>, words: String): List<Film> {
        val turns = (0 until maxOf(films.size, series.size)).flatMap { listOfNotNull(films.getOrNull(it), series.getOrNull(it)) }
        return turns.sortedBy { Search.rank(it.title, words) }.take(MAX)
    }

    /** Films and series from an answer of TMDB, best known first. kind is given for lists that hold only one sort. */
    fun parseTmdb(json: String, only: String? = null, max: Int = MAX): List<Film> {
        val l = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until l.length()).map(l::getJSONObject).mapNotNull { m ->
            val kind = only ?: m.optString("media_type"); val poster = m.optString("poster_path"); val tv = kind == "tv"
            val name = m.optString(if (tv) "name" else "title")
            if (kind !in listOf("movie", "tv") || name.none { it in '0'..'9' || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN } || !poster.startsWith("/")) null
            else Film("$kind/${m.getInt("id")}", name, m.optString(if (tv) "first_air_date" else "release_date").take(4), tv, "https://image.tmdb.org/t/p/w342$poster")
        }.take(max)
    }

    /** Ideas for the search: a kind of film, by its numbers at TMDB for films and for series. */
    class Idea(val name: String, val films: String?, val series: String?)
    val ideas get() = listOf(
        Idea("Anime", "with_keywords=210024", "with_keywords=210024"), Idea(tr("Comedy"), "with_genres=35", "with_genres=35"), Idea(tr("Action"), "with_genres=28", "with_genres=10759"),
        Idea("Thriller", "with_genres=53", "with_genres=9648"), Idea(tr("Sci-fi"), "with_genres=878", "with_genres=10765"), Idea(tr("Crime"), "with_genres=80", "with_genres=80"),
        Idea(tr("Family"), "with_genres=10751", "with_genres=10751"), Idea(tr("Documentaries"), "with_genres=99", "with_genres=99"), Idea(tr("Horror"), "with_genres=27", null),
    )

    /** Blocking. Popular films or series of one kind: in these services, or in general when none is on this TV. */
    fun of(idea: Idea, series: Boolean, country: String, services: List<Service>): List<Film> = try {
        val kind = if (series) "tv" else "movie"; val which = if (series) idea.series else idea.films
        if (!Where.hasKey || which == null) emptyList() else parseTmdb(Where.tmdb("discover/$kind", "language=${Lang.tmdb}&include_adult=false&sort_by=popularity.desc&vote_count.gte=50&$which" +
            if (services.isEmpty()) "" else "&watch_region=$country&with_watch_monetization_types=flatrate&with_watch_providers=" + services.joinToString("%7C") { it.number.toString() }), kind)
    } catch (e: Exception) { emptyList() }

    /** Blocking. What is popular in one service, films and series in turn. */
    fun wall(s: Service, country: String): List<Film> {
        if (!Where.hasKey) return emptyList()
        // In America Prime Video has another number.
        val number = if (s == Service.PRIME) "${s.number}%7C9" else "${s.number}"
        fun list(kind: String) = parseTmdb(Where.tmdb("discover/$kind", "language=${Lang.tmdb}&include_adult=false&sort_by=popularity.desc&vote_count.gte=20&watch_region=$country&with_watch_monetization_types=flatrate&with_watch_providers=$number" + if (kind == "tv") "&without_genres=10763,10764,10766,10767" else ""), kind, 20)
        val films = list("movie"); val series = list("tv")
        return (0 until maxOf(films.size, series.size)).flatMap { listOfNotNull(films.getOrNull(it), series.getOrNull(it)) }.distinctBy { it.poster }
    }

    /** Blocking. The films that are most popular now, wherever they can be watched. */
    fun cinema(): List<Film> = if (!Where.hasKey) emptyList() else (1..2).flatMap { page ->
        parseTmdb(Where.tmdb("discover/movie", "language=${Lang.tmdb}&include_adult=false&sort_by=popularity.desc&vote_count.gte=100&page=$page"), "movie", 20)
    }.distinctBy { it.poster }

    /** Blocking. What people who liked this title also liked. */
    fun like(title: String, series: Boolean): List<Film> = try {
        val only = if (series) "tv" else null
        val found = if (!Where.hasKey) null else parseExact(Where.tmdb("search/${only ?: "multi"}", "language=en-US&include_adult=false&query=" + URLEncoder.encode(title, "UTF-8")), title, only)
        if (found == null) emptyList() else parseTmdb(Where.tmdb("${found.first}/recommendations", "language=${Lang.tmdb}"))
    } catch (e: Exception) { emptyList() }

    // ---------- One's own list ----------

    fun toText(list: List<Film>) = org.json.JSONArray(list.map { JSONObject().put("id", it.id).put("title", it.title).put("year", it.year).put("series", it.series).put("poster", it.poster) }).toString()
    fun fromText(text: String): List<Film> = try { org.json.JSONArray(text).let { l -> (0 until l.length()).map(l::getJSONObject).map { Film(it.getString("id"), it.getString("title"), it.optString("year"), it.optBoolean("series"), it.optString("poster")) } } } catch (e: Exception) { emptyList() }

    /** Blocking. What is popular now and included in these services in this country; empty without a key or connection. */
    fun popular(series: Boolean, country: String, services: List<Service>): List<Film> = try {
        val kind = if (series) "tv" else "movie"
        if (!Where.hasKey || services.isEmpty()) emptyList() else parseTmdb(Where.tmdb("discover/$kind", "language=${Lang.tmdb}&include_adult=false&sort_by=popularity.desc&vote_count.gte=50&watch_region=$country" +
            "&with_watch_monetization_types=flatrate&with_watch_providers=" + services.joinToString("%7C") { it.number.toString() } + (if (series) "&without_genres=10763,10764,10766,10767" else "")), kind)
    } catch (e: Exception) { emptyList() }

    class Person(val name: String, val role: String, val face: String?) {
        override fun equals(other: Any?) = other is Person && other.name == name && other.role == role && other.face == face
        override fun hashCode() = name.hashCode()
        override fun toString() = "$name/$role/$face"
    }

    /** What the page of a film or series shows. rating is 0 when too few have voted; trailer is a video on YouTube; makers directed it or thought it up. */
    data class Details(val about: String, val length: String?, val kinds: List<String>, val rating: Double, val votes: Int, val makers: List<Person>, val cast: List<Person>,
                       val backdrop: String?, val trailer: String?, val land: String, val age: String, val similar: List<Film>)

    /** The best trailer among the videos of a title: its number at YouTube. */
    fun parseTrailer(videos: JSONObject?): String? = videos?.optJSONArray("results")?.let { l -> (0 until l.length()).map(l::getJSONObject) }.orEmpty()
            .filter { it.optString("site") == "YouTube" && it.optString("type") in listOf("Trailer", "Teaser") && Regex("[A-Za-z0-9_-]{6,20}").matches(it.optString("key")) }
            .sortedBy { (if (it.optString("type") == "Trailer") 0 else 4) + (if (it.optString("iso_639_1") == Lang.code) 0 else 2) + (if (it.optBoolean("official")) 0 else 1) }.firstOrNull()?.optString("key")

    /** Blocking, and fails when offline. The trailers of films that are in the cinema or much talked about. */
    fun trailers(country: String): List<String> {
        if (!Where.hasKey) return emptyList()
        val films = (parseTmdb(Where.tmdb("movie/now_playing", "language=${Lang.tmdb}&region=$country"), "movie", 20) + parseTmdb(Where.tmdb("trending/movie/week", "language=${Lang.tmdb}"), "movie", 20)).distinctBy { it.id }.take(30)
        return films.atOnce(background(3)) { f -> try { parseTrailer(JSONObject(Where.tmdb("${f.id}/videos", "language=${Lang.tmdb}&include_video_language=${Lang.code},en"))) } catch (e: Exception) { null } }.filterNotNull().distinct()
    }

    fun parseDetails(json: String, country: String = ""): Details {
        val o = JSONObject(json)
        fun <T> list(a: org.json.JSONArray?, pick: (JSONObject) -> T) = a?.let { l -> (0 until l.length()).map { pick(l.getJSONObject(it)) } }.orEmpty()
        val minutes = o.optInt("runtime"); val seasons = o.optInt("number_of_seasons")
        val length = when {
            seasons > 0 -> if (seasons == 1) tr("1 season") else tr("%s seasons", seasons)
            minutes >= 60 -> "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""
            minutes > 0 -> "$minutes min"
            else -> null
        }
        val kinds = list(o.optJSONArray("genres")) { it.optString("name") }.filter { it.isNotEmpty() }.take(3)
        val trailer = parseTrailer(o.optJSONObject("videos"))
        fun person(p: JSONObject, role: String = "") = Person(p.optString("name"), role, p.optString("profile_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w185$it" })
        val credits = o.optJSONObject("credits")
        val makers = (list(credits?.optJSONArray("crew")) { it }.filter { it.optString("job") == "Director" } + list(o.optJSONArray("created_by")) { it }).map { person(it) }
        val cast = list(credits?.optJSONArray("cast")) { person(it, if (it.isNull("character")) "" else it.optString("character")) }
        val voted = o.optInt("vote_count")
        val land = o.optJSONArray("origin_country")?.optString(0).orEmpty().ifEmpty { list(o.optJSONArray("production_countries")) { it.optString("iso_3166_1") }.firstOrNull().orEmpty() }
        // The age from which it is allowed in this country; only where it is a number.
        val age = (list(o.optJSONObject("release_dates")?.optJSONArray("results")) { it }.firstOrNull { it.optString("iso_3166_1") == country }?.let { list(it.optJSONArray("release_dates")) { d -> d.optString("certification") } }.orEmpty() +
            list(o.optJSONObject("content_ratings")?.optJSONArray("results")) { it }.filter { it.optString("iso_3166_1") == country }.map { it.optString("rating") }).mapNotNull { it.trim().toIntOrNull() }.firstOrNull { it > 0 }?.let { "$it+" }.orEmpty()
        return Details(o.optString("overview").trim(), length, kinds, if (voted >= 10) o.optDouble("vote_average", 0.0) else 0.0, voted, makers.filter { it.name.isNotEmpty() }.distinctBy { it.name }.take(2), cast.filter { it.name.isNotEmpty() }.take(16),
            o.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$LARGE$it" }, trailer, land, age, o.optJSONObject("recommendations")?.let { parseTmdb(it.toString()) }.orEmpty())
    }

    /** 2310000 becomes "2.3M", as numbers this large are only read at a glance. */
    fun short(n: Int): String = when {
        n >= 1_000_000 -> String.format(Lang.locale, "%.1f", n / 1_000_000.0) + "M"
        n >= 10_000 -> "${n / 1000}K"
        else -> String.format(Lang.locale, "%,d", n)
    }

    /** Pictures without writing on them for a title in "Continua a guardare", and its story. */
    data class Art(val poster: String?, val backdrop: String?, val about: String, val kinds: List<String> = emptyList())

    /** Number and story of the film or series with exactly this title, best known first. */
    fun parseExact(json: String, title: String, only: String? = null): Pair<String, String>? {
        val l = JSONObject(json).optJSONArray("results") ?: return null
        return (0 until l.length()).map(l::getJSONObject).firstNotNullOfOrNull { m ->
            val kind = only ?: m.optString("media_type")
            if (kind !in listOf("movie", "tv") || Search.rank(m.optString(if (kind == "tv") "name" else "title"), title) != 0) null
            else "$kind/${m.getInt("id")}" to m.optString("overview").trim()
        }
    }

    fun parseArt(json: String, about: String, kinds: List<String> = emptyList()): Art {
        val o = JSONObject(json)
        fun first(list: String, size: String) = o.optJSONArray(list)?.optJSONObject(0)?.optString("file_path")?.takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$size$it" }
        return Art(first("posters", "w342"), first("backdrops", LARGE), about, kinds)
    }

    /** Blocking. Null when the title is not known, or without a key or connection. Remembered for two weeks. The title is sent. */
    fun art(c: android.content.Context, title: String, series: Boolean): Art? {
        if (!Where.hasKey) return null
        val store = c.getSharedPreferences("pictures", android.content.Context.MODE_PRIVATE); val now = System.currentTimeMillis()
        store.getString(Lang.code + " " + title, null)?.let { JSONObject(it) }?.takeIf { now - it.optLong("at") < 14 * 86_400_000L && it.has("kinds") }?.let { o ->
            return Art(o.optString("poster").ifEmpty { null }, o.optString("backdrop").replace("/w1280/", "/$LARGE/").ifEmpty { null }, o.optString("about"), o.optString("kinds").split("|").filter { it.isNotEmpty() })
        }
        return try {
            val words = URLEncoder.encode(title, "UTF-8"); val only = if (series) "tv" else null
            fun ask(language: String) = Where.tmdb("search/${only ?: "multi"}", "language=$language&include_adult=false&query=$words")
            // The apps may use the English title where the catalogue has an Italian one.
            val found = parseExact(ask(Lang.tmdb), title, only) ?: parseExact(ask("en-US"), title, only) ?: return null
            val more = try { JSONObject(Where.tmdb(found.first, "language=${Lang.tmdb}")) } catch (e: Exception) { JSONObject() }
            val about = more.optString("overview").trim()
            val kinds = more.optJSONArray("genres")?.let { l -> (0 until l.length()).map { l.getJSONObject(it).optString("name") } }.orEmpty().filter { it.isNotEmpty() }.take(2)
            val a = parseArt(Where.tmdb("${found.first}/images", "include_image_language=null"), about.ifEmpty { found.second }, kinds)
            if (store.all.size > 80) store.edit().clear().apply()
            store.edit().putString(Lang.code + " " + title, JSONObject().put("at", now).put("poster", a.poster.orEmpty()).put("backdrop", a.backdrop.orEmpty()).put("about", a.about).put("kinds", a.kinds.joinToString("|")).toString()).apply()
            a
        } catch (e: Exception) { null }
    }

    /** Blocking. Null when it cannot be reached. The story is in English where there is no Italian one. */
    fun details(id: String, country: String): Details? = try {
        val d = parseDetails(Where.tmdb(id, "language=${Lang.tmdb}&append_to_response=videos,credits,recommendations,${if (id.startsWith("tv")) "content_ratings" else "release_dates"}&include_video_language=${Lang.code},en"), country)
        if (d.about.isNotEmpty()) d else d.copy(about = try { JSONObject(Where.tmdb(id, "language=en-US")).optString("overview").trim() } catch (e: Exception) { "" })
    } catch (e: Exception) { null }

    /** Blocking. What many people watch this week; empty without a key or connection. */
    fun popular(): List<Film> = try { if (Where.hasKey) parseTmdb(Where.tmdb("trending/all/week", "language=${Lang.tmdb}")) else emptyList() } catch (e: Exception) { emptyList() }

    /** Blocking. Null when the catalogue cannot be reached. With a TMDB key the titles are Italian. */
    fun find(words: String): List<Film>? = try {
        if (Where.hasKey) parseTmdb(Where.tmdb("search/multi", "language=${Lang.tmdb}&include_adult=false&query=" + URLEncoder.encode(words.trim(), "UTF-8")))
        else mix(ask("movie", words), series(words), words)
    } catch (e: Exception) { null }

    /** Blocking, and fails when offline. */
    fun series(words: String) = ask("series", words)

    private fun ask(kind: String, words: String) = parse(get("https://v3-cinemeta.strem.io/catalog/$kind/top/search=${URLEncoder.encode(words.trim(), "UTF-8").replace("+", "%20")}.json"), kind == "series")

    private fun get(address: String) = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000
        try { inputStream.bufferedReader().readText() } finally { disconnect() }
    }
}
