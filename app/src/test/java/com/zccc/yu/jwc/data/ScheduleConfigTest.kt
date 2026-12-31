package com.zccc.yu.jwc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleConfigTest {

    @Test
    fun defaultYangtzeUTimesAndStudyDays() {
        val cfg = ScheduleConfig()
        assertEquals("08:00", cfg.periodsFor(0)[0].start)
        assertEquals("09:35", cfg.periodsFor(0)[0].end)
        assertEquals("10:05", cfg.periodsFor(0)[1].start)
        assertEquals("11:40", cfg.periodsFor(0)[1].end)
        assertEquals("14:00", cfg.periodsFor(0)[2].start)
        assertEquals("15:35", cfg.periodsFor(0)[2].end)
        assertEquals("16:05", cfg.periodsFor(0)[3].start)
        assertEquals("17:40", cfg.periodsFor(0)[3].end)
        assertEquals("19:00", cfg.periodsFor(0)[4].start)
        assertEquals("20:35", cfg.periodsFor(0)[4].end)

        assertFalse(cfg.morningStudy.enabled)
        assertEquals("07:20", cfg.morningStudy.start)
        assertEquals("07:55", cfg.morningStudy.end)
        assertEquals(setOf(0, 1, 2, 3, 4), cfg.morningStudy.days)

        assertFalse(cfg.eveningStudy.enabled)
        assertEquals("19:00", cfg.eveningStudy.start)
        assertEquals("21:00", cfg.eveningStudy.end)
        assertEquals(setOf(6, 0, 1, 2, 3), cfg.eveningStudy.days)
    }

    @Test
    fun eveningStudyYieldsToConflictingCourse() {
        val cfg = ScheduleConfig(
            eveningStudy = ScheduleConfig.DEFAULT_EVENING_STUDY.copy(enabled = true)
        )
        val dummy = Activity("选修课", "01", "老师", "12教101", BooleanArray(20) { true })
        val morningBlock = CourseBlock(dummy, day = 0, startUnit = 0, endUnit = 0)
        val eveningBlock = CourseBlock(dummy, day = 0, startUnit = 4, endUnit = 4)

        assertFalse(cfg.eveningConflictsWith(listOf(morningBlock)))
        assertTrue(cfg.eveningConflictsWith(listOf(morningBlock, eveningBlock)))
    }

    @Test
    fun timeNormalization() {
        assertEquals("08:05", ScheduleConfig.normalizeTime("8:5"))
        assertEquals("19:00", ScheduleConfig.normalizeTime("19：00"))
        assertEquals(null, ScheduleConfig.normalizeTime("25:00"))
    }

    @Test
    fun studyLocationResolution() {
        val cfg = ScheduleConfig(
            morningStudy = ScheduleConfig.DEFAULT_MORNING_STUDY.copy(
                enabled = true,
                location = "东12-101",
                dayLocations = mapOf(2 to "图书馆"),
                followFirstClass = true,
            ),
            eveningStudy = ScheduleConfig.DEFAULT_EVENING_STUDY.copy(
                enabled = true,
                location = "东13-A-205",
                dayLocations = mapOf(3 to "东12-402"),
            ),
        )
        val firstClass = Activity("高数", "01", "老师", "东13-A-305c", BooleanArray(20) { true })
        val monFirstBlock = CourseBlock(firstClass, day = 0, startUnit = 0, endUnit = 0)
        val wedFirstBlock = CourseBlock(firstClass, day = 2, startUnit = 0, endUnit = 0)

        // Monday: has period 1 -> follows period 1 room
        assertEquals("东13-A-305c", cfg.morningStudy.resolveLocation(0, listOf(monFirstBlock)))
        // Tuesday: no period 1 -> falls back to default morning room
        assertEquals("东12-101", cfg.morningStudy.resolveLocation(1, emptyList()))
        // Wednesday: explicit per-day override wins even when period 1 exists
        assertEquals("图书馆", cfg.morningStudy.resolveLocation(2, listOf(wedFirstBlock)))

        // Evening study: fixed default room, except Thursday override
        assertEquals("东13-A-205", cfg.eveningStudy.resolveLocation(0))
        assertEquals("东12-402", cfg.eveningStudy.resolveLocation(3))
    }
}
