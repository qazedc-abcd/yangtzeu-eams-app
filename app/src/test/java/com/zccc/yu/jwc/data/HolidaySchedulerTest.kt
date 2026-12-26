package com.zccc.yu.jwc.data

import com.zccc.yu.jwc.notify.LiveClassNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class HolidaySchedulerTest {

    private val termStart = LocalDate.of(2026, 9, 7) // Week 1 Monday

    private fun sampleBlocks(): List<CourseBlock> {
        val weeks = BooleanArray(20) { true }
        val wedClass = Activity("高等数学A", "01", "杜老师", "东13-A-205", weeks, mutableListOf(2 to 0))
        val thuClass = Activity("大学英语", "02", "彭老师", "东13-A-305", weeks, mutableListOf(3 to 1))
        return CourseTableData(5, listOf(wedClass, thuClass), null).blocks()
    }

    @Test
    fun statutoryHolidayClearsClassesAndLiveNotification() {
        val oct1 = LocalDate.of(2026, 10, 1) // Thursday in Week 4
        val holidays = mapOf("2026-10-01" to HolidayDay("2026-10-01", "国庆节", isOffDay = true))
        val sched = HolidayScheduler.resolveDay(
            date = oct1,
            week = 4,
            dayIndex = 3,
            termStartEpochDay = termStart.toEpochDay(),
            allBlocks = sampleBlocks(),
            holidays = holidays,
            overrides = emptyMap(),
            autoSkipStatutoryHoliday = true,
        )
        assertTrue(sched.isHolidayOff)
        assertTrue(sched.blocks.isEmpty())
        assertNull(sched.effectiveStudyDay)
        assertEquals("国庆·休", sched.badge)

        // Live notification should stay silent on a statutory holiday
        val data = CourseTableData(5, sampleBlocks().map { it.activity }, null)
        val snap = LiveClassNotifier.computeSnapshot(
            data = data,
            config = ScheduleConfig(),
            currentWeek = 4,
            termStartEpochDay = termStart.toEpochDay(),
            holidays = holidays,
            autoSkipHoliday = true,
            today = oct1,
            now = LocalTime.of(10, 10),
        )
        assertNull(snap)
    }

    @Test
    fun makeupDaySwapsToSourceDateTimetable() {
        val sat = LocalDate.of(2026, 10, 10) // Saturday in Week 5
        val srcWed = LocalDate.of(2026, 10, 7) // Wednesday in Week 5
        val overrides = mapOf(
            "2026-10-10" to DayOverride(
                date = "2026-10-10",
                type = OverrideType.SWAP,
                sourceDate = srcWed.toString(),
                note = "国庆调休",
            )
        )
        val sched = HolidayScheduler.resolveDay(
            date = sat,
            week = 5,
            dayIndex = 5,
            termStartEpochDay = termStart.toEpochDay(),
            allBlocks = sampleBlocks(),
            holidays = emptyMap(),
            overrides = overrides,
            autoSkipStatutoryHoliday = true,
        )
        assertFalse(sched.isHolidayOff)
        assertEquals("调·周三", sched.badge)
        assertEquals(2, sched.effectiveStudyDay)
        assertEquals(1, sched.blocks.size)
        assertEquals("高等数学A", sched.blocks[0].activity.courseName)
        assertEquals(5, sched.blocks[0].day) // Rendered in Saturday column

        // Live notification on Saturday 07:45 should remind about the swapped Wednesday 08:00 class!
        val data = CourseTableData(5, sampleBlocks().map { it.activity }, null)
        val snap = LiveClassNotifier.computeSnapshot(
            data = data,
            config = ScheduleConfig(),
            currentWeek = 5,
            termStartEpochDay = termStart.toEpochDay(),
            overrides = overrides,
            today = sat,
            now = LocalTime.of(7, 45),
        )
        assertNotNull(snap)
        assertEquals("高等数学A", snap!!.title)
        assertEquals("东13-A-205", snap.shortChipText)
    }

    @Test
    fun disablingHolidaySkipRestoresClassesAndStudy() {
        val date = LocalDate.of(2026, 10, 1)
        val schedule = HolidayScheduler.resolveDay(
            date = date,
            week = 4,
            dayIndex = 3,
            termStartEpochDay = termStart.toEpochDay(),
            allBlocks = sampleBlocks(),
            holidays = mapOf(date.toString() to HolidayDay(date.toString(), "国庆节", isOffDay = true)),
            overrides = emptyMap(),
            autoSkipStatutoryHoliday = false,
        )
        assertFalse(schedule.isHolidayOff)
        assertEquals("大学英语", schedule.blocks.single().activity.courseName)
        assertEquals(3, schedule.effectiveStudyDay)
        assertEquals("国庆·休", schedule.badge)
    }

    @Test
    fun enablingHolidaySkipKeepsClassesOnStatutoryMakeupDays() {
        val date = LocalDate.of(2026, 10, 8)
        val schedule = HolidayScheduler.resolveDay(
            date = date,
            week = 5,
            dayIndex = 3,
            termStartEpochDay = termStart.toEpochDay(),
            allBlocks = sampleBlocks(),
            holidays = mapOf(date.toString() to HolidayDay(date.toString(), "国庆节", isOffDay = false)),
            overrides = emptyMap(),
            autoSkipStatutoryHoliday = true,
        )
        assertFalse(schedule.isHolidayOff)
        assertEquals("大学英语", schedule.blocks.single().activity.courseName)
        assertEquals(3, schedule.effectiveStudyDay)
        assertEquals("国庆·班", schedule.badge)
    }
}
