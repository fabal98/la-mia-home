package app.tvhome

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** What lies behind an app on the home screen. */
enum class Pictures {
    DRAWN, SOLID, LIGHT, FILMS, LOGO;

    val title get() = when (this) { DRAWN -> tr("Drawings"); SOLID -> tr("3D pictures"); LIGHT -> tr("Soft light"); FILMS -> tr("Picture wall"); LOGO -> tr("Large logo") }
    val about get() = when (this) {
        DRAWN -> tr("A drawing for each kind of app."); SOLID -> tr("The same scenes in 3D. Still in development."); LIGHT -> tr("A calm glow in the colour of the app."); LOGO -> tr("The logo of the app in its own light.")
        FILMS -> if (Where.hasKey) tr("The picture wall shows what belongs to each app: films, games, album covers, teams. Apps that you added get the soft light.") else tr("Walls of films need the free TMDB key. You add it in the settings, under Films and series.")
    }

    companion object {
        /** The 3D pictures once had a switch of their own, which older backups still have. */
        fun of(stored: String?, solid: Boolean) = values().firstOrNull { it.name == stored } ?: if (solid) SOLID else DRAWN
        fun read(p: SharedPreferences) = of(p.getString("pictures", null), p.getBoolean("solid", false))
        fun choose(p: SharedPreferences, to: Pictures) = p.edit().putString("pictures", to.name).remove("solid").apply()
    }
}

/** What a wall is made of. w, h: the shape of its tiles. days: how long it stays. */
enum class Wall(val w: Float = 176f, val h: Float = 264f, val days: Int = 3) {
    NETFLIX, DISNEY, PRIME, CRUNCHYROLL, CINEMA, TRAILERS(256f, 144f), PLAYSTATION(256f, 144f), NINTENDO(256f, 144f), BADGES(190f, 190f, 1), ALBUMS(200f, 200f), SONGS(200f, 200f), FLAGS(240f, 160f, 365);

    val service get() = Service.values().firstOrNull { it.name == name }
    /** Films are only known with a key for TMDB. */
    val needsKey get() = service != null || this == CINEMA || this == TRAILERS

    companion object {
        /** Null for apps that somebody added: nothing is known about them. */
        fun of(t: Tile): Wall? = if (t.dress.scene != null) when (t.scene) {
            // Somebody chose what the app is about.
            Scene.CINEMA -> CINEMA; Scene.PLAY -> TRAILERS; Scene.ANIME -> CRUNCHYROLL; Scene.FOOTBALL -> BADGES; Scene.EQUALIZER -> ALBUMS; Scene.VINYL -> SONGS; Scene.SHIELD -> FLAGS; else -> null
        } else Service.values().firstOrNull { it.pkg in t.packages }?.let { valueOf(it.name) } ?: when (t.scene) {
            Scene.CONSOLE -> PLAYSTATION; Scene.HANDHELD -> NINTENDO; Scene.PLAY -> TRAILERS; Scene.FOOTBALL -> BADGES; Scene.EQUALIZER -> ALBUMS; Scene.VINYL -> SONGS; Scene.SHIELD -> FLAGS
            else -> null
        }
    }
}

/** Which picture lies where on a wall. n: how many there are. full: for the whole screen, not only for the part right of the title. */
class Grid(val n: Int, val w: Float, val h: Float, full: Boolean = false) {
    val cols = kotlin.math.ceil((if (full) 1376f else 1164f) / (w + GAP)).toInt(); private val rows = kotlin.math.ceil(1128f / (h + GAP)).toInt()
    /** Tiles beside each other on the sheet that holds them all. */
    val across get() = ACROSS
    /** With enough pictures each column has its own, so that the same one is never seen twice, however the columns move. */
    val own = n / cols * (h + GAP) >= (if (full) 900f else 480f)
    /** Where the first column begins, around which point the wall is turned, and how far down it goes. */
    val left = if (full) 640f - (cols * (w + GAP) - GAP) / 2 else 400f; val midX = if (full) 640f else 900f; val midY = if (full) 360f else 300f; val foot = if (full) 820f else 790f
    private val step = Artwork.wallStep(n, cols, cols * rows)
    // The first picture gets the place that is seen best, unless there is one for each place.
    private val mid = if (n >= cols * rows) 0 else 2

    fun at(row: Int, col: Int): Int = if (own) { val c = Math.floorMod(col - mid, cols); c + cols * Math.floorMod(row - mid, (n - c + cols - 1) / cols) }
        else Math.floorMod((row - mid) * step + col - mid, n)
    /** -1 for a column that goes up. All go the same way when they share their pictures. */
    fun direction(col: Int) = if (own && col % 2 == 1) 1 else -1

    companion object { const val GAP = 18f; private const val ACROSS = 6 }
}

/** The walls of pictures behind the apps. Each is made once in Full HD and kept for some days, so that it is there at once and without internet. */
object Walls {
    private const val LEAST = 10

    private fun file(c: Context, w: Wall, country: String): File {
        // Another wall as soon as somebody follows another team.
        val what = if (w == Wall.BADGES) "$country-" + Following.list(c).filter { it.on }.joinToString { it.league + it.id }.hashCode().toUInt().toString(16) else country
        return File(File(c.cacheDir, "walls"), "${w.name}-$what-${if (Look.light) "light" else "dark"}.jpg")
    }
    fun there(c: Context, w: Wall, country: String) = file(c, w, country).length() > 0
    fun fresh(c: Context, w: Wall, country: String) = file(c, w, country).let { it.length() > 0 && sheet(it).length() > 0 && System.currentTimeMillis() - it.lastModified() < w.days * 86_400_000L }

    /** Null when there is none yet. */
    fun read(c: Context, w: Wall, country: String): Bitmap? = try {
        file(c, w, country).takeIf { it.length() > 0 }?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inMutable = true }) }
    } catch (e: Exception) { null }

    /** Blocking. The tiles of a wall one by one, for a wall that moves. */
    fun reel(c: Context, w: Wall, country: String): Pair<Bitmap, Grid>? = open(sheet(file(c, w, country)), w, false)
    /** For the screensaver: larger tiles, always for a dark screen, and no finished wall beside them. */
    private fun bigFile(c: Context, w: Wall, country: String) = file(c, w, country).let { File(it.parentFile, it.name.substringBeforeLast('-') + "-big.reel") }
    fun freshBig(c: Context, w: Wall, country: String) = bigFile(c, w, country).let { it.length() > 0 && System.currentTimeMillis() - it.lastModified() < w.days * 86_400_000L }
    fun big(c: Context, w: Wall, country: String) = open(bigFile(c, w, country), w, true)
    /** Blocking. False when there were too few pictures. */
    fun makeBig(c: Context, w: Wall, country: String, matches: List<Match>): Boolean = try {
        build(c, w, country, matches, true)?.let { (reel, grid) -> val to = bigFile(c, w, country).apply { parentFile!!.mkdirs() }; val part = File.createTempFile("part", null, to.parentFile); write(reel, grid, part); reel.recycle(); part.renameTo(to) } ?: false
    } catch (e: Exception) { false }

    private fun write(reel: Bitmap, grid: Grid, to: File) = java.io.DataOutputStream(to.outputStream().buffered()).use { it.writeInt(grid.n); reel.compress(Bitmap.CompressFormat.JPEG, 93, it) }
    private fun grid(n: Int, w: Wall, big: Boolean) = if (big) Grid(n, w.w * BIG, w.h * BIG, true) else Grid(n, w.w, w.h)
    private const val BIG = 1.3f
    private fun open(f: File, w: Wall, big: Boolean): Pair<Bitmap, Grid>? = try {
        java.io.DataInputStream(f.inputStream().buffered()).use { s -> val n = s.readInt(); BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })!! to grid(n, w, big) }
    } catch (e: Exception) { null }

    /** Beside the finished wall: the number of tiles, then the sheet with all of them. */
    private fun sheet(wall: File) = File(wall.path.removeSuffix(".jpg") + ".reel")

    /** Blocking. False when there were too few pictures; an older wall then stays. Only the finished wall is kept, as its parts would push out the pictures of other pages. */
    fun make(c: Context, w: Wall, country: String, matches: List<Match>): Boolean = try {
        val made = build(c, w, country, matches, false)
        if (made == null) false else {
            val (reel, grid) = made; val to = file(c, w, country).apply { parentFile!!.mkdirs() }; val part = File.createTempFile("part", null, to.parentFile)
            write(reel, grid, part); part.renameTo(sheet(to))
            val wall = Artwork.wall(reel, grid); reel.recycle()
            part.outputStream().use { wall.compress(Bitmap.CompressFormat.JPEG, 94, it) }; wall.recycle()
            // Those of teams, countries and looks that nobody has any more.
            to.parentFile!!.listFiles()?.filter { it != part && System.currentTimeMillis() - it.lastModified() > 30 * 86_400_000L && !it.name.startsWith(Wall.FLAGS.name) }?.forEach { it.delete() }
            part.renameTo(to)
        }
    } catch (e: Exception) { false }

    /** Blocking. The sheet with all tiles. Null when there were too few pictures. */
    private fun build(c: Context, w: Wall, country: String, matches: List<Match>, big: Boolean): Pair<Bitmap, Grid>? {
        val ground = if (big) WallView.GROUND else Artwork.base; val light = Look.light && !big; fun size(width: Int) = if (big) width * 13 / 10 else width
        fun load(from: List<String>, width: Int, turn: (Bitmap) -> Bitmap = { it }) = from.atOnce(background(3)) { WatchNext.poster(c, it, size(width), toDraw = true, keep = false)?.let(turn) }.filterNotNull()
        fun of(l: List<Bitmap>): Pair<Bitmap, Grid>? = (if (l.size < LEAST) null else grid(l.size, w, big).let { g -> Artwork.reel(g, ground) { i, r -> with(Artwork) { fill(l[i], r) } } to g }).also { l.forEach(Bitmap::recycle) }
        val made = when (w) {
            // Pictures of games have the shape of a screen. Those of people and offices hardly ever do.
            Wall.PLAYSTATION -> of(Games.playStationPictures(c).atOnce(background(3)) { post -> post.firstNotNullOfOrNull { a -> WatchNext.poster(c, a, size(400), toDraw = true, keep = false)?.takeIf { it.width / it.height.toFloat() in 1.72f..1.83f } } }.filterNotNull())
            Wall.NINTENDO -> of(load(Games.nintendoGames(c).orEmpty().map { it.picture }.filter { it.isNotEmpty() }, 450))
            Wall.CINEMA -> of(load(Films.cinema().take(if (big) 30 else Artwork.WALL).map { if (big) it.poster.replace("/w342/", "/w500/") else it.poster }, 300))
            Wall.TRAILERS -> of(load(Films.trailers(country).map { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }, 450, Artwork::withoutBars))
            Wall.ALBUMS -> of(load(Charts.covers("albums", country), 300))
            Wall.SONGS -> of(load(Charts.covers("songs", country), 300))
            Wall.BADGES -> of(Football.wall(c, matches).atOnce(background(3)) { a -> Football.versions(a, light).firstNotNullOfOrNull { WatchNext.poster(c, it, size(300), toDraw = true, keep = false) }?.let { Artwork.badge(it, size(285), light) } }.filterNotNull()
                // The men and the women of a club have the same badge under two numbers.
                .distinctBy { b -> IntArray(256).also { Bitmap.createScaledBitmap(b, 16, 16, true).getPixels(it, 0, 16, 0, 0, 16, 16) }.toList() })
            Wall.FLAGS -> grid(Flags.ALL.size, w, big).let { g -> Artwork.reel(g, ground) { i, r -> Flags.draw(this, Flags.ALL[i], r) } to g }
            // Larger tiles need the next size of the posters.
            else -> of(load(Films.wall(w.service!!, country).take(if (big) 30 else Artwork.WALL).map { if (big) it.poster.replace("/w342/", "/w500/") else it.poster }, 300))
        }
        return made
    }
}

/** What is played most in a country, from Apple's public charts. Only the country is sent. */
object Charts {
    fun parse(json: String): List<String> = org.json.JSONObject(json).getJSONObject("feed").getJSONArray("results").let { l -> (0 until l.length()).map(l::getJSONObject) }
        // The TV stands in the living room: nothing that Apple marks as explicit. Apple writes the word without its second i.
        .filter { !it.optString("contentAdvisoryRating").startsWith("Expl") }.map { it.optString("artworkUrl100") }.filter { it.startsWith("https://") }.distinct().map { it.replace("100x100", "400x400") }

    /** Blocking, and fails when offline. A country without charts gets those of the United States. */
    fun covers(what: String, country: String): List<String> = listOf(country.lowercase(), "us").distinct().firstNotNullOfOrNull { land ->
        try { parse(Where.get("https://rss.marketingtools.apple.com/api/v2/$land/music/most-played/100/$what.json")).takeIf { it.size >= 10 } } catch (e: Exception) { null }
    }.orEmpty().take(30)
}
