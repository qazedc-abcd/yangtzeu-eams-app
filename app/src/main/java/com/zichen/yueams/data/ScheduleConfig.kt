package com.zichen.yueams.data

import org.json.JSONArray
import org.json.JSONObject

/** One big section (大节; YangtzeU EAMS indexes courses directly by big period 0..4). */
data class PeriodTime(
    val index: Int, // 1..5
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
    val periods: List<PeriodTime> = DEFAULT_PERIODS,
    val morningStudy: StudySessionConfig = DEFAULT_MORNING_STUDY,
    val eveningStudy: StudySessionConfig = DEFAULT_EVENING_STUDY,
) {
    /** Returns the (start, end) clock labels for a 0-based big period index (0..4). */
    fun unitTimeLabel(unitIndex: Int): Pair<String, String>? {
        val period = periods.getOrNull(unitIndex) ?: return null
        return period.start to period.end
    }

    /** Resolves effective (start, end) "HH:mm" strings for [b], preferring custom time over period time. */
    fun resolveBlockClock(b: CourseBlock): Pair<String, String>? {
        if (b.hasCustomTime) {
            val s = normalizeTime(b.customStartTime!!)
            val e = normalizeTime(b.customEndTime!!)
            if (s != null && e != null) return s to e
        }
        val sp = periods.getOrNull(b.startUnit)?.start ?: return null
        val ep = periods.getOrNull(b.endUnit)?.end ?: return null
        return sp to ep
    }

    /**
     * Checks whether an evening study block conflicts with any scheduled course on the same day.
     * In YangtzeU, evening study (19:00-21:00) overlaps with Period 5 (unit index 4, 19:00-20:35).
     */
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
    fun eveningUnitRange(periodCount: Int): Pair<Int, Int> {
        val maxIdx = (periodCount - 1).coerceAtLeast(0)
        val eStart = parseMinutes(eveningStudy.start)
        val eEnd = parseMinutes(eveningStudy.end)
        if (eStart != null && eEnd != null) {
            val matched = periods.filter {
                val ps = parseMinutes(it.start) ?: return@filter false
                val pe = parseMinutes(it.end) ?: return@filter false
                ps < eEnd && eStart < pe
            }
            if (matched.isNotEmpty()) {
                val startUnit = (matched.first().index - 1).coerceIn(0, maxIdx)
                val endUnit = (matched.last().index - 1).coerceIn(startUnit, maxIdx)
                return startUnit to endUnit
            }
        }
        val idx = 4.coerceAtMost(maxIdx)
        return idx to idx
    }

    fun toJson(): String {
        val root = JSONObject()
        val arr = JSONArray()
        periods.forEach { p ->
            arr.put(JSONObject().put("index", p.index).put("start", p.start).put("end", p.end))
        }
        root.put("periods", arr)
        root.put("morning", studyToJson(morningStudy))
        root.put("evening", studyToJson(eveningStudy))
        return root.toString()
    }

    companion object {
        val DEFAULT_PERIODS = listOf(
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
                val periods = mutableListOf<PeriodTime>()
                val arr = root.optJSONArray("periods")
                if (arr != null && arr.length() == 5) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        periods += PeriodTime(
                            index = o.optInt("index", i + 1),
                            start = o.optString("start", DEFAULT_PERIODS[i].start),
                            end = o.optString("end", DEFAULT_PERIODS[i].end),
                        )
                    }
                }
                ScheduleConfig(
                    periods = if (periods.size == 5) periods else DEFAULT_PERIODS,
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
            return "%02d:%02d".format(mins / 60, mins % 60)
        }
    }
}
