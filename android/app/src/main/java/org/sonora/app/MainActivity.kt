package org.sonora.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.sonora.app.ui.SonoraApp
import org.sonora.app.ui.theme.SonoraTheme

/** Hosts the edge-to-edge Compose shell. */
class MainActivity : ComponentActivity() {
    private var navigationRequest by mutableStateOf<NavigationRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navigationRequest = consumeNavigationRequest(intent)
    }

    private fun consumeNavigationRequest(intent: Intent): NavigationRequest {
        val request = NavigationRequest.from(intent)
        intent.removeExtra(EXTRA_OPEN_NOW_PLAYING)
        intent.removeExtra(EXTRA_OPEN_QUEUE)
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
) {
    companion object {
        /** Reads the navigation destinations carried by an activity intent. */
        fun from(intent: Intent): NavigationRequest = NavigationRequest(
            openNowPlaying = intent.getBooleanExtra(
                MainActivity.EXTRA_OPEN_NOW_PLAYING,
                false,
            ),
            openQueue = intent.getBooleanExtra(
                MainActivity.EXTRA_OPEN_QUEUE,
                false,
            ),
        )
    }
}
