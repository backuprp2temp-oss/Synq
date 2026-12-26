package org.sonora.app.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Removes the browser-session state that must never outlive Sonora's account flow. */
internal object BrowserSessionCleaner {
    private const val PREFERENCES = "sonora_browser_session"
    private const val KEY_DIRTY = "dirty"

    /** Whether a browser sign-in flow has opened since the last completed cleanup. */
    fun needsCleanup(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_DIRTY, false)

    /** Records that WebView session state may exist and should be cleaned up. */
    fun markDirty(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DIRTY, true)
            .apply()
    }

    /** Records that WebView session state has been cleared. */
    fun markClean(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DIRTY, false)
            .apply()
    }

    /**
     * Waits until Android has removed the account-flow cookies and web-storage records.
     *
     * Cleanup is non-cancellable so a dismissed sign-in screen cannot leave the browser credential
     * behind. A device without a WebView provider has no browser session to remove, so the missing
     * provider is treated as an already-clean state. Every completion path is bounded and reports
     * its result exactly once.
     */
    suspend fun clear(webView: WebView? = null, context: Context? = null) {
        withContext(NonCancellable) {
            withContext(Dispatchers.Main.immediate) {
                val failure = awaitCleanup { complete ->
                    startCleanup(webView, complete)
                }
                if (failure != null) throw failure
                context?.let(::markClean)
            }
        }
    }

    /** Starts the same bounded cleanup when an Activity cannot wait for its callback. */
    fun clearAsync(onComplete: (Throwable?) -> Unit) {
        val completed = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        val timeout = Runnable {
            completeOnce(completed, onComplete, browserCleanupTimeout())
        }

        fun complete(failure: Throwable?) {
            if (completed.compareAndSet(false, true)) {
                handler.removeCallbacks(timeout)
                onComplete(failure)
            }
        }

        handler.post(timeout)
        handler.post {
            startCleanup(null) { failure ->
                complete(failure)
            }
        }
    }

    /** Starts one cleanup and guarantees that its outer callback runs at most once. */
    private fun startCleanup(
        webView: WebView?,
        onComplete: (Throwable?) -> Unit,
    ) {
        val completed = AtomicBoolean(false)

        fun complete(failure: Throwable?) {
            if (completed.compareAndSet(false, true)) onComplete(failure)
        }

        try {
            val manager = browserCookieManager()
            if (manager == null) {
                clearWebStorage()
                webView?.let(::clearWebView)
                complete(null)
                return
            }
            clearAccountFlowCookies(manager) { failure ->
                if (failure != null) {
                    complete(failure)
                    return@clearAccountFlowCookies
                }
                try {
                    clearWebStorage()
                    webView?.let(::clearWebView)
                    complete(null)
                } catch (failure: Throwable) {
                    complete(failure)
                }
            }
        } catch (failure: Throwable) {
            complete(failure)
        }
    }

    /** Waits for one bounded browser cleanup. */
    private suspend fun awaitCleanup(start: ((Throwable?) -> Unit) -> Unit): Throwable? {
        val completion = CompletableDeferred<Throwable?>()
        start { failure -> completion.complete(failure) }
        return try {
            withTimeout(CLEANUP_TIMEOUT_MILLIS) { completion.await() }
        } catch (_: TimeoutCancellationException) {
            browserCleanupTimeout().also { completion.complete(it) }
        }
    }

    /** Expires only the cookies that can apply to Sonora's account-flow origins. */
    private fun clearAccountFlowCookies(
        manager: CookieManager,
        onComplete: (Throwable?) -> Unit,
    ) {
        val deletions = try {
            accountFlowCookieDeletions(manager)
        } catch (failure: Throwable) {
            onComplete(failure)
            return
        }
        if (deletions.isEmpty()) {
            try {
                manager.flush()
                onComplete(null)
            } catch (failure: Throwable) {
                onComplete(failure)
            }
            return
        }
        var remaining = deletions.size
        var failure: Throwable? = null
        deletions.forEach { deletion ->
            manager.setCookie(deletion.url, deletion.value) { accepted ->
                if (!accepted && failure == null) {
                    failure = IllegalStateException("Android refused to clear an account-flow browser cookie")
                }
                remaining -= 1
                if (remaining == 0) {
                    try {
                        manager.flush()
                        onComplete(failure)
                    } catch (flushFailure: Throwable) {
                        onComplete(flushFailure)
                    }
                }
            }
        }
    }

    /** Builds host-scoped expiry records for the cookies visible to the account flow. */
    private fun accountFlowCookieDeletions(manager: CookieManager): List<CookieDeletion> {
        val deletions = mutableListOf<CookieDeletion>()
        ACCOUNT_FLOW_COOKIE_URLS.forEach { url ->
            val names = manager.getCookie(url)
                .orEmpty()
                .split(';')
                .map { pair -> pair.substringBefore('=').trim() }
                .filter { name -> name.isNotEmpty() && !name.any(Char::isWhitespace) }
                .toSet()
            names.forEach { name ->
                deletions += CookieDeletion(
                    url = url,
                    value = "$name=; Max-Age=0; Path=/; Secure",
                )
                val domain = accountFlowCookieDomain(url)
                if (domain != null && !name.startsWith("__Host-")) {
                    deletions += CookieDeletion(
                        url = url,
                        value = "$name=; Max-Age=0; Path=/; Secure; Domain=$domain",
                    )
                }
            }
        }
        return deletions
    }

    /** Returns Android's cookie jar, or null when this device has no WebView provider. */
    private fun browserCookieManager(): CookieManager? = try {
        CookieManager.getInstance()
    } catch (failure: Throwable) {
        if (isMissingWebViewProvider(failure)) {
            null
        } else {
            throw failure
        }
    }

    /** Removes web storage only for the origins used by Sonora's account flow. */
    private fun clearWebStorage() {
        try {
            val storage = WebStorage.getInstance()
            ACCOUNT_FLOW_ORIGINS.forEach(storage::deleteOrigin)
        } catch (failure: Throwable) {
            if (!isMissingWebViewProvider(failure)) throw failure
        }
    }

    /** Removes the page's cache, history, and form state. */
    private fun clearWebView(webView: WebView) {
        webView.stopLoading()
        webView.clearCache(true)
        webView.clearHistory()
        webView.clearFormData()
    }

    /** One expiry record understood by Android's cookie manager. */
    private data class CookieDeletion(
        val url: String,
        val value: String,
    )

    /** The web origins that can own a Sonora account-flow credential. */
    internal val ACCOUNT_FLOW_ORIGINS: Set<String> = setOf(
        "https://accounts.google.com",
        "https://accounts.youtube.com",
        "https://music.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
    )

    /** The URLs whose cookies can belong to Sonora's account flow. */
    internal val ACCOUNT_FLOW_COOKIE_URLS: List<String> = listOf(
        "https://accounts.google.com/",
        "https://accounts.youtube.com/",
        "https://music.youtube.com/",
        "https://www.youtube.com/",
        "https://youtube.com/",
    )

    /** The maximum time Android may spend clearing one browser session. */
    private const val CLEANUP_TIMEOUT_MILLIS = 10_000L
}

/** Whether one web-storage origin belongs to Sonora's account flow. */
internal fun isAccountFlowOrigin(origin: String): Boolean =
    origin.trim().trimEnd('/').lowercase() in BrowserSessionCleaner.ACCOUNT_FLOW_ORIGINS

/** The shared cookie domain for one account-flow URL, when it has one. */
internal fun accountFlowCookieDomain(url: String): String? = when {
    url.startsWith("https://accounts.google.com/") -> ".google.com"
    url.startsWith("https://accounts.youtube.com/") -> ".youtube.com"
    url.startsWith("https://music.youtube.com/") -> ".youtube.com"
    url.startsWith("https://www.youtube.com/") -> ".youtube.com"
    url.startsWith("https://youtube.com/") -> ".youtube.com"
    else -> null
}

/** Whether Android failed because this device has no installed WebView provider. */
internal fun isMissingWebViewProvider(failure: Throwable): Boolean {
    val name = failure::class.java.name
    return name == "android.webkit.WebViewFactory\$MissingWebViewPackageException" ||
        name.endsWith("\$MissingWebViewPackageException")
}

/** Completes one browser-cleanup callback at most once. */
internal fun completeOnce(
    completed: AtomicBoolean,
    onComplete: (Throwable?) -> Unit,
    failure: Throwable?,
) {
    if (completed.compareAndSet(false, true)) onComplete(failure)
}

/** The error reported when Android does not finish browser cleanup in time. */
private fun browserCleanupTimeout(): Throwable = IllegalStateException(
    "Android did not finish clearing the browser account session in time",
)
