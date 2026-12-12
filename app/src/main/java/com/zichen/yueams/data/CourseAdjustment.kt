package com.zichen.yueams.data

import org.json.JSONArray
import org.json.JSONObject

enum class AdjustmentScope {
    /** Only adjust this single week's session (supports cross-week moves via [CourseAdjustment.targetWeek]). */
    THIS_WEEK_ONLY,
    /** Adjust this week and all subsequent teaching weeks (`week >= fromWeek`). */
    THIS_AND_FUTURE_WEEKS,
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
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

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
                            note = o.optString("note", ""),
                            createdAt = o.optLong("createdAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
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
        val scopeLabel = if (adj.scope == AdjustmentScope.THIS_WEEK_ONLY) "仅该周" else "第${adj.fromWeek}周起后续"
        if (adj.action == AdjustmentAction.CANCEL) {
            return "$scopeLabel 停课/取消（原 $src）"
        }
        val dstWeek = if (adj.targetWeek > 0) adj.targetWeek else adj.fromWeek
        val weekPart = if (adj.scope == AdjustmentScope.THIS_WEEK_ONLY && dstWeek != adj.fromWeek) "第${dstWeek}周 " else ""
        val dst = "$weekPart${dayLabel(adj.targetDay)} ${unitRangeText(adj.targetStartUnit, adj.targetEndUnit)}"
        val roomPart = if (adj.targetRoom.isNotBlank()) " @${adj.targetRoom}" else ""
        return "$scopeLabel 调至 $dst$roomPart（原 $src）"
    }

    private fun matches(b: CourseBlock, adj: CourseAdjustment): Boolean =
        b.day == adj.sourceDay &&
            b.startUnit == adj.sourceStartUnit &&
            b.endUnit == adj.sourceEndUnit &&
            b.activity.courseName == adj.courseName &&
            (adj.lessonNo.isBlank() || b.activity.lessonNo == adj.lessonNo)

    private fun applyMove(b: CourseBlock, adj: CourseAdjustment, sourceWeek: Int): CourseBlock {
        val updatedActivity = if (adj.targetRoom.isNotBlank() && adj.targetRoom != b.activity.room) {
            b.activity.copy(room = adj.targetRoom)
        } else {
            b.activity
        }
        val orig = b.originalSummary ?: buildString {
            append("原第${sourceWeek}周 ${dayLabel(b.day)} ${unitRangeText(b.startUnit, b.endUnit)}")
            if (b.activity.room.isNotBlank()) append(" @${b.activity.room}")
        }
        return b.copy(
            activity = updatedActivity,
            day = adj.targetDay,
            startUnit = adj.targetStartUnit,
            endUnit = adj.targetEndUnit,
            isAdjusted = true,
            adjustmentId = adj.id,
            originalSummary = orig,
        )
    }
}
