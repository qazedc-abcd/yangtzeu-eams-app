package com.zichen.yueams.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last N network attempts (including failures) so debug export is never empty. */
object RequestLog {
    private val entries = ArrayDeque<String>()
    private const val MAX = 25

    @Synchronized
    fun record(line: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date())
        if (entries.size >= MAX) entries.removeFirst()
        entries.addLast("[$ts] $line")
    }

    @Synchronized
    fun dump(): String = if (entries.isEmpty()) "(尚无网络请求记录)" else entries.joinToString("\n")
}
