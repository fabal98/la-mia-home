package app.tvhome

import android.os.Process
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Work beside the screen. It steps back when the TV is busy, so that moving with the remote stays smooth. */
internal fun background(threads: Int = 1): ExecutorService = Executors.newFixedThreadPool(threads) { work ->
    // One step before the group that Android slows down hard.
    Thread { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE); work.run() }
}

/**
 * Blocking. Asks several things at the same time and gives the answers in the order of the questions.
 * Only a few at once, as large answers need memory. Empty when the page that wanted to know is gone.
 */
internal fun <A, B> List<A>.atOnce(pool: ExecutorService, by: (A) -> B): List<B> {
    if (size < 2) { pool.shutdown(); return map(by) }
    return try {
        map { pool.submit<B> { by(it) } }.map { it.get() }
    } catch (e: InterruptedException) { Thread.currentThread().interrupt(); emptyList()
    } catch (e: ExecutionException) { throw e.cause ?: e
    } finally { pool.shutdownNow() }
}
