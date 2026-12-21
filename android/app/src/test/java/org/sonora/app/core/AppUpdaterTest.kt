package org.sonora.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins version comparison and ABI asset selection for in-app updates. */
class AppUpdaterTest {
    @Test
    fun parsesAndroidAndPlainVersions() {
        assertEquals(ParsedVersion(0, 6, 0), AppUpdater.parseVersion("android-v0.6.0"))
        assertEquals(ParsedVersion(0, 6, 0), AppUpdater.parseVersion("v0.6.0"))
        assertEquals(ParsedVersion(0, 6, 0), AppUpdater.parseVersion("0.6.0"))
        assertEquals(ParsedVersion(0, 7, 0, "rc.1"), AppUpdater.parseVersion("android-v0.7.0-rc.1"))
        assertNull(AppUpdater.parseVersion("nightly-build"))
    }

    @Test
    fun comparesVersionsProperly() {
        assertTrue(AppUpdater.isNewerVersion("android-v0.7.0", "0.6.0"))
        assertTrue(AppUpdater.isNewerVersion("android-v0.6.1", "0.6.0"))
        assertTrue(AppUpdater.isNewerVersion("android-v1.0.0", "0.9.9"))
        assertTrue(AppUpdater.isNewerVersion("android-v0.7.0", "0.7.0-rc.1"))
        assertFalse(AppUpdater.isNewerVersion("android-v0.6.0", "0.6.0"))
        assertFalse(AppUpdater.isNewerVersion("android-v0.5.9", "0.6.0"))
    }

    @Test
    fun picksLatestAndroidReleaseAndIgnoresDraftsAndDesktopTags() {
        val releases = listOf(
            AppReleaseInfo(tagName = "v0.53.0"),
            AppReleaseInfo(tagName = "android-v0.8.0", draft = true),
            AppReleaseInfo(tagName = "android-v0.5.0"),
            AppReleaseInfo(tagName = "android-v0.7.0"),
            AppReleaseInfo(tagName = "android-v0.6.0"),
        )
        assertEquals("android-v0.7.0", AppUpdater.latestAndroidRelease(releases)?.tagName)
    }

    @Test
    fun picksMatchingAbiBeforeUniversalAndPrefersReleaseSigned() {
        val assets = listOf(
            AppReleaseAsset("sonora-android-v0.7.0-arm64-v8a-debug.apk", 10L, "https://example/a-d"),
            AppReleaseAsset("sonora-android-v0.7.0-arm64-v8a-release.apk", 10L, "https://example/a-r"),
            AppReleaseAsset("sonora-android-v0.7.0-x86_64-release.apk", 10L, "https://example/x-r"),
            AppReleaseAsset("sonora-android-v0.7.0-universal-release.apk", 20L, "https://example/u-r"),
            AppReleaseAsset("sonora-android-v0.7.0-arm64-v8a-release.apk.sha256", 1L, "https://example/sha"),
        )

        val arm = AppUpdater.selectApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("sonora-android-v0.7.0-arm64-v8a-release.apk", arm?.name)
        assertEquals(
            "sonora-android-v0.7.0-arm64-v8a-release.apk.sha256",
            AppUpdater.findChecksumAsset(assets, arm!!)?.name,
        )

        val x86 = AppUpdater.selectApkAsset(assets, listOf("x86_64"))
        assertEquals("sonora-android-v0.7.0-x86_64-release.apk", x86?.name)

        val fallback = AppUpdater.selectApkAsset(assets, listOf("armeabi-v7a"))
        assertEquals("sonora-android-v0.7.0-universal-release.apk", fallback?.name)
    }
}
