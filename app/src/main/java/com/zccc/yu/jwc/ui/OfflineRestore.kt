package com.zccc.yu.jwc.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Called on the UI thread. Account caches survive a semester change. */
internal class OfflineRestore(private val scope: CoroutineScope) {
    private var first: Job? = null
    private var account: Job? = null
    private var term: Job? = null

    fun start(
        timetable: suspend () -> Unit,
        accountData: suspend () -> Unit,
        semesterData: suspend () -> Unit,
    ) {
        cancel()
        val priority = scope.launch { timetable() }
        first = priority
        account = scope.launch {
            priority.join()
            accountData()
        }
        term = scope.launch {
            priority.join()
            semesterData()
        }
    }

    fun switchSemester(block: suspend () -> Unit) {
        term?.cancel()
        term = scope.launch {
            first?.join()
            block()
        }
    }

    suspend fun awaitTimetable() = first?.join()
    suspend fun awaitAccount() = account?.join()
    suspend fun awaitSemester() = term?.join()

    fun cancel() {
        account?.cancel()
        term?.cancel()
        first?.cancel()
        account = null
        term = null
        first = null
    }
}
