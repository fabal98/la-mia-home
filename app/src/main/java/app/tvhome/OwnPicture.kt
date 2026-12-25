package app.tvhome

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

/**
 * Pictures of one's own for the tile and the background of an app. The app keeps a copy of each that is chosen,
 * so that a USB stick can be taken out again. They stay on the TV.
 */
object OwnPicture {
    class Found(val uri: Uri, val name: String, val folder: String, private val changed: Long) {
        /** The name of the copy. The same picture has the same one; a picture that was changed gets another. */
        fun id(page: Boolean) = (if (page) "p" else "t") + "${ContentUris.parseId(uri)}x$changed"
    }

    private fun folder(c: Context) = File(c.filesDir, "pictures")
    private fun file(c: Context, id: String) = File(folder(c), id)
    fun valid(id: String?) = id != null && Regex("[pt][0-9]{1,20}x[0-9]{1,20}").matches(id)
    fun there(c: Context, id: String) = valid(id) && file(c, id).length() > 0

    /** Blocking. The newest first. Very small ones are left out: they could not be made to look good. */
    fun all(c: Context): List<Found> = if (!OwnPhotos.allowed(c)) emptyList() else try {
        val m = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION") val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.BUCKET_DISPLAY_NAME, MediaStore.Images.Media.DATE_MODIFIED)
        c.contentResolver.query(m, columns, "${MediaStore.Images.Media.WIDTH} IS NULL OR ${MediaStore.Images.Media.WIDTH} >= 96", null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { q ->
            generateSequence { if (q.moveToNext()) Found(ContentUris.withAppendedId(m, q.getLong(0)), q.getString(1).orEmpty(), q.getString(2).orEmpty(), q.getLong(3)) else null }.toList()
        }.orEmpty()
    } catch (e: Exception) { emptyList() }

    /** Blocking. Copies a picture, no larger than it is needed. Null when it cannot be read. */
    fun keep(c: Context, f: Found, page: Boolean): String? = try {
        val id = f.id(page)
        if (there(c, id)) id else {
            val b = load(c, f.uri, if (page) 1920 else 640, if (page) 1080 else 360)
            folder(c).mkdirs(); val part = File(folder(c), "$id.part")
            part.outputStream().use { b.compress(if (b.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }
            if (part.renameTo(file(c, id))) id else null
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }

    /** Large enough to fill w by h, and no larger. */
    private fun scale(width: Int, height: Int, w: Int, h: Int) = maxOf(w / width.toFloat(), h / height.toFloat()).coerceAtMost(1f)
    private fun load(c: Context, uri: Uri, w: Int, h: Int): Bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
        val k = scale(info.size.width, info.size.height, w, h); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    } else {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }; c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, size) }
        val k = scale(size.outWidth, size.outHeight, w, h)
        c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = maxOf(1, (1 / k).toInt()) }) }!!
    }

    fun read(c: Context, id: String): Bitmap? = if (!there(c, id)) null else try { BitmapFactory.decodeFile(file(c, id).path) } catch (e: OutOfMemoryError) { null }

    // For the backup. A broadcast carries only so much, so a picture goes in parts.
    const val PART = 150_000
    fun names(c: Context) = folder(c).list().orEmpty().filter(::valid).sorted()
    /** Empty after the last part. */
    fun part(c: Context, id: String, n: Int): ByteArray = if (!there(c, id) || n < 0) ByteArray(0) else file(c, id).inputStream().use { s ->
        val from = n.toLong() * PART; if (from >= file(c, id).length()) return ByteArray(0)
        s.skip(from); val b = ByteArray(PART); var at = 0; while (at < PART) { val r = s.read(b, at, PART - at); if (r < 0) break; at += r }
        b.copyOf(at)
    }
    /** The first part begins the file anew, and only a whole picture gets its name. */
    fun put(c: Context, id: String, first: Boolean, last: Boolean, bytes: ByteArray): Boolean {
        if (!valid(id)) return false
        folder(c).mkdirs(); val part = File(folder(c), "$id.back"); if (first) part.delete()
        if (part.length() + bytes.size > 20_000_000) return false
        part.appendBytes(bytes)
        if (!last) return true
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(part.path, size)
        return if (size.outWidth > 0) part.renameTo(file(c, id)) else { part.delete(); false }
    }

    /** Deletes the copies that no app wears any more. */
    fun tidy(c: Context, used: Set<String>) { folder(c).listFiles()?.forEach { if (it.name !in used) it.delete() } }
}
