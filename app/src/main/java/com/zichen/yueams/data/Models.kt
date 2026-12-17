package com.zichen.yueams.data

data class Semester(val id: String, val schoolYear: String, val term: String) {
    val label: String get() = "$schoolYear 第${term}学期"
}

data class SemesterList(val semesters: List<Semester>, val currentId: String?)

/** One [TaskActivity] of the EAMS timetable. weeks[i] == true means teaching week i. */
data class Activity(
    val courseName: String,
    val lessonNo: String,
    val teachers: String,
    val room: String,
    val weeks: BooleanArray,
    val slots: MutableList<Pair<Int, Int>> = mutableListOf(), // (dayIndex 0=Mon, unitIndex 0-based)
) {
    fun activeIn(week: Int) = week in weeks.indices && weeks[week]
    val weekText: String get() = compressWeeks(weeks)
}

/** Contiguous block in the timetable grid, built from [Activity.slots]. */
data class CourseBlock(
    val activity: Activity,
    val day: Int,
    val startUnit: Int,
    val endUnit: Int,
    val isAdjusted: Boolean = false,
    val adjustmentId: String? = null,
    val originalSummary: String? = null,
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val isCustomCourse: Boolean = false,
    val customCourseId: String? = null,
) {
    val hasCustomTime: Boolean
        get() = !customStartTime.isNullOrBlank() && !customEndTime.isNullOrBlank()
}

data class CourseTableData(
    val unitCount: Int,
    val activities: List<Activity>,
    val lessons: TableData?,
) {
    val maxWeek: Int = activities.maxOfOrNull { a -> a.weeks.indexOfLast { it } }?.coerceAtLeast(1) ?: 20

    fun blocks(): List<CourseBlock> = activities.flatMap { a ->
        a.slots.groupBy { it.first }.flatMap { (day, list) ->
            val units = list.map { it.second }.distinct().sorted()
            val out = mutableListOf<CourseBlock>()
            var start = units.first()
            var prev = start
            for (u in units.drop(1)) {
                if (u != prev + 1) {
                    out += CourseBlock(a, day, start, prev); start = u
                }
                prev = u
            }
            out += CourseBlock(a, day, start, prev)
            out
        }
    }
}

data class TableData(val headers: List<String>, val rows: List<List<String>>) {
    fun col(vararg names: String): Int {
        for (n in names) {
            val exact = headers.indexOfFirst { it == n }
            if (exact >= 0) return exact
        }
        for (n in names) {
            val fuzzy = headers.indexOfFirst { it.contains(n) }
            if (fuzzy >= 0) return fuzzy
        }
        return -1
    }

    fun cell(row: List<String>, index: Int) = if (index in row.indices) row[index] else ""
}

data class ExamBatch(val id: String, val name: String, val selected: Boolean)

data class GradeHistory(val summary: TableData?, val grades: TableData?)

fun compressWeeks(weeks: BooleanArray): String {
    val active = weeks.indices.filter { weeks[it] && it > 0 }
    if (active.isEmpty()) return ""
    val ranges = mutableListOf<String>()
    var start = active.first()
    var prev = start
    fun flush() { ranges += if (start == prev) "$start" else "$start-$prev" }
    for (w in active.drop(1)) {
        if (w != prev + 1) { flush(); start = w }
        prev = w
    }
    flush()
    return ranges.joinToString(",") + "周"
}

fun weeksToBooleanArray(weeks: Collection<Int>): BooleanArray {
    val clean = weeks.filter { it in 1..52 }
    val max = clean.maxOrNull() ?: 0
    val arr = BooleanArray(max + 1)
    for (w in clean) arr[w] = true
    return arr
}

fun booleanArrayToWeekSet(weeks: BooleanArray): Set<Int> =
    weeks.indices.filter { it > 0 && weeks[it] }.toSortedSet()
