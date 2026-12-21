package org.sonora.app.potoken

import android.app.Activity
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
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
            if (startedAt != 0L && System.currentTimeMillis() - startedAt > MAX_LIFETIME_MS) {
                runCatching { SonoraCore.nativePoTokenFailed() }
                PoTokenHelper.expired(this@PoTokenMinterActivity)
                finish()
                return
            }
            pollNativeRequest()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        startedAt = System.currentTimeMillis()

        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        )
        window.setLayout(1, 1)
        window.attributes = window.attributes.apply {
            width = 1
            height = 1
            alpha = 0f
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

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        runCatching { SonoraCore.nativePoTokenFailed() }
                        PoTokenHelper.unavailable(this@PoTokenMinterActivity)
                        finish()
                        return true
                    }
                }
                addJavascriptInterface(TokenBridge(), "SonoraPoTokenBridge")
            }
        } catch (_: Throwable) {
            // Some AOSP images and locked-down devices ship without a usable WebView provider.
            // Report the failed mint and let playback try its fallback instead of crashing.
            runCatching { SonoraCore.nativePoTokenFailed() }
            PoTokenHelper.unavailable(this)
            finish()
            return
        }
        webView = createdWebView
        setContentView(createdWebView)
        PoTokenHelper.attach(this)
        runCatching { createdWebView.loadUrl(EMBED_URL) }.onFailure {
            runCatching { SonoraCore.nativePoTokenFailed() }
            PoTokenHelper.unavailable(this)
            finish()
            return
        }
        handler.post(pollRequest)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // Never trap the user on the invisible token helper if it ever receives a back key.
        runCatching { SonoraCore.nativePoTokenFailed() }
        PoTokenHelper.expired(this)
        finish()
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
        runCatching {
            view.evaluateJavascript("$script\ntrue;") {
                scriptReady = true
            }
        }
    }

    private fun pollNativeRequest() {
        if (!scriptReady) return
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
            runOnUiThread {
                val safeBinding = binding?.trim().orEmpty()
                val safeToken = token.orEmpty()
                if (!error.isNullOrBlank() || safeBinding.isEmpty() || safeToken.isBlank()) {
                    runCatching { SonoraCore.nativePoTokenFailed() }
                    return@runOnUiThread
                }
                runCatching { SonoraCore.nativeGivePoToken(safeBinding, safeToken) }
                    .onSuccess { completedBindings += safeBinding }
                    .onFailure { runCatching { SonoraCore.nativePoTokenFailed() } }
            }
        }
    }

    private companion object {
        const val EMBED_URL = "https://www.youtube.com/embed/jNQXAC9IVRw"
        const val POLL_INTERVAL_MS = 500L
        const val MAX_LIFETIME_MS = 90_000L
    }
}
