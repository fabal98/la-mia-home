package app.tvhome

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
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
    private val recent = ArrayDeque<Long>()

    override fun onServiceConnected() {
        running = this
        // After a restart Google TV is on screen before this service can hear of it.
        if (SystemClock.elapsedRealtime() < 4 * 60_000 && !MainActivity.shown) open()
    }
    override fun onUnbind(i: Intent?): Boolean { running = null; return super.onUnbind(i) }
    override fun onInterrupt() { }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.packageName != GOOGLE_TV) return
        if (guest || e.className?.startsWith("$GOOGLE_TV.home.") != true) return
        // Should this app ever fail to open, Google TV must stay usable.
        val now = SystemClock.elapsedRealtime()
        while (recent.isNotEmpty() && now - recent.first() > 20_000) recent.removeFirst()
        if (recent.size >= 6) return
        recent.addLast(now)
        open()
    }

    private fun open() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    companion object {
        const val GOOGLE_TV = "com.google.android.apps.tv.launcherx"
        private var running: AutoHome? = null
        /** Google TV was opened on purpose: leave it alone until this home screen is opened again. */
        var guest = false

        fun on(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.startsWith(c.packageName + "/") && it.endsWith(".AutoHome") }
        fun off() { running?.disableSelf() }
    }
}
