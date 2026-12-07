package com.zichen.yueams.net

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Shares the WebView cookie store with OkHttp, so the aTrust / EAMS session obtained by
 * logging in inside the WebView (CAS + SMS + EAMS login) is reused for native requests.
 */
object WebViewCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val cm = CookieManager.getInstance()
        cookies.forEach { cm.setCookie(url.toString(), it.toString()) }
        cm.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val header = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
        return header.split(';').mapNotNull { part ->
            val kv = part.trim()
            val i = kv.indexOf('=')
            if (i <= 0) return@mapNotNull null
            runCatching {
                Cookie.Builder()
                    .name(kv.substring(0, i))
                    .value(kv.substring(i + 1))
                    .domain(url.host)
                    .path("/")
                    .build()
            }.getOrNull()
        }
    }
}
