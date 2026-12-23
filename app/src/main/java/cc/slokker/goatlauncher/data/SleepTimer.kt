package cc.slokker.goatlauncher.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A timer that is running: when the TV goes to sleep (wall clock, ms) and the minutes it was set for. */
data class SleepAt(val at: Long, val minutes: Int)

/**
 * The sleep timer: in [minutes][set] the TV goes to sleep ([sleep], the accessibility service). Set in Settings, with a
 * button on the remote ([press]) or from the phone, at home or away (RemoteCommands). The time is kept on disk, so a
 * launcher restart keeps it ([start]).
 */
class SleepTimer internal constructor(
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    private val sleep: suspend () -> Boolean,
    private val wait: suspend (Long) -> Unit = { delay(it) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context, scope: CoroutineScope, sleep: suspend () -> Boolean) :
        this(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE), scope, sleep)

    private var job: Job? = null
    private val _running = MutableStateFlow<SleepAt?>(null)

    /** The timer that is running, or null. */
    val running: StateFlow<SleepAt?> = _running.asStateFlow()

    /** When the TV goes to sleep (wall clock, ms), or null with no timer. */
    val at: Long? get() = running.value?.at?.takeIf { it > now() }

    /** The minutes left, rounded up; 0 with no timer. */
    val minutesLeft: Int get() = at?.let(::minutesTo) ?: 0

    /** At launch: a timer set before a restart carries on. */
    @Synchronized
    fun start() {
        val saved = read()
        if (saved != null) arm(saved) else clear()
    }

    /** Sleep in [minutes] (1 to [MAX_MINUTES]); 0 cancels. Returns when it will sleep, or null if cancelled. */
    @Synchronized
    fun set(minutes: Int): Long? {
        job?.cancel()
        job = null
        if (minutes <= 0) {
            clear()
            return null
        }
        val length = minutes.coerceAtMost(MAX_MINUTES)
        val timer = SleepAt(now() + length * MINUTE_MS, length)
        prefs.edit {
            putLong(KEY_AT, timer.at)
            putInt(KEY_MINUTES, timer.minutes)
        }
        arm(timer)
        return timer.at
    }

    /**
     * A press of the button on the remote, like the sleep button of a TV: with no timer it sets the first of the [STEPS],
     * and with one it only tells the time left. While that is still on the screen ([again]), each press goes to the next
     * step, and after the last one it turns the timer off. Returns the minutes left (0: off).
     */
    @Synchronized
    fun press(again: Boolean): Int {
        val left = minutesLeft
        if (left == 0 || again) set(next(left))
        return minutesLeft
    }

    /** The TV was turned off: the timer is over. Without this, a TV turned on again could go off out of the blue. */
    fun tvOff() {
        if (running.value != null) set(0)
    }

    private fun arm(timer: SleepAt) {
        _running.value = timer
        job = scope.launch {
            wait((timer.at - now()).coerceAtLeast(0))
            if (!finish(timer)) return@launch
            Log.i(TAG, if (sleep()) "Sleep timer: TV to sleep" else "Sleep timer: couldn't sleep (no accessibility service)")
        }
    }

    /** The time is up. False if the timer changed meanwhile, or if it is long past (the box was suspended). */
    @Synchronized
    private fun finish(timer: SleepAt): Boolean {
        if (_running.value != timer) return false
        clear()
        return now() - timer.at <= LATE_MS
    }

    private fun clear() {
        _running.value = null
        prefs.edit {
            remove(KEY_AT)
            remove(KEY_MINUTES)
        }
    }

    /** The timer on disk, if its time is still to come (and not absurdly far: a box can start with the wrong date). */
    private fun read(): SleepAt? {
        val at = prefs.getLong(KEY_AT, 0L)
        if (at - now() !in 1..MAX_MINUTES * MINUTE_MS) return null
        // A timer set by a version that did not keep the minutes: the ones left.
        return SleepAt(at, prefs.getInt(KEY_MINUTES, 0).takeIf { it > 0 } ?: minutesTo(at))
    }

    private fun minutesTo(at: Long): Int = ((at - now() + MINUTE_MS - 1) / MINUTE_MS).toInt()

    internal companion object {
        const val PREFS = "sleep_timer"
        const val KEY_AT = "at"
        const val KEY_MINUTES = "minutes"
        const val MAX_MINUTES = 12 * 60
        private const val MINUTE_MS = 60_000L
        private const val LATE_MS = 2 * MINUTE_MS
        private const val TAG = "SleepTimer"

        /** The times to choose from, in minutes. */
        val STEPS = listOf(15, 30, 45, 60, 90, 120)

        /** The step after [minutes], or 0 (off) after the last one. */
        fun next(minutes: Int): Int = STEPS.firstOrNull { it > minutes } ?: 0

        /** The [STEPS] and, in its place, the time that is [set] (the phone can ask for others). */
        fun choices(set: Int?): List<Int> = (STEPS + listOfNotNull(set)).distinct().sorted()
    }
}
