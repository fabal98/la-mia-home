package app.tvhome

import org.junit.Assert.*
import org.junit.Test

class FilmsTest {
    @org.junit.Before fun italian() { Lang.code = "it" }
    private fun film(t: String, s: Boolean = false) = Film(t, t, "", s, "https://x")
    @Test fun titlesWithTheWordsComeFirst() =
        assertEquals(listOf("Batman", "Batman Beyond", "Superman"), Films.mix(listOf(film("Superman"), film("Batman")), listOf(film("Batman Beyond", true)), "batman").map { it.title })
    @Test fun tmdb() = assertEquals(listOf(Film("tv/119051", "Mercoled\u00EC", "2022", true, "https://image.tmdb.org/t/p/w342/a.jpg")), Films.parseTmdb("""{"results":[
        {"id":119051,"media_type":"tv","name":"Mercoled\u00EC","first_air_date":"2022-11-23","poster_path":"/a.jpg"},{"id":1,"media_type":"person","name":"X"},{"id":2,"media_type":"movie","title":"Y","poster_path":null}]}"""))
    @Test fun detailsOfAFilm() {
        val d = Films.parseDetails("""{"overview":" Storia. ","runtime":156,"vote_average":7.79,"vote_count":900,"backdrop_path":"/b.jpg","genres":[{"name":"A"},{"name":"B"},{"name":"C"},{"name":"D"}],
            "origin_country":["US"],"release_dates":{"results":[{"iso_3166_1":"US","release_dates":[{"certification":"PG-13"}]},{"iso_3166_1":"FR","release_dates":[{"certification":""},{"certification":"12"}]}]},
            "videos":{"results":[{"site":"YouTube","type":"Clip","key":"clip123"},{"site":"YouTube","type":"Trailer","iso_639_1":"en","official":true,"key":"engl123"},{"site":"YouTube","type":"Trailer","iso_639_1":"it","official":false,"key":"ital123"}]},
            "credits":{"cast":[{"name":"X","character":"Hero","profile_path":"/x.jpg"},{"name":"Y","character":null,"profile_path":null}],"crew":[{"name":"P","job":"Producer"},{"name":"Z","job":"Director"}]},
            "recommendations":{"results":[{"id":5,"media_type":"movie","title":"Altro","release_date":"2020-01-01","poster_path":"/p.jpg"}]}}""", "FR")
        assertEquals(Films.Details("Storia.", "2 h 36 min", listOf("A", "B", "C"), 7.79, 900, listOf(Films.Person("Z", "", null)), listOf(Films.Person("X", "Hero", "https://image.tmdb.org/t/p/w185/x.jpg"), Films.Person("Y", "", null)),
            "https://image.tmdb.org/t/p/w1920_and_h1080_bestv2/b.jpg", "ital123", "US", "12+", listOf(Film("movie/5", "Altro", "2020", false, "https://image.tmdb.org/t/p/w342/p.jpg"))), d)
        assertEquals(Films.Details("", "1 stagione", emptyList(), 0.0, 2, emptyList(), emptyList(), null, null, "", "", emptyList()), Films.parseDetails("""{"number_of_seasons":1,"vote_average":9.0,"vote_count":2,"backdrop_path":null}"""))
    }
    @Test fun ownListComesBack() {
        val l = listOf(Film("tv/1", "D\u00e9j\u00e0 \"vu\"", "2022", true, "https://x/a.jpg")); assertEquals(l, Films.fromText(Films.toText(l))); assertEquals(emptyList<Film>(), Films.fromText("broken"))
    }
    @Test fun endingsOfTitles() = assertEquals(listOf("Dune", "Dune: Part Two", "The Dunes"), Search.endings("dun", listOf("The Dunes", "Dune", "Heat", "dune", "Dune: Part Two")))
    @Test fun photosFromCommons() {
        assertEquals(listOf("File:A.jpg", "File:C.JPG"), OnlinePhotos.parseList("""{"query":{"categorymembers":[{"title":"File:A.jpg"},{"title":"File:B.svg"},{"title":"File:C.JPG"}]}}"""))
        assertEquals(listOf("https://x/t.jpg" to "Ann & Bob  \u00b7  CC BY-SA 4.0  \u00b7  Wikimedia Commons"), OnlinePhotos.parseShots("""{"query":{"pages":{
            "1":{"imageinfo":[{"width":4000,"height":2500,"thumburl":"https://x/t.jpg?utm=1","extmetadata":{"Artist":{"value":"<a href=\"x\">Ann &amp; Bob</a>"},"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]},
            "2":{"imageinfo":[{"width":2500,"height":4000,"thumburl":"https://x/u.jpg"}]},"3":{}}}}"""))
    }
    @Test fun onlyTitlesThatCanBeRead() = assertEquals(listOf("Dune"), Films.parseTmdb("""{"results":[{"id":1,"title":"Dune","poster_path":"/a.jpg"},{"id":2,"title":"\u0938\u0940","poster_path":"/b.jpg"}]}""", "movie").map { it.title })
    @Test fun picturesForAnExactTitle() {
        val list = """{"results":[{"id":1,"media_type":"tv","name":"Blue Box Briefing"},{"id":2,"media_type":"person","name":"Blue Box"},{"id":3,"media_type":"tv","name":"Blue Box","overview":"Storia"}]}"""
        assertEquals("tv/3" to "Storia", Films.parseExact(list, "blue box"))
        assertNull(Films.parseExact(list, "Red Box"))
        assertEquals(Films.Art("https://image.tmdb.org/t/p/w342/p.jpg", null, "x"), Films.parseArt("""{"posters":[{"file_path":"/p.jpg"},{"file_path":"/q.jpg"}],"backdrops":[]}""", "x"))
    }
}
