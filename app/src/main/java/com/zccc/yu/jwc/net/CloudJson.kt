package com.zccc.yu.jwc.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.zccc.yu.jwc.update.UpdateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Public JSON only. No EAMS cookies, disk cache or APK download timeouts. */
class CloudJson internal constructor(
    private val online: () -> Boolean,
    private val download: (String) -> String,
) {
    suspend fun <T> fetch(file: String, parse: (String) -> T): Result<T> = withContext(Dispatchers.IO) {
        if (!online()) return@withContext Result.failure(IOException("当前无网络连接"))
        var failure: Exception? = null
        for (manifest in listOf(UpdateLogic.PRIMARY_MANIFEST_URL, UpdateLogic.FALLBACK_MANIFEST_URL)) {
            ensureActive()
            try {
                val url = manifest.substringBeforeLast('/') + "/" + file
                val result = parse(download(url))
                ensureActive()
                return@withContext Result.success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
        }
        Result.failure(failure ?: IOException("无法获取云端配置"))
    }

    companion object {
        fun create(context: Context): CloudJson {
            val network = context.getSystemService(ConnectivityManager::class.java)
            val http by lazy {
                OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).followRedirects(false).build()
            }
            return CloudJson(
                online = {
                    val capabilities = network?.activeNetwork?.let(network::getNetworkCapabilities)
                    capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                },
                download = { url ->
                    val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
                    require(request.isHttps)
                    http.newCall(request).execute().use { response ->
                        if (response.code != 200) throw IOException("HTTP ${response.code}")
                        val source = requireNotNull(response.body).source()
                        require(!source.request(128 * 1024L + 1))
                        source.readUtf8()
                    }
                },
            )
        }
    }
}
