package org.sonora.app.potoken

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.sonora.app.core.SonoraCore

/**
 * Runs YouTube's proof-of-origin BotGuard minter inside an invisible 1x1 `WebView` attached to
 * [MainActivity] instead of launching a separate translucent `Activity`.
 *
 * Keeping the WebView inside `MainActivity` ensures the main window never loses focus, hardware
 * volume buttons always keep working, and background activity launch restrictions never trigger.
 */
class PoTokenWebViewHost(
    private val activity: Activity,
    private val onFinished: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private val askedBindings = mutableSetOf<String>()
    private val completedBindings = mutableSetOf<String>()
    private var scriptReady = false
    private var startedAt = 0L
    private var running = false

    private val pollRequest = object : Runnable {
        override fun run() {
            if (!running) return
            if (startedAt != 0L && System.currentTimeMillis() - startedAt > MAX_LIFETIME_MS) {
                runCatching { SonoraCore.nativePoTokenFailed() }
                stop()
                onFinished()
                return
            }
            pollNativeRequest()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    /** Starts the hidden WebView minter when it is not already running. */
    fun start() {
        activity.runOnUiThread {
            if (running || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            val container = activity.findViewById<ViewGroup>(android.R.id.content) ?: run {
                runCatching { SonoraCore.nativePoTokenFailed() }
                onFinished()
                return@runOnUiThread
            }
            running = true
            startedAt = System.currentTimeMillis()
            askedBindings.clear()
            completedBindings.clear()
            scriptReady = false

            val created = try {
                WebView(activity).apply {
                    layoutParams = FrameLayout.LayoutParams(1, 1, Gravity.START or Gravity.TOP)
                    alpha = 0f
                    // Keep VISIBLE (at 1x1, alpha 0) so Chromium never suspends BotGuard timers.
                    visibility = View.VISIBLE
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isClickable = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setBackgroundColor(Color.TRANSPARENT)
                    overScrollMode = View.OVER_SCROLL_NEVER
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            installMinter(view)
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            Log.w("potoken", "WebView renderer exited while minting")
                            runCatching { SonoraCore.nativePoTokenFailed() }
                            stop()
                            onFinished()
                            return true
                        }
                    }
                    addJavascriptInterface(TokenBridge(), "SonoraPoTokenBridge")
                }
            } catch (_: Throwable) {
                runCatching { SonoraCore.nativePoTokenFailed() }
                stop()
                onFinished()
                return@runOnUiThread
            }

            webView = created
            container.addView(created)
            runCatching { created.loadUrl(EMBED_URL) }.onFailure {
                runCatching { SonoraCore.nativePoTokenFailed() }
                stop()
                onFinished()
                return@runOnUiThread
            }
            handler.post(pollRequest)
        }
    }

    /** Stops polling and releases the hidden WebView immediately. */
    fun stop() {
        activity.runOnUiThread {
            running = false
            handler.removeCallbacksAndMessages(null)
            webView?.let { view ->
                runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                runCatching { view.removeJavascriptInterface("SonoraPoTokenBridge") }
                runCatching { view.stopLoading() }
                runCatching { view.destroy() }
            }
            webView = null
            scriptReady = false
            askedBindings.clear()
            completedBindings.clear()
        }
    }

    private fun installMinter(view: WebView) {
        if (!running) return
        val script = runCatching {
            activity.assets.open("potoken.js").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        runCatching {
            view.evaluateJavascript("$script\ntrue;") {
                scriptReady = true
            }
        }
    }

    private fun pollNativeRequest() {
        if (!scriptReady || !running) return
        val raw = runCatching { SonoraCore.nativeTakePoTokenRequest() }.getOrNull()
        val binding = bindingFrom(raw) ?: return
        if (binding in completedBindings) return
        if (binding in askedBindings) {
            if (runCatching { SonoraCore.nativeHasPoToken(binding) }.getOrDefault(false)) {
                completedBindings += binding
            }
            return
        }

        askedBindings += binding
        val quoted = org.json.JSONObject.quote(binding)
        runCatching {
            webView?.evaluateJavascript(
                "window.sonoraPoToken && window.sonoraPoToken($quoted); true;",
                null,
            )
        }
    }

    private fun bindingFrom(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (!value.startsWith("{")) return value

        return runCatching {
            val objectValue = Json.parseToJsonElement(value) as? JsonObject
            val binding = objectValue?.get("binding")
                ?: objectValue?.get("request")
                ?: objectValue?.get("value")
            (binding as? JsonPrimitive)?.contentOrNull
        }.getOrNull()
    }

    private inner class TokenBridge {
        @JavascriptInterface
        fun deliver(binding: String?, token: String?, error: String?) {
            activity.runOnUiThread {
                val safeBinding = binding?.trim().orEmpty()
                val safeToken = token.orEmpty()
                if (!error.isNullOrBlank() || safeBinding.isEmpty() || safeToken.isBlank()) {
                    Log.w("potoken", "Token mint failed: ${error ?: "empty token"}")
                    runCatching { SonoraCore.nativePoTokenFailed() }
                    return@runOnUiThread
                }
                Log.d("potoken", "Minted token for binding")
                runCatching { SonoraCore.nativeGivePoToken(safeBinding, safeToken) }
                    .onSuccess { completedBindings += safeBinding }
                    .onFailure { runCatching { SonoraCore.nativePoTokenFailed() } }
            }
        }
    }

    private companion object {
        const val EMBED_URL = "https://www.youtube.com/embed/jNQXAC9IVRw"
        const val POLL_INTERVAL_MS = 500L
        const val MAX_LIFETIME_MS = 45_000L
    }
}
