package com.zccc.yu.jwc.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineRestoreTest {
    @Test
    fun secondaryReadsWaitForTimetable() = runBlocking {
        val restore = OfflineRestore(this)
        val ready = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        restore.start(
            { ready.await(); events.add("course") },
            { events.add("account") },
            { events.add("term") },
        )
        yield()
        assertTrue(events.isEmpty())
        ready.complete(Unit)
        restore.awaitAccount()
        restore.awaitSemester()
        assertEquals("course", events.first())
        assertEquals(setOf("course", "account", "term"), events.toSet())
    }

    @Test
    fun changingSemesterKeepsAccountAndDiscardsOldTerm() = runBlocking {
        val restore = OfflineRestore(this)
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        restore.start({}, { finish.await(); events.add("account") }, {
            started.complete(Unit)
            finish.await()
            events.add("old")
        })
        started.await()
        restore.switchSemester { events.add("new") }
        finish.complete(Unit)
        restore.awaitSemester()
        restore.awaitAccount()
        assertEquals(setOf("account", "new"), events.toSet())
    }

    @Test
    fun clearingDuringFirstReadPreventsLatePublication() = runBlocking {
        val restore = OfflineRestore(this)
        val finish = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        restore.start({ finish.await(); events.add("course") }, { events.add("account") }, { events.add("term") })
        yield()
        restore.cancel()
        finish.complete(Unit)
        yield()
        assertTrue(events.isEmpty())
    }
}
