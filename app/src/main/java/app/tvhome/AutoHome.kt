package app.tvhome

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Opens this home screen whenever Google TV's own one appears: after the Home button and after switching on.
 * Android gives Google's home screen precedence, and switching that off would take remote buttons with it,
 * so it stays as it is. The service hears of nothing but Google TV's windows (res/xml/auto_home.xml)
 * and has to be allowed on the TV.
 */
class AutoHome : AccessibilityService() {
    private val brake = Brake()
    private val main = Handler(Looper.getMainLooper())
    private val later = Runnable { if (!guest && !here && googleHome) open() }
    /** Whether the last window of Google TV was its home screen, and not a panel of its own that somebody wants to see. */
    private var googleHome = false

    /**
     * Android says when Home was pressed, also when Google TV is already open and no window changes. It only tells: the key itself
     * goes its usual way, so nothing here can hold it up.
     */
    private val homeKey = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.getStringExtra("reason") != "homekey") return
            if (guest) { guest = false; open() }
            if (!here) { val before = arrivals; main.postDelayed({ if (arrivals == before) Report.seldom("Home was pressed, but this home screen did not come within 5 s") }, 5_000) }
            // Pressed again while this app was still opening, Google TV stays in front without a new window: look once more.
            main.removeCallbacks(later); main.postDelayed(later, 1_000)
        }
    }
    private var listening = false

    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag") // there is no such flag before Android 13
    override fun onServiceConnected() {
        running = this; Report.note("The service for the Home button is on")
        if (!listening) {
            @Suppress("DEPRECATION") val closed = IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            // Comes from the system only: since Android 12 no app may send it.
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(homeKey, closed, RECEIVER_NOT_EXPORTED) else registerReceiver(homeKey, closed)
            listening = true
        }
        // After a restart Google TV is on screen before this service can hear of it.
        if (SystemClock.elapsedRealtime() < 4 * 60_000 && !MainActivity.shown) open()
    }
    override fun onUnbind(i: Intent?): Boolean { running = null; Report.note("The service for the Home button has ended"); deafen(); return super.onUnbind(i) }
    override fun onDestroy() { deafen(); super.onDestroy() }
    private fun deafen() { main.removeCallbacks(later); if (listening) { listening = false; unregisterReceiver(homeKey) } }
    override fun onInterrupt() { }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.packageName != GOOGLE_TV) return
        // Small windows without a name of their own come and go on every page of it: they say nothing.
        val name = e.className?.toString()?.takeIf { it.startsWith(GOOGLE_TV) } ?: return
        googleHome = name.startsWith("$GOOGLE_TV.home.")
        if (guest || !googleHome) return
        when (brake.next(SystemClock.elapsedRealtime())) {
            Brake.Way.OPEN -> open()
            Brake.Way.WAIT -> { main.removeCallbacks(later); main.postDelayed(later, 3_000) }
            Brake.Way.STOP -> Report.seldom("This home screen did not open six times in a row: Google TV is left alone for a while")
        }
    }

    private fun open() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    companion object {
        const val GOOGLE_TV = "com.google.android.apps.tv.launcherx"
        private var running: AutoHome? = null
        /** Google TV was opened on purpose: leave it alone until Home is pressed or this home screen is opened again. */
        var guest = false
        /** Whether this home screen is on show. */
        var here = false
            set(v) { field = v; if (v) { arrivals++; running?.brake?.arrived() } }
        private var arrivals = 0

        fun on(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.startsWith(c.packageName + "/") && it.endsWith(".AutoHome") }
        fun off() { running?.disableSelf() }
    }
}

/**
 * Should this app ever fail to open, Google TV must stay usable: after six tries in a row without success it is left alone for a while.
 * Somebody who presses Home many times is no failure. But both home screens must not take turns without end either, so then there is a short wait.
 */
class Brake {
    enum class Way { OPEN, WAIT, STOP }
    private val failed = ArrayDeque<Long>()
    private val all = ArrayDeque<Long>()

    fun arrived() = failed.clear()
    fun next(now: Long): Way {
        for (l in listOf(failed, all)) while (l.isNotEmpty() && now - l.first() > 20_000) l.removeFirst()
        if (failed.size >= 6) return Way.STOP
        if (all.size >= 12) return Way.WAIT
        failed.addLast(now); all.addLast(now)
        return Way.OPEN
    }
}
