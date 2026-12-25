package app.tvhome

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Flags, drawn instead of loaded, so that they are sharp in every size. */
object Flags {
    private const val W = 0xFFFFFF; private const val K = 0x1A1A1A
    /** Stripes from the left to the right. */
    private val UPRIGHT = mapOf("IT" to listOf(0x008C45, 0xF4F5F0, 0xCD212A), "FR" to listOf(0x0055A4, W, 0xEF4135), "BE" to listOf(K, 0xFDDA24, 0xEF3340), "IE" to listOf(0x169B62, W, 0xFF883E), "RO" to listOf(0x002B7F, 0xFCD116, 0xCE1126))
    /** Stripes from the top to the bottom. */
    private val LYING = mapOf("DE" to listOf(K, 0xDD0000, 0xFFCE00), "NL" to listOf(0xAE1C28, W, 0x21468B), "AT" to listOf(0xC8102E, W, 0xC8102E), "PL" to listOf(W, 0xDC143C), "UA" to listOf(0x0057B7, 0xFFD700), "HU" to listOf(0xCE2939, W, 0x477050),
        "EE" to listOf(0x0072CE, K, W), "LT" to listOf(0xFDB913, 0x006A44, 0xC1272D), "BG" to listOf(W, 0x00966E, 0xD62612), "LV" to listOf(0x9E3039, 0x9E3039, W, 0x9E3039, 0x9E3039))
    /** Ground, cross, and a second cross inside the first. */
    private val NORDIC = mapOf("SE" to listOf(0x006AA7, 0xFECC02), "DK" to listOf(0xC8102E, W), "FI" to listOf(W, 0x002F6C), "NO" to listOf(0xBA0C2F, W, 0x00205B), "IS" to listOf(0x02529C, W, 0xDC1E35))
    /** In the order of the wall: neighbours should not look alike. */
    val ALL = listOf("IT", "SE", "JP", "FR", "GB", "PL", "CH", "DE", "NO", "GR", "UA", "IE", "DK", "NL", "CZ", "BE", "FI", "HU", "EE", "IS", "AT", "LT", "RO", "BG", "LV")

    private fun ink(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK or c }
    private fun way(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }

    fun known(code: String) = code in UPRIGHT || code in LYING || code in NORDIC || code in listOf("CH", "JP", "GR", "GB", "CZ")

    /** Fills r with the flag. */
    fun draw(c: Canvas, code: String, r: RectF) {
        val w = r.width(); val h = r.height(); c.save(); c.clipRect(r); c.translate(r.left, r.top)
        fun box(x: Float, y: Float, x2: Float, y2: Float, col: Int) = c.drawRect(x, y, x2, y2, ink(col))
        UPRIGHT[code]?.let { l -> l.forEachIndexed { i, col -> box(w * i / l.size, 0f, w, h, col) } }
        LYING[code]?.let { l -> l.forEachIndexed { i, col -> box(0f, h * i / l.size, w, h, col) } }
        NORDIC[code]?.let { l ->
            box(0f, 0f, w, h, l[0])
            for (i in 1 until l.size) { val t = h * (if (l.size == 2) .1f else if (i == 1) .125f else .0625f); box(w * .37f - t, 0f, w * .37f + t, h, l[i]); box(0f, h / 2 - t, w, h / 2 + t, l[i]) }
        }
        when (code) {
            "CH" -> { box(0f, 0f, w, h, 0xDA291C); val a = h * .3f; val t = h * .094f; box(w / 2 - a, h / 2 - t, w / 2 + a, h / 2 + t, W); box(w / 2 - t, h / 2 - a, w / 2 + t, h / 2 + a, W) }
            "JP" -> { box(0f, 0f, w, h, W); c.drawCircle(w / 2, h / 2, h * .3f, ink(0xBC002D)) }
            "CZ" -> { box(0f, 0f, w, h / 2, W); box(0f, h / 2, w, h, 0xD7141A); c.drawPath(way(0f, 0f, w / 2, h / 2, 0f, h), ink(0x11457E)) }
            "GR" -> { val s = h / 9; for (i in 0..8) box(0f, s * i, w, h, if (i % 2 == 0) 0x0D5EAF else W); box(0f, 0f, s * 5, s * 5, 0x0D5EAF); box(s * 2, 0f, s * 3, s * 5, W); box(0f, s * 2, s * 5, s * 3, W) }
            "GB" -> {
                box(0f, 0f, w, h, 0x012169)
                fun beam(from: Pair<Float, Float>, to: Pair<Float, Float>, t: Float, col: Int) = c.drawLine(from.first, from.second, to.first, to.second, ink(col).apply { strokeWidth = t })
                beam(0f to 0f, w to h, h * .2f, W); beam(0f to h, w to 0f, h * .2f, W)
                // The red beams lie beside the middle of the white ones, turned round at the centre.
                val l = Math.hypot(w.toDouble(), h.toDouble()).toFloat(); val dx = h / l * h * .033f; val dy = w / l * h * .033f; val m = w / 2 to h / 2
                fun red(x: Float, y: Float, sx: Float, sy: Float) = beam(x + sx * dx to y + sy * dy, m.first + sx * dx to m.second + sy * dy, h * .067f, 0xC8102E)
                red(0f, 0f, -1f, 1f); red(w, h, 1f, -1f); red(w, 0f, -1f, -1f); red(0f, h, 1f, 1f)
                box(w / 2 - h * .167f, 0f, w / 2 + h * .167f, h, W); box(0f, h / 2 - h * .167f, w, h / 2 + h * .167f, W)
                box(w / 2 - h * .1f, 0f, w / 2 + h * .1f, h, 0xC8102E); box(0f, h / 2 - h * .1f, w, h / 2 + h * .1f, 0xC8102E)
            }
        }
        c.restore()
    }
}
