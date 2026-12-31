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

class CourseAdjustmentTest {
    private fun activity(
        name: String,
        lessonNo: String = "01",
        room: String = "东12教101",
        activeWeeks: IntRange = 1..16,
        slots: MutableList<Pair<Int, Int>>,
    ): Activity {
        val weeks = BooleanArray(20) { it in activeWeeks }
        return Activity(name, lessonNo, "张老师", room, weeks, slots)
    }

    @Test
    fun singleWeekMoveAndRoomChangeDoesNotAffectOtherWeeks() {
        val math = activity("高等数学", "01", "东12教101", slots = mutableListOf(0 to 0))
        val blocks = CourseTableData(5, listOf(math), null).blocks()
        val adj = CourseAdjustment(
            id = "a1",
            courseName = "高等数学",
            lessonNo = "01",
            fromWeek = 5,
            sourceDay = 0,
            sourceStartUnit = 0,
            sourceEndUnit = 0,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.MOVE,
            targetWeek = 5,
            targetDay = 2,
            targetStartUnit = 2,
            targetEndUnit = 2,
            targetRoom = "东12教305",
            createdAt = 1L,
        )

        val w4 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 4, listOf(adj))
        assertEquals(1, w4.size)
        assertEquals(0, w4[0].day)
        assertEquals(0, w4[0].startUnit)
        assertEquals("东12教101", w4[0].activity.room)
        assertFalse(w4[0].isAdjusted)

        val w5 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 5, listOf(adj))
        assertEquals(1, w5.size)
        assertEquals(2, w5[0].day)
        assertEquals(2, w5[0].startUnit)
        assertEquals("东12教305", w5[0].activity.room)
        assertTrue(w5[0].isAdjusted)
        assertNotNull(w5[0].originalSummary)

        val w6 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 6, listOf(adj))
        assertEquals(0, w6[0].day)
        assertEquals(0, w6[0].startUnit)
        assertFalse(w6[0].isAdjusted)
    }

    @Test
    fun crossWeekMoveRemovesFromSourceWeekAndInsertsIntoTargetWeek() {
        val physics = activity("大学物理", "02", "11教202", slots = mutableListOf(1 to 1))
        val blocks = CourseTableData(5, listOf(physics), null).blocks()
        val adj = CourseAdjustment(
            id = "cross1",
            courseName = "大学物理",
            lessonNo = "02",
            fromWeek = 8,
            sourceDay = 1,
            sourceStartUnit = 1,
            sourceEndUnit = 1,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.MOVE,
            targetWeek = 9,
            targetDay = 4,
            targetStartUnit = 3,
            targetEndUnit = 3,
            targetRoom = "11教501",
            createdAt = 10L,
        )

        val w8 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 8, listOf(adj))
        assertTrue(w8.isEmpty())

        val w9 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 9, listOf(adj))
        assertEquals(2, w9.size)
        val moved = w9.first { it.isAdjusted }
        assertEquals(4, moved.day)
        assertEquals(3, moved.startUnit)
        assertEquals("11教501", moved.activity.room)
        assertTrue(moved.originalSummary!!.contains("第8周"))
    }

    @Test
    fun futureWeeksMoveOnlyAffectsMatchedSlotAndPreservesEarlierWeeks() {
        val english = activity("大学英语", "03", "外语楼102", slots = mutableListOf(0 to 0, 2 to 1))
        val blocks = CourseTableData(5, listOf(english), null).blocks()
        val adj = CourseAdjustment(
            id = "fut1",
            courseName = "大学英语",
            lessonNo = "03",
            fromWeek = 5,
            sourceDay = 0,
            sourceStartUnit = 0,
            sourceEndUnit = 0,
            scope = AdjustmentScope.THIS_AND_FUTURE_WEEKS,
            action = AdjustmentAction.MOVE,
            targetDay = 3,
            targetStartUnit = 2,
            targetEndUnit = 2,
            targetRoom = "外语楼308",
            createdAt = 20L,
        )

        val w4 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 4, listOf(adj))
        assertTrue(w4.any { it.day == 0 && it.startUnit == 0 && !it.isAdjusted })
        assertTrue(w4.any { it.day == 2 && it.startUnit == 1 && !it.isAdjusted })

        for (w in listOf(5, 8, 12)) {
            val resolved = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, w, listOf(adj))
            assertEquals(2, resolved.size)
            assertTrue(resolved.any { it.day == 3 && it.startUnit == 2 && it.activity.room == "外语楼308" && it.isAdjusted })
            // Wednesday slot stays untouched
            assertTrue(resolved.any { it.day == 2 && it.startUnit == 1 && it.activity.room == "外语楼102" && !it.isAdjusted })
        }
    }

    @Test
    fun stackedRulesApplyChronologicallyAndSupportTwoCourseSwap() {
        val c1 = activity("线性代数", "10", "东12教101", slots = mutableListOf(0 to 0))
        val c2 = activity("离散数学", "11", "东12教202", slots = mutableListOf(2 to 1))
        val blocks = CourseTableData(5, listOf(c1, c2), null).blocks()

        // Rule 1: permanently move 线性代数 from week 5 to Tuesday unit 3
        val permanent = CourseAdjustment(
            id = "p1",
            courseName = "线性代数",
            lessonNo = "10",
            fromWeek = 5,
            sourceDay = 0,
            sourceStartUnit = 0,
            sourceEndUnit = 0,
            scope = AdjustmentScope.THIS_AND_FUTURE_WEEKS,
            action = AdjustmentAction.MOVE,
            targetDay = 1,
            targetStartUnit = 3,
            targetEndUnit = 3,
            createdAt = 100L,
        )
        // Rule 2: in week 8 only, swap 线性代数 (now at Tue unit 3) with 离散数学 (Wed unit 1)
        val swapA = CourseAdjustment(
            id = "s1",
            courseName = "线性代数",
            lessonNo = "10",
            fromWeek = 8,
            sourceDay = 1,
            sourceStartUnit = 3,
            sourceEndUnit = 3,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.MOVE,
            targetWeek = 8,
            targetDay = 2,
            targetStartUnit = 1,
            targetEndUnit = 1,
            createdAt = 200L,
        )
        val swapB = CourseAdjustment(
            id = "s2",
            courseName = "离散数学",
            lessonNo = "11",
            fromWeek = 8,
            sourceDay = 2,
            sourceStartUnit = 1,
            sourceEndUnit = 1,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.MOVE,
            targetWeek = 8,
            targetDay = 1,
            targetStartUnit = 3,
            targetEndUnit = 3,
            createdAt = 201L,
        )

        val rules = listOf(permanent, swapA, swapB)
        val w8 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 8, rules)
        assertTrue(w8.any { it.activity.courseName == "线性代数" && it.day == 2 && it.startUnit == 1 })
        assertTrue(w8.any { it.activity.courseName == "离散数学" && it.day == 1 && it.startUnit == 3 })

        val w9 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 9, rules)
        assertTrue(w9.any { it.activity.courseName == "线性代数" && it.day == 1 && it.startUnit == 3 })
        assertTrue(w9.any { it.activity.courseName == "离散数学" && it.day == 2 && it.startUnit == 1 })
    }

    @Test
    fun singleAndFutureCancellationsRemoveTargetSessions() {
        val chem = activity("大学化学", "04", "13教105", slots = mutableListOf(4 to 0))
        val blocks = CourseTableData(5, listOf(chem), null).blocks()

        val cancelOne = CourseAdjustment(
            id = "c1",
            courseName = "大学化学",
            lessonNo = "04",
            fromWeek = 3,
            sourceDay = 4,
            sourceStartUnit = 0,
            sourceEndUnit = 0,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.CANCEL,
            createdAt = 1L,
        )
        assertTrue(CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 3, listOf(cancelOne)).isEmpty())
        assertEquals(1, CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 4, listOf(cancelOne)).size)

        val cancelFuture = cancelOne.copy(id = "c2", fromWeek = 6, scope = AdjustmentScope.THIS_AND_FUTURE_WEEKS)
        assertEquals(1, CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 5, listOf(cancelFuture)).size)
        assertTrue(CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 6, listOf(cancelFuture)).isEmpty())
        assertTrue(CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 10, listOf(cancelFuture)).isEmpty())
    }

    @Test
    fun integratesWithHolidaySchedulerAndLiveClassNotifier() {
        val termStart = LocalDate.of(2026, 3, 2) // Week 1 Monday
        val course = activity("数据结构", "05", "东12教101", slots = mutableListOf(0 to 0)) // Mon unit 0 (08:00-09:35)
        val table = CourseTableData(5, listOf(course), null)
        val blocks = table.blocks()

        // Move Mon week 1 unit 0 -> Wed week 1 unit 2 (14:00-15:35) @东12教408
        // Even if Wednesday is marked as statutory holiday off-day, explicitly moved-in single-week class should still appear!
        val wedDate = LocalDate.of(2026, 3, 4)
        val holidays = mapOf(wedDate.toString() to HolidayDay(wedDate.toString(), "校庆", isOffDay = true))
        val adj = CourseAdjustment(
            id = "m1",
            courseName = "数据结构",
            lessonNo = "05",
            fromWeek = 1,
            sourceDay = 0,
            sourceStartUnit = 0,
            sourceEndUnit = 0,
            scope = AdjustmentScope.THIS_WEEK_ONLY,
            action = AdjustmentAction.MOVE,
            targetWeek = 1,
            targetDay = 2,
            targetStartUnit = 2,
            targetEndUnit = 2,
            targetRoom = "东12教408",
        )

        val daySched = HolidayScheduler.resolveDay(
            date = wedDate,
            week = 1,
            dayIndex = 2,
            termStartEpochDay = termStart.toEpochDay(),
            allBlocks = blocks,
            holidays = holidays,
            overrides = emptyMap(),
            autoSkipStatutoryHoliday = true,
            adjustments = listOf(adj),
        )
        assertFalse(daySched.isHolidayOff)
        assertEquals(1, daySched.blocks.size)
        assertEquals("东12教408", daySched.blocks[0].activity.room)

        // Monday original slot has no class anymore -> snapshot at 07:45 is null
        assertNull(
            LiveClassNotifier.computeSnapshot(
                data = table,
                config = ScheduleConfig(),
                currentWeek = 1,
                termStartEpochDay = termStart.toEpochDay(),
                adjustments = listOf(adj),
                today = termStart,
                now = LocalTime.of(7, 45),
            )
        )

        // Wednesday 13:45 (15 min before 14:00) -> snapshot shows 数据结构 @东12教408
        val snap = LiveClassNotifier.computeSnapshot(
            data = table,
            config = ScheduleConfig(),
            currentWeek = 1,
            termStartEpochDay = termStart.toEpochDay(),
            holidays = holidays,
            adjustments = listOf(adj),
            today = wedDate,
            now = LocalTime.of(13, 45),
        )
        assertNotNull(snap)
        assertEquals("数据结构", snap!!.title)
        assertEquals("东12教408", snap.room)
        assertEquals(15, snap.minutesLeft)

        // Trigger delay from Wed 13:00 -> 13:40 (20 min before 14:00) = 40 min
        val delay = LiveClassNotifier.computeNextTriggerDelayMs(
            data = table,
            config = ScheduleConfig(),
            currentWeek = 1,
            termStartEpochDay = termStart.toEpochDay(),
            holidays = holidays,
            adjustments = listOf(adj),
            today = wedDate,
            now = LocalTime.of(13, 0),
        )
        assertEquals(40 * 60_000L, delay)
    }

    @Test
    fun customWeeksExtendsOfficialCourseAndAppliesCustomTimeAndDeselectedWeeks() {
        val official = activity("编译原理", "09", "东12教301", activeWeeks = 12..18, slots = mutableListOf(0 to 2))
        val blocks = CourseTableData(5, listOf(official), null).blocks()

        // Extend 12..18 -> 12..19 with custom clock 13:30-15:10
        val extendAdj = CourseAdjustment(
            id = "cw1",
            courseName = "编译原理",
            lessonNo = "09",
            fromWeek = 12,
            sourceDay = 0,
            sourceStartUnit = 2,
            sourceEndUnit = 2,
            scope = AdjustmentScope.CUSTOM_WEEKS,
            action = AdjustmentAction.MOVE,
            targetDay = 0,
            targetStartUnit = 2,
            targetEndUnit = 2,
            targetRoom = "东12教502",
            customWeeks = (12..19).toSet(),
            customStartTime = "13:30",
            customEndTime = "15:10",
            createdAt = 1L,
        )

        assertTrue(CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 11, listOf(extendAdj)).isEmpty())
        val w19 = CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 19, listOf(extendAdj))
        assertEquals(1, w19.size)
        assertTrue(w19[0].isAdjusted)
        assertEquals("12-19周", w19[0].activity.weekText)
        assertEquals("东12教502", w19[0].activity.room)
        assertTrue(w19[0].hasCustomTime)
        assertEquals("13:30", w19[0].customStartTime)
        assertEquals("15:10", w19[0].customEndTime)
        assertTrue(w19[0].originalSummary!!.contains("12-18周"))
        assertEquals(19, CourseAdjustmentEngine.maxAdjustedWeek(listOf(extendAdj)))

        // Deselect week 15 -> week 15 becomes empty while 14 and 19 remain active
        val skipWeek15 = extendAdj.copy(customWeeks = (12..19).toSet() - 15)
        assertTrue(CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 15, listOf(skipWeek15)).isEmpty())
        assertEquals(1, CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 14, listOf(skipWeek15)).size)
        assertEquals(1, CourseAdjustmentEngine.resolveBlocksForWeek(blocks, 19, listOf(skipWeek15)).size)
        assertTrue(CourseAdjustmentEngine.describe(extendAdj).contains("13:30-15:10"))
    }

    @Test
    fun customCourseHelpersClockInferenceEveningConflictAndMaxWeekWork() {
        val config = ScheduleConfig()
        assertEquals(2 to 2, CourseAdjustmentEngine.inferUnitRangeFromClock("13:30", "15:10", config, day = 0))
        assertEquals(2 to 2, CourseAdjustmentEngine.inferUnitRangeFromClock("12:30", "13:40", config, day = 0))
        assertEquals(0 to 1, CourseAdjustmentEngine.inferUnitRangeFromClock("09:00", "11:00", config, day = 0))
        assertEquals(0 to 0, CourseAdjustmentEngine.inferUnitRangeFromClock("07:00", "07:45", config, day = 0))
        assertEquals(4 to 4, CourseAdjustmentEngine.inferUnitRangeFromClock("18:30", "20:00", config, day = 0))
        assertEquals(5 to 5, CourseAdjustmentEngine.inferUnitRangeFromClock("21:00", "22:00", config, day = 0))

        val lunchCourse = CustomCourse(
            id = "c_lunch",
            courseName = "科研讨论",
            room = "实验楼204",
            teachers = "李老师",
            weeks = setOf(1, 3, 21),
            day = 2,
            startUnit = 2,
            endUnit = 2,
            customStartTime = "12:30",
            customEndTime = "13:40",
        )
        val lunchBlock = lunchCourse.toCourseBlock()
        assertTrue(lunchBlock.isCustomCourse)
        assertEquals("c_lunch", lunchBlock.customCourseId)
        assertTrue(lunchBlock.hasCustomTime)
        assertEquals(setOf(1, 3, 21), booleanArrayToWeekSet(lunchBlock.activity.weeks))
        assertFalse(config.eveningConflictsWith(listOf(lunchBlock)))

        val eveningCustom = CustomCourse(
            id = "c_eve",
            courseName = "英语角",
            weeks = setOf(2),
            day = 2,
            startUnit = 3, // Even if grid unit is 3, custom time 18:30-20:00 overlaps 19:00-21:00 evening study
            endUnit = 3,
            customStartTime = "18:30",
            customEndTime = "20:00",
        )
        assertTrue(config.eveningConflictsWith(listOf(eveningCustom.toCourseBlock())))
        assertEquals(21, CourseAdjustmentEngine.maxAdjustedWeek(emptyList(), listOf(lunchCourse, eveningCustom)))
    }
}
