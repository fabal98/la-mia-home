package app.tvhome

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.*
import android.os.PowerManager
import android.widget.Toast

/** Needed for one thing only: putting the TV in standby (see res/xml/admin.xml). Has to be allowed on the TV. */
class Admin : DeviceAdminReceiver()

/** Puts the TV in standby after a while, also when another app or a console is on screen. */
object SleepTimer {
    private const val WARN = "app.tvhome.WARN"
    private const val OFF = "app.tvhome.OFF"

    private fun prefs(c: Context) = c.getSharedPreferences("timer", Context.MODE_PRIVATE)
    private fun policy(c: Context) = c.getSystemService(DevicePolicyManager::class.java)
    private fun admin(c: Context) = ComponentName(c, Admin::class.java)

    fun allowed(c: Context) = policy(c).isAdminActive(admin(c))
    fun disallow(c: Context) { cancel(c); policy(c).removeActiveAdmin(admin(c)) }
    fun ask(c: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(c))
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, tr("Only used by the timer, to put the TV in standby."))

    private fun pending(c: Context, action: String, flag: Int) =
        PendingIntent.getBroadcast(c, 0, Intent(action).setClass(c, SleepReceiver::class.java), flag or PendingIntent.FLAG_IMMUTABLE)

    /** When the TV goes off, 0 without a timer. Android forgets alarms when it restarts, hence the look at the alarm itself. */
    fun at(c: Context): Long = prefs(c).getLong("at", 0).takeIf { it > System.currentTimeMillis() && pending(c, OFF, PendingIntent.FLAG_NO_CREATE) != null } ?: 0

    fun start(c: Context, minutes: Int) {
        cancel(c)
        val at = System.currentTimeMillis() + minutes * 60_000L
        val alarms = c.getSystemService(AlarmManager::class.java)
        fun set(action: String, time: Long) = alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending(c, action, PendingIntent.FLAG_UPDATE_CURRENT))
        set(WARN, at - 60_000); set(OFF, at)
        prefs(c).edit().putLong("at", at).apply()
    }

    fun cancel(c: Context) {
        for (action in listOf(WARN, OFF)) pending(c, action, PendingIntent.FLAG_NO_CREATE)?.let { c.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
        prefs(c).edit().remove("at").apply()
    }

    fun fired(c: Context, action: String?) {
        val on = c.getSystemService(PowerManager::class.java).isInteractive
        if (action == WARN && on) Toast.makeText(c, tr("The TV turns off in one minute"), Toast.LENGTH_LONG).show()
        if (action == OFF) {
            cancel(c)
            if (on && allowed(c)) policy(c).lockNow()
        }
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Lang.load(c); SleepTimer.fired(c, i.action) }
}
