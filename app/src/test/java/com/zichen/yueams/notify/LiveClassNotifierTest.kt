package com.zichen.yueams.notify

import com.zichen.yueams.data.Activity
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.data.TableData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LiveClassNotifierTest {

    private val monday = LocalDate.of(2026, 12, 7) // Monday

    private fun sampleCourse(): CourseTableData {
        val weeks = BooleanArray(20) { true }
        val act = Activity("高等数学A(上)", "0101", "张老师", "东12教301", weeks, mutableListOf(0 to 0))
        return CourseTableData(unitCount = 5, activities = listOf(act), lessons = null)
    }

    @Test
    fun triggers20MinutesBeforeClassAndHonorsHideDuringClass() {
        val cfg = ScheduleConfig()
        val data = sampleCourse()

        // 07:35 (25 min before 08:00) -> should NOT trigger yet
        assertNull(LiveClassNotifier.computeSnapshot(data, cfg, 6, today = monday, now = LocalTime.of(7, 35)))

        // 07:45 (15 min before 08:00) -> upcoming
        val upcoming = LiveClassNotifier.computeSnapshot(data, cfg, 6, today = monday, now = LocalTime.of(7, 45))
        assertNotNull(upcoming)
        assertFalse(upcoming!!.inProgress)
        assertEquals(15, upcoming.minutesLeft)
        assertEquals("东12教301", upcoming.shortChipText)

        // 08:30 (in progress) with hideDuringClass = false -> shows in progress
        val active = LiveClassNotifier.computeSnapshot(data, cfg, 6, hideDuringClass = false, today = monday, now = LocalTime.of(8, 30))
        assertNotNull(active)
        assertTrue(active!!.inProgress)

        // 08:30 (in progress) with hideDuringClass = true -> auto-hidden
        val hidden = LiveClassNotifier.computeSnapshot(data, cfg, 6, hideDuringClass = true, today = monday, now = LocalTime.of(8, 30))
        assertNull(hidden)
    }

    @Test
    fun examTakesPriorityWithin60Minutes() {
        val cfg = ScheduleConfig()
        val data = sampleCourse()
        val exams = TableData(
            headers = listOf("课程名称", "考试日期", "考试安排", "考试地点", "考场座位号"),
            rows = listOf(listOf("大学物理", monday.toString(), "09:00-11:00", "12教201", "18")),
        )
        // 08:15: class is in progress, exam is 45 min away -> exam takes priority
        val snap = LiveClassNotifier.computeSnapshot(data, cfg, 6, exams = exams, today = monday, now = LocalTime.of(8, 15))
        assertNotNull(snap)
        assertTrue(snap!!.isExam)
        assertEquals("18", snap.seat)
        assertEquals(45, snap.minutesLeft)
        assertEquals("12教201 18座", snap.shortChipText)
    }
}
