package org.sonora.app.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * The permission the app needs to read the songs on the device.
 *
 * Android asks for one permission from version 13 on, and for the older one before it, so
 * the app asks for whichever the device knows.
 */
object LocalAudioPermission {
    /** The permission Android asks for on this version. */
    val name: String
        get() = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                Manifest.permission.READ_MEDIA_AUDIO
            }
            else -> Manifest.permission.READ_EXTERNAL_STORAGE
        }

    /** Whether the app may read the songs on the device. */
    fun granted(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        name,
    ) == PackageManager.PERMISSION_GRANTED
}
