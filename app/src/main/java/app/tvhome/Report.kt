package app.tvhome

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Starts the report with the app, whichever part of it comes first: the page, the screensaver or the service for the Home button. */
class HomeApp : Application() {
    override fun onCreate() { super.onCreate(); Report.start(this) }
}

/**
 * What went wrong on this TV, for somebody who wants to find out why. A small text file inside the app, that is never sent anywhere.
 * It holds times, technical words and amounts of memory. Never names, places, apps, titles, addresses or keys: for this reason not
 * even the message of an error is kept, only its kind and where in this app it happened.
 */
object Report {
    private const val LINES = 150
    private const val ALIVE = 5 * 60_000L
    private const val ASK = 5_000L
    private var dir: File? = null
    private var work: Handler? = null
    @Volatile var saver = false
    private val log get() = dir?.let { File(it, "report.txt") }
    private val alive get() = dir?.let { File(it, "alive.txt") }
    private fun time(at: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(at))

    fun start(c: Application) {
        dir = File(c.filesDir, "report").apply { mkdirs() }
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { write("The app crashed: " + crash(e)) } catch (_: Throwable) { }
            before?.uncaughtException(t, e)
        }
        val h = Handler(HandlerThread("report", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper); work = h
        h.post { try { look(c) } catch (_: Exception) { } }
        h.postDelayed(object : Runnable { override fun run() { sign(c); h.postDelayed(this, ALIVE) } }, 20_000)
        h.postDelayed(Watch(h), 15_000)
        val off = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) = write("The TV was switched off or restarted in the normal way") }
        // Only the system may send it.
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(off, IntentFilter(Intent.ACTION_SHUTDOWN), Context.RECEIVER_NOT_EXPORTED) else c.registerReceiver(off, IntentFilter(Intent.ACTION_SHUTDOWN))
    }

    /** From any thread, without waiting for the file. */
    fun note(what: String) { val at = System.currentTimeMillis(); work?.post { try { write(what, at) } catch (_: Exception) { } } }

    private val said = HashMap<String, Long>()
    /** For what can happen many times: at most once in half an hour. */
    fun seldom(what: String) { synchronized(said) { val now = SystemClock.elapsedRealtime(); if (now - (said[what] ?: -HALF) < HALF) return; said[what] = now }; note(what) }
    private const val HALF = 30 * 60_000L

    @Synchronized private fun write(what: String, at: Long = System.currentTimeMillis()) {
        val f = log ?: return
        f.appendText("${time(at)}  $what\n")
        if (f.length() > 24_000) { val part = File(f.path + ".part"); part.writeText(shorter(f.readLines()).joinToString("\n", postfix = "\n")); part.renameTo(f) }
    }
    fun shorter(l: List<String>) = l.takeLast(LINES * 2 / 3).let { k -> var room = 16_000; k.asReversed().takeWhile { room -= it.length + 1; room > 0 }.asReversed() }

    /** The kind of an error and the lines of this app it went through. Without its message, which could hold an address with a key. */
    fun crash(e: Throwable): String = generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(4).joinToString(" < because of ") { x ->
        val at = x.stackTrace.filter { it.className.startsWith("app.tvhome.") }.take(5).ifEmpty { x.stackTrace.take(3) }
        x.javaClass.name + at.joinToString("") { " | " + place(it) }
    }
    private fun place(s: StackTraceElement) = "${s.className.removePrefix("app.tvhome.")}.${s.methodName}:${s.lineNumber}"

    private fun memory(c: Context) = ActivityManager.MemoryInfo().also { (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
    private fun mb(n: Long) = "${n / 1_048_576} MB"
    private fun boots(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** A sign of life every few minutes. After a power cut it tells when the TV was last well, and how much memory it had. */
    private fun sign(c: Context) = try {
        val m = memory(c)
        if (m.lowMemory) seldom("The TV is short of memory: ${mb(m.availMem)} free")
        alive?.writeText("${boots(c)}\n${time(System.currentTimeMillis())}, ${mb(m.availMem)} free, ${if (saver) "screensaver" else if (AutoHome.here) "home screen" else "something else"} on show")
    } catch (_: Exception) { }

    private fun look(c: Context) {
        val last = alive?.takeIf { it.exists() }?.readLines().orEmpty(); val store = c.getSharedPreferences("report", Context.MODE_PRIVATE)
        val seen = store.getLong("exits", 0L); val now = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT >= 30) (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getHistoricalProcessExitReasons(null, 0, 12)
            .filter { it.timestamp > seen }.asReversed().forEach { write("The app was ended: ${why(it.reason)}" + if (it.pss > 0) ", it used ${mb(it.pss * 1024)}" else "", it.timestamp) }
        store.edit().putLong("exits", now).apply()
        if (last.size >= 2 && last[0] != boots(c).toString()) write("The TV has started again. Last sign of life before: ${last[1]}")
        write("Started, version ${BuildConfig.VERSION_NAME}, ${mb(memory(c).availMem)} free")
    }

    fun why(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "it did not answer any more"
        ApplicationExitInfo.REASON_CRASH -> "it crashed"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "it crashed inside Android's own code"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "the TV needed the memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "it used too much"
        ApplicationExitInfo.REASON_SIGNALED -> "by the system"
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> "by hand, or for an update"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "a permission was changed"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED, ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "for an update"
        ApplicationExitInfo.REASON_OTHER, ApplicationExitInfo.REASON_DEPENDENCY_DIED, ApplicationExitInfo.REASON_FREEZER -> "by the system"
        else -> "reason $reason"
    }

    /** Asks the page for an answer while it is on show. Without one for five seconds, the place where it hangs is written down. */
    private class Watch(private val h: Handler) : Runnable {
        private val main = Handler(Looper.getMainLooper())
        @Volatile private var answered = true
        private var asked = 0L; private var told = false; private var ran = 0L
        override fun run() {
            val now = SystemClock.uptimeMillis()
            // Android stops apps in the background now and then, this one here too. That is not a page that hangs.
            if (now - ran > 8 * ASK) { answered = true; told = false }
            ran = now
            if (!answered) {
                if (!told && now - asked >= ASK) {
                    told = true
                    val s = Looper.getMainLooper().thread.stackTrace
                    try { write("The screen did not answer for ${(now - asked) / 1000} s, at " + (s.take(2) + s.filter { it.className.startsWith("app.tvhome.") }.take(4)).distinct().joinToString(" | ") { place(it) }) } catch (_: Exception) { }
                }
            } else {
                if (told) { told = false; try { write("It answers again, after at most ${(now - asked) / 1000} s") } catch (_: Exception) { } }
                if (AutoHome.here || saver) { answered = false; asked = now; main.post { answered = true } }
            }
            // Behind other apps there is nothing to watch, only to see whether somebody has come back.
            h.postDelayed(this, if (AutoHome.here || saver || !answered) ASK else 6 * ASK)
        }
    }

    /** What somebody in front of the TV may have noticed. The end of an app that crashed is not counted twice. */
    private val TROUBLE = listOf("The app crashed", "did not answer", "inside Android's own code", "short of memory", "did not come within", "did not open six")
    fun troubles(l: List<String>, since: String) = l.count { x -> x >= since && TROUBLE.any { it in x } }
    /** In the last seven days. */
    fun troubles() = troubles(lines(), time(System.currentTimeMillis() - 7 * 86_400_000L))
    @Synchronized private fun lines() = log?.takeIf { it.exists() }?.readLines().orEmpty()

    fun clear() { work?.post { synchronized(this) { log?.delete() } } }

    /** Blocking. All of it as text, the latest first. In English, as it is for whoever repairs it. */
    fun text(c: Context): String {
        val p = c.getSharedPreferences("home", Context.MODE_PRIVATE); val m = memory(c)
        val dream = Settings.Secure.getString(c.contentResolver, "screensaver_components").orEmpty().startsWith(c.packageName + "/")
        val happened = lines().asReversed()
        fun yes(b: Boolean) = if (b) "on" else "off"
        return listOf(
            "La mia Home ${BuildConfig.VERSION_NAME}",
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
            "Memory: ${mb(m.availMem)} free of ${mb(m.totalMem)}",
            "Running since ${time(System.currentTimeMillis() - SystemClock.elapsedRealtime())}",
            "Internet: ${yes(c.getSystemService(android.net.ConnectivityManager::class.java).let { n -> n.activeNetwork?.let(n::getNetworkCapabilities)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true })}",
            "Home button: ${yes(AutoHome.on(c))}. Screensaver: ${if (dream) p.getString("saver", null) ?: "on" else "off"}",
            "Pictures: ${Artwork.pictures.name.lowercase()}. Glass: ${Glass.now.name.lowercase()}. Moving: ${yes(p.getBoolean("animated", false))}",
        ).joinToString("\n") + "\n\n" + happened.joinToString("\n").ifEmpty { "Nothing has been written down yet." }
    }
}
