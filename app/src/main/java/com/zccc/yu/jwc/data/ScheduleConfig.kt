package com.zccc.yu.jwc.data

import org.json.JSONArray
import org.json.JSONObject

/** One big section (大节; EAMS uses zero-based slots). */
data class PeriodTime(
    val index: Int, // one-based
    val start: String,
    val end: String,
)

data class StudySessionConfig(
    val enabled: Boolean,
    val start: String,
    val end: String,
    /** Day indices: 0 = Mon, 1 = Tue, ..., 5 = Sat, 6 = Sun. */
    val days: Set<Int>,
    val location: String = "",
    val dayLocations: Map<Int, String> = emptyMap(),
    val followFirstClass: Boolean = false,
) {
    /**
     * Resolves the effective room for [day]:
     * 1) Explicit per-day override if non-blank;
     * 2) Period-1 (早八) course room when [followFirstClass] is enabled and period 1 has a room;
     * 3) Default [location].
     */
    fun resolveLocation(day: Int, dayBlocks: List<CourseBlock> = emptyList()): String {
        val perDay = dayLocations[day]?.trim().orEmpty()
        if (perDay.isNotBlank()) return perDay
        if (followFirstClass) {
            val firstRoom = dayBlocks.firstOrNull { it.startUnit == 0 }?.activity?.room?.trim().orEmpty()
            if (firstRoom.isNotBlank()) return firstRoom
        }
        return location.trim()
    }
}

data class ScheduleConfig(
    val week: List<List<PeriodTime>> = ScheduleDocument.bundled.week,
    val overrides: Map<Int, Map<Int, PeriodTime>> = emptyMap(),
    val morningStudy: StudySessionConfig = DEFAULT_MORNING_STUDY,
    val eveningStudy: StudySessionConfig = DEFAULT_EVENING_STUDY,
) {
    private val effectiveWeek = week.mapIndexed { day, periods ->
        val edits = overrides[day]
        if (edits.isNullOrEmpty()) periods else periods.map { edits[it.index] ?: it }
    }

    fun periodsFor(day: Int): List<PeriodTime> = effectiveWeek.getOrNull(day).orEmpty()

    fun isOverridden(day: Int, index: Int) = overrides[day]?.containsKey(index) == true

    fun withPeriod(day: Int, period: PeriodTime): ScheduleConfig {
        val original = week[day][period.index - 1]
        val edits = overrides[day].orEmpty()
        val updated = if (period == original) edits - period.index else edits + (period.index to period)
        return copy(overrides = if (updated.isEmpty()) overrides - day else overrides + (day to updated))
    }

    /** Resolves effective (start, end) "HH:mm" strings for [b], preferring custom time over period time. */
    fun resolveBlockClock(b: CourseBlock): Pair<String, String>? {
        if (b.hasCustomTime) {
            val s = normalizeTime(b.customStartTime!!)
            val e = normalizeTime(b.customEndTime!!)
            if (s != null && e != null) return s to e
        }
        val periods = periodsFor(b.day)
        val sp = periods.getOrNull(b.startUnit)?.start ?: return null
        val ep = periods.getOrNull(b.endUnit)?.end ?: return null
        return sp to ep
    }

    fun overlaps(first: CourseBlock, second: CourseBlock): Boolean {
        if (first.day != second.day) return false
        val a = resolveBlockClock(first)
        val b = resolveBlockClock(second)
        return if (a != null && b != null) a.first < b.second && b.first < a.second
        else first.startUnit <= second.endUnit && second.startUnit <= first.endUnit
    }

    /** Study runs only when its actual clock range is free. */
    fun eveningConflictsWith(dayBlocks: List<CourseBlock>): Boolean {
        val eStart = parseMinutes(eveningStudy.start)
        val eEnd = parseMinutes(eveningStudy.end)
        for (b in dayBlocks) {
            if (eStart != null && eEnd != null) {
                val clock = resolveBlockClock(b)
                val pStart = clock?.first?.let { parseMinutes(it) }
                val pEnd = clock?.second?.let { parseMinutes(it) }
                if (pStart != null && pEnd != null) {
                    if (pStart < eEnd && eStart < pEnd) return true
                    continue
                }
            }
            if (b.endUnit >= 4) return true
        }
        return false
    }

    /** Target big-period range (inclusive) where the evening study block should be placed. */
    fun eveningUnitRange(day: Int): Pair<Int, Int> =
        CourseAdjustmentEngine.inferUnitRangeFromClock(eveningStudy.start, eveningStudy.end, this, day)

    // Only personal settings are persisted here. School times use their own versioned cache.
    fun toJson(): String {
        val root = JSONObject()
        val arr = JSONArray()
        overrides.forEach { (day, edits) ->
            edits.values.forEach { p ->
                arr.put(JSONObject().put("day", day).put("index", p.index).put("start", p.start).put("end", p.end))
            }
        }
        root.put("overrides", arr)
        root.put("morning", studyToJson(morningStudy))
        root.put("evening", studyToJson(eveningStudy))
        return root.toString()
    }

    companion object {
        // Frozen v1.0.1 defaults, used only to distinguish old personal edits from saved defaults.
        private val legacyPeriods = listOf(
            PeriodTime(1, "08:00", "09:35"),
            PeriodTime(2, "10:05", "11:40"),
            PeriodTime(3, "14:00", "15:35"),
            PeriodTime(4, "16:05", "17:40"),
            PeriodTime(5, "19:00", "20:35"),
        )

        // 早自习：默认关闭，07:20-07:55，周一到周五，早八有课时默认沿用早八教室
        val DEFAULT_MORNING_STUDY = StudySessionConfig(
            enabled = false,
            start = "07:20",
            end = "07:55",
            days = setOf(0, 1, 2, 3, 4),
            followFirstClass = true,
        )

        // 晚自习：默认关闭，19:00-21:00，周日、周一到周四，默认固定一个教室
        val DEFAULT_EVENING_STUDY = StudySessionConfig(
            enabled = false,
            start = "19:00",
            end = "21:00",
            days = setOf(6, 0, 1, 2, 3),
            followFirstClass = false,
        )

        fun fromJson(raw: String?): ScheduleConfig {
            if (raw.isNullOrBlank()) return ScheduleConfig()
            return runCatching {
                val root = JSONObject(raw)
                val legacy = !root.has("overrides")
                val arr = root.optJSONArray(if (legacy) "periods" else "overrides") ?: JSONArray()
                val edits = mutableMapOf<Int, MutableMap<Int, PeriodTime>>()
                for (i in 0 until arr.length()) {
                    val entry = arr.getJSONObject(i)
                    val index = entry.optInt("index", i + 1)
                    val start = normalizeTime(entry.optString("start")) ?: continue
                    val end = normalizeTime(entry.optString("end")) ?: continue
                    if (start >= end || index !in 1..16) continue
                    val period = PeriodTime(index, start, end)
                    if (legacy && legacyPeriods.getOrNull(index - 1) == period) continue
                    val day = entry.optInt("day", -1)
                    val days = if (legacy) 0..6 else day..day
                    for (d in days) if (d in 0..6) edits.getOrPut(d) { mutableMapOf() }[index] = period
                }
                ScheduleConfig(
                    overrides = edits,
                    morningStudy = studyFromJson(root.optJSONObject("morning"), DEFAULT_MORNING_STUDY),
                    eveningStudy = studyFromJson(root.optJSONObject("evening"), DEFAULT_EVENING_STUDY),
                )
            }.getOrDefault(ScheduleConfig())
        }

        private fun studyToJson(s: StudySessionConfig): JSONObject = JSONObject().apply {
            put("enabled", s.enabled)
            put("start", s.start)
            put("end", s.end)
            put("days", JSONArray(s.days.sorted()))
            put("location", s.location)
            put("followFirstClass", s.followFirstClass)
            val dl = JSONObject()
            s.dayLocations.forEach { (k, v) -> if (v.isNotBlank()) dl.put(k.toString(), v.trim()) }
            put("dayLocations", dl)
        }

        private fun studyFromJson(o: JSONObject?, fallback: StudySessionConfig): StudySessionConfig {
            if (o == null) return fallback
            val days = mutableSetOf<Int>()
            val arr = o.optJSONArray("days")
            if (arr != null) {
                for (i in 0 until arr.length()) days += arr.optInt(i)
            }
            val dayLocs = mutableMapOf<Int, String>()
            val dl = o.optJSONObject("dayLocations")
            if (dl != null) {
                val keys = dl.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val d = k.toIntOrNull() ?: continue
                    val v = dl.optString(k, "").trim()
                    if (v.isNotBlank()) dayLocs[d] = v
                }
            }
            return StudySessionConfig(
                enabled = o.optBoolean("enabled", fallback.enabled),
                start = o.optString("start", fallback.start),
                end = o.optString("end", fallback.end),
                days = if (arr != null) days else fallback.days,
                location = o.optString("location", fallback.location),
                dayLocations = dayLocs,
                followFirstClass = o.optBoolean("followFirstClass", fallback.followFirstClass),
            )
        }

        fun parseMinutes(hhmm: String): Int? {
            val parts = hhmm.trim().replace('：', ':').split(':')
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }

        fun normalizeTime(hhmm: String): String? {
            val mins = parseMinutes(hhmm) ?: return null
            return "%02d:%02d".format(java.util.Locale.ROOT, mins / 60, mins % 60)
        }
    }
}
