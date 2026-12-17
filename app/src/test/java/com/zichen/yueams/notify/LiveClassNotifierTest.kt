package com.zichen.yueams.notify

import com.zichen.yueams.data.Activity
import com.zichen.yueams.data.AdjustmentAction
import com.zichen.yueams.data.AdjustmentScope
import com.zichen.yueams.data.CourseAdjustment
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.CustomCourse
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.data.TableData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LiveClassNotifierTest {
    @Test
    fun computeNextTriggerDelayMsTargetsClassPreReminderAndTomorrow() {
        val config = ScheduleConfig() // period 0 = 08:00-09:35
        val weeks = BooleanArray(22) { it == 1 }
        val act = Activity(
            courseName = "高等数学",
            lessonNo = "01",
            teachers = "张老师",
            room = "12教101",
            weeks = weeks,
            slots = mutableListOf(0 to 0),
        )
        val data = CourseTableData(unitCount = 5, activities = listOf(act), lessons = null)
        val monday = LocalDate.of(2026, 3, 2) // Monday

        // At 07:00 -> next trigger should be 07:40 (20 min before 08:00) = 40 min
        val delayBeforeClass = LiveClassNotifier.computeNextTriggerDelayMs(
            data = data,
            config = config,
            currentWeek = 1,
            today = monday,
            now = LocalTime.of(7, 0),
        )
        assertEquals(40 * 60_000L, delayBeforeClass)

        // At 21:00 -> no more classes today -> 00:05 tomorrow = 3h 5m = 185 min
        val delayAfterDay = LiveClassNotifier.computeNextTriggerDelayMs(
            data = data,
            config = config,
            currentWeek = 1,
            today = monday,
            now = LocalTime.of(21, 0),
        )
        assertEquals(185 * 60_000L, delayAfterDay)
    }

    @Test
    fun computeNextTriggerDelayMsTargetsExamSixtyMinutesBefore() {
        val config = ScheduleConfig()
        val exams = TableData(
            headers = listOf("课程名称", "考试日期", "考试安排", "考试地点", "考场座位号"),
            rows = listOf(listOf("大学物理", "2026-06-20", "14:30-16:30", "11教201", "18")),
        )
        val delay = LiveClassNotifier.computeNextTriggerDelayMs(
            data = null,
            config = config,
            currentWeek = 16,
            exams = exams,
            today = LocalDate.of(2026, 6, 20),
            now = LocalTime.of(13, 0),
        )
        // Exam at 14:30 -> 60 min before is 13:30 -> 30 min from 13:00
        assertEquals(30 * 60_000L, delay)
    }

    @Test
    fun customCourseWithCustomClockTriggersAccuratePreClassAndLiveSnapshot() {
        val config = ScheduleConfig()
        val monday = LocalDate.of(2026, 3, 2) // Monday
        val custom = CustomCourse(
            id = "custom1",
            courseName = "科研例会",
            room = "图书馆研讨室",
            weeks = setOf(1),
            day = 0,
            startUnit = 2,
            endUnit = 2,
            customStartTime = "12:30",
            customEndTime = "13:40",
        )

        // At 12:00 -> 20 min before 12:30 is 12:10 -> 10 min delay
        val delay = LiveClassNotifier.computeNextTriggerDelayMs(
            data = null,
            config = config,
            currentWeek = 1,
            customCourses = listOf(custom),
            today = monday,
            now = LocalTime.of(12, 0),
        )
        assertEquals(10 * 60_000L, delay)

        // At 12:15 -> 15 min before 12:30
        val preSnap = LiveClassNotifier.computeSnapshot(
            data = null,
            config = config,
            currentWeek = 1,
            customCourses = listOf(custom),
            today = monday,
            now = LocalTime.of(12, 15),
        )
        assertNotNull(preSnap)
        assertEquals("科研例会", preSnap!!.title)
        assertEquals("图书馆研讨室", preSnap.room)
        assertEquals("12:30", preSnap.startText)
        assertEquals("13:40", preSnap.endText)
        assertFalse(preSnap.inProgress)
        assertEquals(15, preSnap.minutesLeft)

        // At 13:05 -> 35 min elapsed out of 70 min -> 50% progress, 35 min left
        val liveSnap = LiveClassNotifier.computeSnapshot(
            data = null,
            config = config,
            currentWeek = 1,
            customCourses = listOf(custom),
            today = monday,
            now = LocalTime.of(13, 5),
        )
        assertNotNull(liveSnap)
        assertTrue(liveSnap!!.inProgress)
        assertEquals(35, liveSnap.minutesLeft)
        assertEquals(50, liveSnap.progressPercent)
    }

    @Test
    fun customTimeAdjustmentOverridesOfficialPeriodClockInLiveNotifier() {
        val config = ScheduleConfig()
        val weeks = BooleanArray(20) { it in 12..18 }
        val act = Activity(
            courseName = "软件工程",
            lessonNo = "08",
            teachers = "王老师",
            room = "12教202",
            weeks = weeks,
            slots = mutableListOf(2 to 2), // Wed unit 2 (default 14:00-15:35)
        )
        val data = CourseTableData(unitCount = 5, activities = listOf(act), lessons = null)
        val adj = CourseAdjustment(
            id = "adj_cw",
            courseName = "软件工程",
            lessonNo = "08",
            fromWeek = 12,
            sourceDay = 2,
            sourceStartUnit = 2,
            sourceEndUnit = 2,
            scope = AdjustmentScope.CUSTOM_WEEKS,
            action = AdjustmentAction.MOVE,
            targetDay = 2,
            targetStartUnit = 2,
            targetEndUnit = 2,
            customWeeks = (12..19).toSet(),
            customStartTime = "13:30",
            customEndTime = "15:10",
        )
        val wednesday = LocalDate.of(2026, 7, 8) // Wednesday

        // At 13:00 -> 20 min before 13:30 is 13:10 -> 10 min delay
        val delay = LiveClassNotifier.computeNextTriggerDelayMs(
            data = data,
            config = config,
            currentWeek = 19,
            adjustments = listOf(adj),
            today = wednesday,
            now = LocalTime.of(13, 0),
        )
        assertEquals(10 * 60_000L, delay)

        // At 13:15 -> pre-class snapshot with custom 13:30-15:10 clock
        val snap = LiveClassNotifier.computeSnapshot(
            data = data,
            config = config,
            currentWeek = 19,
            adjustments = listOf(adj),
            today = wednesday,
            now = LocalTime.of(13, 15),
        )
        assertNotNull(snap)
        assertEquals("软件工程", snap!!.title)
        assertEquals("13:30", snap.startText)
        assertEquals("15:10", snap.endText)
        assertFalse(snap.inProgress)
        assertEquals(15, snap.minutesLeft)
    }
}
