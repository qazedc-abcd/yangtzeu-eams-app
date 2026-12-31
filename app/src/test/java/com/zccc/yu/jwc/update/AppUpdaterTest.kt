package com.zccc.yu.jwc.update

import com.zccc.yu.jwc.net.CloudJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun versionChecksSkipOfflineAndReadFreshManifestOnEachReturn() = runBlocking {
        var online = false
        var version = 36
        val calls = mutableListOf<String>()
        val updater = AppUpdater(CloudJson({ online }) { url ->
            calls += url
            if (url == UpdateLogic.PRIMARY_MANIFEST_URL) "<html>bad response</html>"
            else """{"versionCode":$version,"versionName":"v$version","apkUrl":"https://example.org/app.apk"}"""
        })
        assertTrue(updater.fetchUpdateInfo().isFailure)
        assertTrue(calls.isEmpty())
        online = true
        assertEquals(36L, updater.fetchUpdateInfo().getOrThrow().versionCode)
        version++
        assertEquals(37L, updater.fetchUpdateInfo().getOrThrow().versionCode)
        val attempt = listOf(UpdateLogic.PRIMARY_MANIFEST_URL, UpdateLogic.FALLBACK_MANIFEST_URL)
        assertEquals(attempt + attempt, calls)
    }


    private fun sampleInfo(
        versionCode: Long = 30L,
        versionName: String = "0.9.0",
        apkUrl: String = "https://upd.yujwc.zichenccc.cn/app-0.9.0.apk",
        fallbackUrl: String = "https://yujwc.zichenccc.cn/app-0.9.0.apk",
        forceUpdate: Boolean = false,
        minSupportedVersionCode: Long = 0L,
    ) = UpdateInfo(
        versionCode = versionCode,
        versionName = versionName,
        apkUrl = apkUrl,
        fallbackUrl = fallbackUrl,
        forceUpdate = forceUpdate,
        minSupportedVersionCode = minSupportedVersionCode,
    )

    @Test
    fun hasUpdateChecksVersionCodeStrictly() {
        val info = sampleInfo(versionCode = 28L)
        assertTrue(UpdateLogic.hasUpdate(27L, info))
        assertFalse(UpdateLogic.hasUpdate(28L, info))
        assertFalse(UpdateLogic.hasUpdate(29L, info))
    }

    @Test
    fun isForcedHandlesFlagAndMinSupportedVersion() {
        val flagged = sampleInfo(versionCode = 30L, forceUpdate = true)
        assertTrue(UpdateLogic.isForced(27L, flagged))
        assertFalse(UpdateLogic.isForced(30L, flagged))

        val minSupported = sampleInfo(versionCode = 30L, minSupportedVersionCode = 28L)
        assertTrue(UpdateLogic.isForced(27L, minSupported))
        assertFalse(UpdateLogic.isForced(28L, minSupported))
        assertFalse(UpdateLogic.isForced(29L, minSupported))
        assertFalse(UpdateLogic.isForced(30L, minSupported))

        val noMin = sampleInfo(versionCode = 30L, minSupportedVersionCode = 0L)
        assertFalse(UpdateLogic.isForced(27L, noMin))
    }

    @Test
    fun shouldPromptUpdateRespectsIgnoreForceAndManual() {
        val normal = sampleInfo(versionCode = 30L)
        // Normal update, not ignored
        assertTrue(UpdateLogic.shouldPromptUpdate(27L, 0L, normal, manual = false))
        assertTrue(UpdateLogic.shouldPromptUpdate(27L, 29L, normal, manual = false))
        // Normal update, ignored
        assertFalse(UpdateLogic.shouldPromptUpdate(27L, 30L, normal, manual = false))
        // Manual check overrides ignored
        assertTrue(UpdateLogic.shouldPromptUpdate(27L, 30L, normal, manual = true))
        // Forced update overrides ignored
        val forced = sampleInfo(versionCode = 30L, forceUpdate = true)
        assertTrue(UpdateLogic.shouldPromptUpdate(27L, 30L, forced, manual = false))
        val minForced = sampleInfo(versionCode = 30L, minSupportedVersionCode = 28L)
        assertTrue(UpdateLogic.shouldPromptUpdate(27L, 30L, minForced, manual = false))
        // No update never prompts even when manual
        assertFalse(UpdateLogic.shouldPromptUpdate(30L, 0L, normal, manual = true))
        assertFalse(UpdateLogic.shouldPromptUpdate(31L, 0L, forced, manual = true))
    }

    @Test
    fun isValidHttpsUrlValidatesSchemeHostAndWhitespace() {
        assertTrue(UpdateLogic.isValidHttpsUrl("https://upd.yujwc.zichenccc.cn/update.json"))
        assertTrue(UpdateLogic.isValidHttpsUrl("HTTPS://yujwc.zichenccc.cn/app.apk"))

        assertFalse(UpdateLogic.isValidHttpsUrl(null))
        assertFalse(UpdateLogic.isValidHttpsUrl(""))
        assertFalse(UpdateLogic.isValidHttpsUrl("   "))
        assertFalse(UpdateLogic.isValidHttpsUrl("http://upd.yujwc.zichenccc.cn/update.json"))
        assertFalse(UpdateLogic.isValidHttpsUrl("file:///sdcard/app.apk"))
        assertFalse(UpdateLogic.isValidHttpsUrl("https:///update.json"))
        assertFalse(UpdateLogic.isValidHttpsUrl(" https://upd.yujwc.zichenccc.cn/update.json"))
        assertFalse(UpdateLogic.isValidHttpsUrl("https://upd.yujwc.zichenccc.cn/update.json\n"))
        assertFalse(UpdateLogic.isValidHttpsUrl("https://upd.yujwc.zichenccc.cn/a b.apk"))
        assertFalse(UpdateLogic.isValidHttpsUrl("https://upd.yujwc.zichenccc.cn/a\u0000b.apk"))
    }

    @Test
    fun selectDownloadUrlsTrimsFiltersAndDeduplicates() {
        val info = sampleInfo(
            apkUrl = "  https://upd.yujwc.zichenccc.cn/app.apk  ",
            fallbackUrl = "http://insecure.example.com/app.apk",
        )
        assertEquals(
            listOf("https://upd.yujwc.zichenccc.cn/app.apk"),
            UpdateLogic.selectDownloadUrls(info),
        )

        val duplicate = sampleInfo(
            apkUrl = "https://upd.yujwc.zichenccc.cn/app.apk",
            fallbackUrl = " https://upd.yujwc.zichenccc.cn/app.apk ",
        )
        assertEquals(
            listOf("https://upd.yujwc.zichenccc.cn/app.apk"),
            UpdateLogic.selectDownloadUrls(duplicate),
        )

        val both = sampleInfo(
            apkUrl = "https://upd.yujwc.zichenccc.cn/app.apk",
            fallbackUrl = "https://yujwc.zichenccc.cn/app.apk",
        )
        assertEquals(
            listOf(
                "https://upd.yujwc.zichenccc.cn/app.apk",
                "https://yujwc.zichenccc.cn/app.apk",
            ),
            UpdateLogic.selectDownloadUrls(both),
        )
    }

    @Test
    fun sha256HexComputesLowercaseDigest() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            UpdateLogic.sha256Hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateLogic.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
    }

    @Test
    fun formatByteSizeFormatsHumanReadableUnits() {
        assertEquals("", UpdateLogic.formatByteSize(0L))
        assertEquals("", UpdateLogic.formatByteSize(-512L))
        assertEquals("512 B", UpdateLogic.formatByteSize(512L))
        assertEquals("1.0 KB", UpdateLogic.formatByteSize(1024L))
        assertEquals("1.5 KB", UpdateLogic.formatByteSize(1536L))
        assertEquals("1.0 MB", UpdateLogic.formatByteSize(1024L * 1024L))
        assertEquals("12.5 MB", UpdateLogic.formatByteSize(12L * 1024L * 1024L + 512L * 1024L))
    }
}
