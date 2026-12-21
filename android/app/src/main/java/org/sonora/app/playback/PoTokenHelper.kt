package org.sonora.app.playback

import android.app.Activity
import android.content.Context
import java.lang.ref.WeakReference
import org.sonora.app.core.SonoraCore
import org.sonora.app.potoken.PoTokenMinterActivity
import org.sonora.app.potoken.PoTokenWebViewHost

/**
 * Coordinates the hidden proof-of-origin WebView minter.
 *
 * When [MainActivity] is attached, minting runs inside an invisible `1x1` WebView inside the
 * main activity so window focus, hardware volume buttons, and gesture navigation are never
 * interrupted by launching a separate translucent activity.
 */
object PoTokenHelper {
    private var host = WeakReference<PoTokenWebViewHost>(null)
    private var activity = WeakReference<PoTokenMinterActivity>(null)
    private var leases = 0
    private var suppressRelaunch = false

    /** Attaches the in-activity WebView host owned by [MainActivity]. */
    @Synchronized
    fun attachHost(owner: Activity) {
        host.get()?.stop()
        val created = PoTokenWebViewHost(
            activity = owner,
            onFinished = {
                synchronized(this) {
                    suppressRelaunch = true
                }
            },
        )
        host = WeakReference(created)
        if (leases > 0 && !suppressRelaunch) {
            created.start()
        }
    }

    /** Detaches and tears down the in-activity WebView host when [MainActivity] is destroyed. */
    @Synchronized
    fun detachHost() {
        host.get()?.stop()
        host.clear()
        if (leases > 0 && !suppressRelaunch) {
            runCatching { SonoraCore.nativePoTokenFailed() }
        }
    }

    /** Starts the helper when it is not already running. */
    @Synchronized
    fun start(@Suppress("UNUSED_PARAMETER") context: Context) {
        leases += 1
        suppressRelaunch = false
        val activeHost = host.get()
        if (activeHost != null) {
            activeHost.start()
        } else {
            // No foreground activity attached (e.g. background autoplay) — let playback proceed
            // without launching a focus-stealing translucent activity.
            runCatching { SonoraCore.nativePoTokenFailed() }
        }
    }

    /** Ends the helper after native playback has resolved or rejected its request. */
    @Synchronized
    fun stop() {
        leases = (leases - 1).coerceAtLeast(0)
        if (leases == 0) {
            suppressRelaunch = false
            host.get()?.stop()
            activity.get()?.finishFromHelper()
        }
    }

    @Synchronized
    internal fun attach(value: PoTokenMinterActivity) {
        activity = WeakReference(value)
        if (leases == 0) {
            value.finishFromHelper()
        }
    }

    @Synchronized
    internal fun detach(value: PoTokenMinterActivity) {
        if (activity.get() !== value) return
        activity.clear()
        if (leases > 0 && !suppressRelaunch) {
            runCatching { SonoraCore.nativePoTokenFailed() }
        }
    }

    @Synchronized
    internal fun expired(value: PoTokenMinterActivity) {
        if (activity.get() === value) {
            activity.clear()
        }
        suppressRelaunch = true
    }

    @Synchronized
    internal fun unavailable(value: PoTokenMinterActivity) {
        if (activity.get() === value) {
            activity.clear()
        }
        suppressRelaunch = true
    }
}
