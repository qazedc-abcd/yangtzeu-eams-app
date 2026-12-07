package com.zichen.yueams.net

import android.content.Context
import android.webkit.WebSettings
import com.zichen.yueams.data.RequestLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class SessionExpiredException : IOException("登录已失效，请重新登录")

class ServerUnavailableException(cause: Throwable? = null) : IOException(
    "无法连接教务系统（夜间等封闭时段服务器会关闭，可先查看离线缓存）",
    cause,
)

/**
 * Minimal EAMS client. All requests are serialized and spaced out, because EAMS answers
 * "请不要过快点击" when it is hit too quickly.
 */
class EamsClient(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val userAgent: String = Eams.DESKTOP_UA

    private val http = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val mutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun get(path: String, params: Map<String, String> = emptyMap(), ajax: Boolean = true): String {
        val url = (Eams.BASE + path).toHttpUrl().newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
            if (ajax) {
                addQueryParameter("_", System.currentTimeMillis().toString())
                addQueryParameter("sf_request_type", "ajax")
            }
        }.build()
        return execute(Request.Builder().url(url).get(), ajax)
    }

    suspend fun post(path: String, form: Map<String, String>, query: Map<String, String> = emptyMap(), ajax: Boolean = true): String {
        val url = (Eams.BASE + path).toHttpUrl().newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
            if (ajax) addQueryParameter("sf_request_type", "ajax")
        }.build()
        val body = FormBody.Builder().apply { form.forEach { (k, v) -> add(k, v) } }.build()
        return execute(Request.Builder().url(url).post(body), ajax)
    }

    private suspend fun execute(builder: Request.Builder, ajax: Boolean): String = withContext(Dispatchers.IO) {
        builder.header("User-Agent", userAgent)
            .header("Referer", Eams.HOME)
            .header("Accept-Language", "zh-CN,zh;q=0.9")
        if (ajax) builder.header("X-Requested-With", "XMLHttpRequest")
        val request = builder.build()
        val reqLabel = "${request.method} ${request.url.encodedPath}"
        mutex.withLock {
            for (attempt in 0 until 3) {
                val wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastRequestAt)
                if (wait > 0) delay(wait)
                lastRequestAt = System.currentTimeMillis()
                val body = try {
                    http.newCall(request).execute().use { resp ->
                        val finalUrl = resp.request.url
                        val text = resp.body?.string().orEmpty()
                        RequestLog.record("$reqLabel -> HTTP ${resp.code} (${finalUrl.host}${finalUrl.encodedPath}, ${text.length}B)")
                        if (resp.code == 401 || resp.code == 403) throw SessionExpiredException()
                        if (resp.code in 502..504) throw ServerUnavailableException()
                        if (finalUrl.host != Eams.HOST || finalUrl.encodedPath.contains("login.action")) {
                            throw SessionExpiredException()
                        }
                        if (!resp.isSuccessful) throw IOException("教务系统返回 HTTP ${resp.code}")
                        text
                    }
                } catch (e: SessionExpiredException) {
                    throw e
                } catch (e: ServerUnavailableException) {
                    throw e
                } catch (e: IOException) {
                    RequestLog.record("$reqLabel -> ${e.javaClass.simpleName}: ${e.message}")
                    if (e is ConnectException || e is SocketTimeoutException || e is UnknownHostException || e is NoRouteToHostException) {
                        throw ServerUnavailableException(e)
                    }
                    throw e
                }
                if (looksLikeLoginPage(body)) {
                    RequestLog.record("$reqLabel -> detected login page in body")
                    throw SessionExpiredException()
                }
                if (body.contains("请不要过快点击")) {
                    RequestLog.record("$reqLabel -> rate-limited, retry ${attempt + 1}")
                    delay(2500L * (attempt + 1))
                    continue
                }
                return@withContext body
            }
            throw IOException("教务系统提示“请不要过快点击”，请稍后再试")
        }
    }

    private fun looksLikeLoginPage(body: String): Boolean {
        if (body.contains("portal/shortcut.html") || body.contains("/authserver/login")) return true
        return body.contains("login.action") && body.contains("type=\"password\"")
    }

    companion object {
        private const val MIN_INTERVAL_MS = 1300L
    }
}
