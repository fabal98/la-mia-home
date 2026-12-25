package app.tvhome

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.tv.TvContract
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

/** Something started in an app, as that app shares it with home screens. */
data class Program(
    val pkg: String, val title: String, val season: String? = null, val episode: String? = null,
    val type: Int = 0, val position: Long = 0, val duration: Long = 0, val poster: String? = null, val intent: String? = null, val seen: Long = 0,
) {
    val progress get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    /** "Netflix", "S1 E3", "24 min rimasti" */
    fun detail(app: String): List<String> {
        val part = listOfNotNull(season?.let { "S$it" }, episode?.let { "E$it" }).joinToString(" ").ifEmpty { null }
        val left = when {
            type == 1 -> tr("Next episode")
            type == 2 -> tr("New episode")
            type == 3 -> tr("In your list")
            duration > position && position > 0 -> tr("%s min left", maxOf(1, (duration - position) / 60_000))
            else -> null
        }
        return listOfNotNull(app.ifEmpty { null }, part, left)
    }
}

object WatchNext {
    const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    val URI: Uri get() = TvContract.WatchNextPrograms.CONTENT_URI

    fun allowed(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Blocking. Empty when nothing is shared or the permission is missing. */
    fun read(c: Context, gone: Set<String> = emptySet()): List<Program> = if (!allowed(c)) emptyList() else try {
        c.contentResolver.query(URI, null, null, null, null)?.use { q ->
            generateSequence { if (q.moveToNext()) q else null }.filter { it.long("browsable") != 0L }.mapNotNull(::program).toList()
        }.orEmpty().filterNot { hidden(it, gone) }.sortedByDescending { it.seen }.take(12)
    } catch (e: Exception) { emptyList() }

    private fun key(p: Program) = "${p.pkg}|${p.title}|"
    /** Taken out of the row, and not watched any further since then. */
    fun hidden(p: Program, gone: Set<String>) = gone.any { it.startsWith(key(p)) && (it.substringAfterLast('|').toLongOrNull() ?: 0) >= p.seen }
    fun hide(gone: Set<String>, p: Program, yes: Boolean): Set<String> = gone.filterNot { it.startsWith(key(p)) }.takeLast(60).toSet() + if (yes) setOf(key(p) + p.seen) else emptySet()

    private fun Cursor.str(name: String) = getColumnIndex(name).let { if (it < 0) null else getString(it) }?.ifBlank { null }
    private fun Cursor.long(name: String) = getColumnIndex(name).let { if (it < 0) 0L else getLong(it) }

    private fun program(q: Cursor): Program? {
        val title = q.str("title") ?: q.str("episode_title") ?: return null
        return Program(q.str("package_name") ?: return null, title, q.str("season_display_number"), q.str("episode_display_number"),
            q.long("watch_next_type").toInt(), q.long("last_playback_position_millis"), q.long("duration_millis"),
            q.str("poster_art_uri") ?: q.str("thumbnail_uri"), q.str("intent_uri"), q.long("last_engagement_time_utc_millis"))
    }

    /** The link comes from another app: open it without lending it any of our rights. */
    fun intent(p: Program): Intent? = try {
        p.intent?.let { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }?.apply {
            selector = null
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    } catch (e: Exception) { null }

    /** Blocking. The poster, scaled down to about the size of a tile (or to another width). Kept only in the memory for graphics, not twice, unless it is to be drawn on. */
    fun poster(c: Context, address: String, width: Int = 420, toDraw: Boolean = false, keep: Boolean = true): Bitmap? = try {
        val uri = Uri.parse(address)
        val data = when (uri.scheme) {
            "https" -> if (keep) save(c, address) else fetch(address)
            "content", "android.resource" -> c.contentResolver.openInputStream(uri)?.use { it.limited() }
            else -> null
        }
        data?.let {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(it, 0, it.size, o)
            var s = 1; while (o.outWidth / (s * 2) >= width) s *= 2
            BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = s; if (!toDraw) inPreferredConfig = Bitmap.Config.HARDWARE })
        }
    } catch (e: Exception) { null }

    internal fun fetch(address: String): ByteArray? = (URL(address).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000
        try { inputStream.use { it.limited() } } finally { disconnect() }
    }

    /** Blocking. The picture from the TV's own storage, or from the internet and then kept there. The oldest go when there are many. */
    fun save(c: Context, address: String): ByteArray? = try {
        val folder = java.io.File(c.cacheDir, "pictures").apply { mkdirs() }
        val file = java.io.File(folder, java.security.MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).take(16).joinToString("") { "%02x".format(it) })
        if (file.length() > 0) { file.setLastModified(System.currentTimeMillis()); file.readBytes() }
        else fetch(address)?.also { data ->
            // Written under another name first, so that a half-written picture is never read.
            val part = java.io.File.createTempFile("part", null, folder); part.writeBytes(data); part.renameTo(file)
            folder.listFiles()?.takeIf { it.size > KEEP }?.sortedBy { it.lastModified() }?.take(KEEP / 4)?.forEach { it.delete() }
        }
    } catch (e: Exception) { null }

    /** How many pictures are kept: about 25 MB. */
    private const val KEEP = 160

    private fun java.io.InputStream.limited(max: Int = 8_000_000): ByteArray? {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(16_384)
        while (true) { val n = read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n); if (out.size() > max) return null }
    }

    /** For the emulator, whose apps share nothing: the open films of the Blender Foundation, which are on YouTube. */
    val DEMO = listOf(
        Program("com.google.android.youtube.tv", "Sintel", position = 6 * 60_000, duration = 15 * 60_000),
        Program("com.google.android.youtube.tv", "Big Buck Bunny", position = 8 * 60_000, duration = 10 * 60_000),
        Program("com.google.android.youtube.tv", "Sprite Fright", type = 3),
        Program("com.google.android.youtube.tv", "Tears of Steel", position = 3 * 60_000, duration = 12 * 60_000),
        Program("com.google.android.youtube.tv", "Cosmos Laundromat", type = 3),
    )
}
