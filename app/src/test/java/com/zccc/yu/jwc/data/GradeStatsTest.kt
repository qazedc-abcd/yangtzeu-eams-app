package com.zccc.yu.jwc.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GradeStatsTest {
    @Test
    fun pendingCoursesCountOnlyTowardTotalCredit() {
        val table = TableData(listOf("绩点", "学分"), listOf(
            listOf("4", "3"), listOf("2", "1"), listOf("未发布", "2"), listOf("3")
        ))
        assertEquals(GradeStats(6.0, 3.5), table.gradeStats())
    }

    @Test
    fun missingGpaColumnHidesAverage() {
        val table = TableData(listOf("学分"), listOf(listOf("1.5")))
        assertEquals(GradeStats(1.5, null), table.gradeStats())
    }

    @Test
    fun zeroCreditWithPublishedGpaStillDisplaysZero() {
        val table = TableData(listOf("学分", "绩点"), listOf(listOf("0", "4")))
        assertEquals(GradeStats(0.0, 0.0), table.gradeStats())
    }
}
