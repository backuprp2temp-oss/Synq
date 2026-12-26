package org.sonora.app.core

import android.app.Application
import android.content.Context
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.sonora.app.BuildConfig

/** The shared state of the in-app GitHub Releases updater across startup dialog and Settings. */
sealed interface AppUpdateState {
    /** No update check has run yet. */
    data object Idle : AppUpdateState

    /** Querying GitHub Releases for a newer version. */
    data object Checking : AppUpdateState

    /** The installed build is already up to date. */
    data object UpToDate : AppUpdateState

    /** A newer release is available to download. */
    data class Available(
        val release: AppReleaseInfo,
        val apk: AppReleaseAsset,
        val checksum: AppReleaseAsset?,
    ) : AppUpdateState

    /** Downloading and verifying the update APK. */
    data class Downloading(
        val release: AppReleaseInfo,
        val progress: Float,
    ) : AppUpdateState

    /** The APK is downloaded and verified, ready to pass to Android's installer. */
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val file: File,
        val permissionNeeded: Boolean = false,
    ) : AppUpdateState

    /** Checking, downloading, or verifying the update failed. */
    data class Error(
        val message: String,
        val releaseUrl: String? = null,
    ) : AppUpdateState
}

/**
 * Coordinates automatic startup update checks and manual checks in Settings so both share
 * one state machine, one download, and one dialog prompt per version.
 */
class AppUpdateController(
    private val application: Application,
    private val scope: CoroutineScope,
) {
    private val preferences =
        application.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    private val mutablePromptVisible = MutableStateFlow(false)
    private var autoChecked = false
    private var dismissedVersion: String? = null

    /** The latest updater state observed by Settings and the startup dialog. */
    val state: StateFlow<AppUpdateState> = mutableState.asStateFlow()

    /** Whether the automatic update popup dialog should currently be shown. */
    val promptVisible: StateFlow<Boolean> = mutablePromptVisible.asStateFlow()

    /**
     * Checks GitHub Releases for a newer Android version.
     *
     * When [automatic] is true, runs at most once per cooldown window and stays completely silent
     * when offline, up to date, or when the user already dismissed that version.
     */
    fun checkForUpdates(automatic: Boolean = false) {
        if (automatic) {
            if (autoChecked) return
            val lastCheck = preferences.getLong(KEY_LAST_AUTO_CHECK_MS, 0L)
            if (System.currentTimeMillis() - lastCheck < AUTO_CHECK_COOLDOWN_MS) {
                autoChecked = true
                return
            }
        }
        if (mutableState.value is AppUpdateState.Checking ||
            mutableState.value is AppUpdateState.Downloading
        ) {
            return
        }
        if (automatic) {
            autoChecked = true
            preferences.edit().putLong(KEY_LAST_AUTO_CHECK_MS, System.currentTimeMillis()).apply()
        }
        val previous = mutableState.value
        if (!automatic) {
            mutableState.value = AppUpdateState.Checking
        }
        scope.launch {
            when (val result = AppUpdater.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpToDate -> {
                    mutableState.value = AppUpdateState.UpToDate
                    mutablePromptVisible.value = false
                }
                is UpdateCheckResult.Available -> {
                    mutableState.value = AppUpdateState.Available(
                        release = result.release,
                        apk = result.apk,
                        checksum = result.checksum,
                    )
                    if (automatic && result.release.version != dismissedVersion) {
                        mutablePromptVisible.value = true
                    }
                }
                is UpdateCheckResult.Failed -> {
                    mutableState.value = if (automatic) {
                        previous
                    } else {
                        AppUpdateState.Error(message = result.message)
                    }
                }
            }
        }
    }

    /** Downloads and verifies the pending update APK into app cache. */
    fun downloadUpdate() {
        val current = mutableState.value as? AppUpdateState.Available ?: return
        mutableState.value = AppUpdateState.Downloading(release = current.release, progress = 0f)
        scope.launch {
            try {
                val file = AppUpdater.downloadAndVerify(
                    context = application,
                    apk = current.apk,
                    checksum = current.checksum,
                    onProgress = { progress ->
                        mutableState.value = AppUpdateState.Downloading(
                            release = current.release,
                            progress = progress,
                        )
                    },
                )
                mutableState.value = AppUpdateState.ReadyToInstall(
                    release = current.release,
                    file = file,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.value = AppUpdateState.Error(
                    message = error.message ?: "Download failed",
                    releaseUrl = current.release.htmlUrl,
                )
            }
        }
    }

    /** Records whether Android asked for unknown-app install permission first. */
    fun setInstallPermissionNeeded(needed: Boolean) {
        val current = mutableState.value as? AppUpdateState.ReadyToInstall ?: return
        mutableState.value = current.copy(permissionNeeded = needed)
    }

    /** Hides the startup update popup for the current version without cancelling downloads. */
    fun dismissPrompt() {
        val version = when (val current = mutableState.value) {
            is AppUpdateState.Available -> current.release.version
            is AppUpdateState.ReadyToInstall -> current.release.version
            else -> null
        }
        if (version != null) {
            dismissedVersion = version
        }
        mutablePromptVisible.value = false
    }

    companion object {
        private const val PREFERENCES = "sonora_updater"
        private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
        private const val AUTO_CHECK_COOLDOWN_MS = 12L * 60L * 60L * 1000L
    }
}
