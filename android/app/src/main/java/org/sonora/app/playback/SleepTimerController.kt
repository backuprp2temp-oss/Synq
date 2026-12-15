package org.sonora.app.playback

/** Owns sleep timer deadlines independently of Android UI state. */
class SleepTimerController(
    private val elapsedRealtime: () -> Long,
) {
    private var mode = SleepTimerMode.OFF
    private var durationMinutes: Int? = null
    private var deadlineMillis: Long? = null

    /** Replaces the timer and returns its new public state. */
    fun set(mode: SleepTimerMode, minutes: Int? = null): SleepTimerState {
        val countdownMinutes = minutes
        require(mode != SleepTimerMode.COUNTDOWN || (countdownMinutes != null && countdownMinutes > 0)) {
            "Countdown timers need positive minutes"
        }
        this.mode = mode
        durationMinutes = null
        deadlineMillis = null
        when (mode) {
            SleepTimerMode.OFF -> Unit
            SleepTimerMode.END_OF_TRACK -> Unit
            SleepTimerMode.COUNTDOWN -> {
                val duration = checkNotNull(countdownMinutes)
                durationMinutes = duration
                deadlineMillis = elapsedRealtime() + duration * 60_000L
            }
        }
        return state()
    }

    /** Advances a countdown and reports whether playback should now pause. */
    fun tick(): Boolean {
        val deadline = deadlineMillis ?: return false
        if (elapsedRealtime() < deadline) return false
        set(SleepTimerMode.OFF)
        return true
    }

    /** Handles a real track boundary and reports whether playback should now pause. */
    fun trackEnded(): Boolean {
        if (mode != SleepTimerMode.END_OF_TRACK) return false
        set(SleepTimerMode.OFF)
        return true
    }

    /** Returns the timer state, including the current countdown remainder. */
    fun state(): SleepTimerState {
        val remaining = deadlineMillis?.let { (it - elapsedRealtime()).coerceAtLeast(0L) } ?: 0L
        return SleepTimerState(
            mode = mode,
            durationMinutes = durationMinutes,
            remainingMillis = remaining,
        )
    }
}
