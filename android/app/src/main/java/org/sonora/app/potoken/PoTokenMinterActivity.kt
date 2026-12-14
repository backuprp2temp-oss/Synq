package org.sonora.app.potoken

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.sonora.app.core.SonoraCore
import org.sonora.app.playback.PoTokenHelper

/**
 * A nearly invisible browser page that asks YouTube for a proof-of-origin token.
 *
 * The page loads YouTube's embed player because it carries Google's BotGuard minting client. The
 * bundled `potoken.js` adapts Sonora's desktop behavior to Android: it exposes
 * `window.sonoraPoToken(binding)`, finds the player's `wpc` minter, calls
 * `mws({c: binding, mc: false, me: false})`, and returns the token through the JavaScript bridge.
 * The native side then calls `nativeGivePoToken` or `nativePoTokenFailed`.
 */
class PoTokenMinterActivity : Activity() {
    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val askedBindings = mutableSetOf<String>()
    private val completedBindings = mutableSetOf<String>()
    private var scriptReady = false
    private var startedAt = 0L

    private val pollRequest = object : Runnable {
        override fun run() {
            pollNativeRequest()
            if (startedAt != 0L && System.currentTimeMillis() - startedAt <= MAX_LIFETIME_MS) {
                handler.postDelayed(this, POLL_INTERVAL_MS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startedAt = System.currentTimeMillis()

        window.setLayout(1, 1)
        window.attributes = window.attributes.apply {
            width = 1
            height = 1
        }

        val createdWebView = try {
            WebView(this).apply {
                layoutParams = ViewGroup.LayoutParams(1, 1)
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
                }
                addJavascriptInterface(TokenBridge(), "SonoraPoTokenBridge")
            }
        } catch (_: RuntimeException) {
            // Some AOSP images and locked-down devices ship without a WebView provider. The
            // native client may still have a usable cold-start source, so report the failed mint
            // and let playback try it instead of taking down the whole application.
            runCatching { SonoraCore.nativePoTokenFailed() }
            PoTokenHelper.unavailable(this)
            finish()
            return
        }
        webView = createdWebView
        setContentView(createdWebView)
        PoTokenHelper.attach(this)
        createdWebView.loadUrl(EMBED_URL)
        handler.post(pollRequest)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // This helper is deliberately non-cancelable while native playback waits for a token.
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        PoTokenHelper.detach(this)
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.removeJavascriptInterface("SonoraPoTokenBridge")
            view.destroy()
        }
        webView = null
        super.onDestroy()
    }

    /** Ends this helper after native playback has obtained or rejected its token. */
    fun finishFromHelper() {
        runOnUiThread { finish() }
    }

    private fun installMinter(view: WebView) {
        val script = runCatching {
            assets.open("potoken.js").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        view.evaluateJavascript("$script\ntrue;") {
            scriptReady = true
        }
    }

    private fun pollNativeRequest() {
        val raw = runCatching { SonoraCore.nativeTakePoTokenRequest() }.getOrNull()
        val binding = bindingFrom(raw) ?: return
        if (!scriptReady || binding in completedBindings) return
        if (binding in askedBindings) {
            if (runCatching { SonoraCore.nativeHasPoToken(binding) }.getOrDefault(false)) {
                completedBindings += binding
            }
            return
        }

        askedBindings += binding
        val quoted = org.json.JSONObject.quote(binding)
        webView?.evaluateJavascript(
            "window.sonoraPoToken && window.sonoraPoToken($quoted); true;",
            null,
        )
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
        fun deliver(binding: String, token: String, error: String?) {
            runOnUiThread {
                if (!error.isNullOrBlank()) {
                    runCatching { SonoraCore.nativePoTokenFailed() }
                    return@runOnUiThread
                }
                if (token.isBlank()) {
                    runCatching { SonoraCore.nativePoTokenFailed() }
                    return@runOnUiThread
                }
                runCatching { SonoraCore.nativeGivePoToken(binding, token) }
                    .onSuccess { completedBindings += binding }
            }
        }
    }

    private companion object {
        const val EMBED_URL = "https://www.youtube.com/embed/jNQXAC9IVRw"
        const val POLL_INTERVAL_MS = 500L
        const val MAX_LIFETIME_MS = 90_000L
    }
}
