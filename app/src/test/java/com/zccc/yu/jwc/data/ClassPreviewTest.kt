package com.zccc.yu.jwc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassPreviewTest {
    private val config = ScheduleConfig()
    private val first = CourseBlock(Activity("数学", "", "", "", booleanArrayOf()), 0, 0, 0)
    private val second = first.copy(startUnit = 1, endUnit = 1)
    private val blocks = listOf(second, first)

    @Test fun respectsPeriodBoundariesAndUnsortedInput() {
        assertEquals(ClassPreview(first, "08:00", false), config.classAtOrAfter(blocks, 479))
        assertEquals(ClassPreview(first, "08:00", true), config.classAtOrAfter(blocks, 480))
        assertEquals(ClassPreview(second, "10:05", false), config.classAtOrAfter(blocks, 575))
        assertNull(config.classAtOrAfter(blocks, 700))
    }

    @Test fun emptyOrCancelledDayHasNoStrip() {
        assertNull(config.classAtOrAfter(emptyList(), 480))
    }

    @Test fun usesCustomTimesAndIgnoresUnknownPeriods() {
        val custom = first.copy(customStartTime = "12:40", customEndTime = "13:10", isCustomCourse = true)
        val unknown = first.copy(startUnit = 18, endUnit = 18)
        assertEquals(ClassPreview(custom, "12:40", true), config.classAtOrAfter(listOf(unknown, custom), 765))
        assertNull(config.classAtOrAfter(listOf(custom), 790))
    }
}
