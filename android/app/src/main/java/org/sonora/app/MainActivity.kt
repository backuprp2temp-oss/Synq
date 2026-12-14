package org.sonora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.sonora.app.ui.SonoraApp
import org.sonora.app.ui.theme.SonoraTheme

/** Hosts the edge-to-edge Compose shell. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SonoraTheme {
                SonoraApp()
            }
        }
    }
}
