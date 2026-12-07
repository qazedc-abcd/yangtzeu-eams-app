package com.zichen.yueams.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zichen.yueams.App
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.DayOverride
import com.zichen.yueams.data.ExamBatch
import com.zichen.yueams.data.GradeHistory
import com.zichen.yueams.data.HolidayDay
import com.zichen.yueams.data.RequestLog
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.data.Semester
import com.zichen.yueams.data.SemesterList
import com.zichen.yueams.data.TableData
import com.zichen.yueams.net.Eams
import com.zichen.yueams.net.SessionExpiredException
import com.zichen.yueams.notify.LiveClassNotifier
import com.zichen.yueams.parse.EamsParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class Load<T>(
    val data: T? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
    val updatedAt: Long = 0L,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val client get() = app.client
    private val cache get() = app.cache
    private val prefs get() = app.prefs

    private val _showOnboarding = MutableStateFlow(!prefs.onboardingDone)
    val showOnboarding: StateFlow<Boolean> = _showOnboarding.asStateFlow()

    /** true → user explicitly opened the login WebView. Never auto-forced on cold start. */
    private val _needLogin = MutableStateFlow(false)
    val needLogin: StateFlow<Boolean> = _needLogin.asStateFlow()

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _semesters = MutableStateFlow<SemesterList?>(cache.get(KEY_SEMESTERS)?.let(EamsParser::parseSemesters))
    val semesters: StateFlow<SemesterList?> = _semesters.asStateFlow()

    private val _semesterId = MutableStateFlow(prefs.semesterId)
    val semesterId: StateFlow<String?> = _semesterId.asStateFlow()

    val course = MutableStateFlow(Load<CourseTableData>())
    val grades = MutableStateFlow(Load<TableData?>())
    val history = MutableStateFlow(Load<GradeHistory>())
    val examBatches = MutableStateFlow(Load<List<ExamBatch>>())
    val exams = MutableStateFlow(Load<TableData?>())
    val profile = MutableStateFlow(Load<List<Pair<String, String>>>())
    val plan = MutableStateFlow(Load<List<Pair<String, String>>>())

    private val _selectedBatch = MutableStateFlow<String?>(null)
    val selectedBatch: StateFlow<String?> = _selectedBatch.asStateFlow()

    private val _termStart = MutableStateFlow<Long?>(null)
    val termStart: StateFlow<Long?> = _termStart.asStateFlow()

    private val _showWeekend = MutableStateFlow(prefs.showWeekend)
    val showWeekend: StateFlow<Boolean> = _showWeekend.asStateFlow()

    private val _scheduleConfig = MutableStateFlow(prefs.scheduleConfig)
    val scheduleConfig: StateFlow<ScheduleConfig> = _scheduleConfig.asStateFlow()

    private val _liveNotifyEnabled = MutableStateFlow(prefs.liveNotifyEnabled)
    val liveNotifyEnabled: StateFlow<Boolean> = _liveNotifyEnabled.asStateFlow()

    private val _hideDuringClass = MutableStateFlow(prefs.hideDuringClass)
    val hideDuringClass: StateFlow<Boolean> = _hideDuringClass.asStateFlow()

    private val _holidays = MutableStateFlow<Map<String, HolidayDay>>(app.holidays.loadAll())
    val holidays: StateFlow<Map<String, HolidayDay>> = _holidays.asStateFlow()

    private val _holidayYears = MutableStateFlow<List<Int>>(app.holidays.cachedYears())
    val holidayYears: StateFlow<List<Int>> = _holidayYears.asStateFlow()

    private val _holidaySyncing = MutableStateFlow(false)
    val holidaySyncing: StateFlow<Boolean> = _holidaySyncing.asStateFlow()

    private val _holidaySyncMessage = MutableStateFlow<String?>(null)
    val holidaySyncMessage: StateFlow<String?> = _holidaySyncMessage.asStateFlow()

    private val _autoSkipHoliday = MutableStateFlow(prefs.autoSkipHoliday)
    val autoSkipHoliday: StateFlow<Boolean> = _autoSkipHoliday.asStateFlow()

    private val _dayOverrides = MutableStateFlow<List<DayOverride>>(prefs.dayOverrides)
    val dayOverrides: StateFlow<List<DayOverride>> = _dayOverrides.asStateFlow()

    private var syncJob: Job? = null

    init {
        // Offline-first: load local cache immediately, NEVER fire network requests on app launch.
        loadFromCache()
    }

    val currentSemester: Semester?
        get() = _semesters.value?.semesters?.firstOrNull { it.id == _semesterId.value }

    fun hasAnyCache(): Boolean = cache.get(KEY_COURSE_ENTRY) != null

    // ------------------------------------------------------------------ onboarding & login

    fun finishOnboarding(openLogin: Boolean) {
        prefs.onboardingDone = true
        _showOnboarding.value = false
        if (openLogin) _needLogin.value = true
    }

    fun reopenOnboarding() {
        _showOnboarding.value = true
    }

    /** After login completes, only fetch semester list + timetable to avoid hammering EAMS. */
    fun onLoggedIn() {
        CookieManager.getInstance().flush()
        _needLogin.value = false
        _sessionExpired.value = false
        syncCoreCourseOnly()
    }

    fun requestLogin() { _needLogin.value = true }

    fun cancelLogin() { _needLogin.value = false }

    fun logout() {
        viewModelScope.launch {
            runCatching { client.get(Eams.LOGOUT, ajax = false) }
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            cache.clear()
            prefs.studentIds = null
            course.value = Load(); grades.value = Load(); history.value = Load()
            examBatches.value = Load(); exams.value = Load(); profile.value = Load(); plan.value = Load()
            _semesters.value = null
            _sessionExpired.value = false
        }
    }

    fun clearCache() {
        cache.clear()
        loadFromCache()
    }

    private fun handle(e: Throwable): String {
        if (e is SessionExpiredException) _sessionExpired.value = true
        return e.message ?: e.javaClass.simpleName
    }

    // ------------------------------------------------------------------ sync (explicit only)

    private suspend fun ensureMeta(): Boolean {
        val entry = client.get(Eams.COURSE_ENTRY)
        cache.put(KEY_COURSE_ENTRY, entry)
        EamsParser.parseIds(entry)?.let { prefs.studentIds = it }
        val defaultId = EamsParser.parseDefaultSemesterId(entry)
        val sem = client.post(
            Eams.DATA_QUERY,
            mapOf(
                "tagId" to EamsParser.parseSemesterTagId(entry),
                "dataType" to "semesterCalendar",
                "value" to (defaultId ?: _semesterId.value ?: ""),
                "empty" to "false",
            )
        )
        cache.put(KEY_SEMESTERS, sem)
        val list = EamsParser.parseSemesters(sem)
        _semesters.value = list
        if (_semesterId.value == null || list.semesters.none { it.id == _semesterId.value }) {
            setSemesterInternal(defaultId ?: list.currentId ?: list.semesters.lastOrNull()?.id)
        }
        _sessionExpired.value = false
        return true
    }

    /** Lightweight sync after login or when refreshing timetable. */
    fun syncCoreCourseOnly() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            course.update { it.copy(loading = true, error = null) }
            try {
                ensureMeta()
            } catch (e: Throwable) {
                course.update { it.copy(loading = false, error = handle(e)) }
                return@launch
            }
            loadCourse()
        }
    }

    /** Triggered ONLY when user explicitly taps "我的 → 刷新缓存数据". */
    fun refreshAllCache() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            try {
                _syncMessage.value = "正在同步 (1/5)：学期与课表参数…"
                ensureMeta()
                _syncMessage.value = "正在同步 (2/5)：当前学期课表…"
                loadCourse()
                _syncMessage.value = "正在同步 (3/5)：当前学期成绩…"
                loadGrades()
                _syncMessage.value = "正在同步 (4/5)：考试安排…"
                loadExamBatches()
                _syncMessage.value = "正在同步 (5/5)：学籍与培养计划…"
                loadProfile()
                _syncMessage.value = null
            } catch (e: Throwable) {
                val msg = handle(e)
                course.update { it.copy(loading = false, error = msg) }
                _syncMessage.value = null
            }
        }
    }

    fun selectSemester(id: String) {
        if (id == _semesterId.value) return
        setSemesterInternal(id)
        loadFromCacheForSemester()
        if (cache.get("course_$id") == null) {
            viewModelScope.launch { loadCourse() }
        }
    }

    private fun setSemesterInternal(id: String?) {
        _semesterId.value = id
        prefs.semesterId = id
        _termStart.value = prefs.termStart(id ?: DEFAULT_TERM_KEY)
    }

    // ------------------------------------------------------------------ generic loader

    private suspend fun <T> load(
        state: MutableStateFlow<Load<T>>,
        key: String,
        fetch: suspend () -> String,
        parse: (String) -> T,
    ) {
        state.update { it.copy(loading = true, error = null) }
        try {
            val raw = fetch()
            cache.put(key, raw)
            state.value = Load(parse(raw), updatedAt = System.currentTimeMillis())
        } catch (e: Throwable) {
            val msg = handle(e)
            val cached = cache.get(key)?.let { runCatching { parse(it) }.getOrNull() }
            state.value = Load(cached ?: state.value.data, error = msg, fromCache = cached != null, updatedAt = cache.time(key))
        }
    }

    private fun <T> fromCache(state: MutableStateFlow<Load<T>>, key: String, parse: (String) -> T) {
        val raw = cache.get(key) ?: run { state.value = Load(); return }
        runCatching { parse(raw) }.onSuccess { state.value = Load(it, fromCache = true, updatedAt = cache.time(key)) }
    }

    private fun loadFromCache() {
        _termStart.value = prefs.termStart(_semesterId.value ?: DEFAULT_TERM_KEY)
        loadFromCacheForSemester()
        fromCache(history, KEY_HISTORY, EamsParser::parseGradeHistory)
        fromCache(profile, KEY_PROFILE) { EamsParser.parseKeyValues(it) }
        fromCache(plan, KEY_PLAN) { EamsParser.parseKeyValues(it, "table.infoTable") }
    }

    private fun loadFromCacheForSemester() {
        val sid = _semesterId.value ?: return
        fromCache(course, "course_$sid", EamsParser::parseCourseTable)
        fromCache(grades, "grades_$sid", EamsParser::parseGrades)
        fromCache(examBatches, "exambatch_$sid", EamsParser::parseExamBatches)
        val batch = examBatches.value.data?.let { pickBatch(it) }
        _selectedBatch.value = batch
        if (batch != null) fromCache(exams, "exam_$batch", EamsParser::parseExams) else exams.value = Load()
    }

    // ------------------------------------------------------------------ features

    fun refreshCourse() = viewModelScope.launch {
        if (prefs.studentIds == null || _semesterId.value == null) {
            syncCoreCourseOnly()
        } else {
            loadCourse()
        }
    }

    private suspend fun loadCourse() {
        val sid = _semesterId.value ?: return
        val ids = prefs.studentIds
        if (ids == null) {
            course.update { it.copy(loading = false, error = "尚未同步学生课表参数，请先登录教务系统") }
            return
        }
        load(course, "course_$sid", {
            client.post(
                Eams.COURSE_TABLE,
                mapOf(
                    "ignoreHead" to "1",
                    "setting.kind" to "std",
                    "startWeek" to "",
                    "project.id" to "1",
                    "semester.id" to sid,
                    "ids" to ids,
                )
            )
        }, EamsParser::parseCourseTable)
    }

    fun refreshGrades() = viewModelScope.launch {
        if (_semesterId.value == null) {
            try { ensureMeta() } catch (e: Throwable) {
                grades.update { it.copy(loading = false, error = handle(e)) }; return@launch
            }
        }
        loadGrades()
    }

    private suspend fun loadGrades() {
        val sid = _semesterId.value ?: return
        load(grades, "grades_$sid", {
            client.get(Eams.GRADE_SEARCH, mapOf("semesterId" to sid, "projectType" to ""))
        }, EamsParser::parseGrades)
    }

    fun refreshHistory() = viewModelScope.launch {
        load(history, KEY_HISTORY, {
            client.post(Eams.GRADE_HISTORY, emptyMap(), query = mapOf("projectType" to "MAJOR"), ajax = false)
        }, EamsParser::parseGradeHistory)
    }

    fun refreshExams() = viewModelScope.launch {
        if (_semesterId.value == null) {
            try { ensureMeta() } catch (e: Throwable) {
                examBatches.update { it.copy(loading = false, error = handle(e)) }; return@launch
            }
        }
        loadExamBatches()
    }

    private suspend fun loadExamBatches() {
        val sid = _semesterId.value ?: return
        load(examBatches, "exambatch_$sid", {
            client.post(Eams.EXAM_ENTRY, mapOf("project.id" to "1", "semester.id" to sid))
        }, EamsParser::parseExamBatches)
        val batch = examBatches.value.data?.let { pickBatch(it) }
        _selectedBatch.value = batch
        if (batch != null) loadExams(batch) else exams.value = Load(null)
    }

    private fun pickBatch(list: List<ExamBatch>): String? {
        val cur = _selectedBatch.value
        if (cur != null && list.any { it.id == cur }) return cur
        return (list.firstOrNull { it.selected } ?: list.firstOrNull())?.id
    }

    fun selectBatch(id: String) {
        _selectedBatch.value = id
        fromCache(exams, "exam_$id", EamsParser::parseExams)
        if (cache.get("exam_$id") == null) {
            viewModelScope.launch { loadExams(id) }
        }
    }

    private suspend fun loadExams(batch: String) {
        load(exams, "exam_$batch", {
            client.get(Eams.EXAM_TABLE, mapOf("examBatch.id" to batch))
        }, EamsParser::parseExams)
    }

    fun refreshProfile() = viewModelScope.launch { loadProfile() }

    private suspend fun loadProfile() {
        load(profile, KEY_PROFILE, { client.get(Eams.STD_DETAIL) }) { EamsParser.parseKeyValues(it) }
        load(plan, KEY_PLAN, { client.get(Eams.PLAN_COMPL) }) { EamsParser.parseKeyValues(it, "table.infoTable") }
    }

    // ------------------------------------------------------------------ weeks & schedule config

    fun currentWeek(): Int? {
        val start = _termStart.value ?: return null
        val days = LocalDate.now().toEpochDay() - start
        return (Math.floorDiv(days, 7L) + 1).toInt()
    }

    /** User says "this week is week N" → remember Monday of week 1 for this semester. */
    fun setCurrentWeek(week: Int) {
        val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        setTermStartDate(monday.minusWeeks((week - 1).toLong()))
    }

    /** User picks any date in teaching week 1 → snap to that week's Monday. */
    fun setTermStartDate(date: LocalDate) {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        prefs.setTermStart(key, monday)
        _termStart.value = monday
    }

    fun setShowWeekend(show: Boolean) {
        prefs.showWeekend = show
        _showWeekend.value = show
    }

    fun updateScheduleConfig(config: ScheduleConfig) {
        prefs.scheduleConfig = config
        _scheduleConfig.value = config
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun resetScheduleConfig() {
        updateScheduleConfig(ScheduleConfig())
    }

    fun setLiveNotifyEnabled(enabled: Boolean) {
        prefs.liveNotifyEnabled = enabled
        _liveNotifyEnabled.value = enabled
        if (enabled) {
            LiveClassNotifier.refreshFromCache(app)
        } else {
            LiveClassNotifier.cancel(app)
            LiveClassNotifier.cancelSchedule(app)
        }
    }

    fun setHideDuringClass(hide: Boolean) {
        prefs.hideDuringClass = hide
        _hideDuringClass.value = hide
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun setAutoSkipHoliday(skip: Boolean) {
        prefs.autoSkipHoliday = skip
        _autoSkipHoliday.value = skip
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun upsertDayOverride(override: DayOverride) {
        val next = (_dayOverrides.value.filterNot { it.date == override.date } + override).sortedBy { it.date }
        prefs.dayOverrides = next
        _dayOverrides.value = next
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun removeDayOverride(date: String) {
        val next = _dayOverrides.value.filterNot { it.date == date }
        prefs.dayOverrides = next
        _dayOverrides.value = next
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun syncHolidays() {
        if (_holidaySyncing.value) return
        viewModelScope.launch {
            _holidaySyncing.value = true
            _holidaySyncMessage.value = null
            val curYear = LocalDate.now().year
            val (updated, err) = app.holidays.syncYears(listOf(curYear, curYear + 1))
            _holidays.value = app.holidays.loadAll()
            _holidayYears.value = app.holidays.cachedYears()
            _holidaySyncMessage.value = if (updated.isNotEmpty()) {
                "已同步 ${updated.joinToString("、")} 年法定节假日数据"
            } else {
                err ?: "节假日同步失败，请稍后重试"
            }
            _holidaySyncing.value = false
            if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
        }
    }

    fun debugDump(): String = buildString {
        appendLine("长大教务 诊断日志（已不含个人缓存正文）")
        appendLine("semesterId=${_semesterId.value}, hasIds=${prefs.studentIds != null}, cachedFiles=${cache.exportAll().keys.sorted().joinToString(",")}")
        appendLine("\n===== 最近网络与网页日志 =====")
        appendLine(RequestLog.dump())
    }

    companion object {
        const val KEY_COURSE_ENTRY = "course_entry"
        const val KEY_SEMESTERS = "semesters"
        const val KEY_HISTORY = "grade_history"
        const val KEY_PROFILE = "profile"
        const val KEY_PLAN = "plan"
        private const val DEFAULT_TERM_KEY = "default"
    }
}
