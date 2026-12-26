package com.zccc.yu.jwc.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Entry from NateScarlet/holiday-cn annual JSON. */
data class HolidayDay(
    val date: String, // YYYY-MM-DD
    val name: String,
    val isOffDay: Boolean,
)

enum class OverrideType {
    /** Extra day off (e.g. sports day / school holiday) -> clear classes & study. */
    HOLIDAY,
    /** Work/makeup day -> follow another date's (or weekday's) timetable. */
    SWAP,
}

/** User-configured makeup/swap or extra-holiday rule for a specific date. */
data class DayOverride(
    val date: String, // YYYY-MM-DD
    val type: OverrideType,
    /** If non-blank, copy the exact timetable of this date (YYYY-MM-DD). */
    val sourceDate: String = "",
    /** Fallback weekday index (0=Mon..6=Sun) if sourceDate is blank. */
    val sourceDayOfWeek: Int = 0,
    val note: String = "",
)

data class EffectiveDaySchedule(
    val blocks: List<CourseBlock>,
    val isHolidayOff: Boolean,
    /** Weekday index (0..6) used to evaluate morning/evening study rules; null when off. */
    val effectiveStudyDay: Int?,
    /** Short badge shown under the column date header (e.g. "国庆·休", "调·周三", "调·班"). */
    val badge: String?,
    val badgeIsOff: Boolean = false,
)

object HolidayScheduler {
    private val SHORT_DAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun parseHolidayJson(raw: String): List<HolidayDay> {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("days") ?: return emptyList()
        val out = mutableListOf<HolidayDay>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val date = o.optString("date", "").trim()
            if (date.isBlank()) continue
            out += HolidayDay(
                date = date,
                name = o.optString("name", "").trim(),
                isOffDay = o.optBoolean("isOffDay", true),
            )
        }
        return out
    }

    fun overridesToJson(list: List<DayOverride>): String {
        val arr = JSONArray()
        list.forEach { o ->
            arr.put(
                JSONObject()
                    .put("date", o.date)
                    .put("type", o.type.name)
                    .put("sourceDate", o.sourceDate)
                    .put("sourceDayOfWeek", o.sourceDayOfWeek)
                    .put("note", o.note)
            )
        }
        return arr.toString()
    }

    fun overridesFromJson(raw: String?): List<DayOverride> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val date = o.optString("date", "").trim()
                    if (date.isBlank()) continue
                    val type = runCatching { OverrideType.valueOf(o.optString("type", "SWAP")) }
                        .getOrDefault(OverrideType.SWAP)
                    add(
                        DayOverride(
                            date = date,
                            type = type,
                            sourceDate = o.optString("sourceDate", "").trim(),
                            sourceDayOfWeek = o.optInt("sourceDayOfWeek", 0).coerceIn(0, 6),
                            note = o.optString("note", "").trim(),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Resolves the effective classes, study weekday, and header badge for a given column/day,
     * taking statutory holidays and user swap/holiday overrides into account.
     */
    fun resolveDay(
        date: LocalDate?,
        week: Int,
        dayIndex: Int, // 0=Mon..6=Sun
        termStartEpochDay: Long?,
        allBlocks: List<CourseBlock>,
        holidays: Map<String, HolidayDay>,
        overrides: Map<String, DayOverride>,
        autoSkipStatutoryHoliday: Boolean,
        adjustments: List<CourseAdjustment> = emptyList(),
        showStatutoryBadge: Boolean = true,
    ): EffectiveDaySchedule {
        val normalBlocks = CourseAdjustmentEngine
            .resolveBlocksForWeek(allBlocks, week, adjustments)
            .filter { it.day == dayIndex }
        if (date == null) {
            return EffectiveDaySchedule(normalBlocks, isHolidayOff = false, effectiveStudyDay = dayIndex, badge = null)
        }

        val explicitIncoming = CourseAdjustmentEngine.explicitlyMovedIntoDay(allBlocks, week, dayIndex, adjustments)
        val dateStr = date.toString()
        val override = overrides[dateStr]
        val holiday = holidays[dateStr]

        // 1. User explicit override always takes highest priority
        if (override != null) {
            return when (override.type) {
                OverrideType.HOLIDAY -> {
                    val badge = override.note.ifBlank { "停课" }.take(4)
                    if (explicitIncoming.isNotEmpty()) {
                        EffectiveDaySchedule(
                            blocks = explicitIncoming,
                            isHolidayOff = false,
                            effectiveStudyDay = null,
                            badge = badge,
                            badgeIsOff = true,
                        )
                    } else {
                        EffectiveDaySchedule(
                            blocks = emptyList(),
                            isHolidayOff = true,
                            effectiveStudyDay = null,
                            badge = badge,
                            badgeIsOff = true,
                        )
                    }
                }
                OverrideType.SWAP -> {
                    val srcDate = override.sourceDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val srcDayIndex = srcDate?.let { it.dayOfWeek.value - 1 } ?: override.sourceDayOfWeek
                    val srcWeek = if (srcDate != null && termStartEpochDay != null) {
                        (Math.floorDiv(srcDate.toEpochDay() - termStartEpochDay, 7L) + 1).toInt()
                    } else {
                        week
                    }
                    val srcBlocks = CourseAdjustmentEngine
                        .resolveBlocksForWeek(allBlocks, srcWeek, adjustments)
                        .filter { it.day == srcDayIndex }
                        .map { it.copy(day = dayIndex) }
                    val merged = srcBlocks + explicitIncoming.filter { inc ->
                        srcBlocks.none { it.adjustmentId != null && it.adjustmentId == inc.adjustmentId }
                    }
                    EffectiveDaySchedule(
                        blocks = merged,
                        isHolidayOff = false,
                        effectiveStudyDay = srcDayIndex,
                        badge = "调·${SHORT_DAYS[srcDayIndex]}",
                        badgeIsOff = false,
                    )
                }
            }
        }

        // 2. Statutory holiday from NateScarlet/holiday-cn
        if (holiday != null) {
            val shortName = holiday.name.replace("节", "").take(2)
            return if (holiday.isOffDay) {
                val badgeText = if (!showStatutoryBadge) null else if (shortName.isNotBlank()) "${shortName}·休" else "休"
                if (autoSkipStatutoryHoliday) {
                    if (explicitIncoming.isNotEmpty()) {
                        EffectiveDaySchedule(explicitIncoming, isHolidayOff = false, effectiveStudyDay = null, badge = badgeText, badgeIsOff = true)
                    } else {
                        EffectiveDaySchedule(emptyList(), isHolidayOff = true, effectiveStudyDay = null, badge = badgeText, badgeIsOff = true)
                    }
                } else {
                    EffectiveDaySchedule(normalBlocks, isHolidayOff = false, effectiveStudyDay = dayIndex, badge = badgeText, badgeIsOff = true)
                }
            } else {
                val badgeText = if (!showStatutoryBadge) null else if (shortName.isNotBlank()) "${shortName}·班" else "调·班"
                EffectiveDaySchedule(normalBlocks, isHolidayOff = false, effectiveStudyDay = dayIndex, badge = badgeText, badgeIsOff = false)
            }
        }

        return EffectiveDaySchedule(normalBlocks, isHolidayOff = false, effectiveStudyDay = dayIndex, badge = null)
    }
}

/** Downloads and caches annual China statutory holiday JSON files (NateScarlet/holiday-cn). */
class HolidayStore(context: Context) {
    private val dir = File(context.filesDir, "holidays").apply { mkdirs() }
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun file(year: Int) = File(dir, "$year.json")

    fun cachedYears(): List<Int> =
        dir.listFiles()?.mapNotNull { it.nameWithoutExtension.toIntOrNull() }?.sorted().orEmpty()

    fun loadAll(): Map<String, HolidayDay> {
        val map = LinkedHashMap<String, HolidayDay>()
        dir.listFiles()?.sortedBy { it.name }?.forEach { f ->
            runCatching { HolidayScheduler.parseHolidayJson(f.readText()) }
                .getOrNull()
                ?.forEach { map[it.date] = it }
        }
        return map
    }

    /** Syncs the given years from jsDelivr mirrors; returns successfully updated years. */
    suspend fun syncYears(years: List<Int>): Pair<List<Int>, String?> = withContext(Dispatchers.IO) {
        val updated = mutableListOf<Int>()
        var lastErr: String? = null
        for (y in years.distinct()) {
            var ok = false
            for (mirror in MIRRORS) {
                val url = mirror.format(y)
                val body = runCatching {
                    val req = Request.Builder().url(url).header("Accept", "application/json").build()
                    http.newCall(req).execute().use { resp ->
                        if (resp.code == 404) return@runCatching "NOT_FOUND"
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                        resp.body?.string().orEmpty()
                    }
                }.onFailure { lastErr = "${it.javaClass.simpleName}: ${it.message}" }.getOrNull()

                if (body == "NOT_FOUND") {
                    // Next year's holiday schedule may not be published by State Council yet.
                    break
                }
                if (!body.isNullOrBlank()) {
                    val parsed = runCatching { HolidayScheduler.parseHolidayJson(body) }.getOrNull()
                    if (!parsed.isNullOrEmpty()) {
                        file(y).writeText(body)
                        updated += y
                        ok = true
                        break
                    }
                }
            }
            if (!ok && y == LocalDate.now().year && lastErr == null) {
                lastErr = "未能获取 $y 年节假日数据"
            }
        }
        updated to if (updated.isEmpty()) (lastErr ?: "同步失败，请检查网络") else null
    }

    companion object {
        private val MIRRORS = listOf(
            "https://fastly.jsdelivr.net/gh/NateScarlet/holiday-cn@master/%d.json",
            "https://cdn.jsdelivr.net/gh/NateScarlet/holiday-cn@master/%d.json",
            "https://gcore.jsdelivr.net/gh/NateScarlet/holiday-cn@master/%d.json",
        )
    }
}
