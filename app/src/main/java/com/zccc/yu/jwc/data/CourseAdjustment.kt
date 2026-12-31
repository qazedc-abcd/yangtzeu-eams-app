package com.zccc.yu.jwc.data

import org.json.JSONArray
import org.json.JSONObject

enum class AdjustmentScope {
    /** Only adjust this single week's session (supports cross-week moves via [CourseAdjustment.targetWeek]). */
    THIS_WEEK_ONLY,
    /** Adjust this week and all subsequent teaching weeks (`week >= fromWeek`). */
    THIS_AND_FUTURE_WEEKS,
    /** Adjust for an explicit custom set of teaching weeks ([CourseAdjustment.customWeeks]). */
    CUSTOM_WEEKS,
}

enum class AdjustmentAction {
    /** Move day / period / week and/or change classroom. */
    MOVE,
    /** Cancel / hide this session without altering the raw server cache. */
    CANCEL,
}

/**
 * Per-semester overlay patch applied on top of the cached EAMS timetable.
 * Refreshing official EAMS cache preserves user adjustments; switching accounts clears them.
 */
data class CourseAdjustment(
    val id: String,
    val courseName: String,
    val lessonNo: String = "",
    val teachers: String = "",
    val fromWeek: Int,
    val sourceDay: Int,
    val sourceStartUnit: Int,
    val sourceEndUnit: Int,
    val scope: AdjustmentScope,
    val action: AdjustmentAction = AdjustmentAction.MOVE,
    val targetWeek: Int = fromWeek,
    val targetDay: Int = sourceDay,
    val targetStartUnit: Int = sourceStartUnit,
    val targetEndUnit: Int = sourceEndUnit,
    val targetRoom: String = "",
    val targetCourseName: String = "",
    val targetTeachers: String = "",
    val customWeeks: Set<Int> = emptySet(),
    val customStartTime: String = "",
    val customEndTime: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** User-created custom course overlaid onto the timetable alongside official EAMS blocks. */
data class CustomCourse(
    val id: String,
    val courseName: String,
    val room: String = "",
    val teachers: String = "",
    val weeks: Set<Int>,
    val day: Int,
    val startUnit: Int = 0,
    val endUnit: Int = startUnit,
    val customStartTime: String = "",
    val customEndTime: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val hasCustomTime: Boolean
        get() = customStartTime.isNotBlank() && customEndTime.isNotBlank()

    fun toCourseBlock(): CourseBlock {
        val sUnit = startUnit.coerceAtLeast(0)
        val eUnit = endUnit.coerceAtLeast(sUnit)
        val act = Activity(
            courseName = courseName,
            lessonNo = "custom:$id",
            teachers = teachers,
            room = room,
            weeks = weeksToBooleanArray(weeks),
            slots = (sUnit..eUnit).map { day.coerceIn(0, 6) to it }.toMutableList(),
        )
        return CourseBlock(
            activity = act,
            day = day.coerceIn(0, 6),
            startUnit = sUnit,
            endUnit = eUnit,
            customStartTime = customStartTime.takeIf { it.isNotBlank() },
            customEndTime = customEndTime.takeIf { it.isNotBlank() },
            isCustomCourse = true,
            customCourseId = id,
        )
    }
}

object CourseAdjustmentEngine {
    private val SHORT_DAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun unitRangeText(startUnit: Int, endUnit: Int): String =
        if (startUnit == endUnit) "第${startUnit + 1}大节" else "第${startUnit + 1}-${endUnit + 1}大节"

    fun dayLabel(dayIndex: Int): String = SHORT_DAYS.getOrElse(dayIndex) { "周?" }

    fun toJson(list: List<CourseAdjustment>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("courseName", a.courseName)
                    .put("lessonNo", a.lessonNo)
                    .put("teachers", a.teachers)
                    .put("fromWeek", a.fromWeek)
                    .put("sourceDay", a.sourceDay)
                    .put("sourceStartUnit", a.sourceStartUnit)
                    .put("sourceEndUnit", a.sourceEndUnit)
                    .put("scope", a.scope.name)
                    .put("action", a.action.name)
                    .put("targetWeek", a.targetWeek)
                    .put("targetDay", a.targetDay)
                    .put("targetStartUnit", a.targetStartUnit)
                    .put("targetEndUnit", a.targetEndUnit)
                    .put("targetRoom", a.targetRoom)
                    .put("targetCourseName", a.targetCourseName)
                    .put("targetTeachers", a.targetTeachers)
                    .put("customWeeks", JSONArray(a.customWeeks.filter { it in 1..52 }.sorted()))
                    .put("customStartTime", a.customStartTime)
                    .put("customEndTime", a.customEndTime)
                    .put("note", a.note)
                    .put("createdAt", a.createdAt)
            )
        }
        return arr.toString()
    }

    fun fromJson(raw: String?): List<CourseAdjustment> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val courseName = o.optString("courseName", "").trim()
                    if (id.isBlank() || courseName.isBlank()) continue
                    val scope = runCatching { AdjustmentScope.valueOf(o.optString("scope", "THIS_WEEK_ONLY")) }
                        .getOrDefault(AdjustmentScope.THIS_WEEK_ONLY)
                    val action = runCatching { AdjustmentAction.valueOf(o.optString("action", "MOVE")) }
                        .getOrDefault(AdjustmentAction.MOVE)
                    val fromWeek = o.optInt("fromWeek", 1).coerceAtLeast(1)
                    val sourceDay = o.optInt("sourceDay", 0).coerceIn(0, 6)
                    val sourceStart = o.optInt("sourceStartUnit", 0).coerceAtLeast(0)
                    val sourceEnd = o.optInt("sourceEndUnit", sourceStart).coerceAtLeast(sourceStart)
                    val targetWeek = o.optInt("targetWeek", fromWeek).coerceAtLeast(1)
                    val targetDay = o.optInt("targetDay", sourceDay).coerceIn(0, 6)
                    val targetStart = o.optInt("targetStartUnit", sourceStart).coerceAtLeast(0)
                    val targetEnd = o.optInt("targetEndUnit", sourceEnd).coerceAtLeast(targetStart)
                    val cwArr = o.optJSONArray("customWeeks")
                    val customWeeks = buildList {
                        if (cwArr != null) {
                            for (j in 0 until cwArr.length()) {
                                val w = cwArr.optInt(j, -1)
                                if (w in 1..52) add(w)
                            }
                        }
                    }.toSortedSet()
                    add(
                        CourseAdjustment(
                            id = id,
                            courseName = courseName,
                            lessonNo = o.optString("lessonNo", ""),
                            teachers = o.optString("teachers", ""),
                            fromWeek = fromWeek,
                            sourceDay = sourceDay,
                            sourceStartUnit = sourceStart,
                            sourceEndUnit = sourceEnd,
                            scope = scope,
                            action = action,
                            targetWeek = targetWeek,
                            targetDay = targetDay,
                            targetStartUnit = targetStart,
                            targetEndUnit = targetEnd,
                            targetRoom = o.optString("targetRoom", ""),
                            targetCourseName = o.optString("targetCourseName", ""),
                            targetTeachers = o.optString("targetTeachers", ""),
                            customWeeks = customWeeks,
                            customStartTime = o.optString("customStartTime", ""),
                            customEndTime = o.optString("customEndTime", ""),
                            note = o.optString("note", ""),
                            createdAt = o.optLong("createdAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun customCoursesToJson(list: List<CustomCourse>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("courseName", c.courseName)
                    .put("room", c.room)
                    .put("teachers", c.teachers)
                    .put("weeks", JSONArray(c.weeks.filter { it in 1..52 }.sorted()))
                    .put("day", c.day)
                    .put("startUnit", c.startUnit)
                    .put("endUnit", c.endUnit)
                    .put("customStartTime", c.customStartTime)
                    .put("customEndTime", c.customEndTime)
                    .put("createdAt", c.createdAt)
            )
        }
        return arr.toString()
    }

    fun customCoursesFromJson(raw: String?): List<CustomCourse> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val courseName = o.optString("courseName", "").trim()
                    if (id.isBlank() || courseName.isBlank()) continue
                    val wArr = o.optJSONArray("weeks")
                    val weeks = buildList {
                        if (wArr != null) {
                            for (j in 0 until wArr.length()) {
                                val w = wArr.optInt(j, -1)
                                if (w in 1..52) add(w)
                            }
                        }
                    }.toSortedSet()
                    val day = o.optInt("day", 0).coerceIn(0, 6)
                    val sUnit = o.optInt("startUnit", 0).coerceAtLeast(0)
                    val eUnit = o.optInt("endUnit", sUnit).coerceAtLeast(sUnit)
                    add(
                        CustomCourse(
                            id = id,
                            courseName = courseName,
                            room = o.optString("room", ""),
                            teachers = o.optString("teachers", ""),
                            weeks = weeks,
                            day = day,
                            startUnit = sUnit,
                            endUnit = eUnit,
                            customStartTime = o.optString("customStartTime", ""),
                            customEndTime = o.optString("customEndTime", ""),
                            createdAt = o.optLong("createdAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun maxAdjustedWeek(
        adjustments: List<CourseAdjustment>,
        customCourses: List<CustomCourse> = emptyList(),
    ): Int {
        val customMax = customCourses.asSequence()
            .flatMap { it.weeks.asSequence() }
            .filter { it in 1..52 }
            .maxOrNull() ?: 0
        val adjMax = adjustments.asSequence()
            .filter { it.action == AdjustmentAction.MOVE }
            .map { adj ->
                when (adj.scope) {
                    AdjustmentScope.THIS_WEEK_ONLY -> if (adj.targetWeek > 0) adj.targetWeek else adj.fromWeek
                    AdjustmentScope.CUSTOM_WEEKS -> adj.customWeeks.filter { it in 1..52 }.maxOrNull() ?: 0
                    AdjustmentScope.THIS_AND_FUTURE_WEEKS -> adj.fromWeek
                }
            }
            .maxOrNull() ?: 0
        return maxOf(customMax, adjMax)
    }

    fun inferUnitRangeFromClock(
        startTime: String,
        endTime: String,
        config: ScheduleConfig,
        day: Int,
    ): Pair<Int, Int> {
        val sm = ScheduleConfig.parseMinutes(startTime) ?: return 0 to 0
        val em = ScheduleConfig.parseMinutes(endTime) ?: return 0 to 0
        val parsed = config.periodsFor(day).mapNotNull { p ->
            val ps = ScheduleConfig.parseMinutes(p.start) ?: return@mapNotNull null
            val pe = ScheduleConfig.parseMinutes(p.end) ?: return@mapNotNull null
            Triple(p, ps, pe)
        }
        if (parsed.isEmpty()) return 0 to 0
        val matched = parsed.filter { (_, ps, pe) -> ps < em && sm < pe }
        if (matched.isNotEmpty()) {
            val firstIdx = (matched.first().first.index - 1).coerceAtLeast(0)
            val lastIdx = (matched.last().first.index - 1).coerceAtLeast(firstIdx)
            return firstIdx to lastIdx
        }
        val nextPeriod = parsed.firstOrNull { (_, _, pe) -> sm < pe }
        val idx = if (nextPeriod != null) {
            (nextPeriod.first.index - 1).coerceAtLeast(0)
        } else {
            (parsed.last().first.index - 1).coerceAtLeast(0)
        }
        return idx to idx
    }

    /**
     * Resolves all effective [CourseBlock]s in [week] after applying [adjustments] chronologically.
     * Supports single-week moves (including cross-week), permanent-from-week moves, swaps, and cancellations.
     */
    fun resolveBlocksForWeek(
        allBlocks: List<CourseBlock>,
        week: Int,
        adjustments: List<CourseAdjustment>,
    ): List<CourseBlock> {
        if (week <= 0) return emptyList()
        if (adjustments.isEmpty()) return allBlocks.filter { it.activity.activeIn(week) }

        val relevantWeeks = buildSet {
            add(week)
            adjustments.forEach {
                if (it.fromWeek > 0) add(it.fromWeek)
                if (it.targetWeek > 0) add(it.targetWeek)
                it.customWeeks.forEach { cw -> if (cw > 0) add(cw) }
            }
        }

        val weekMap = LinkedHashMap<Int, MutableList<CourseBlock>>(relevantWeeks.size)
        for (w in relevantWeeks) {
            weekMap[w] = allBlocks.filter { it.activity.activeIn(w) }.toMutableList()
        }

        for (adj in adjustments.sortedBy { it.createdAt }) {
            when (adj.scope) {
                AdjustmentScope.THIS_AND_FUTURE_WEEKS -> {
                    for (w in relevantWeeks) {
                        if (w < adj.fromWeek) continue
                        val list = weekMap[w] ?: continue
                        val matching = list.filter { matches(it, adj) }
                        if (matching.isEmpty()) continue
                        list.removeAll { matches(it, adj) }
                        if (adj.action == AdjustmentAction.MOVE) {
                            matching.forEach { b -> list += applyMove(b, adj, w) }
                        }
                    }
                }
                AdjustmentScope.THIS_WEEK_ONLY -> {
                    val srcList = weekMap[adj.fromWeek] ?: continue
                    val idx = srcList.indexOfFirst { matches(it, adj) }
                    if (idx < 0) continue
                    val matched = srcList.removeAt(idx)
                    if (adj.action == AdjustmentAction.MOVE) {
                        val dstWeek = if (adj.targetWeek > 0) adj.targetWeek else adj.fromWeek
                        weekMap[dstWeek]?.add(applyMove(matched, adj, adj.fromWeek))
                    }
                }
                AdjustmentScope.CUSTOM_WEEKS -> {
                    val template = allBlocks.firstOrNull { matches(it, adj) }
                        ?: weekMap.values.asSequence().flatten().firstOrNull { matches(it, adj) }
                    for (w in relevantWeeks) {
                        val list = weekMap[w] ?: continue
                        if (adj.action == AdjustmentAction.CANCEL) {
                            if (w in adj.customWeeks) list.removeAll { matches(it, adj) }
                        } else {
                            list.removeAll { matches(it, adj) }
                            if (template != null && w in adj.customWeeks) {
                                list += applyMove(template, adj, sourceWeek = w, overrideWeeks = adj.customWeeks)
                            }
                        }
                    }
                }
            }
        }

        return weekMap[week].orEmpty()
    }

    /**
     * Returns blocks explicitly moved into `(week, dayIndex)` via a [AdjustmentScope.THIS_WEEK_ONLY] move.
     * Used so manually rescheduling a make-up session onto a holiday still takes effect on that date.
     */
    fun explicitlyMovedIntoDay(
        allBlocks: List<CourseBlock>,
        week: Int,
        dayIndex: Int,
        adjustments: List<CourseAdjustment>,
    ): List<CourseBlock> {
        if (adjustments.isEmpty() || week <= 0) return emptyList()
        val incomingIds = adjustments
            .filter {
                it.scope == AdjustmentScope.THIS_WEEK_ONLY &&
                    it.action == AdjustmentAction.MOVE &&
                    (if (it.targetWeek > 0) it.targetWeek else it.fromWeek) == week &&
                    it.targetDay == dayIndex
            }
            .map { it.id }
            .toSet()
        if (incomingIds.isEmpty()) return emptyList()
        return resolveBlocksForWeek(allBlocks, week, adjustments)
            .filter { it.day == dayIndex && it.isAdjusted && it.adjustmentId in incomingIds }
    }

    fun describe(adj: CourseAdjustment): String {
        val src = "第${adj.fromWeek}周 ${dayLabel(adj.sourceDay)} ${unitRangeText(adj.sourceStartUnit, adj.sourceEndUnit)}"
        val scopeLabel = when (adj.scope) {
            AdjustmentScope.THIS_WEEK_ONLY -> "仅该周"
            AdjustmentScope.THIS_AND_FUTURE_WEEKS -> "第${adj.fromWeek}周起后续"
            AdjustmentScope.CUSTOM_WEEKS -> {
                val wk = compressWeeks(weeksToBooleanArray(adj.customWeeks)).ifBlank { "无周次" }
                "指定周($wk)"
            }
        }
        if (adj.action == AdjustmentAction.CANCEL) {
            return "$scopeLabel 停课/取消（原 $src）"
        }
        val dstWeek = if (adj.targetWeek > 0) adj.targetWeek else adj.fromWeek
        val weekPart = if (adj.scope == AdjustmentScope.THIS_WEEK_ONLY && dstWeek != adj.fromWeek) "第${dstWeek}周 " else ""
        val timePart = if (adj.customStartTime.isNotBlank() && adj.customEndTime.isNotBlank()) {
            "${adj.customStartTime}-${adj.customEndTime}"
        } else {
            unitRangeText(adj.targetStartUnit, adj.targetEndUnit)
        }
        val dst = "$weekPart${dayLabel(adj.targetDay)} $timePart"
        val namePart = if (adj.targetCourseName.isNotBlank() && adj.targetCourseName != adj.courseName) {
            " [${adj.targetCourseName}]"
        } else ""
        val roomPart = if (adj.targetRoom.isNotBlank()) " @${adj.targetRoom}" else ""
        return "$scopeLabel 调至 $dst$namePart$roomPart（原 $src）"
    }

    private fun matches(b: CourseBlock, adj: CourseAdjustment): Boolean =
        b.day == adj.sourceDay &&
            b.startUnit == adj.sourceStartUnit &&
            b.endUnit == adj.sourceEndUnit &&
            b.activity.courseName == adj.courseName &&
            (adj.lessonNo.isBlank() || b.activity.lessonNo == adj.lessonNo)

    private fun applyMove(
        b: CourseBlock,
        adj: CourseAdjustment,
        sourceWeek: Int,
        overrideWeeks: Set<Int>? = null,
    ): CourseBlock {
        val newRoom = if (adj.targetRoom.isNotBlank()) adj.targetRoom else b.activity.room
        val newCourseName = if (adj.targetCourseName.isNotBlank()) adj.targetCourseName else b.activity.courseName
        val newTeachers = if (adj.targetTeachers.isNotBlank()) adj.targetTeachers else b.activity.teachers
        val newWeeks = if (overrideWeeks != null) weeksToBooleanArray(overrideWeeks) else b.activity.weeks
        val updatedActivity = if (
            newRoom != b.activity.room ||
            newCourseName != b.activity.courseName ||
            newTeachers != b.activity.teachers ||
            overrideWeeks != null
        ) {
            b.activity.copy(
                courseName = newCourseName,
                teachers = newTeachers,
                room = newRoom,
                weeks = newWeeks,
            )
        } else {
            b.activity
        }
        val orig = b.originalSummary ?: buildString {
            if (adj.scope == AdjustmentScope.CUSTOM_WEEKS) {
                val wk = b.activity.weekText.ifBlank { "第${sourceWeek}周" }
                append("原$wk ${dayLabel(b.day)} ${unitRangeText(b.startUnit, b.endUnit)}")
            } else {
                append("原第${sourceWeek}周 ${dayLabel(b.day)} ${unitRangeText(b.startUnit, b.endUnit)}")
            }
            if (b.activity.room.isNotBlank()) append(" @${b.activity.room}")
        }
        val hasCustom = adj.customStartTime != "-" &&
            adj.customStartTime.isNotBlank() &&
            adj.customEndTime.isNotBlank()
        return b.copy(
            activity = updatedActivity,
            day = adj.targetDay,
            startUnit = adj.targetStartUnit,
            endUnit = adj.targetEndUnit,
            isAdjusted = true,
            adjustmentId = adj.id,
            originalSummary = orig,
            customStartTime = if (hasCustom) adj.customStartTime else null,
            customEndTime = if (hasCustom) adj.customEndTime else null,
        )
    }
}
