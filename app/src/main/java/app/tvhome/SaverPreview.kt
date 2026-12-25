package app.tvhome

import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

/** The real screensaver on a small TV, with the kind of pictures or the clock that is about to be chosen. */
internal class SaverPreview(private val a: MainActivity) : FrameLayout(a) {
    private val main = Handler(Looper.getMainLooper())
    private val running = ArrayList<Scenery>()
    private var kind: String? = null
    private var clock = Saver.style(a)
    private var face = Saver.face(a) ?: ClockFace.now

    init {
        setBackgroundColor(android.graphics.Color.rgb(8, 9, 12))
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, a.dp(16).toFloat()) }
        clipToOutline = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        foreground = GradientDrawable().apply { cornerRadius = a.dp(16).toFloat(); setColor(0); setStroke(a.dp(1), tone(70, 255, 255, 255)) }
    }

    fun clock(s: ClockStyle) { clock = s; running.forEach { it.clock = s; it.showTime() } }

    fun face(f: ClockFace) { face = f; running.forEach { it.face = f; it.showTime() } }

    /** Somebody who runs through the list does not start every one of them. */
    fun show(new: String) {
        if (new == kind) return
        main.removeCallbacksAndMessages(null)
        val first = kind == null; kind = new
        main.postDelayed({
            lateinit var s: Scenery
            s = Scenery(a, preview = true, small = true, kind = new) { if (running.lastOrNull() === s) main.postDelayed({ if (running.lastOrNull() === s) while (running.size > 1) stop(running[0]) }, 700) }
            s.clock = clock; s.face = face; s.stage.background = null
            running += s; addView(s.stage, LayoutParams(-1, -1)); s.start()
        }, if (first) 0L else 350L)
    }

    private fun stop(s: Scenery) { running.remove(s); s.end(); removeView(s.stage) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); main.removeCallbacksAndMessages(null); running.forEach { it.end() }; running.clear(); kind = null }
}
