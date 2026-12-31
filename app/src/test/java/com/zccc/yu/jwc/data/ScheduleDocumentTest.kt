package com.zccc.yu.jwc.data

import com.zccc.yu.jwc.notify.LiveClassNotifier
import com.zccc.yu.jwc.net.CloudJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ScheduleDocumentTest {
    private val raw = checkNotNull(javaClass.getResourceAsStream("/schedule.json")).bufferedReader().use { it.readText() }
    private val document = ScheduleDocument.parse(raw)
    private val spring = Semester("429", "2026-2027", "2")
    private val config = ScheduleConfig(week = document.weekFor(spring))
    private val activity = Activity("晚课", "1", "", "", booleanArrayOf(false, true), mutableListOf(3 to 5))
    private val sixth = CourseBlock(activity, 3, 5, 5)

    @Test
    fun allDaysHaveSixPeriodsAndOnlySpringThursdayChanges() {
        for (semester in listOf(null, spring.copy(term = "1"), spring.copy(schoolYear = "2027-2028"))) {
            val week = document.weekFor(semester)
            assertEquals(7, week.size)
            for (day in week) {
                assertEquals(PeriodTime(5, "19:00", "20:35"), day[4])
                assertEquals(PeriodTime(6, "21:00", "22:35"), day[5])
            }
        }
        for (day in 0..6) if (day != 3) assertEquals(document.week[day], config.periodsFor(day))
        assertEquals(document.week[3].take(4), config.periodsFor(3).take(4))
        assertEquals("18:20" to "19:50", config.resolveBlockClock(sixth.copy(startUnit = 4, endUnit = 4)))
        assertEquals("20:00" to "21:30", config.resolveBlockClock(sixth))
        assertEquals("18:20" to "21:30", config.resolveBlockClock(sixth.copy(startUnit = 4)))
    }

    @Test
    fun selectionAndStudyUseActualWeekdayWhileExplicitTimesWin() {
        assertEquals(4 to 5, config.eveningUnitRange(3))
        assertEquals(4 to 4, config.eveningUnitRange(4))
        assertTrue(config.eveningConflictsWith(listOf(sixth)))
        assertFalse(config.eveningConflictsWith(listOf(sixth.copy(day = 4))))
        assertEquals(5 to 5, CourseAdjustmentEngine.inferUnitRangeFromClock("20:01", "20:34", config, 3))
        assertEquals(4 to 4, CourseAdjustmentEngine.inferUnitRangeFromClock("20:01", "20:34", config, 2))
        val custom = sixth.copy(customStartTime = "21:01", customEndTime = "22:00")
        assertEquals("21:01" to "22:00", config.resolveBlockClock(custom))
        assertFalse(config.eveningConflictsWith(listOf(custom)))
        assertTrue(config.overlaps(sixth, custom))
        assertFalse(config.overlaps(sixth, custom.copy(customStartTime = "21:30")))
    }

    @Test
    fun localEditDoesNotPinOtherDaysOrPeriods() {
        val edit = PeriodTime(6, "20:10", "21:40")
        val changed = config.withPeriod(3, edit)
        assertTrue(changed.isOverridden(3, 6))
        assertFalse(changed.isOverridden(4, 6))
        assertEquals(config.periodsFor(4), changed.periodsFor(4))
        assertEquals(edit, changed.periodsFor(3)[5])
        assertEquals(config, changed.withPeriod(3, config.periodsFor(3)[5]))
        val next = ScheduleDocument.parse(raw.replaceFirst("08:00-09:35", "08:10-09:35"))
        val synced = changed.copy(week = next.weekFor(spring))
        assertEquals("08:10", synced.periodsFor(0).first().start)
        assertEquals("08:00", synced.periodsFor(1).first().start)
        assertEquals(edit, synced.periodsFor(3)[5])
    }

    @Test
    fun legacyDefaultsDoNotMaskSchoolTimesAndPersonalEditsRoundTrip() {
        val legacy = """{
            "periods":[{"index":1,"start":"07:55","end":"09:35"},{"index":5,"start":"19:00","end":"20:35"}],
            "morning":{"enabled":true,"location":"A101"}
        }"""
        val restored = ScheduleConfig.fromJson(legacy).copy(week = config.week)
        assertTrue(restored.morningStudy.enabled)
        assertEquals("A101", restored.morningStudy.location)
        for (day in 0..6) assertEquals("07:55", restored.periodsFor(day)[0].start)
        assertEquals("18:20", restored.periodsFor(3)[4].start)
        assertFalse(restored.isOverridden(3, 5))
        val edited = restored.withPeriod(1, PeriodTime(6, "21:10", "22:30"))
        assertEquals(edited, ScheduleConfig.fromJson(edited.toJson()).copy(week = config.week))
    }

    @Test
    fun malformedOrPartialReplacementCannotBeUsed() {
        for (bad in listOf(
            "<html>login</html>", raw.dropLast(5), raw + "{}", raw.replace("monday", "sunday"),
            raw.replace("18:20", "25:20"), raw.replace("18:20", "17:30"), raw.replace("18:20", "19:59"),
            raw.replace("2026-2027-2", "2026-2029-2"), raw.replace(", \"21:00-22:35\"", ""),
            raw.replace("\"schema\": 1", "\"schema\": 2"), raw.replace("thursday", "thurs"),
        )) {
            assertTrue(runCatching { ScheduleDocument.parse(bad) }.isFailure)
            assertEquals(document, ScheduleDocument.restored(bad))
        }
        assertEquals(document, ScheduleDocument.restored(null))
        val updated = raw.replace("\"revision\": 1", "\"revision\": 2").replace("18:20", "18:25")
        assertEquals("18:25", ScheduleDocument.restored(updated).weekFor(spring)[3][4].start)
    }

    @Test
    fun refreshSkipsOfflineRetriesBackupAndRejectsStaleOrBrokenResponses() = runBlocking {
        var online = false
        var cached: String? = null
        val calls = mutableListOf<String>()
        var response = raw.replace("\"revision\": 1", "\"revision\": 2").replace("18:20", "18:25")
        val repo = ScheduleRepository(null, CloudJson({ online }) { url ->
            calls.add(url)
            if (url.startsWith("https://upd.")) error("unreachable")
            response
        }) { cached = it }
        assertFalse(repo.refresh())
        assertTrue(calls.isEmpty())
        online = true
        assertTrue(repo.refresh())
        assertEquals(response, cached)
        assertEquals("18:25", repo.document.value.weekFor(spring)[3][4].start)
        val saved = cached
        response = raw
        assertFalse(repo.refresh())
        response = "<html>login</html>"
        assertFalse(repo.refresh())
        assertEquals(6, calls.size)
        assertTrue(calls.all { it.startsWith("https://") && it.endsWith("/schedule.json") })
        assertEquals(saved, cached)
        assertEquals(ScheduleDocument.restored(saved), repo.document.value)
    }

    @Test
    fun thursdayPreviewNotificationAndAlarmAgree() {
        val day = LocalDate.of(2027, 3, 4)
        val data = CourseTableData(6, listOf(activity), null)
        val blocks = data.blocks()
        assertEquals("20:00", config.classAtOrAfter(blocks, 19 * 60 + 50)?.start)
        assertTrue(config.classAtOrAfter(blocks, 20 * 60)!!.inProgress)
        assertNull(config.classAtOrAfter(blocks, 21 * 60 + 30))
        val delay = LiveClassNotifier.computeNextTriggerDelayMs(data, config, 1, today = day, now = LocalTime.of(19, 30))
        assertEquals(10 * 60_000L, delay)
        fun snapshot(time: String) =
            LiveClassNotifier.computeSnapshot(data, config, 1, today = day, now = LocalTime.parse(time))
        assertNull(snapshot("19:39"))
        assertEquals("20:00", snapshot("19:40")?.startText)
        assertEquals("21:30", snapshot("21:29")?.endText)
        assertNull(snapshot("21:30"))
    }
}
