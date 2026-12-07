package com.zichen.yueams.notify

import com.zichen.yueams.data.Activity
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.data.TableData
import org.junit.Assert.assertEquals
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
}
