package com.zccc.yu.jwc.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zccc.yu.jwc.R
import com.zccc.yu.jwc.App
import com.zccc.yu.jwc.data.CourseAdjustment
import com.zccc.yu.jwc.data.CourseTableData
import com.zccc.yu.jwc.data.CustomCourse
import com.zccc.yu.jwc.data.DayOverride
import com.zccc.yu.jwc.data.HolidayDay
import com.zccc.yu.jwc.data.HolidayScheduler
import com.zccc.yu.jwc.data.ScheduleConfig
import com.zccc.yu.jwc.data.TableData
import com.zccc.yu.jwc.parse.EamsParser
import com.zccc.yu.jwc.ui.MainActivity
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

data class LiveClassSnapshot(
    val title: String,
    val room: String,
    val seat: String = "",
    val startMin: Int,
    val endMin: Int,
    val startText: String,
    val endText: String,
    val inProgress: Boolean,
    val minutesLeft: Int,
    val progressPercent: Int,
    val isStudy: Boolean,
    val isExam: Boolean = false,
) {
    val shortChipText: String
        get() {
            val shortRoom = room.replace("校区", "").trim()
            val shortName = title.replace(Regex("""\([^)]*\)"""), "").take(4)
            return when {
                isExam && shortRoom.isNotBlank() && seat.isNotBlank() -> "$shortRoom ${seat}座"
                isExam && shortRoom.isNotBlank() -> "考 $shortRoom"
                isExam && seat.isNotBlank() -> "考$shortName ${seat}座"
                isExam -> "考$shortName"
                shortRoom.isNotBlank() -> shortRoom
                else -> shortName
            }
        }

    val notificationTitle: String
        get() = when {
            isExam && inProgress -> "正在考试：$title"
            isExam -> "即将考试：$title"
            inProgress -> "正在进行：$title"
            else -> "即将开始：$title"
        }

    val notificationBody: String
        get() {
            val loc = listOfNotNull(
                room.takeIf { it.isNotBlank() },
                seat.takeIf { it.isNotBlank() }?.let { "${it}号座" },
            ).joinToString(" · ")
            val prefix = if (loc.isNotBlank()) "$loc · " else ""
            val state = when {
                isExam && inProgress -> "剩 $minutesLeft 分钟结束"
                isExam -> "$minutesLeft 分钟后开考"
                inProgress -> "剩 $minutesLeft 分钟下课"
                else -> "$minutesLeft 分钟后开始"
            }
            return "$prefix$startText-$endText · $state"
        }
}

object LiveClassNotifier {
    const val CHANNEL_ID = "yu_live_class"
    const val NOTIFY_ID = 40901
    private const val PRE_CLASS_MINUTES = 20
    private const val PRE_EXAM_MINUTES = 60
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    enum class Vendor { ColorOS, HyperOS, OriginOS, Standard }

    fun detectVendor(): Vendor {
        val m = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> Vendor.ColorOS
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> Vendor.HyperOS
            m.contains("vivo") || m.contains("iqoo") -> Vendor.OriginOS
            else -> Vendor.Standard
        }
    }

    fun statusSummary(context: Context): String {
        val vendor = detectVendor()
        val vendorLabel = when (vendor) {
            Vendor.ColorOS -> "ColorOS / 欧加"
            Vendor.HyperOS -> "小米澎湃 OS"
            Vendor.OriginOS -> "vivo OriginOS"
            Vendor.Standard -> "Android"
        }
        return if (Build.VERSION.SDK_INT >= 36) {
            val promoted = canPostPromoted(context)
            if (promoted) "$vendorLabel · 已启用 Android 16 实时动态通知（Live Updates）"
            else "$vendorLabel · 支持 Android 16 实时动态通知（需在系统通知设置开启“实时更新”）"
        } else {
            when (vendor) {
                Vendor.HyperOS -> "小米澎湃 OS（Android ${Build.VERSION.RELEASE}）· 附加焦点参数，未注册白名单时自动回落原生动态通知"
                Vendor.ColorOS -> "ColorOS（Android ${Build.VERSION.RELEASE}）· 私有流体云需企业白名单，已自动回落原生动态通知"
                Vendor.OriginOS -> "OriginOS（Android ${Build.VERSION.RELEASE}）· 私有原子岛需企业白名单，已自动回落原生动态通知"
                Vendor.Standard -> "Android ${Build.VERSION.RELEASE} · 系统原生实时进度动态通知"
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun openPromotedSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Pure offline computation of active/upcoming exam (<=60 min) or class/study (<=20 min). */
    fun computeSnapshot(
        data: CourseTableData?,
        config: ScheduleConfig,
        currentWeek: Int?,
        exams: TableData? = null,
        hideDuringClass: Boolean = false,
        termStartEpochDay: Long? = null,
        holidays: Map<String, HolidayDay> = emptyMap(),
        overrides: Map<String, DayOverride> = emptyMap(),
        autoSkipHoliday: Boolean = true,
        adjustments: List<CourseAdjustment> = emptyList(),
        customCourses: List<CustomCourse> = emptyList(),
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
    ): LiveClassSnapshot? {
        computeExamSnapshot(exams, hideDuringClass, today, now)?.let { return it }
        val dayIndex = today.dayOfWeek.value - 1 // 0 = Mon .. 6 = Sun
        val nowMin = now.hour * 60 + now.minute

        val allBlocks = data?.blocks().orEmpty() + customCourses.map { it.toCourseBlock() }
        val effective = HolidayScheduler.resolveDay(
            date = today,
            week = currentWeek ?: 1,
            dayIndex = dayIndex,
            termStartEpochDay = termStartEpochDay,
            allBlocks = if (currentWeek != null && currentWeek > 0) allBlocks else emptyList(),
            holidays = holidays,
            overrides = overrides,
            autoSkipStatutoryHoliday = autoSkipHoliday,
            adjustments = adjustments,
        )
        if (effective.isHolidayOff) return null

        val dayBlocks = effective.blocks
        val studyDay = effective.effectiveStudyDay

        data class Slot(val title: String, val room: String, val startMin: Int, val endMin: Int, val sText: String, val eText: String, val isStudy: Boolean)
        val slots = mutableListOf<Slot>()

        // 1. Official & custom classes (already mapped for makeup/swap days)
        for (b in dayBlocks) {
            val (sText, eText) = config.resolveBlockClock(b) ?: continue
            val sm = ScheduleConfig.parseMinutes(sText) ?: continue
            val em = ScheduleConfig.parseMinutes(eText) ?: continue
            slots += Slot(b.activity.courseName, b.activity.room, sm, em, sText, eText, false)
        }

        // 2. Morning study
        if (studyDay != null && config.morningStudy.enabled && studyDay in config.morningStudy.days) {
            val sm = ScheduleConfig.parseMinutes(config.morningStudy.start)
            val em = ScheduleConfig.parseMinutes(config.morningStudy.end)
            if (sm != null && em != null) {
                val loc = config.morningStudy.resolveLocation(studyDay, dayBlocks)
                slots += Slot("早自习", loc, sm, em, config.morningStudy.start, config.morningStudy.end, true)
            }
        }

        // 3. Evening study (yields to conflicting official courses)
        if (studyDay != null && config.eveningStudy.enabled && studyDay in config.eveningStudy.days && !config.eveningConflictsWith(dayBlocks)) {
            val sm = ScheduleConfig.parseMinutes(config.eveningStudy.start)
            val em = ScheduleConfig.parseMinutes(config.eveningStudy.end)
            if (sm != null && em != null) {
                val loc = config.eveningStudy.resolveLocation(studyDay, dayBlocks)
                slots += Slot("晚自习", loc, sm, em, config.eveningStudy.start, config.eveningStudy.end, true)
            }
        }

        slots.sortBy { it.startMin }

        // In-progress session takes priority (unless user chose to auto-hide during class)
        if (!hideDuringClass) {
            slots.firstOrNull { nowMin in it.startMin until it.endMin }?.let { s ->
                val duration = (s.endMin - s.startMin).coerceAtLeast(1)
                val elapsed = (nowMin - s.startMin).coerceIn(0, duration)
                val pct = (elapsed * 100 / duration).coerceIn(1, 99)
                return LiveClassSnapshot(
                    title = s.title,
                    room = s.room,
                    startMin = s.startMin,
                    endMin = s.endMin,
                    startText = s.sText,
                    endText = s.eText,
                    inProgress = true,
                    minutesLeft = (s.endMin - nowMin).coerceAtLeast(1),
                    progressPercent = pct,
                    isStudy = s.isStudy,
                )
            }
        }

        // Otherwise look for an upcoming session within 20 minutes
        slots.firstOrNull { it.startMin in (nowMin + 1)..(nowMin + PRE_CLASS_MINUTES) }?.let { s ->
            val left = (s.startMin - nowMin).coerceAtLeast(1)
            val pct = ((PRE_CLASS_MINUTES - left) * 100 / PRE_CLASS_MINUTES).coerceIn(5, 95)
            return LiveClassSnapshot(
                title = s.title,
                room = s.room,
                startMin = s.startMin,
                endMin = s.endMin,
                startText = s.sText,
                endText = s.eText,
                inProgress = false,
                minutesLeft = left,
                progressPercent = pct,
                isStudy = s.isStudy,
            )
        }

        return null
    }

    /** Finds an exam scheduled for [today] that is in progress or starting within 60 minutes. */
    fun computeExamSnapshot(
        exams: TableData?,
        hideDuringClass: Boolean = false,
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
    ): LiveClassSnapshot? {
        if (exams == null || exams.rows.isEmpty()) return null
        val nameCol = exams.col("课程名称")
        val dateCol = exams.col("考试日期")
        val timeCol = exams.col("考试安排", "考试时间")
        val roomCol = exams.col("考试地点", "考场")
        val seatCol = exams.col("考场座位号", "座位号")
        val todayStr = today.toString() // yyyy-MM-dd
        val nowMin = now.hour * 60 + now.minute
        val timeRegex = Regex("""(\d{1,2}[:：]\d{2})\s*[-~～至]\s*(\d{1,2}[:：]\d{2})""")

        data class ExamSlot(val name: String, val room: String, val seat: String, val sMin: Int, val eMin: Int, val sText: String, val eText: String)
        val slots = mutableListOf<ExamSlot>()
        for (r in exams.rows) {
            val dText = exams.cell(r, dateCol)
            val tText = exams.cell(r, timeCol)
            val combined = "$dText $tText"
            if (!combined.contains(todayStr)) continue
            val m = timeRegex.find(combined) ?: continue
            val sNorm = ScheduleConfig.normalizeTime(m.groupValues[1]) ?: continue
            val eNorm = ScheduleConfig.normalizeTime(m.groupValues[2]) ?: continue
            val sm = ScheduleConfig.parseMinutes(sNorm) ?: continue
            val em = ScheduleConfig.parseMinutes(eNorm) ?: continue
            val name = exams.cell(r, nameCol).ifBlank { "考试" }
            slots += ExamSlot(name, exams.cell(r, roomCol), exams.cell(r, seatCol), sm, em, sNorm, eNorm)
        }
        slots.sortBy { it.sMin }

        if (!hideDuringClass) {
            slots.firstOrNull { nowMin in it.sMin until it.eMin }?.let { s ->
                val dur = (s.eMin - s.sMin).coerceAtLeast(1)
                val pct = ((nowMin - s.sMin) * 100 / dur).coerceIn(1, 99)
                return LiveClassSnapshot(
                    title = s.name, room = s.room, seat = s.seat,
                    startMin = s.sMin, endMin = s.eMin, startText = s.sText, endText = s.eText,
                    inProgress = true, minutesLeft = (s.eMin - nowMin).coerceAtLeast(1),
                    progressPercent = pct, isStudy = false, isExam = true,
                )
            }
        }

        slots.firstOrNull { it.sMin in (nowMin + 1)..(nowMin + PRE_EXAM_MINUTES) }?.let { s ->
            val left = (s.sMin - nowMin).coerceAtLeast(1)
            val pct = ((PRE_EXAM_MINUTES - left) * 100 / PRE_EXAM_MINUTES).coerceIn(5, 95)
            return LiveClassSnapshot(
                title = s.name, room = s.room, seat = s.seat,
                startMin = s.sMin, endMin = s.eMin, startText = s.sText, endText = s.eText,
                inProgress = false, minutesLeft = left,
                progressPercent = pct, isStudy = false, isExam = true,
            )
        }
        return null
    }

    /**
     * Computes delay in milliseconds until the next relevant class/exam reminder boundary today,
     * or until 00:05 tomorrow when no further sessions remain today.
     */
    fun computeNextTriggerDelayMs(
        data: CourseTableData?,
        config: ScheduleConfig,
        currentWeek: Int?,
        exams: TableData? = null,
        termStartEpochDay: Long? = null,
        holidays: Map<String, HolidayDay> = emptyMap(),
        overrides: Map<String, DayOverride> = emptyMap(),
        autoSkipHoliday: Boolean = true,
        adjustments: List<CourseAdjustment> = emptyList(),
        customCourses: List<CustomCourse> = emptyList(),
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
    ): Long {
        val nowMin = now.hour * 60 + now.minute
        val candidates = mutableListOf<Int>()

        // 1. Upcoming exam reminder boundaries (60 min before start, and start time)
        if (exams != null && exams.rows.isNotEmpty()) {
            val dateCol = exams.col("考试日期")
            val timeCol = exams.col("考试安排", "考试时间")
            val todayStr = today.toString()
            val timeRegex = Regex("""(\d{1,2}[:：]\d{2})\s*[-~～至]\s*(\d{1,2}[:：]\d{2})""")
            for (r in exams.rows) {
                val combined = "${exams.cell(r, dateCol)} ${exams.cell(r, timeCol)}"
                if (!combined.contains(todayStr)) continue
                val m = timeRegex.find(combined) ?: continue
                val sm = ScheduleConfig.normalizeTime(m.groupValues[1])?.let(ScheduleConfig::parseMinutes) ?: continue
                val remindMin = (sm - PRE_EXAM_MINUTES).coerceAtLeast(0)
                if (remindMin > nowMin) candidates += remindMin
                if (sm > nowMin) candidates += sm
            }
        }

        // 2. Upcoming class / study reminder boundaries (20 min before start, and start time)
        val dayIndex = today.dayOfWeek.value - 1
        val allBlocks = data?.blocks().orEmpty() + customCourses.map { it.toCourseBlock() }
        val effective = HolidayScheduler.resolveDay(
            date = today,
            week = currentWeek ?: 1,
            dayIndex = dayIndex,
            termStartEpochDay = termStartEpochDay,
            allBlocks = if (currentWeek != null && currentWeek > 0) allBlocks else emptyList(),
            holidays = holidays,
            overrides = overrides,
            autoSkipStatutoryHoliday = autoSkipHoliday,
            adjustments = adjustments,
        )
        if (!effective.isHolidayOff) {
            for (b in effective.blocks) {
                val (sText, _) = config.resolveBlockClock(b) ?: continue
                val sm = ScheduleConfig.parseMinutes(sText) ?: continue
                val remindMin = (sm - PRE_CLASS_MINUTES).coerceAtLeast(0)
                if (remindMin > nowMin) candidates += remindMin
                if (sm > nowMin) candidates += sm
            }
            val studyDay = effective.effectiveStudyDay
            if (studyDay != null && config.morningStudy.enabled && studyDay in config.morningStudy.days) {
                ScheduleConfig.parseMinutes(config.morningStudy.start)?.let { sm ->
                    val r = (sm - PRE_CLASS_MINUTES).coerceAtLeast(0)
                    if (r > nowMin) candidates += r
                }
            }
            if (studyDay != null && config.eveningStudy.enabled && studyDay in config.eveningStudy.days &&
                !config.eveningConflictsWith(effective.blocks)
            ) {
                ScheduleConfig.parseMinutes(config.eveningStudy.start)?.let { sm ->
                    val r = (sm - PRE_CLASS_MINUTES).coerceAtLeast(0)
                    if (r > nowMin) candidates += r
                }
            }
        }

        val nextMin = candidates.minOrNull()
        val deltaMinutes = if (nextMin != null) {
            (nextMin - nowMin).coerceAtLeast(1)
        } else {
            // Wake up at 00:05 tomorrow to evaluate next day's classes/exams/holidays.
            (24 * 60 - nowMin + 5).coerceAtLeast(5)
        }
        return deltaMinutes * 60_000L
    }

    /** Refreshes the live notification from local offline cache; cancels it if no active/upcoming class or exam. */
    fun refreshFromCache(context: Context): Boolean {
        val app = context.applicationContext as? App ?: return false
        if (!app.prefs.liveNotifyEnabled || !hasNotificationPermission(context)) {
            cancel(context)
            cancelSchedule(context)
            return false
        }
        val sid = app.prefs.semesterId
        val data = sid?.let { app.cache.get("course_$it") }?.let { runCatching { EamsParser.parseCourseTable(it) }.getOrNull() }
        val batches = sid?.let { app.cache.get("exambatch_$it") }?.let { runCatching { EamsParser.parseExamBatches(it) }.getOrNull() }
        val userBatch = sid?.let { app.prefs.selectedExamBatch(it) }
        val batchId = when {
            userBatch != null && batches?.any { it.id == userBatch } == true -> userBatch
            else -> batches?.firstOrNull { it.selected }?.id ?: batches?.firstOrNull()?.id
        }
        val exams = batchId?.let { app.cache.get("exam_$it") }?.let { runCatching { EamsParser.parseExams(it) }.getOrNull() }
        val start = app.prefs.termStart(sid ?: "default")
        val week = start?.let { (Math.floorDiv(LocalDate.now().toEpochDay() - it, 7L) + 1).toInt() }
        val holidays = app.holidays.loadAll()
        val overrides = app.prefs.dayOverrides.associateBy { it.date }
        val autoSkip = app.prefs.autoSkipHoliday
        val adjustments = app.prefs.courseAdjustments(sid ?: "default")
        val customCourses = app.prefs.customCourses(sid ?: "default")
        val semester = sid?.let { id ->
            app.cache.get("semesters")?.let { EamsParser.parseSemesters(it).semesters.firstOrNull { s -> s.id == id } }
        }
        val config = app.prefs.scheduleConfig.copy(week = app.schedules.document.value.weekFor(semester))
        val snap = computeSnapshot(
            data = data,
            config = config,
            currentWeek = week,
            exams = exams,
            hideDuringClass = app.prefs.hideDuringClass,
            termStartEpochDay = start,
            holidays = holidays,
            overrides = overrides,
            autoSkipHoliday = autoSkip,
            adjustments = adjustments,
            customCourses = customCourses,
        )
        if (snap == null) {
            cancel(context)
            val delayMs = computeNextTriggerDelayMs(
                data = data,
                config = config,
                currentWeek = week,
                exams = exams,
                termStartEpochDay = start,
                holidays = holidays,
                overrides = overrides,
                autoSkipHoliday = autoSkip,
                adjustments = adjustments,
                customCourses = customCourses,
            )
            scheduleNextTick(context, delayMs = delayMs)
            return false
        }
        post(context, snap, timeoutMs = null)
        scheduleNextTick(context, delayMs = 60_000L)
        return true
    }

    /** Sends a sample live notification (auto-dismisses after 45s) so the user can test capsule UI anytime. */
    fun postDemo(context: Context, isExam: Boolean = false): Boolean {
        if (!hasNotificationPermission(context)) return false
        val demo = if (isExam) {
            LiveClassSnapshot(
                title = "高等数学A(上)（演示）",
                room = "东12教201",
                seat = "18",
                startMin = 540,
                endMin = 660,
                startText = "09:00",
                endText = "11:00",
                inProgress = false,
                minutesLeft = 20,
                progressPercent = 66,
                isStudy = false,
                isExam = true,
            )
        } else {
            LiveClassSnapshot(
                title = "高等数学A(上)（演示）",
                room = "东12教301",
                startMin = 605,
                endMin = 700,
                startText = "10:05",
                endText = "11:40",
                inProgress = true,
                minutesLeft = 35,
                progressPercent = 63,
                isStudy = false,
                isExam = false,
            )
        }
        post(context, demo, timeoutMs = 45_000L)
        return true
    }

    fun cancel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.cancel(NOTIFY_ID)
    }

    fun cancelSchedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(alarmIntent(context))
    }

    private fun scheduleNextTick(context: Context, delayMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = System.currentTimeMillis() + delayMs
        val pi = alarmIntent(context)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
                .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            40902,
            Intent(context, LiveClassReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "上课实时动态通知",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "显示正在进行或即将开始的课程进度（支持 Android 16 实时胶囊与系统动态通知）"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, snap: LiveClassSnapshot, timeoutMs: Long? = null) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = if (Build.VERSION.SDK_INT >= 36) {
            buildAndroid16LiveUpdate(context, snap, openApp, timeoutMs)
        } else {
            buildFallbackDynamicNotification(context, snap, openApp, timeoutMs)
        }

        // Optional non-intrusive Xiaomi HyperOS focus extra: works if whitelisted, otherwise ignored cleanly.
        if (detectVendor() == Vendor.HyperOS) {
            notification.extras.putString("miui.focus.param", buildHyperOsFocusJson(snap))
        }

        nm.notify(NOTIFY_ID, notification)
    }

    @RequiresApi(36)
    private fun buildAndroid16LiveUpdate(
        context: Context,
        snap: LiveClassSnapshot,
        contentIntent: PendingIntent,
        timeoutMs: Long?,
    ): Notification {
        val accent = Color.parseColor(if (snap.isExam) "#D84315" else "#0F6CBD")
        val progressStyle = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgress(snap.progressPercent)
            .setProgressSegments(listOf(Notification.ProgressStyle.Segment(100).setColor(accent)))

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_class)
            .setContentTitle(snap.notificationTitle)
            .setContentText(snap.notificationBody)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setStyle(progressStyle)
            .setShortCriticalText(snap.shortChipText)
        if (timeoutMs != null) builder.setTimeoutAfter(timeoutMs)

        val n = builder.build()
        n.extras.putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        return n
    }

    private fun buildFallbackDynamicNotification(
        context: Context,
        snap: LiveClassSnapshot,
        contentIntent: PendingIntent,
        timeoutMs: Long?,
    ): Notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_class)
        .setContentTitle(snap.notificationTitle)
        .setContentText(snap.notificationBody)
        .setSubText(snap.shortChipText)
        .setContentIntent(contentIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setProgress(100, snap.progressPercent, false)
        .apply { if (timeoutMs != null) setTimeoutAfter(timeoutMs) }
        .build()

    /** Standard HyperOS param_v2 JSON; ignored by HyperOS when app is not on Xiaomi's enterprise whitelist. */
    private fun buildHyperOsFocusJson(snap: LiveClassSnapshot): String {
        val baseInfo = JSONObject()
            .put("type", 1)
            .put("title", snap.title)
            .put("content", snap.notificationBody)
        val paramV2 = JSONObject()
            .put("business", "course_live")
            .put("ticker", snap.shortChipText)
            .put("enableFloat", false)
            .put("updatable", true)
            .put("baseInfo", baseInfo)
        return JSONObject().put("param_v2", paramV2).toString()
    }
}

class LiveClassReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        LiveClassNotifier.refreshFromCache(context)
    }
}
