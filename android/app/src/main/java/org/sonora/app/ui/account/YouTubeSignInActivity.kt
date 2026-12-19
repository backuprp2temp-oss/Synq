package org.sonora.app.ui.account

import android.annotation.SuppressLint
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.Toast
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.sonora.app.R
import org.sonora.app.SonoraApplication
import org.sonora.app.core.BrowserSessionCleaner
import org.sonora.app.core.SonoraCoreException
import org.sonora.app.core.model.YouTubeAccount
import org.sonora.app.ui.theme.SonoraTheme

/** A private WebView that hands a signed-in YouTube cookie session straight to the Rust core. */
class YouTubeSignInActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            CookieManager.getInstance().setAcceptCookie(true)
        } catch (_: Exception) {
            Toast.makeText(
                this,
                R.string.account_browser_unavailable,
                Toast.LENGTH_LONG,
            ).show()
            finish()
            return
        }
        setContent {
            SonoraTheme {
                YouTubeSignInScreen(onFinished = ::finish)
            }
        }
    }

    override fun onDestroy() {
        BrowserSessionCleaner.clearAsync { failure ->
            if (failure != null) {
                Log.w("account", "The browser session could not be cleared", failure)
            }
        }
        super.onDestroy()
    }
}

/** The WebView sign-in screen and its profile chooser. */
@Composable
private fun YouTubeSignInScreen(onFinished: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val application = context.applicationContext as SonoraApplication
    val coreClient = application.coreClient
    val scope = rememberCoroutineScope()
    val webView = remember {
        runCatching { WebView(context) }.getOrNull()
    }
    if (webView == null) {
        LaunchedEffectUnavailable(context, onFinished)
        return
    }
    val rejectedMessage = stringResource(R.string.settings_account_rejected)
    var cookieHeader by remember { mutableStateOf("") }
    var handoffCookieHeader by remember { mutableStateOf("") }
    var accounts by remember { mutableStateOf<List<YouTubeAccount>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    @SuppressLint("SetJavaScriptEnabled")
    DisposableEffect(webView) {
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                cookieHeader = browserCookieHeader()
            }
        }
        webView.loadUrl(SIGN_IN_URL)
        onDispose {
            runCatching {
                webView.stopLoading()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
            }
        }
    }

    BackHandler(enabled = !busy) {
        if (webView.canGoBack()) webView.goBack() else onFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.account_sign_in_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.account_sign_in_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (busy) {
            CircularProgressIndicator()
        } else {
            Button(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val selectedCookieHeader = cookieHeader
                            BrowserSessionCleaner.clear(webView)
                            accounts = coreClient.discoverYouTubeAccounts(selectedCookieHeader).accounts
                            handoffCookieHeader = if (accounts.isEmpty()) "" else selectedCookieHeader
                            if (accounts.isEmpty()) {
                                error = rejectedMessage
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = browserFailureMessage(context, failure)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = cookieHeader.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.account_sign_in_continue))
            }
        }
        OutlinedButton(
            onClick = onFinished,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.common_cancel))
        }
        Text(
            text = stringResource(R.string.account_sign_in_fallback),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (accounts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {
                accounts = emptyList()
                handoffCookieHeader = ""
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.settings_account_choose_profile)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEach { account ->
                        TextButton(
                            onClick = {
                                accounts = emptyList()
                                busy = true
                                error = null
                                scope.launch {
                                    try {
                                        val selectedCookieHeader = handoffCookieHeader
                                        BrowserSessionCleaner.clear(webView)
                                        coreClient.signInYouTube(selectedCookieHeader, account.id)
                                        cookieHeader = ""
                                        handoffCookieHeader = ""
                                        webView.stopLoading()
                                        (context as? Activity)?.setResult(
                                            Activity.RESULT_OK,
                                            Intent().putExtra(EXTRA_ACCOUNT_ID, account.id),
                                        )
                                        onFinished()
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        error = browserFailureMessage(context, failure)
                                        busy = false
                                    }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(account.name)
                                account.detail?.let { Text(it) }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = {
                        accounts = emptyList()
                        handoffCookieHeader = ""
                    },
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun LaunchedEffectUnavailable(
    context: android.content.Context,
    onFinished: () -> Unit,
) {
    DisposableEffect(Unit) {
        Toast.makeText(
            context,
            R.string.account_browser_unavailable,
            Toast.LENGTH_LONG,
        ).show()
        onFinished()
        onDispose {}
    }
}

/** Reads only the cookies that apply to YouTube Music. */
private fun browserCookieHeader(): String {
    val raw = try {
        CookieManager.getInstance().getCookie(YOUTUBE_COOKIE_URL)
    } catch (_: Exception) {
        null
    }
    return youTubeCookieHeader(raw)
}

/** Keeps the browser's `name=value` pairs without widening their host scope. */
internal fun youTubeCookieHeader(raw: String?): String = raw.orEmpty()
    .split(';')
    .map { pair -> pair.trim() }
    .filter { pair -> pair.contains('=') && !pair.any(Char::isWhitespace) }
    .map { pair ->
        val name = pair.substringBefore('=')
        val value = pair.substringAfter('=', "")
        if (name.isNotEmpty() && value.isNotEmpty()) "$name=$value" else ""
    }
    .filter(String::isNotEmpty)
    .joinToString("; ")

/** Maps a native or browser failure to a stable message for the sign-in screen. */
private fun browserFailureMessage(context: android.content.Context, failure: Exception): String =
    when (failure) {
        is SonoraCoreException -> when {
            failure.retryable ||
                failure.code == "network" ||
                failure.code == "network_blocked" ||
                failure.code == "rate_limited" -> {
                context.getString(R.string.settings_account_error_network)
            }
            failure.code == "authentication" || failure.code == "provider" -> {
                context.getString(R.string.settings_account_error_rejected)
            }
            failure.code == "storage" -> {
                context.getString(R.string.settings_account_error_storage)
            }
            else -> context.getString(R.string.settings_account_error_unknown)
        }
        else -> failure.message ?: context.getString(R.string.settings_account_error_unknown)
    }

private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
private const val YOUTUBE_COOKIE_URL = "https://music.youtube.com/"

/** The account id returned after the WebView handoff. It carries no credential. */
const val EXTRA_ACCOUNT_ID = "org.sonora.app.extra.YOUTUBE_ACCOUNT_ID"
