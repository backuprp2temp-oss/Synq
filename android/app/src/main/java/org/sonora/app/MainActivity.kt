package org.sonora.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.sonora.app.core.AppLocale
import org.sonora.app.playback.PoTokenHelper
import org.sonora.app.ui.SonoraApp
import org.sonora.app.ui.theme.SonoraTheme

/** Hosts the edge-to-edge Compose shell. */
class MainActivity : ComponentActivity() {
    private var navigationRequest by mutableStateOf<NavigationRequest?>(null)

    override fun attachBaseContext(newBase: Context) {
        // The app draws itself in the language the listener chose, which Android only knows
        // how to do per app from version 13 on, so the app wraps its own context.
        super.attachBaseContext(AppLocale.wrap(newBase, AppLocale.chosen(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge()
        PoTokenHelper.attachHost(this)
        navigationRequest = consumeNavigationRequest(intent)
        setContent {
            val settings by (application as SonoraApplication).appSettings.state
                .collectAsStateWithLifecycle()
            SonoraTheme(
                theme = settings.theme,
                dynamicColor = settings.dynamicColor,
            ) {
                SonoraApp(navigationRequest)
            }
        }
    }

    override fun onDestroy() {
        PoTokenHelper.detachHost()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navigationRequest = consumeNavigationRequest(intent)
    }

    private fun consumeNavigationRequest(intent: Intent): NavigationRequest {
        val request = NavigationRequest.from(intent)
        intent.removeExtra(EXTRA_OPEN_NOW_PLAYING)
        intent.removeExtra(EXTRA_OPEN_QUEUE)
        intent.removeExtra(Intent.EXTRA_TEXT)
        if (intent.action == Intent.ACTION_VIEW) {
            intent.data = null
        }
        return request
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "org.sonora.app.extra.OPEN_NOW_PLAYING"
        const val EXTRA_OPEN_QUEUE = "org.sonora.app.extra.OPEN_QUEUE"
    }
}

/** One navigation request delivered to the Compose shell. */
class NavigationRequest private constructor(
    val openNowPlaying: Boolean,
    val openQueue: Boolean,
    val sharedLink: String?,
) {
    companion object {
        /** Reads the navigation destinations and shared links carried by an activity intent. */
        fun from(intent: Intent): NavigationRequest {
            val link = when (intent.action) {
                Intent.ACTION_VIEW -> intent.dataString
                Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::extractUrl)
                else -> null
            }?.takeIf { it.isNotBlank() }
            return NavigationRequest(
                openNowPlaying = intent.getBooleanExtra(
                    MainActivity.EXTRA_OPEN_NOW_PLAYING,
                    false,
                ),
                openQueue = intent.getBooleanExtra(
                    MainActivity.EXTRA_OPEN_QUEUE,
                    false,
                ),
                sharedLink = link,
            )
        }

        private fun extractUrl(text: String): String {
            val match = Regex("https?://\\S+|[a-z]+://\\S+").find(text)
            return match?.value?.trimEnd('.', ',', ')', ']') ?: text.trim()
        }
    }
}
