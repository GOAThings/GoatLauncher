package cc.slokker.goatlauncher.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * GoatRemote's sleep timer: in [minutes][set] the TV goes to sleep ([sleep], the accessibility service). The time is
 * kept on disk, so a launcher restart keeps it ([start]). Set from the phone at home or away (RemoteCommands).
 */
class SleepTimer(
    context: Context,
    private val scope: CoroutineScope,
    private val sleep: suspend () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var job: Job? = null

    /** When the TV goes to sleep (wall clock, ms), or null with no timer. */
    val at: Long? get() = prefs.getLong(KEY_AT, 0L).takeIf { it > now() }

    /** At launch: a timer set before a restart carries on. */
    fun start() {
        at?.let { arm(it) } ?: prefs.edit { remove(KEY_AT) }
    }

    /** Sleep in [minutes] (1 to [MAX_MINUTES]); 0 cancels. Returns when it will sleep, or null if cancelled. */
    @Synchronized
    fun set(minutes: Int): Long? {
        job?.cancel()
        job = null
        if (minutes <= 0) {
            prefs.edit { remove(KEY_AT) }
            return null
        }
        val at = now() + minutes.coerceAtMost(MAX_MINUTES) * 60_000L
        prefs.edit { putLong(KEY_AT, at) }
        arm(at)
        return at
    }

    private fun arm(at: Long) {
        job = scope.launch {
            delay((at - now()).coerceAtLeast(0))
            prefs.edit { remove(KEY_AT) }
            Log.i(TAG, if (sleep()) "Sleep timer: TV to sleep" else "Sleep timer: couldn't sleep (no accessibility service)")
        }
    }

    internal companion object {
        const val PREFS = "sleep_timer"
        const val KEY_AT = "at"
        const val MAX_MINUTES = 12 * 60
        private const val TAG = "SleepTimer"
    }
}
