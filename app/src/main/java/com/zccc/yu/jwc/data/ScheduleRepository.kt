package com.zccc.yu.jwc.data

import android.content.Context
import androidx.core.content.edit
import com.zccc.yu.jwc.net.CloudJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ScheduleRepository internal constructor(
    cached: String?,
    private val cloud: CloudJson,
    private val persist: (String) -> Unit,
) {
    private val current = MutableStateFlow(ScheduleDocument.restored(cached))
    val document = current.asStateFlow()
    private val lock = Mutex()

    suspend fun refresh(): Boolean = lock.withLock {
        val (raw, next) = cloud.fetch("schedule.json") { raw ->
            val next = ScheduleDocument.parse(raw)
            require(next.revision >= current.value.revision)
            raw to next
        }.getOrNull() ?: return@withLock false
        if (next.revision == current.value.revision) return@withLock false
        persist(raw)
        current.value = next
        true
    }

    companion object {
        fun create(context: Context, cloud: CloudJson): ScheduleRepository {
            val storage = context.getSharedPreferences("school_schedule", Context.MODE_PRIVATE)
            return ScheduleRepository(storage.getString("document", null), cloud) { raw ->
                storage.edit { putString("document", raw) }
            }
        }
    }
}
