package app.tvhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

/** How the time is shown. The home screen and the screensaver each have their own. */
enum class ClockFace {
    THIN, BOLD, COLOUR, STACKED, DIAL, SMALL;

    val title get() = when (this) { THIN -> tr("Thin"); BOLD -> tr("Bold"); COLOUR -> tr("In the app's colour"); STACKED -> tr("Stacked"); DIAL -> tr("Dial"); SMALL -> tr("Small") }
    val about get() = when (this) {
        THIN -> tr("Fine and quiet."); BOLD -> tr("The easiest to read from far away."); COLOUR -> tr("The colour changes with the app.")
        STACKED -> tr("The hours stand above the minutes."); DIAL -> tr("Like a clock on the wall."); SMALL -> tr("Leaves more room for the picture.")
    }
    /** On the screensaver there is no app to take a colour from. */
    val saverTitle get() = if (this == COLOUR) tr("In the colour of the day") else title
    val saverAbout get() = if (this == COLOUR) tr("Gold in the morning, then blue, orange in the evening and violet at night.") else about
    /** Not written in one line. */
    val drawn get() = this == STACKED || this == DIAL
    /** usual: the weight of the thin lettering at that size. */
    fun weight(usual: Int) = when (this) { BOLD -> 700; COLOUR -> 600; else -> usual }

    companion object {
        /** The one of the home screen. */
        @Volatile var now = THIN
        fun of(stored: String?) = values().firstOrNull { it.name == stored } ?: THIN
        fun load(c: Context) { now = of(c.getSharedPreferences("home", Context.MODE_PRIVATE).getString("clock_face", null)) }
        fun choose(c: Context, f: ClockFace) { now = f; c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("clock_face", f.name).apply() }

        /** The colour of an app, light enough for lettering on a dark page, or dark enough for a bright one. Greys become plain lettering. */
        fun tint(accent: Int): Int {
            val hsv = FloatArray(3); Color.colorToHSV(accent, hsv)
            if (hsv[1] < .12f || hsv[2] < .08f) return INK
            if (Look.light) hsv[2] = minOf(hsv[2], .62f) else { hsv[1] = minOf(hsv[1], .6f); hsv[2] = 1f }
            return Color.HSVToColor(hsv)
        }
        /** For the screensaver, where there is no app: gold in the morning, then blue, orange in the evening and violet at night. */
        fun ofDay(hour: Int) = when (hour) { in 5..9 -> Color.rgb(255, 214, 130); in 10..16 -> Color.rgb(150, 208, 255); in 17..20 -> Color.rgb(255, 178, 122); else -> Color.rgb(192, 176, 255) }
        fun minutes(at: Date) = Calendar.getInstance().apply { time = at }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        /** The small clock has a short date. */
        fun day(face: ClockFace, at: Date): String = SimpleDateFormat(Lang.date(if (face == SMALL) "EEE d MMM" else if (Look.large) "EEE d MMMM" else "EEEE d MMMM"), Lang.locale).format(at)
    }
}

/** Draws the clocks. font: the lettering in a weight. */
class ClockArt(private val font: (Int) -> Typeface) {
    val pen = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun size(f: ClockFace) = if (f == ClockFace.SMALL) 34f else 62f
    private fun ready(f: ClockFace, u: Float) = pen.apply { style = Paint.Style.FILL; textAlign = Paint.Align.LEFT; textSize = size(f) * u; typeface = font(if (f == ClockFace.SMALL) 300 else f.weight(200)); letterSpacing = if (f == ClockFace.BOLD || f == ClockFace.COLOUR) -.03f else -.02f }

    /** Width and height on the home screen. u: how many points make one unit of a page that is 960 wide. */
    fun width(f: ClockFace, at: Date, u: Float): Float = when (f) {
        ClockFace.DIAL -> DIAL * u
        ClockFace.STACKED -> Clock.big(at).split(":").let { (h, m) -> stackedWidth(h, m, Clock.half(at), HIGH * u) }
        else -> { ready(f, u); val a = pen.measureText(Clock.big(at)); val half = Clock.half(at); if (half == null) a else { pen.textSize *= .32f; a + pen.measureText(" $half") } }
    }
    fun height(f: ClockFace, u: Float): Float = when (f) { ClockFace.DIAL -> (TOP + DIAL + 8) * u; ClockFace.STACKED -> (TOP + HIGH + 14) * u; else -> ready(f, u).let { it.descent() - it.ascent() } }

    /** right and top: the corner of the space it takes on the home screen. */
    fun draw(c: Canvas, f: ClockFace, at: Date, right: Float, top: Float, u: Float, colour: Int) {
        pen.color = colour
        when (f) {
            ClockFace.DIAL -> dial(c, ClockFace.minutes(at), right - DIAL * u / 2, top + (TOP + DIAL / 2) * u, DIAL * u / 2, Artwork.alpha(Artwork.base, 130))
            ClockFace.STACKED -> Clock.big(at).split(":").let { (h, m) -> stacked(c, h, m, Clock.half(at), right, top + (TOP + HIGH) * u, HIGH * u, Paint.Align.RIGHT) }
            else -> {
                val x = right - width(f, at, u); ready(f, u); val y = top - pen.ascent(); val text = Clock.big(at)
                c.drawText(text, x, y, pen); Clock.half(at)?.let { val w = pen.measureText(text); pen.textSize *= .32f; c.drawText(" $it", x + w, y, pen) }
            }
        }
    }

    private fun stackedPen(high: Float, weight: Int) = pen.apply { style = Paint.Style.FILL; textSize = high / 1.5f; letterSpacing = -.03f; typeface = font(weight) }
    fun stackedWidth(h: String, m: String, half: String?, high: Float): Float {
        val a = stackedPen(high, 700).measureText(h); val b = stackedPen(high, 220).measureText(m)
        return maxOf(a, b + if (half == null) 0f else { pen.textSize *= .3f; pen.measureText("$half ") })
    }
    /** high: from the top of the hours to the foot of the minutes. */
    fun stacked(c: Canvas, h: String, m: String, half: String?, x: Float, foot: Float, high: Float, side: Paint.Align) {
        stackedPen(high, 700).textAlign = side; c.drawText(h, x, foot - high / 1.5f * .8f, pen)
        stackedPen(high, 220); c.drawText(m, x, foot, pen)
        if (half != null) { val w = pen.measureText(m); pen.textSize *= .3f; c.drawText("$half ", x - w, foot, pen) }
        pen.textAlign = Paint.Align.LEFT
    }

    fun dial(c: Canvas, minutes: Int, x: Float, y: Float, r: Float, ground: Int = 0) {
        val ink = pen.color; val a = Color.alpha(ink); pen.style = Paint.Style.FILL
        // ground: calms the picture behind the hands.
        if (ground != 0) { pen.color = ground; c.drawCircle(x, y, r * .97f, pen); pen.color = ink }
        pen.alpha = a * 20 / 255; c.drawCircle(x, y, r * .97f, pen)
        pen.style = Paint.Style.STROKE; pen.strokeCap = Paint.Cap.ROUND
        pen.alpha = a * 105 / 255; pen.strokeWidth = r * .024f; c.drawCircle(x, y, r * .97f, pen)
        fun ray(turn: Float, from: Float, to: Float, wide: Float) { val w = Math.toRadians(turn.toDouble()); val dx = sin(w).toFloat() * r; val dy = -cos(w).toFloat() * r; pen.strokeWidth = r * wide; c.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, pen) }
        pen.alpha = a * 215 / 255; for (i in 0 until 12) ray(i * 30f, if (i % 3 == 0) .74f else .8f, .85f, if (i % 3 == 0) .04f else .026f)
        pen.color = ink; ray(minutes % 720 / 2f, 0f, .48f, .092f); ray(minutes % 60 * 6f, 0f, .73f, .056f)
        pen.style = Paint.Style.FILL; c.drawCircle(x, y, r * .065f, pen)
    }

    private companion object {
        /** Where the figures of one line begin below the top of their line, so that all styles stand equally high. */
        const val TOP = 18f; const val DIAL = 98f; const val HIGH = 102f
    }
}

/** The clock at the top right of the home screen. */
internal class ClockView(a: MainActivity) : View(a) {
    private val art = ClockArt(a::outfit)
    private val u = resources.displayMetrics.density
    private var at = Date()
    /** The colour of the app that is selected. */
    var accent = Color.WHITE
        set(v) { if (field != v) { field = v; if (ClockFace.now == ClockFace.COLOUR) invalidate() } }

    fun show(now: Date) { at = now; requestLayout(); invalidate() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(kotlin.math.ceil(art.width(ClockFace.now, at, u)).toInt(), kotlin.math.ceil(art.height(ClockFace.now, u)).toInt())
    override fun onDraw(c: Canvas) = art.draw(c, ClockFace.now, at, width.toFloat(), 0f, u, if (ClockFace.now == ClockFace.COLOUR) ClockFace.tint(accent) else INK)
}
