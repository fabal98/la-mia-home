package app.tvhome

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils

/** What is on the tile of an app. */
enum class Front {
    AUTO, ICON, ICON_NAME, NAME, OWN;

    val title get() = when (this) { AUTO -> tr("Automatic"); ICON -> tr("Icon"); ICON_NAME -> tr("Icon and name"); NAME -> tr("Name"); OWN -> tr("My picture") }
}

/** The colours to choose from. White lettering can be read on all of them but the yellow, where it turns dark by itself. */
enum class Shade(val colour: Int) {
    RED(rgb(200, 38, 48)), ORANGE(rgb(226, 96, 20)), YELLOW(rgb(228, 176, 16)), GREEN(rgb(28, 146, 78)), TURQUOISE(rgb(0, 146, 158)),
    BLUE(rgb(30, 100, 230)), VIOLET(rgb(112, 72, 220)), PINK(rgb(214, 52, 130)), GREY(rgb(92, 100, 118));

    val title get() = when (this) {
        RED -> tr("Red"); ORANGE -> tr("Orange"); YELLOW -> tr("Yellow"); GREEN -> tr("Green"); TURQUOISE -> tr("Turquoise")
        BLUE -> tr("Blue"); VIOLET -> tr("Violet"); PINK -> tr("Pink"); GREY -> tr("Grey")
    }
}
private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b

/** How somebody wants one app to look. Null: as it comes. tile, page: the pictures of one's own, see OwnPicture. */
data class Dress(val front: Front = Front.AUTO, val shade: Shade? = null, val scene: Scene? = null, val tile: String = "", val page: String = "") {
    fun text() = "${front.name},${shade?.name.orEmpty()},${scene?.name.orEmpty()}" + if (tile.isEmpty() && page.isEmpty()) "" else ",$tile,$page"
    fun with(f: Front) = copy(front = f, tile = "")
    fun with(s: Scene?) = copy(scene = s, page = "")
    /** Without the pictures that are not there, after a backup from another TV for example. */
    fun only(there: (String) -> Boolean) = (if (front == Front.OWN && !there(tile)) with(Front.AUTO) else this).let { if (it.scene == Scene.PHOTO && !there(it.page)) it.with(null) else it }

    /** The style of the background: what was chosen for this app goes before what was chosen for all of them. wall: whether there is one for it. */
    fun style(own: Scene, all: Pictures, wall: Boolean): Pictures = when (scene) {
        // An added app has no drawing. Its icon stands in its own light instead.
        null -> if (own == Scene.OWN && (all == Pictures.DRAWN || all == Pictures.SOLID)) Pictures.LOGO else all
        Scene.LIGHT -> Pictures.LIGHT
        Scene.OWN -> Pictures.LOGO
        else -> if (all == Pictures.SOLID || (all == Pictures.FILMS && wall)) all else Pictures.DRAWN
    }

    companion object {
        val NONE = Dress()
        /** In this order they are offered. */
        val SCENES = listOf(Scene.LIGHT, Scene.OWN, Scene.CINEMA, Scene.PLAY, Scene.ANIME, Scene.FOOTBALL, Scene.EQUALIZER, Scene.VINYL, Scene.PAD, Scene.STARRY, Scene.SHIELD)
        fun title(s: Scene?) = when (s) {
            null -> tr("Automatic"); Scene.LIGHT -> tr("Soft light"); Scene.OWN -> tr("Large logo"); Scene.CINEMA -> tr("Cinema"); Scene.PLAY -> "Video"; Scene.ANIME -> "Anime"; Scene.FOOTBALL -> tr("Football")
            Scene.EQUALIZER -> tr("Music"); Scene.VINYL -> tr("Record"); Scene.PAD -> tr("Games"); Scene.STARRY -> tr("Night sky"); Scene.PHOTO -> tr("My picture"); else -> "VPN"
        }
        /** What makes no sense, from a newer version for example, is left out. */
        fun of(s: String?): Dress {
            val p = s.orEmpty().split(",")
            val tile = p.getOrNull(3)?.takeIf(OwnPicture::valid).orEmpty(); val page = p.getOrNull(4)?.takeIf(OwnPicture::valid).orEmpty()
            return Dress(Front.values().firstOrNull { it.name == p[0] } ?: Front.AUTO, Shade.values().firstOrNull { it.name == p.getOrNull(1) }, (SCENES + Scene.PHOTO).firstOrNull { it.name == p.getOrNull(2) }, tile, page).only { it.isNotEmpty() }
        }
    }
}

/**
 * The icon of an app, taken apart: what it shows, and what it lies on. So it needs no square of its own on a tile or on the page.
 * ground: the plain colour below it, 0 for none. under: a ground of several colours. whole: a picture that cannot be taken apart.
 */
class Icon(val front: Bitmap, val ground: Int, val under: Bitmap?, val whole: Boolean) {
    companion object {
        /** side: how large it is drawn, in pixels. */
        fun of(d: Drawable, side: Int): Icon {
            if (d is AdaptiveIconDrawable && d.foreground != null) {
                // Of 108 parts, the 72 in the middle are what is seen.
                val full = side * 3 / 2; val at = (full - side) / 2
                fun layer(x: Drawable) = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888).also { x.mutate().apply { setBounds(0, 0, full, full); draw(Canvas(it)) } }
                val front = Bitmap.createBitmap(layer(d.foreground), at, at, side, side); val under = d.background?.let(::layer)
                val f = front.pixels(); val u = under?.let { Bitmap.createBitmap(it, at, at, side, side).pixels() }
                // Some have everything on the upper layer; then it is an ordinary icon.
                if (Cut.filled(f) < .85f) return Icon(Dark.trimmed(front), u?.let { Cut.plain(it, side, side) } ?: 0, under?.takeIf { u != null && Cut.filled(u) > .98f && Cut.plain(u, side, side) == 0 }, false)
            }
            val b = Dark.trimmed(if (side == 0) (d as android.graphics.drawable.BitmapDrawable).bitmap else Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { val old = d.copyBounds(); d.setBounds(0, 0, side, side); d.draw(Canvas(it)); d.bounds = old })
            val p = b.pixels(); val ground = Cut.plain(p, b.width, b.height)
            if (ground == 0) return Icon(b, 0, null, Cut.square(p, b.width, b.height))
            val cut = Cut.without(p, b.width, ground); val left = Cut.filled(cut)
            return if (left < .02f || left > .8f) Icon(b, ground, null, true) else Icon(Dark.trimmed(Bitmap.createBitmap(cut, b.width, b.height, Bitmap.Config.ARGB_8888)), ground, null, false)
        }
        private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    }
}

/** Work on plain pixels, without anything of Android, so that it can be tested. */
object Cut {
    private fun far(a: Int, b: Int) = maxOf(Math.abs((a shr 16 and 255) - (b shr 16 and 255)), Math.abs((a shr 8 and 255) - (b shr 8 and 255)), Math.abs((a and 255) - (b and 255)))
    private fun light(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
    private fun chroma(c: Int) = maxOf(c shr 16 and 255, c shr 8 and 255, c and 255) - minOf(c shr 16 and 255, c shr 8 and 255, c and 255)

    /** How much of it is not see-through, from 0 to 1. */
    fun filled(p: IntArray) = p.count { it ushr 24 > 128 } / maxOf(1, p.size).toFloat()

    /** Points a little inside of the four sides. The corners are left out, as they are often round. */
    private fun rim(p: IntArray, w: Int, h: Int): List<Int> = (0..8).flatMap { i ->
        val k = .22f + .56f * i / 8; val x = (w * k).toInt(); val y = (h * k).toInt(); val dx = maxOf(1, w / 20); val dy = maxOf(1, h / 20)
        listOf(p[minOf(dy, h - 1) * w + x], p[maxOf(0, h - 1 - dy) * w + x], p[y * w + minOf(dx, w - 1)], p[y * w + maxOf(0, w - 1 - dx)])
    }
    /** A picture that goes to all four sides. */
    fun square(p: IntArray, w: Int, h: Int) = rim(p, w, h).all { it ushr 24 > 200 }

    /** The one colour a picture lies on, or 0. */
    fun plain(p: IntArray, w: Int, h: Int): Int {
        val r = rim(p, w, h); if (r.any { it ushr 24 <= 200 }) return 0
        fun part(s: Int) = r.map { it shr s and 255 }.sorted()[r.size / 2]
        val mid = (255 shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0)
        return if (r.count { far(it, mid) > 22 } <= 2) mid else 0
    }

    /** Takes the ground away. Its soft edge becomes see-through: a pixel there is a mixture of the ground and of the strongest colour beside it. */
    fun without(p: IntArray, w: Int, ground: Int): IntArray {
        val h = p.size / w; val off = IntArray(p.size) { if (p[it] ushr 24 < 8) 0 else far(p[it], ground) }
        return IntArray(p.size) { i ->
            val c = p[i]; if (off[i] <= NEAR) return@IntArray 0
            val x = i % w; val y = i / w; var most = off[i]; var edge = false
            for (v in maxOf(0, y - 2)..minOf(h - 1, y + 2)) for (u in maxOf(0, x - 2)..minOf(w - 1, x + 2)) off[v * w + u].let { if (it <= NEAR) edge = true; if (it > most) most = it }
            val a = off[i] / most.toFloat()
            if (!edge || a > .97f) c else {
                fun part(s: Int) = (((c shr s and 255) - (ground shr s and 255) * (1 - a)) / a).toInt().coerceIn(0, 255)
                (((c ushr 24) * a).toInt() shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0)
            }
        }
    }
    private const val NEAR = 12

    /** True if most of it would not be seen on this colour. */
    fun lost(p: IntArray, on: Int): Boolean {
        val seen = p.filter { it ushr 24 > 128 }
        return seen.count { Math.abs(light(it) - light(on)) < 48 && far(it, on) < 90 } * 2 > seen.size
    }
    /** Black, grey and white turn into the lettering that suits the ground. Colours stay, unless nothing but them would be lost. */
    fun turned(p: IntArray, on: Int): IntArray { val to = lettering(on) and 0xFFFFFF; val grey = p.count { it ushr 24 > 128 && chroma(it) <= 70 } * 2 > p.count { it ushr 24 > 128 }
        return IntArray(p.size) { val c = p[it]; if (c ushr 24 == 0 || (grey && chroma(c) > 70)) c else (c and (255 shl 24)) or to } }
    fun lettering(on: Int) = if (light(on) > 158) Dark.FACE else rgb(244, 245, 248)
    /** The colour that was wanted for lettering if it can be read on this ground, else white or nearly black. */
    fun readable(wanted: Int, on: Int) = if (Math.abs(light(wanted) - light(on)) >= 45) wanted else lettering(on)
}

/** Draws the front of a tile from the icon or the name of an app. All of it in one picture, so that it looks the same wherever the app is shown. */
class TileFront(private val typeface: (Int) -> Typeface) {
    /** colour: what the tile is made of where the picture does not reach. */
    class Made(val picture: Bitmap, val colour: Int)

    private fun tile(draw: Canvas.() -> Unit) = Bitmap.createBitmap((W * K).toInt(), (H * K).toInt(), Bitmap.Config.ARGB_8888).also { Canvas(it).apply { scale(K, K); draw() } }
    private val fine = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private fun Canvas.fit(b: Bitmap, x: Float, y: Float, w: Float, h: Float) { val k = minOf(w / b.width, h / b.height); drawBitmap(b, null, RectF(x - b.width * k / 2, y - b.height * k / 2, x + b.width * k / 2, y + b.height * k / 2), fine) }
    private fun Canvas.rounded(b: Bitmap, x: Float, y: Float, side: Float) {
        val k = side / maxOf(b.width, b.height); val r = RectF(x - b.width * k / 2, y - b.height * k / 2, x + b.width * k / 2, y + b.height * k / 2)
        drawRoundRect(r, side * .2f, side * .2f, Paint(fine).apply { shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(k, k); postTranslate(r.left, r.top) }) } })
    }

    /** The ground of the icon goes over the whole tile. wanted: a colour that was chosen, else 0. usual: for icons that lie on nothing. */
    fun icon(i: Icon, wanted: Int, usual: Int, dark: Boolean): Made {
        val ground = ground(i, wanted, usual, dark)
        return Made(tile {
            drawColor(ground)
            if (wanted == 0) (i.under ?: i.front.takeIf { i.whole && i.ground == 0 })?.let { u ->
                // A picture that cannot be taken apart lies on itself, large and out of focus.
                val soft = if (i.under == null) Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(u, 6, 6, true), 60, 60, true) else u
                val cut = soft.height * H / W; drawBitmap(soft, Rect(0, ((soft.height - cut) / 2).toInt(), soft.width, ((soft.height + cut) / 2).toInt()), RectF(0f, 0f, W, H), fine)
                if (i.under == null) drawColor(Color.argb(70, 10, 11, 15))
            }
            if (i.whole) rounded(i.front, W / 2, H / 2, if (i.ground != 0 && wanted == 0) H else 66f) else fit(if (i.under != null && wanted == 0) i.front else seen(i.front, ground), W / 2, H / 2, 124f, 60f)
        }, ground)
    }

    /** A picture of one's own. A wide one fills the tile; a logo or something square is treated like an icon. */
    fun own(b: Bitmap, wanted: Int, usual: Int, dark: Boolean): Made {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        if (b.width < b.height * 1.3f || Cut.filled(p) < .97f) return Icon.of(android.graphics.drawable.BitmapDrawable(null as android.content.res.Resources?, b), 0).let { icon(it, wanted, usual, dark) }
        return Made(tile { val k = maxOf(W / b.width, H / b.height); drawBitmap(b, null, RectF((W - b.width * k) / 2, (H - b.height * k) / 2, (W + b.width * k) / 2, (H + b.height * k) / 2), fine) }, usual)
    }

    fun iconAndName(i: Icon, name: String, wanted: Int, usual: Int, dark: Boolean): Made {
        val ground = ground(i, wanted, usual, dark)
        return Made(tile {
            drawColor(ground)
            val t = words(name, 98, listOf(20f, 18f, 16f), Cut.lettering(ground), Layout.Alignment.ALIGN_NORMAL); val wide = (0 until t.lineCount).maxOf { t.getLineWidth(it) }
            val x = (W - 42 - 11 - wide) / 2
            if (i.whole) rounded(i.front, x + 21, H / 2, 42f) else fit(seen(i.front, ground), x + 21, H / 2, 42f, 42f)
            translate(x + 53, (H - t.height) / 2); t.draw(this)
        }, ground)
    }

    fun name(name: String, ink: Int, ground: Int) = Made(tile {
        drawColor(ground); val t = words(name, 148, listOf(28f, 25f, 22f, 20f), Cut.readable(ink, ground), Layout.Alignment.ALIGN_CENTER)
        translate((W - 148) / 2, (H - t.height) / 2); t.draw(this)
    }, ground)

    private fun ground(i: Icon, wanted: Int, usual: Int, dark: Boolean) = when {
        wanted != 0 -> wanted
        i.ground == 0 -> usual
        dark && !i.whole && (Dark.white(i.ground) || Dark.black(i.ground)) -> Dark.FACE
        else -> i.ground
    }

    /** One line in the largest size that fits, else two in the smallest. */
    private fun words(s: String, wide: Int, sizes: List<Float>, ink: Int, side: Layout.Alignment): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(700); color = ink; letterSpacing = -.02f }
        p.textSize = sizes.firstOrNull { p.textSize = Look.size(it); p.measureText(s) <= wide }?.let { Look.size(it) } ?: Look.size(sizes.last())
        return StaticLayout.Builder.obtain(s, 0, s.length, p, wide).setAlignment(side).setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, .95f).build()
    }

    companion object {
        const val W = 176f; const val H = 99f
        /** Pixels for each unit: sharp on a Full HD page, also on the larger tile that is selected. */
        private const val K = 2.25f

        /** The front of an icon as it can be seen on this colour. */
        fun seen(b: Bitmap, on: Int): Bitmap {
            val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
            return if (Cut.lost(p, on)) Bitmap.createBitmap(Cut.turned(p, on), b.width, b.height, Bitmap.Config.ARGB_8888) else b
        }
    }
}
