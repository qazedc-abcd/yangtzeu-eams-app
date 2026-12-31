package com.zccc.yu.jwc.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.edit
import com.zccc.yu.jwc.update.UpdateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Public school data only. Never use EAMS cookies or its login/sync queue. */
class ScheduleRepository internal constructor(
    cached: String?,
    private val online: () -> Boolean,
    private val download: (String) -> String,
    private val persist: (String) -> Unit,
) {
    private val current = MutableStateFlow(ScheduleDocument.restored(cached))
    val document = current.asStateFlow()
    private val lock = Mutex()

    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!online()) return@withLock false
            for (manifest in listOf(UpdateLogic.PRIMARY_MANIFEST_URL, UpdateLogic.FALLBACK_MANIFEST_URL)) {
                ensureActive()
                val url = manifest.substringBeforeLast('/') + "/schedule.json"
                val (raw, next) = try {
                    val raw = download(url)
                    raw to ScheduleDocument.parse(raw)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
                ensureActive()
                if (next.revision < current.value.revision) continue
                if (next.revision == current.value.revision) return@withLock false
                persist(raw)
                current.value = next
                return@withLock true
            }
            false
        }
    }

    companion object {
        fun create(context: Context): ScheduleRepository {
            val network = context.getSystemService(ConnectivityManager::class.java)
            val storage = context.getSharedPreferences("school_schedule", Context.MODE_PRIVATE)
            val http by lazy {
                OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).followRedirects(false).build()
            }
            return ScheduleRepository(
                cached = storage.getString("document", null),
                online = {
                    val capabilities = network?.activeNetwork?.let(network::getNetworkCapabilities)
                    capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                },
                download = { url ->
                    val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
                    require(request.isHttps)
                    http.newCall(request).execute().use { response ->
                        require(response.code == 200)
                        val source = requireNotNull(response.body).source()
                        require(!source.request(128 * 1024L + 1))
                        source.readUtf8()
                    }
                },
                persist = { storage.edit { putString("document", it) } },
            )
        }
    }
}
