package com.zichen.yueams.data

import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last N network attempts (including failures) with URLs stripped of query/fragment secrets. */
object RequestLog {
    private val entries = ArrayDeque<String>()
    private const val MAX = 30

    /** Strips query string, fragment, and matrix jsessionid so tickets/tokens never leak into logs. */
    fun sanitizeUrl(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val noFragment = raw.substringBefore('#')
        val noQuery = noFragment.substringBefore('?')
        val cleaned = noQuery.replace(Regex(""";jsessionid=[^/?#]*""", RegexOption.IGNORE_CASE), "")
        return runCatching {
            val uri = Uri.parse(cleaned)
            val scheme = uri.scheme
            val host = uri.host
            val path = uri.path.orEmpty()
            if (!scheme.isNullOrBlank() && !host.isNullOrBlank()) "$scheme://$host$path" else cleaned
        }.getOrDefault(cleaned)
    }

    @Synchronized
    fun record(line: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date())
        if (entries.size >= MAX) entries.removeFirst()
        entries.addLast("[$ts] $line")
    }

    @Synchronized
    fun dump(): String = if (entries.isEmpty()) "(尚无网络请求记录)" else entries.joinToString("\n")
}
