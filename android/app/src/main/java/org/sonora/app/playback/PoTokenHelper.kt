package org.sonora.app.playback

import android.content.Context
import android.content.Intent
import java.lang.ref.WeakReference
import org.sonora.app.core.SonoraCore
import org.sonora.app.potoken.PoTokenMinterActivity

/** Starts and stops the one-pixel proof-of-origin WebView helper. */
object PoTokenHelper {
    private var activity = WeakReference<PoTokenMinterActivity>(null)
    private var appContext: Context? = null
    private var pendingStart = false
    private var leases = 0
    private var suppressRelaunch = false

    /** Starts the helper when it is not already running or starting. */
    @Synchronized
    fun start(context: Context) {
        leases += 1
        appContext = context.applicationContext
        suppressRelaunch = false
        if (activity.get() != null || pendingStart) return
        launch()
    }

    /** Ends the helper after native playback has resolved or rejected its request. */
    @Synchronized
    fun stop() {
        leases = (leases - 1).coerceAtLeast(0)
        if (leases == 0) {
            suppressRelaunch = false
            activity.get()?.finishFromHelper()
        }
    }

    @Synchronized
    internal fun attach(value: PoTokenMinterActivity) {
        pendingStart = false
        activity = WeakReference(value)
        if (leases == 0) {
            value.finishFromHelper()
        }
    }

    @Synchronized
    internal fun detach(value: PoTokenMinterActivity) {
        if (activity.get() !== value) return

        activity.clear()
        pendingStart = false
        if (leases > 0 && !suppressRelaunch) {
            runCatching { SonoraCore.nativePoTokenFailed() }
        }
    }

    /** Records that the helper timed out and should not relaunch for the current lease. */
    @Synchronized
    internal fun expired(value: PoTokenMinterActivity) {
        if (activity.get() === value) {
            activity.clear()
        }
        pendingStart = false
        suppressRelaunch = true
    }

    /** Records that the platform has no usable WebView provider for this attempt. */
    @Synchronized
    internal fun unavailable(value: PoTokenMinterActivity) {
        if (activity.get() === value) {
            activity.clear()
        }
        pendingStart = false
        suppressRelaunch = true
    }

    private fun launch() {
        val context = appContext ?: return
        pendingStart = true
        val intent = Intent(context, PoTokenMinterActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            pendingStart = false
            suppressRelaunch = true
            runCatching { SonoraCore.nativePoTokenFailed() }
        }
    }
}
