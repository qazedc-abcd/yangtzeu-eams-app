package com.zichen.yueams.update

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

data class CloudNotice(
    val id: String,
    val title: String,
    val message: String,
    val url: String,
)

data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val fallbackUrl: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val minSupportedVersionCode: Long = 0L,
    val notice: CloudNotice? = null,
)

object UpdateLogic {
    const val PRIMARY_MANIFEST_URL = "https://upd.yujwc.zichenccc.cn/update.json"
    const val FALLBACK_MANIFEST_URL = "https://yujwc.zichenccc.cn/update.json"
    const val CHECK_COOLDOWN_MS = 12L * 3600L * 1000L

    private const val HEX_CHARS = "0123456789abcdef"

    fun isValidHttpsUrl(url: String?): Boolean {
        if (url.isNullOrEmpty()) return false
        if (url.any { it.isWhitespace() || it.isISOControl() }) return false
        return runCatching {
            val uri = URI(url)
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun hasUpdate(currentVersionCode: Long, info: UpdateInfo): Boolean =
        info.versionCode > currentVersionCode

    fun isForced(currentVersionCode: Long, info: UpdateInfo): Boolean =
        hasUpdate(currentVersionCode, info) &&
            (info.forceUpdate || (info.minSupportedVersionCode > 0L && currentVersionCode < info.minSupportedVersionCode))

    fun shouldPromptUpdate(
        currentVersionCode: Long,
        ignoredVersionCode: Long,
        info: UpdateInfo,
        manual: Boolean,
    ): Boolean {
        if (!hasUpdate(currentVersionCode, info)) return false
        if (manual || isForced(currentVersionCode, info)) return true
        return info.versionCode != ignoredVersionCode
    }

    fun selectDownloadUrls(info: UpdateInfo): List<String> =
        listOf(info.apkUrl, info.fallbackUrl)
            .map { it.trim() }
            .filter { isValidHttpsUrl(it) }
            .distinct()

    fun sha256Hex(bytes: ByteArray): String =
        bytesToHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    internal fun bytesToHex(digest: ByteArray): String {
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xff
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0f])
        }
        return sb.toString()
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        if (bytes < 1024L) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
