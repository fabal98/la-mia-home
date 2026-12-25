package app.tvhome

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color

/** Turns logos made for a white background into ones for a dark background. */
object Dark {
    const val FACE = (255 shl 24) or (24 shl 16) or (26 shl 8) or 33

    private fun red(c: Int) = c shr 16 and 255
    private fun green(c: Int) = c shr 8 and 255
    private fun blue(c: Int) = c and 255
    private fun chroma(c: Int) = maxOf(red(c), green(c), blue(c)) - minOf(red(c), green(c), blue(c))
    private fun light(c: Int) = (red(c) * 299 + green(c) * 587 + blue(c) * 114) / 1000

    /** A tile that counts as white. */
    fun white(c: Int) = light(c) > 225 && chroma(c) < 24

    /** A tile that is black already (Spotify): it gets the same dark as the others. */
    fun black(c: Int) = light(c) < 40 && chroma(c) < 24

    /** A see-through logo: black and grey lettering becomes white, colours and white parts stay. */
    fun lettering(c: Int): Int = if (Color.alpha(c) == 0 || chroma(c) > 70 || light(c) > 140) c else Color.argb(Color.alpha(c), 244, 245, 248)

    /** The other way round: white lettering becomes dark on a bright page. */
    fun ink(c: Int): Int = if (c ushr 24 == 0 || chroma(c) > 40 || light(c) < 190) c else (c and (255 shl 24)) or (FACE and 0xFFFFFF)

    /** A finished picture on white: white becomes the dark face and grey lettering light, colours stay. */
    fun onWhite(c: Int): Int {
        val keep = ((chroma(c) - 30) / 70f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val l = ((light(c) - 40) / 198f).coerceIn(0f, 1f) // off-white counts as white, so that all tiles end up equally dark
        fun part(own: Int, dark: Int) = ((dark + (245 - dark) * (1 - l)) * (1 - keep) + own * keep).toInt()
        return (c and (255 shl 24)) or (part(red(c), red(FACE)) shl 16) or (part(green(c), green(FACE)) shl 8) or part(blue(c), blue(FACE))
    }

    /** Logos are mostly plain areas: a colour that comes again right after itself is not worked out twice. */
    private inline fun each(p: IntArray, by: (Int) -> Int, put: (Int, Int) -> Unit) {
        if (p.isEmpty()) return
        var last = p[0]; var made = by(last)
        for (i in p.indices) { if (p[i] != last) { last = p[i]; made = by(last) }; put(i, made) }
    }

    fun recolour(b: Bitmap, by: (Int) -> Int): Bitmap {
        val p = IntArray(b.width * b.height)
        b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        each(p, by) { i, c -> p[i] = c }
        return Bitmap.createBitmap(p, b.width, b.height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Darkens a finished picture on white, but white that lies inside a colour (YouTube's triangle) stays white.
     * Runs while the home screen is being built, so it works with plain arrays only: no objects for single pixels.
     */
    fun onWhite(p: IntArray, w: Int, h: Int): IntArray {
        val whites = BooleanArray(p.size); each(p, { if (white(it)) 1 else 0 }) { i, c -> whites[i] = c == 1 }
        val seen = BooleanArray(p.size); val stay = BooleanArray(p.size)
        val area = IntArray(p.size) // the white patch being walked through; each pixel enters once
        for (start in p.indices) if (whites[start] && !seen[start]) {
            var size = 1; var edge = false; var coloured = 0; var grey = 0; var n = 0
            seen[start] = true; area[0] = start
            while (n < size) {
                val i = area[n++]; val x = i % w; val y = i / w
                for (side in 0..3) {
                    val dx = if (side == 0) -1 else if (side == 1) 1 else 0; val dy = if (side == 2) -1 else if (side == 3) 1 else 0
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || nx >= w || ny < 0 || ny >= h) { edge = true; continue }
                    val j = ny * w + nx
                    if (whites[j]) { if (!seen[j]) { seen[j] = true; area[size++] = j } } else {
                        // Look past the soft edge at what really surrounds it.
                        val far = p[(y + dy * 4).coerceIn(0, h - 1) * w + (x + dx * 4).coerceIn(0, w - 1)]
                        if (chroma(far) > 90) coloured++ else grey++
                    }
                }
            }
            if (!edge && coloured > grey) for (k in 0 until size) { val cx = area[k] % w; val cy = area[k] / w
                for (y in maxOf(0, cy - 3)..minOf(h - 1, cy + 3)) for (x in maxOf(0, cx - 3)..minOf(w - 1, cx + 3)) stay[y * w + x] = true
            }
        }
        val out = IntArray(p.size)
        each(p, { onWhite(it) }) { i, c -> out[i] = if (stay[i]) p[i] else c }
        return out
    }

    fun onWhite(b: Bitmap): Bitmap {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        return Bitmap.createBitmap(onWhite(p, b.width, b.height), b.width, b.height, Bitmap.Config.ARGB_8888)
    }

    /** Without the empty margin that many icons have. */
    fun trimmed(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height; val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h)
        var l = w; var t = h; var r = -1; var u = -1
        for (y in 0 until h) for (x in 0 until w) if (p[y * w + x] ushr 24 > 40) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > u) u = y }
        return if (r < l) b else Bitmap.createBitmap(b, l, t, r - l + 1, u - t + 1)
    }

    /** True if the picture's four corners are white. */
    fun hasWhiteEdge(b: Bitmap) = listOf(3 to 3, b.width - 4 to 3, 3 to b.height - 4, b.width - 4 to b.height - 4).all { (x, y) -> b.getPixel(x, y).let { Color.alpha(it) > 250 && white(it) } }

    fun picture(d: android.graphics.drawable.Drawable): Bitmap {
        val w = d.intrinsicWidth.coerceIn(8, 640); val h = d.intrinsicHeight.coerceIn(8, 360)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, w, h); d.draw(Canvas(it)) }
    }
}
