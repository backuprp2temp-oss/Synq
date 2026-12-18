package org.sonora.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Keeps the display on while the screen that asks for it is open.
 *
 * The music itself keeps the app alive through its foreground service, so the display is the
 * only thing left to hold. The flag belongs to the window, so it is taken while the screen
 * is composed and given back when the screen is left or the listener says otherwise.
 *
 * @param enabled whether the display should stay on.
 */
@Composable
fun KeepScreenAwake(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(context, enabled) {
        val window = context.findActivity()?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

/**
 * The activity a context belongs to.
 *
 * Compose hands out a themed wrapper rather than the activity itself, so the wrapper is
 * unwrapped to find the window that has to be held awake.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
