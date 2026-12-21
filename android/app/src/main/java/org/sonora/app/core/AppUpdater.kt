package org.sonora.app.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the Android app looks for published releases. */
internal const val GITHUB_RELEASES_API =
    "https://api.github.com/repos/backuprp2temp-oss/sonora-android/releases?per_page=10"

/** Tag prefix used exclusively by Android releases in this repository. */
internal const val ANDROID_TAG_PREFIX = "android-v"

/** One downloadable asset attached to a GitHub release. */
@Serializable
data class AppReleaseAsset(
    val name: String,
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val downloadUrl: String,
)

/** One GitHub release relevant to the Android app. */
@Serializable
data class AppReleaseInfo(
    @SerialName("tag_name")
    val tagName: String,
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<AppReleaseAsset> = emptyList(),
) {
    /** The semantic version portion of [tagName] without `android-v` or `v`. */
    val version: String
        get() = tagName.removePrefix(ANDROID_TAG_PREFIX).removePrefix("v")
}

/** The result of checking GitHub Releases for a newer Android build. */
sealed interface UpdateCheckResult {
    /** The installed build matches or is newer than the latest published release. */
    data object UpToDate : UpdateCheckResult

    /** A newer Android release is available to download. */
    data class Available(
        val release: AppReleaseInfo,
        val apk: AppReleaseAsset,
        val checksum: AppReleaseAsset?,
    ) : UpdateCheckResult

    /** The update check could not complete. */
    data class Failed(val message: String) : UpdateCheckResult
}

/** Outcome of attempting to open Android's package installer for a downloaded APK. */
sealed interface InstallLaunchResult {
    /** Android's installer screen was launched. */
    data object Started : InstallLaunchResult

    /** The user must allow installing unknown apps from Sonora before installing. */
    data class NeedsPermission(val settingsIntent: Intent) : InstallLaunchResult

    /** Launching the installer failed unexpectedly. */
    data class Failed(val message: String) : InstallLaunchResult
}

/** Parsed numeric version for deterministic comparison. */
data class ParsedVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: String = "",
) : Comparable<ParsedVersion> {
    override fun compareTo(other: ParsedVersion): Int {
        val majorCmp = major.compareTo(other.major)
        if (majorCmp != 0) return majorCmp
        val minorCmp = minor.compareTo(other.minor)
        if (minorCmp != 0) return minorCmp
        val patchCmp = patch.compareTo(other.patch)
        if (patchCmp != 0) return patchCmp
        return when {
            prerelease.isEmpty() && other.prerelease.isEmpty() -> 0
            prerelease.isEmpty() -> 1
            other.prerelease.isEmpty() -> -1
            else -> prerelease.compareTo(other.prerelease)
        }
    }
}

/** Checks GitHub Releases, verifies checksums, and hands APK updates to Android. */
object AppUpdater {
    private val json = Json { ignoreUnknownKeys = true }
    private val versionRegex = Regex("""^(?:android-)?v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$""")

    /** Parses an `android-vX.Y.Z`, `vX.Y.Z`, or `X.Y.Z` tag into numeric components. */
    fun parseVersion(raw: String): ParsedVersion? {
        val match = versionRegex.matchEntire(raw.trim()) ?: return null
        return ParsedVersion(
            major = match.groupValues[1].toIntOrNull() ?: return null,
            minor = match.groupValues[2].toIntOrNull() ?: return null,
            patch = match.groupValues[3].toIntOrNull() ?: return null,
            prerelease = match.groupValues[4],
        )
    }

    /** Returns true when [candidate] represents a strictly newer version than [current]. */
    fun isNewerVersion(candidate: String, current: String): Boolean {
        val parsedCandidate = parseVersion(candidate) ?: return false
        val parsedCurrent = parseVersion(current) ?: return false
        return parsedCandidate > parsedCurrent
    }

    /**
     * Picks the newest valid Android release from a GitHub Releases response.
     *
     * Draft releases and non-Android tags are ignored so desktop tags never trigger
     * a bogus Android update prompt.
     */
    fun latestAndroidRelease(releases: List<AppReleaseInfo>): AppReleaseInfo? =
        releases
            .filter { !it.draft && it.tagName.startsWith(ANDROID_TAG_PREFIX) }
            .filter { parseVersion(it.tagName) != null }
            .maxWithOrNull(compareBy { parseVersion(it.tagName) })

    /**
     * Chooses the best APK asset for [supportedAbis], preferring release-signed builds
     * and the narrowest matching ABI before falling back to a universal APK.
     */
    fun selectApkAsset(
        assets: List<AppReleaseAsset>,
        supportedAbis: List<String>,
    ): AppReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null

        fun rank(asset: AppReleaseAsset): Pair<Int, Int> {
            val lower = asset.name.lowercase()
            val signedRank = if ("-debug." in lower) 1 else 0
            val abiIndex = supportedAbis.indexOfFirst { abi -> abi.lowercase() in lower }
            val abiRank = when {
                abiIndex >= 0 -> abiIndex
                "universal" in lower -> supportedAbis.size
                "arm64" !in lower && "x86_64" !in lower && "armeabi" !in lower -> supportedAbis.size + 1
                else -> supportedAbis.size + 10
            }
            return abiRank to signedRank
        }

        val best = apks.minWithOrNull(compareBy({ rank(it).first }, { rank(it).second })) ?: return null
        return if (rank(best).first >= supportedAbis.size + 10) null else best
    }

    /** Finds the matching `.sha256` sidecar asset for [apk], when published. */
    fun findChecksumAsset(
        assets: List<AppReleaseAsset>,
        apk: AppReleaseAsset,
    ): AppReleaseAsset? = assets.firstOrNull { it.name == "${apk.name}.sha256" }

    /** Fetches the latest Android release metadata from GitHub. */
    suspend fun checkForUpdate(
        currentVersion: String,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val payload = fetchText(GITHUB_RELEASES_API)
            val releases = json.decodeFromString<List<AppReleaseInfo>>(payload)
            val latest = latestAndroidRelease(releases) ?: return@withContext UpdateCheckResult.UpToDate
            if (!isNewerVersion(latest.tagName, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }
            val apk = selectApkAsset(latest.assets, supportedAbis)
                ?: return@withContext UpdateCheckResult.Failed("No compatible APK found for this device")
            val checksum = findChecksumAsset(latest.assets, apk)
            UpdateCheckResult.Available(release = latest, apk = apk, checksum = checksum)
        } catch (error: Exception) {
            UpdateCheckResult.Failed(error.message ?: "Unable to check for updates")
        }
    }

    /**
     * Downloads [apk] into the app's cache folder and verifies its SHA-256 checksum
     * whenever [checksum] is available.
     */
    suspend fun downloadAndVerify(
        context: Context,
        apk: AppReleaseAsset,
        checksum: AppReleaseAsset?,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clear stale cached APKs so updates never pile up inside app cache.
        updatesDir.listFiles()?.forEach { old ->
            if (old.name != apk.name) old.delete()
        }

        val target = File(updatesDir, apk.name)
        val temp = File(updatesDir, "${apk.name}.part")
        if (temp.exists()) temp.delete()

        val connection = (URL(apk.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Sonora-Android/${Build.VERSION.RELEASE}")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Download failed with HTTP $status")
            }
            val total = if (connection.contentLengthLong > 0L) {
                connection.contentLengthLong
            } else {
                apk.size
            }
            var copied = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0L) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        } finally {
            connection.disconnect()
        }

        if (checksum != null) {
            val expected = fetchText(checksum.downloadUrl).trim().split(Regex("\\s+")).firstOrNull()?.lowercase()
            if (!expected.isNullOrBlank()) {
                val actual = sha256(temp).lowercase()
                if (actual != expected) {
                    temp.delete()
                    throw SecurityException("SHA-256 verification failed")
                }
            }
        }

        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        onProgress(1f)
        target
    }

    /** Hands a downloaded APK to Android's system package installer. */
    fun launchInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return InstallLaunchResult.NeedsPermission(intent)
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Started
        } catch (error: Exception) {
            InstallLaunchResult.Failed(error.message ?: "Could not open package installer")
        }
    }

    private fun fetchText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Sonora-Android/${Build.VERSION.RELEASE}")
        }
        return try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("GitHub responded with HTTP $status")
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
}
