package com.zccc.yu.jwc.data

import android.content.Context
import com.zccc.yu.jwc.parse.CurriculumParser
import com.zccc.yu.jwc.update.UpdateLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches and caches structured curriculum JSON files from the standalone static HTTPS host
 * without attaching EAMS/aTrust cookies.
 */
class CurriculumRepository(context: Context) {
    private val dir = File(context.filesDir, "curricula-cache").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")

    // Cookie-less HTTP client so EAMS/aTrust session cookies are never sent to external hosts.
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                if (!req.isHttps) {
                    throw IOException("仅允许 HTTPS 下载培养方案数据")
                }
                chain.proceed(req)
            }
            .build()
    }

    private fun detailFile(relativeFile: String): File {
        val hash = UpdateLogic.sha256Hex(relativeFile.toByteArray(Charsets.UTF_8)).take(24)
        return File(dir, "major_$hash.json")
    }

    fun loadCachedIndex(): CurriculumIndex? = runCatching {
        if (!indexFile.exists()) return null
        CurriculumParser.parseIndex(indexFile.readText(Charsets.UTF_8))
    }.getOrNull()

    fun indexUpdatedAt(): Long = indexFile.takeIf { it.exists() }?.lastModified() ?: 0L

    suspend fun fetchIndex(): CurriculumIndex = withContext(Dispatchers.IO) {
        ensureActive()
        val request = Request.Builder()
            .url(INDEX_URL)
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        val bytes = executeGetBytes(request)
        val text = bytes.toString(Charsets.UTF_8)
        val parsed = CurriculumParser.parseIndex(text)
        if (parsed.entries.isEmpty()) {
            throw IOException("培养方案索引为空")
        }
        writeBytesAtomically(indexFile, bytes)
        parsed
    }

    fun loadCachedDetail(relativeFile: String): CurriculumDetail? = runCatching {
        val file = detailFile(relativeFile)
        if (!file.exists()) return null
        CurriculumParser.parseDetail(file.readText(Charsets.UTF_8))
    }.getOrNull()

    fun detailUpdatedAt(relativeFile: String): Long =
        detailFile(relativeFile).takeIf { it.exists() }?.lastModified() ?: 0L

    suspend fun fetchDetail(
        entry: CurriculumIndexEntry,
        forceRefresh: Boolean = false,
    ): CurriculumDetail = withContext(Dispatchers.IO) {
        ensureActive()
        val file = detailFile(entry.file)
        val expectedSha = entry.sha256.trim()

        if (!forceRefresh && file.exists()) {
            val cached = runCatching {
                val cachedBytes = file.readBytes()
                val shaValid = expectedSha.isBlank() ||
                    UpdateLogic.sha256Hex(cachedBytes).equals(expectedSha, ignoreCase = true)
                if (!shaValid) return@runCatching null
                CurriculumParser.parseDetail(cachedBytes.toString(Charsets.UTF_8))
            }.getOrNull()
            if (cached != null) {
                return@withContext cached
            }
        }

        ensureActive()
        val url = CurriculumParser.buildFileUrl(BASE_URL, entry.file)
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        val bytes = executeGetBytes(request)
        if (expectedSha.isNotBlank() &&
            !UpdateLogic.sha256Hex(bytes).equals(expectedSha, ignoreCase = true)
        ) {
            throw IOException("培养方案校验失败，请重试")
        }

        val text = bytes.toString(Charsets.UTF_8)
        val parsed = CurriculumParser.parseDetail(text)
        writeBytesAtomically(file, bytes)
        parsed
    }

    fun clearCache() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun executeGetBytes(request: Request): ByteArray =
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            response.body?.bytes() ?: throw IOException("响应内容为空")
        }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        dir.mkdirs()
        val tmp = File(dir, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (target.exists()) {
            target.delete()
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        const val BASE_URL = "https://upd.yujwc.zichenccc.cn/database"
        const val INDEX_URL = "$BASE_URL/index.json"
    }
}
