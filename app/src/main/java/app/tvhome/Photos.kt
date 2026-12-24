package app.tvhome

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

/** One photo for the screensaver. credit names who took it; the free licences ask for that. */
class Shot(val image: Bitmap, val credit: String)

/**
 * Photos from Wikimedia Commons, the picture library of Wikipedia: only those its readers chose as the best. No key or account
 * is needed, and nothing is sent but the names of the pictures. The list of a theme is kept for a month.
 */
object OnlinePhotos {
    /** The first one stands for all the others in turn. */
    val THEMES = linkedMapOf(
        "" to emptyList(),
        "landscapes" to listOf("Featured pictures of landscapes"),
        "mountains" to listOf("Featured pictures of mountains", "Featured pictures of volcanoes"),
        "sea" to listOf("Featured pictures of coasts", "Featured pictures of beaches", "Featured pictures of bodies of water"),
        "forests" to listOf("Featured pictures of forests", "Featured pictures of waterfalls"),
        "cities" to listOf("Featured pictures of cityscapes"),
        "castles" to listOf("Featured pictures of castles", "Featured pictures of buildings"),
        "night" to listOf("Featured night photography"),
        "space" to listOf("Featured pictures of galaxies", "Featured pictures of nebulae in the Milky Way", "Featured pictures of the Milky Way", "Featured pictures of aurora borealis", "Featured pictures taken from satellites"),
        "animals" to listOf("Featured pictures of birds in flight", "Featured pictures of Cetacea", "Featured pictures of Rodentia", "Featured pictures of Marsupialia", "Featured pictures of Passeriformes", "Featured pictures of Anseriformes"),
        "flowers" to listOf("Featured pictures of flowers"),
    )

    fun themeName(id: String) = when (id) {
        "landscapes" -> tr("Landscapes"); "mountains" -> tr("Mountains"); "sea" -> tr("Sea and coasts"); "forests" -> tr("Forests and waterfalls"); "cities" -> tr("Cities")
        "castles" -> tr("Castles and buildings"); "night" -> tr("Night"); "space" -> tr("Space"); "animals" -> tr("Animals"); "flowers" -> tr("Flowers"); else -> tr("Surprise me")
    }

    /** Names of the photos in a category; drawings and films are left out. */
    fun parseList(json: String): List<String> = JSONObject(json).optJSONObject("query")?.optJSONArray("categorymembers")?.let { l -> (0 until l.length()).map { l.getJSONObject(it).optString("title") } }.orEmpty()
        .filter { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) }

    /** Address and credit of those photos that fill a wide screen. */
    fun parseShots(json: String): List<Pair<String, String>> {
        val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        return pages.keys().asSequence().mapNotNull { pages.getJSONObject(it).optJSONArray("imageinfo")?.optJSONObject(0) }.mapNotNull { i ->
            val w = i.optInt("width"); val h = i.optInt("height"); val address = i.optString("thumburl").substringBefore("?")
            if (h == 0 || w < 1920 || w / h.toFloat() !in 1.3f..2.3f || !address.startsWith("https://")) return@mapNotNull null
            val more = i.optJSONObject("extmetadata"); fun value(name: String) = more?.optJSONObject(name)?.optString("value").orEmpty().replace(Regex("<[^>]*>"), " ").replace("&amp;", "&").replace(Regex("&[#a-z0-9]+;"), " ").replace(Regex("\\s+"), " ").trim()
            address to listOf(value("Artist").let { if (it.length > 48) it.take(47) + "…" else it }, value("LicenseShortName"), "Wikimedia Commons").filter { it.isNotEmpty() }.joinToString("  ·  ")
        }.toList()
    }

    private fun names(c: Context, theme: String): List<String> {
        val store = c.getSharedPreferences("photos", Context.MODE_PRIVATE); val now = System.currentTimeMillis()
        val kept = store.getString(theme, null)?.let { JSONArray(it) }?.let { l -> (0 until l.length()).map(l::getString) }.orEmpty()
        if (kept.isNotEmpty() && now - store.getLong("$theme at", 0) < 30 * 86_400_000L) return kept
        val found = THEMES.getValue(theme).flatMap { category ->
            try { parseList(get(API + "&list=categorymembers&cmtype=file&cmlimit=500&cmtitle=" + URLEncoder.encode("Category:$category", "UTF-8"))) } catch (e: Exception) { emptyList() }
        }.distinct()
        if (found.isNotEmpty()) store.edit().putString(theme, JSONArray(found).toString()).putLong("$theme at", now).apply()
        return found.ifEmpty { kept }
    }

    /** Photos that were already looked up, so that one question is enough for several pictures. */
    private val ready = ArrayDeque<Pair<String, String>>()
    private var readyFor: String? = null

    /** Blocking. Null when there is no connection. */
    @Synchronized fun next(c: Context, theme: String): Shot? {
        if (readyFor != theme) { ready.clear(); readyFor = theme }
        repeat(3) {
            if (ready.isEmpty()) {
                val names = names(c, theme.ifEmpty { THEMES.keys.filter { it.isNotEmpty() }.random() }).shuffled().take(12)
                if (names.isEmpty()) return null
                try {
                    ready.addAll(parseShots(get(API + "&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiurlwidth=1920&iiextmetadatafilter=Artist%7CLicenseShortName&titles=" + URLEncoder.encode(names.joinToString("|"), "UTF-8"))).shuffled())
                } catch (e: Exception) { return null }
            }
            val (address, credit) = ready.removeFirstOrNull() ?: return@repeat
            val data = try { open(address) { it.readBytes() } } catch (e: Exception) { null } ?: return@repeat
            val image = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE }) ?: return@repeat
            // The last one is there at once the next time, and also without a connection.
            try { java.io.File(c.filesDir, "photo.jpg").writeBytes(data); c.getSharedPreferences("photos", Context.MODE_PRIVATE).edit().putString("credit", credit).putString("last", theme).apply() } catch (e: Exception) { }
            return Shot(image, credit)
        }
        return null
    }

    /** The photo shown last, if it was of this theme. */
    fun last(c: Context, theme: String): Shot? {
        val store = c.getSharedPreferences("photos", Context.MODE_PRIVATE)
        if (store.getString("last", null) != theme) return null
        return BitmapFactory.decodeFile(java.io.File(c.filesDir, "photo.jpg").path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })?.let { Shot(it, store.getString("credit", "")!!) }
    }

    private const val API = "https://commons.wikimedia.org/w/api.php?action=query&format=json"
    private fun <T> open(address: String, read: (java.io.InputStream) -> T): T = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 15000; setRequestProperty("User-Agent", "tv-home-screen/0.3")
        try { read(inputStream) } finally { disconnect() }
    }
    private fun get(address: String) = open(address) { it.bufferedReader().readText() }
}

/** One's own photos: those on the TV and on a USB stick. They stay on the TV. */
object OwnPhotos {
    val PERMISSION = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    fun allowed(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Blocking. Every photo with the name of its folder; small pictures are not photos. */
    fun all(c: Context): List<Pair<Uri, String>> = if (!allowed(c)) emptyList() else try {
        val table = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION")
        c.contentResolver.query(table, arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME), "${MediaStore.Images.Media.WIDTH} IS NULL OR ${MediaStore.Images.Media.WIDTH} >= 800", null, null)?.use { q ->
            generateSequence { if (q.moveToNext()) ContentUris.withAppendedId(table, q.getLong(0)) to q.getString(1).orEmpty() else null }.toList()
        }.orEmpty()
    } catch (e: Exception) { emptyList() }

    /** Blocking. Any photo of this folder, or of all when it is empty; null when there are none. */
    fun next(c: Context, folder: String): Shot? {
        val some = all(c).filter { folder.isEmpty() || it.second == folder }.shuffled(Random(System.nanoTime()))
        return some.take(4).firstNotNullOfOrNull { (uri, _) -> load(c, uri)?.let { Shot(it, "") } }
    }

    private fun load(c: Context, uri: Uri): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            // Large enough to fill the screen, and no larger. Turned the right way by itself.
            val k = maxOf(1920f / info.size.width, 1080f / info.size.height).coerceAtMost(1f)
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        } else c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 }) }
    } catch (e: Exception) { null }
}

/** Shows a photo that comes closer very slowly. Upright photos stand in front of a soft copy of themselves. */
class PhotoView(c: Context, private val shot: Shot, font: Typeface) : SaverView(c, font, 1f, Mood()) {
    private val image = shot.image
    private val upright = image.width < image.height * 1.25f
    /** So small that stretching it makes it soft. */
    private val soft: Bitmap? = if (!upright) null else image.copy(Bitmap.Config.ARGB_8888, false).let { b -> Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 96, 96 * b.height / b.width, true), 14, maxOf(1, 14 * b.height / b.width), true) }
    private val foot = Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, H, 0f, 470f, intArrayOf(Color.argb(165, 0, 0, 0), Color.argb(70, 0, 0, 0), 0), null, Shader.TileMode.CLAMP) }
    private val head = Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, 110f, Color.argb(95, 0, 0, 0), 0, Shader.TileMode.CLAMP) }
    private val credit = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; fontVariationSettings = "'wght' 480"; textSize = 14f; color = Color.argb(215, 255, 255, 255); textAlign = Paint.Align.RIGHT; setShadowLayer(4f, 0f, 1f, Color.argb(170, 0, 0, 0)) }

    private fun Canvas.fill(b: Bitmap, zoom: Float, dx: Float) {
        val k = maxOf(W / b.width, H / b.height) * zoom; val w = b.width * k; val h = b.height * k
        box.set((W - w) / 2 + dx, (H - h) / 2, (W + w) / 2 + dx, (H + h) / 2); drawBitmap(b, null, box, pic)
    }

    override fun picture(canvas: Canvas, t: Float, glide: Float) {
        pic.alpha = 255
        val near = (1 - glide) / 2 // from 0 to 1
        if (soft != null) {
            canvas.fill(soft, 1.1f, 0f); canvas.drawColor(Color.argb(120, 0, 0, 0))
            val h = H * (1f + .03f * near); val w = image.width * h / image.height; box.set((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2); canvas.drawBitmap(image, null, box, pic)
        } else canvas.fill(image, 1.03f + .06f * near, glide * 9)
        if (style != ClockStyle.NONE || forecast != null) canvas.drawRect(0f, 470f, W, H, foot)
        if (style == ClockStyle.LARGE) canvas.drawColor(Color.argb(64, 0, 0, 0))
        if (shot.credit.isNotEmpty()) { canvas.drawRect(0f, 0f, W, 110f, head); canvas.drawText(shot.credit, W - 32 + shift.coerceAtMost(0f), 34f, credit) }
        largeClock(canvas, 392f)
    }
}
