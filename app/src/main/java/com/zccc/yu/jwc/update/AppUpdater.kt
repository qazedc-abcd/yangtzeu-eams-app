package com.zccc.yu.jwc.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdater {
    // Dedicated HTTP client without WebViewCookieJar so EAMS/aTrust cookies are never leaked.
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (!request.isHttps) {
                    throw IOException("Only HTTPS URLs are allowed")
                }
                chain.proceed(request)
            }
            .build()
    }

    fun currentVersionCode(context: Context): Long {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        return PackageInfoCompat.getLongVersionCode(pi)
    }

    fun currentVersionName(context: Context): String {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        return pi.versionName.orEmpty()
    }

    suspend fun fetchUpdateInfo(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        val manifestUrls = listOf(
            UpdateLogic.PRIMARY_MANIFEST_URL,
            UpdateLogic.FALLBACK_MANIFEST_URL,
        ).filter { UpdateLogic.isValidHttpsUrl(it) }

        var lastError: Throwable? = null
        for (url in manifestUrls) {
            ensureActive()
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

                val bodyText = http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    response.body?.string() ?: throw IOException("Empty response body")
                }

                return@withContext Result.success(parseManifest(bodyText))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IOException("No valid HTTPS manifest URL"))
    }

    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetName = "update-${info.versionCode}.apk"

        dir.listFiles()?.forEach { file ->
            if (file.isFile &&
                file.name != targetName &&
                (file.name.endsWith(".apk") || file.name.endsWith(".part"))
            ) {
                file.delete()
            }
        }

        val finalFile = File(dir, targetName)
        val expectedSha = info.sha256.trim()
        if (finalFile.exists()) {
            val cachedValid = if (expectedSha.isBlank()) {
                finalFile.length() > 0L
            } else {
                runCatching {
                    fileSha256Hex(finalFile).equals(expectedSha, ignoreCase = true)
                }.getOrDefault(false)
            }
            if (cachedValid) {
                val len = finalFile.length()
                onProgress(len, len)
                return@withContext Result.success(finalFile)
            } else {
                finalFile.delete()
            }
        }

        val urls = UpdateLogic.selectDownloadUrls(info)
        if (urls.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No valid HTTPS download URL"))
        }

        var lastError: Throwable? = null
        for (url in urls) {
            ensureActive()
            val partFile = File(dir, "$targetName.part")
            partFile.delete()
            try {
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .build()

                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty response body")
                    val contentLength = body.contentLength()
                    val totalBytes = if (contentLength > 0L) contentLength else info.sizeBytes.coerceAtLeast(0L)

                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(8192)
                    var downloadedBytes = 0L
                    var lastReportAt = 0L

                    onProgress(0L, totalBytes)
                    body.byteStream().use { input ->
                        partFile.outputStream().use { output ->
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read > 0) {
                                    output.write(buffer, 0, read)
                                    digest.update(buffer, 0, read)
                                    downloadedBytes += read
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastReportAt >= 80L) {
                                        lastReportAt = now
                                        onProgress(downloadedBytes, totalBytes)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloadedBytes <= 0L) {
                        throw IOException("Downloaded file is empty")
                    }

                    if (expectedSha.isNotBlank()) {
                        val actualSha = UpdateLogic.bytesToHex(digest.digest())
                        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                            throw IOException("SHA-256 mismatch")
                        }
                    }

                    if (finalFile.exists()) {
                        finalFile.delete()
                    }
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }

                    val finalLen = finalFile.length()
                    onProgress(finalLen, finalLen)
                    return@withContext Result.success(finalFile)
                }
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (t: Throwable) {
                partFile.delete()
                lastError = t
            }
        }

        Result.failure(lastError ?: IOException("Failed to download update APK"))
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun buildInstallPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun parseManifest(raw: String): UpdateInfo {
        val json = JSONObject(raw)
        val versionCode = json.optLong("versionCode", 0L)
        val versionName = json.safeString("versionName").trim()
        if (versionCode <= 0L || versionName.isBlank()) {
            throw IllegalStateException("Invalid update manifest")
        }

        val noticeObj = json.optJSONObject("notice")
        val notice = noticeObj?.let { n ->
            val id = n.safeString("id").trim()
            val title = n.safeString("title").trim()
            val message = n.safeString("message").trim()
            val noticeUrl = n.safeString("url").trim()
            if (id.isNotBlank() && (title.isNotBlank() || message.isNotBlank())) {
                CloudNotice(
                    id = id,
                    title = title,
                    message = message,
                    url = noticeUrl,
                )
            } else {
                null
            }
        }

        return UpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = json.safeString("apkUrl").trim(),
            fallbackUrl = json.safeString("fallbackUrl").trim(),
            sha256 = json.safeString("sha256").trim(),
            sizeBytes = json.optLong("sizeBytes", 0L),
            releaseNotes = json.safeString("releaseNotes"),
            forceUpdate = json.optBoolean("forceUpdate", false),
            minSupportedVersionCode = json.optLong("minSupportedVersionCode", 0L),
            notice = notice,
        )
    }

    private fun fileSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return UpdateLogic.bytesToHex(digest.digest())
    }

    private fun JSONObject.safeString(key: String): String =
        if (isNull(key)) "" else optString(key, "")
}
