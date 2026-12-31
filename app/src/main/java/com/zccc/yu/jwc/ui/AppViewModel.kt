package com.zccc.yu.jwc.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zccc.yu.jwc.App
import com.zccc.yu.jwc.data.AdjustmentAction
import com.zccc.yu.jwc.data.AdjustmentScope
import com.zccc.yu.jwc.data.CourseAdjustment
import com.zccc.yu.jwc.data.CourseTableData
import com.zccc.yu.jwc.data.CurriculumDetail
import com.zccc.yu.jwc.data.CurriculumIndex
import com.zccc.yu.jwc.data.CurriculumIndexEntry
import com.zccc.yu.jwc.data.CustomCourse
import com.zccc.yu.jwc.data.DayOverride
import com.zccc.yu.jwc.data.EvaluationForm
import com.zccc.yu.jwc.data.EvaluationLessonItem
import com.zccc.yu.jwc.data.EvaluationListData
import com.zccc.yu.jwc.data.EvaluationTarget
import com.zccc.yu.jwc.data.ExamBatch
import com.zccc.yu.jwc.data.GradeHistory
import com.zccc.yu.jwc.data.HolidayDay
import com.zccc.yu.jwc.data.PeriodTime
import com.zccc.yu.jwc.data.RequestLog
import com.zccc.yu.jwc.data.ScheduleConfig
import com.zccc.yu.jwc.data.Semester
import com.zccc.yu.jwc.data.SemesterList
import com.zccc.yu.jwc.data.TableData
import com.zccc.yu.jwc.net.Eams
import com.zccc.yu.jwc.net.SessionExpiredException
import com.zccc.yu.jwc.notify.LiveClassNotifier
import com.zccc.yu.jwc.parse.CurriculumParser
import com.zccc.yu.jwc.parse.EamsParser
import com.zccc.yu.jwc.parse.EvaluationParser
import com.zccc.yu.jwc.ui.theme.AppPalette
import com.zccc.yu.jwc.update.CloudNotice
import com.zccc.yu.jwc.update.UpdateInfo
import com.zccc.yu.jwc.update.UpdateLogic
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Load<T>(
    val data: T? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false,
    val updatedAt: Long = 0L,
)

data class UpdateState(
    val checking: Boolean = false,
    val available: UpdateInfo? = null,
    val forced: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val error: String? = null,
    val statusMessage: String? = null,
    val activeNotice: CloudNotice? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val client get() = app.client
    private val cache get() = app.cache
    private val prefs get() = app.prefs
    private val updater get() = app.updater

    val currentVersionName: String = updater.currentVersionName(app)
    val currentVersionCode: Long = updater.currentVersionCode(app)

    private val _palette = MutableStateFlow(
        AppPalette.entries.firstOrNull { it.name == prefs.paletteKey } ?: AppPalette.Ink
    )
    val palette = _palette.asStateFlow()
    fun setPalette(value: AppPalette) {
        prefs.paletteKey = value.name
        _palette.value = value
    }

    private val _showNextClass = MutableStateFlow(prefs.showNextClass)
    val showNextClass = _showNextClass.asStateFlow()
    fun setShowNextClass(value: Boolean) {
        prefs.showNextClass = value
        _showNextClass.value = value
    }

    private val _showOnboarding = MutableStateFlow(!prefs.onboardingDone)
    val showOnboarding: StateFlow<Boolean> = _showOnboarding.asStateFlow()

    /** true → user explicitly opened the login WebView. Never auto-forced on cold start. */
    private val _needLogin = MutableStateFlow(false)
    val needLogin: StateFlow<Boolean> = _needLogin.asStateFlow()

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _semesters = MutableStateFlow<SemesterList?>(null)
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
    val evaluations = MutableStateFlow(Load<EvaluationListData>())
    val evaluationForm = MutableStateFlow(Load<EvaluationForm>())
    val curriculumIndex = MutableStateFlow(Load<CurriculumIndex>())
    val curriculumDetail = MutableStateFlow(Load<CurriculumDetail>())

    private val _selectedCurriculumFile = MutableStateFlow(prefs.selectedCurriculumFile)
    val selectedCurriculumFile: StateFlow<String?> = _selectedCurriculumFile.asStateFlow()

    private val _activeEvaluationLesson = MutableStateFlow<EvaluationLessonItem?>(null)
    val activeEvaluationLesson: StateFlow<EvaluationLessonItem?> = _activeEvaluationLesson.asStateFlow()

    private val _activeEvaluationTarget = MutableStateFlow<EvaluationTarget?>(null)
    val activeEvaluationTarget: StateFlow<EvaluationTarget?> = _activeEvaluationTarget.asStateFlow()

    private val _evaluationSubmitting = MutableStateFlow(false)
    val evaluationSubmitting: StateFlow<Boolean> = _evaluationSubmitting.asStateFlow()

    private val _evaluationSubmitMessage = MutableStateFlow<String?>(null)
    val evaluationSubmitMessage: StateFlow<String?> = _evaluationSubmitMessage.asStateFlow()

    private val _selectedBatch = MutableStateFlow<String?>(null)
    val selectedBatch: StateFlow<String?> = _selectedBatch.asStateFlow()

    private val _weekPromptKey = MutableStateFlow<String?>(null)
    val weekPromptKey = _weekPromptKey.asStateFlow()

    private val _termStart = MutableStateFlow<Long?>(null)
    val termStart: StateFlow<Long?> = _termStart.asStateFlow()

    private val _showWeekend = MutableStateFlow(prefs.showWeekend)
    val showWeekend: StateFlow<Boolean> = _showWeekend.asStateFlow()

    private val _scheduleConfig = MutableStateFlow(prefs.scheduleConfig)
    val scheduleConfig = combine(_scheduleConfig, app.schedules.document, semesters, semesterId) { local, school, list, id ->
        val semester = list?.semesters?.firstOrNull { it.id == id }
        local.copy(week = school.weekFor(semester))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _scheduleConfig.value.copy(week = app.schedules.document.value.week))

    private val _liveNotifyEnabled = MutableStateFlow(prefs.liveNotifyEnabled)
    val liveNotifyEnabled: StateFlow<Boolean> = _liveNotifyEnabled.asStateFlow()

    private val _hideDuringClass = MutableStateFlow(prefs.hideDuringClass)
    val hideDuringClass: StateFlow<Boolean> = _hideDuringClass.asStateFlow()

    private val _holidays = MutableStateFlow<Map<String, HolidayDay>>(emptyMap())
    val holidays: StateFlow<Map<String, HolidayDay>> = _holidays.asStateFlow()

    private val _holidayYears = MutableStateFlow<List<Int>>(emptyList())
    val holidayYears: StateFlow<List<Int>> = _holidayYears.asStateFlow()

    private val _holidaySyncing = MutableStateFlow(false)
    val holidaySyncing: StateFlow<Boolean> = _holidaySyncing.asStateFlow()

    private val _holidaySyncMessage = MutableStateFlow<String?>(null)
    val holidaySyncMessage: StateFlow<String?> = _holidaySyncMessage.asStateFlow()

    private val _autoSkipHoliday = MutableStateFlow(prefs.autoSkipHoliday)
    val autoSkipHoliday: StateFlow<Boolean> = _autoSkipHoliday.asStateFlow()

    private val _dayOverrides = MutableStateFlow<List<DayOverride>>(prefs.dayOverrides)
    val dayOverrides: StateFlow<List<DayOverride>> = _dayOverrides.asStateFlow()

    private val _courseAdjustments = MutableStateFlow<List<CourseAdjustment>>(emptyList())
    val courseAdjustments: StateFlow<List<CourseAdjustment>> = _courseAdjustments.asStateFlow()

    private val _customCourses = MutableStateFlow<List<CustomCourse>>(emptyList())
    val customCourses: StateFlow<List<CustomCourse>> = _customCourses.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateState())
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var syncJob: Job? = null
    private var updateJob: Job? = null

    private val restore = OfflineRestore(viewModelScope)
    private var batchJob: Job? = null
    private var semesterFetch: Job? = null
    private var evaluationFetch: Job? = null

    init {
        // Offline-first: load local cache immediately, NEVER fire network requests on app launch.
        loadFromCache()
    }

    val currentSemester: Semester?
        get() = _semesters.value?.semesters?.firstOrNull { it.id == _semesterId.value }

    fun hasAnyCache(): Boolean = cache.contains(KEY_COURSE_ENTRY)

    // ------------------------------------------------------------------ onboarding & login

    fun finishOnboarding(openLogin: Boolean) {
        prefs.onboardingDone = true
        _showOnboarding.value = false
        if (openLogin) _needLogin.value = true
        else if (_semesterId.value == null) offerWeekSetup(DEFAULT_TERM_KEY)
    }

    fun reopenOnboarding() {
        _showOnboarding.value = true
    }

    /** After login completes, perform full 6-step sync unless returning directly to portal. */
    fun onLoggedIn(refreshAll: Boolean = true) {
        CookieManager.getInstance().flush()
        _needLogin.value = false
        _sessionExpired.value = false
        if (refreshAll) refreshAllCache()
    }

    fun requestLogin() { _needLogin.value = true }

    fun markSessionExpiredAndRequestLogin() {
        _sessionExpired.value = true
        _needLogin.value = true
    }

    fun cancelLogin() { _needLogin.value = false }

    private fun resetAccountMemoryState() {
        course.value = Load()
        grades.value = Load()
        history.value = Load()
        examBatches.value = Load()
        exams.value = Load()
        profile.value = Load()
        plan.value = Load()
        evaluations.value = Load()
        evaluationForm.value = Load()
        curriculumDetail.value = Load()
        _selectedCurriculumFile.value = null
        _activeEvaluationLesson.value = null
        _activeEvaluationTarget.value = null
        _evaluationSubmitting.value = false
        _evaluationSubmitMessage.value = null
        _selectedBatch.value = null
        _semesters.value = null
        _semesterId.value = null
        _weekPromptKey.value = null
        _termStart.value = null
        _courseAdjustments.value = emptyList()
        _customCourses.value = emptyList()
    }

    /** Isolates previous account's offline files & in-memory data when switching accounts. */
    private fun clearPreviousAccountData() {
        restore.cancel()
        cancelSemesterRequests()
        cache.clear()
        prefs.clearAccountState()
        resetAccountMemoryState()
        if (prefs.liveNotifyEnabled) LiveClassNotifier.cancel(app)
    }

    fun logout() {
        viewModelScope.launch {
            // Cancel and await any running sync so it cannot write stale data back after logout.
            val running = syncJob
            syncJob = null
            running?.cancel()
            running?.join()
            _syncMessage.value = null

            runCatching { client.get(Eams.LOGOUT, ajax = false) }
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            clearPreviousAccountData()
            _sessionExpired.value = false
        }
    }

    private fun cancelSemesterRequests() {
        batchJob?.cancel()
        semesterFetch?.cancel()
        evaluationFetch?.cancel()
    }

    fun clearCache() {
        syncJob?.cancel()
        _syncMessage.value = null
        restore.cancel()
        cancelSemesterRequests()
        cache.clear()
        loadFromCache()
    }

    private fun handle(e: Throwable): String {
        if (e is CancellationException) throw e
        if (e is SessionExpiredException) _sessionExpired.value = true
        return e.message ?: e.javaClass.simpleName
    }

    // ------------------------------------------------------------------ sync (explicit only)

    private suspend fun ensureMeta() {
        restore.awaitAccount()
        restore.awaitSemester()
        batchJob?.join()
        semesterFetch?.join()
        val entry = client.get(Eams.COURSE_ENTRY)
        val newIds = EamsParser.parseIds(entry)
            ?: throw IOException("未能从教务系统解析学生课表参数（ids），原有缓存已保留")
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
        val list = EamsParser.parseSemesters(sem)
        if (list.semesters.isEmpty()) {
            throw IOException("未能解析学期列表，原有缓存已保留")
        }

        // Account switch isolation: if student ids changed, purge previous account's cache & state first!
        val prevIds = prefs.studentIds
        if (prevIds != null && prevIds != newIds) {
            RequestLog.record("Detected account switch, purging previous account cache")
            clearPreviousAccountData()
        }

        // Write cache only after parsing & validation succeed.
        cache.put(KEY_COURSE_ENTRY, entry)
        cache.put(KEY_SEMESTERS, sem)
        prefs.studentIds = newIds
        _semesters.value = list
        if (_semesterId.value == null || list.semesters.none { it.id == _semesterId.value }) {
            setSemesterInternal(defaultId ?: list.currentId ?: list.semesters.lastOrNull()?.id)
        }
        if (_semesterId.value == null) {
            throw IOException("当前学期为空，请稍后重试")
        }
        _sessionExpired.value = false
    }

    /** Lightweight sync after login or when refreshing timetable. */
    fun syncCoreCourseOnly() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            course.update { it.copy(loading = true, error = null) }
            try {
                ensureMeta()
                loadCourse()
            } catch (e: Throwable) {
                course.update { it.copy(loading = false, error = handle(e)) }
            } finally {
                if (isActive) {
                    course.update { if (it.loading) it.copy(loading = false) else it }
                    if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
                }
            }
        }
    }

    /** Triggered on explicit manual refresh or after login completes. */
    fun refreshAllCache() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            try {
                _syncMessage.value = "正在同步 (1/6)：学期与课表参数…"
                ensureMeta()
                if (_sessionExpired.value) return@launch
                _syncMessage.value = "正在同步 (2/6)：当前学期课表…"
                loadCourse()
                if (_sessionExpired.value) return@launch
                _syncMessage.value = "正在同步 (3/6)：当前学期成绩…"
                loadGrades()
                if (_sessionExpired.value) return@launch
                _syncMessage.value = "正在同步 (4/6)：全部历史成绩…"
                loadHistory()
                if (_sessionExpired.value) return@launch
                _syncMessage.value = "正在同步 (5/6)：考试安排…"
                loadExamBatches()
                if (_sessionExpired.value) return@launch
                _syncMessage.value = "正在同步 (6/6)：学籍与培养计划…"
                loadProfile()
            } catch (e: Throwable) {
                val msg = handle(e)
                course.update { it.copy(loading = false, error = msg) }
            } finally {
                if (isActive) {
                    _syncMessage.value = null
                    course.update { if (it.loading) it.copy(loading = false) else it }
                    if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
                }
            }
        }
    }

    fun selectSemester(id: String) {
        if (id == _semesterId.value || syncJob?.isActive == true) return
        cancelSemesterRequests()
        setSemesterInternal(id)
        prepareSemester()
        restore.switchSemester {
            fromCache(course, "course_$id", EamsParser::parseCourseTable)
            if (course.value.data != null) offerWeekSetup(id)
            loadFromCacheForSemester(id)
            if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
            if (course.value.data == null) {
                semesterFetch = viewModelScope.launch { loadCourse() }
            }
        }
    }

    private fun offerWeekSetup(key: String) {
        if (key != (_semesterId.value ?: DEFAULT_TERM_KEY)) return
        if (_termStart.value == null && !prefs.weekPromptDismissed(key)) _weekPromptKey.value = key
    }

    fun dismissWeekSetup(key: String) {
        if (_weekPromptKey.value != key) return
        prefs.dismissWeekPrompt(key)
        _weekPromptKey.value = null
    }

    fun confirmWeekSetup(key: String, date: LocalDate) {
        if (_weekPromptKey.value == key && key == (_semesterId.value ?: DEFAULT_TERM_KEY)) {
            setTermStartDate(date)
        }
    }

    private fun setSemesterInternal(id: String?) {
        _weekPromptKey.value = null
        _semesterId.value = id
        prefs.semesterId = id
        readTermSettings(id)
    }

    private fun readTermSettings(id: String?) {
        val key = id ?: DEFAULT_TERM_KEY
        _termStart.value = prefs.termStart(key)
        _courseAdjustments.value = prefs.courseAdjustments(key)
        _customCourses.value = prefs.customCourses(key)
    }

    // ------------------------------------------------------------------ generic loader

    private suspend fun <T> load(
        state: MutableStateFlow<Load<T>>,
        key: String,
        fetch: suspend () -> String,
        validateRaw: (String) -> Boolean = { it.isNotBlank() },
        parse: (String) -> T,
    ) {
        state.update { it.copy(loading = true, error = null) }
        try {
            val raw = fetch()
            if (!validateRaw(raw)) {
                throw IOException("教务返回内容格式异常，已保留原有缓存")
            }
            val parsed = withContext(Dispatchers.Default) { parse(raw) }
            // Persist only after validation & parsing succeed so corrupt HTML never overwrites valid cache.
            cache.put(key, raw)
            state.value = Load(parsed, updatedAt = System.currentTimeMillis())
        } catch (e: Throwable) {
            val msg = handle(e)
            val saved = cached(key, parse)
            state.value = saved.copy(data = saved.data ?: state.value.data, error = msg)
        }
    }

    private suspend fun <T> cached(key: String, parse: (String) -> T): Load<T> =
        withContext(Dispatchers.IO) {
            try {
                val raw = cache.get(key) ?: return@withContext Load<T>()
                Load(parse(raw), fromCache = true, updatedAt = cache.time(key))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A damaged entry must not prevent other offline pages from loading.
                Load<T>()
            }
        }

    private suspend fun <T> fromCache(state: MutableStateFlow<Load<T>>, key: String, parse: (String) -> T) {
        state.value = cached(key, parse)
    }

    private fun prepareSemester() {
        val pending = _semesterId.value != null
        course.value = Load(loading = pending)
        grades.value = Load(loading = pending)
        examBatches.value = Load(loading = pending)
        exams.value = Load(loading = pending)
        evaluations.value = Load(loading = pending)
        _selectedBatch.value = null
    }

    private suspend fun readHolidays() {
        val (days, years) = withContext(Dispatchers.IO) {
            app.holidays.loadAll() to app.holidays.cachedYears()
        }
        _holidays.value = days
        _holidayYears.value = years
    }

    private fun loadFromCache() {
        val sid = _semesterId.value
        readTermSettings(sid)
        prepareSemester()
        history.value = Load(loading = true)
        profile.value = Load(loading = true)
        plan.value = Load(loading = true)
        restore.start(
            timetable = {
                val saved = sid?.let { cached("course_$it", EamsParser::parseCourseTable) }
                _semesters.value = cached(KEY_SEMESTERS, EamsParser::parseSemesters).data
                readHolidays()
                if (sid != null && _semesterId.value == sid && saved != null) {
                    course.value = saved
                    if (saved.data != null) offerWeekSetup(sid)
                }
            },
            accountData = {
                fromCache(history, KEY_HISTORY, EamsParser::parseGradeHistory)
                fromCache(profile, KEY_PROFILE) { EamsParser.parseKeyValues(it) }
                fromCache(plan, KEY_PLAN) { EamsParser.parseKeyValues(it, "table.infoTable") }
                loadCurriculumFromCache()
            },
            semesterData = { if (sid != null) loadFromCacheForSemester(sid) },
        )
    }

    suspend fun awaitAccountCache() { restore.awaitAccount() }
    suspend fun awaitSemesterCache() { restore.awaitSemester() }

    private suspend fun loadCurriculumFromCache() {
        val file = _selectedCurriculumFile.value
        val (index, detail) = withContext(Dispatchers.IO) {
            val repo = app.curricula
            val index = repo.loadCachedIndex()?.let { Load(it, fromCache = true, updatedAt = repo.indexUpdatedAt()) }
            val detail = file?.takeIf { it.isNotBlank() }?.let { name ->
                repo.loadCachedDetail(name)?.let { Load(it, fromCache = true, updatedAt = repo.detailUpdatedAt(name)) }
            }
            index to detail
        }
        if (index != null) curriculumIndex.value = index
        if (file == _selectedCurriculumFile.value && detail != null) curriculumDetail.value = detail
    }

    private suspend fun loadFromCacheForSemester(sid: String) {
        fromCache(grades, "grades_$sid", EamsParser::parseGrades)
        fromCache(examBatches, "exambatch_$sid", EamsParser::parseExamBatches)
        val batch = examBatches.value.data?.let { pickBatch(sid, it) }
        _selectedBatch.value = batch
        if (batch != null) {
            val saved = cached("exam_$batch", EamsParser::parseExams)
            if (_selectedBatch.value == batch) exams.value = saved
        } else exams.value = Load()
        fromCache(evaluations, "eval_$sid", EvaluationParser::parseEvaluationList)
    }

    // ------------------------------------------------------------------ features

    fun refreshCourse() {
        refreshAllCache()
    }

    private suspend fun loadCourse() {
        val sid = _semesterId.value ?: run {
            course.update { it.copy(loading = false, error = "未选定学期，请重新同步") }
            return
        }
        val ids = prefs.studentIds
        if (ids == null) {
            course.update { it.copy(loading = false, error = "尚未同步学生课表参数，请先登录教务系统") }
            return
        }
        load(
            state = course,
            key = "course_$sid",
            fetch = {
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
            },
            validateRaw = { raw ->
                raw.contains("manualArrangeCourseTable") || raw.contains("CourseTable") || raw.contains("TaskActivity")
            },
            parse = EamsParser::parseCourseTable,
        )
        if (course.value.data != null && course.value.error == null) offerWeekSetup(sid)
    }

    fun refreshGrades() {
        refreshAllCache()
    }

    private suspend fun loadGrades() {
        val sid = _semesterId.value ?: run {
            grades.update { it.copy(loading = false, error = "未选定学期") }
            return
        }
        load(
            state = grades,
            key = "grades_$sid",
            fetch = { client.get(Eams.GRADE_SEARCH, mapOf("semesterId" to sid, "projectType" to "")) },
            validateRaw = { it.contains("gridtable") || it.contains("课程名称") },
            parse = EamsParser::parseGrades,
        )
    }

    fun refreshHistory() {
        refreshAllCache()
    }

    private suspend fun loadHistory() {
        load(
            state = history,
            key = KEY_HISTORY,
            fetch = { client.post(Eams.GRADE_HISTORY, emptyMap(), query = mapOf("projectType" to "MAJOR"), ajax = false) },
            validateRaw = { it.contains("gridtable") || it.contains("成绩列表") },
            parse = EamsParser::parseGradeHistory,
        )
    }

    fun refreshExams() {
        refreshAllCache()
    }

    private suspend fun loadExamBatches() {
        val sid = _semesterId.value ?: run {
            examBatches.update { it.copy(loading = false, error = "未选定学期") }
            return
        }
        load(
            state = examBatches,
            key = "exambatch_$sid",
            fetch = { client.post(Eams.EXAM_ENTRY, mapOf("project.id" to "1", "semester.id" to sid)) },
            validateRaw = { it.contains("examBatch") || it.contains("考试批次") },
            parse = EamsParser::parseExamBatches,
        )
        if (_sessionExpired.value) return
        val batch = examBatches.value.data?.let { pickBatch(sid, it) }
        _selectedBatch.value = batch
        if (batch != null) loadExams(batch) else exams.value = Load(null)
    }

    private fun pickBatch(sid: String, list: List<ExamBatch>): String? {
        val persisted = prefs.selectedExamBatch(sid)
        if (persisted != null && list.any { it.id == persisted }) return persisted
        val cur = _selectedBatch.value
        if (cur != null && list.any { it.id == cur }) return cur
        return (list.firstOrNull { it.selected } ?: list.firstOrNull())?.id
    }

    fun selectBatch(id: String) {
        if (syncJob?.isActive == true || id == _selectedBatch.value) return
        batchJob?.cancel()
        _selectedBatch.value = id
        _semesterId.value?.let { prefs.setSelectedExamBatch(it, id) }
        exams.value = Load(loading = true)
        batchJob = viewModelScope.launch {
            val saved = cached("exam_$id", EamsParser::parseExams)
            if (saved.fromCache) exams.value = saved else loadExams(id)
            if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
        }
    }

    private suspend fun loadExams(batch: String) {
        load(
            state = exams,
            key = "exam_$batch",
            fetch = { client.get(Eams.EXAM_TABLE, mapOf("examBatch.id" to batch)) },
            validateRaw = { it.contains("gridtable") || it.contains("考试") },
            parse = EamsParser::parseExams,
        )
    }

    fun refreshProfile() {
        refreshAllCache()
    }

    private suspend fun loadProfile() {
        load(
            state = profile,
            key = KEY_PROFILE,
            fetch = { client.get(Eams.STD_DETAIL) },
            validateRaw = { it.contains("studentInfoTb") || it.contains("学籍信息") },
            parse = { EamsParser.parseKeyValues(it) },
        )
        if (_sessionExpired.value) return
        load(
            state = plan,
            key = KEY_PLAN,
            fetch = { client.get(Eams.PLAN_COMPL) },
            validateRaw = { it.contains("infoTable") || it.contains("计划完成情况") },
            parse = { EamsParser.parseKeyValues(it, "table.infoTable") },
        )
    }

    // ------------------------------------------------------------------ teaching evaluation

    fun refreshEvaluations(targetSemesterId: String? = _semesterId.value) {
        evaluationFetch?.cancel()
        evaluationFetch = viewModelScope.launch {
            restore.awaitSemester()
            if (targetSemesterId == _semesterId.value) loadEvaluations(targetSemesterId)
        }
    }

    private suspend fun loadEvaluations(targetSemesterId: String? = _semesterId.value) {
        val sid = targetSemesterId ?: _semesterId.value
        val cacheKey = "eval_${sid ?: DEFAULT_TERM_KEY}"
        load(
            state = evaluations,
            key = cacheKey,
            fetch = {
                if (sid != null) {
                    client.post(
                        Eams.EVALUATE_LIST,
                        mapOf("project.id" to "1", "semester.id" to sid),
                        ajax = false,
                    )
                } else {
                    client.get(Eams.EVALUATE_LIST, ajax = false)
                }
            },
            validateRaw = {
                it.contains("gridtable") ||
                    it.contains("量化评教") ||
                    it.contains("stdEvaluate") ||
                    it.contains("评教")
            },
            parse = EvaluationParser::parseEvaluationList,
        )
    }

    fun openEvaluationForm(target: EvaluationTarget, lesson: EvaluationLessonItem? = _activeEvaluationLesson.value) {
        _activeEvaluationLesson.value = lesson
        _activeEvaluationTarget.value = target
        viewModelScope.launch {
            evaluationForm.value = Load(loading = true)
            try {
                val html = client.get(target.path, target.params, ajax = false)
                val parsed = EvaluationParser.parseEvaluationForm(html)
                evaluationForm.value = Load(parsed, updatedAt = System.currentTimeMillis())
            } catch (e: Throwable) {
                evaluationForm.value = Load(error = handle(e))
            }
        }
    }

    fun clearEvaluationForm() {
        _activeEvaluationLesson.value = null
        _activeEvaluationTarget.value = null
        evaluationForm.value = Load()
    }

    fun reloadEvaluationAfterLogin() {
        val target = _activeEvaluationTarget.value
        if (target != null) {
            openEvaluationForm(target, _activeEvaluationLesson.value)
        } else {
            refreshEvaluations()
        }
    }

    fun clearEvaluationSubmitMessage() {
        _evaluationSubmitMessage.value = null
    }

    // ------------------------------------------------------------------ curriculum / training plan

    fun recommendedCurriculumEntry(): CurriculumIndexEntry? {
        val entries = curriculumIndex.value.data?.entries ?: return null
        val infoMap = profile.value.data.orEmpty().toMap()
        return CurriculumParser.findBestMatchingEntry(
            entries = entries,
            profileCollege = infoMap["院系"],
            profileMajor = infoMap["专业"],
            studentNo = infoMap["学号"],
        )
    }

    fun ensureCurriculumLoaded() {
        viewModelScope.launch {
            restore.awaitAccount()
            var idx = curriculumIndex.value.data
            if (idx == null && !curriculumIndex.value.loading) {
                idx = fetchCurriculumIndexInternal()
            }
            val currentFile = _selectedCurriculumFile.value
            val entries = idx?.entries.orEmpty()
            val targetEntry = when {
                !currentFile.isNullOrBlank() -> entries.firstOrNull { it.file == currentFile }
                else -> recommendedCurriculumEntry()
            }
            if (targetEntry != null) {
                if (_selectedCurriculumFile.value != targetEntry.file) {
                    prefs.selectedCurriculumFile = targetEntry.file
                    _selectedCurriculumFile.value = targetEntry.file
                }
                if (curriculumDetail.value.data == null && !curriculumDetail.value.loading) {
                    fetchCurriculumDetailInternal(targetEntry, forceRefresh = false)
                }
            }
        }
    }

    fun refreshCurriculum(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            restore.awaitAccount()
            val idx = fetchCurriculumIndexInternal() ?: curriculumIndex.value.data ?: return@launch
            val currentFile = _selectedCurriculumFile.value
            val targetEntry = when {
                !currentFile.isNullOrBlank() -> idx.entries.firstOrNull { it.file == currentFile }
                else -> recommendedCurriculumEntry()
            }
            if (targetEntry != null) {
                if (_selectedCurriculumFile.value != targetEntry.file) {
                    prefs.selectedCurriculumFile = targetEntry.file
                    _selectedCurriculumFile.value = targetEntry.file
                }
                fetchCurriculumDetailInternal(targetEntry, forceRefresh = forceRefresh)
            }
        }
    }

    fun selectCurriculumEntry(entry: CurriculumIndexEntry) {
        prefs.selectedCurriculumFile = entry.file
        _selectedCurriculumFile.value = entry.file
        curriculumDetail.value = Load(loading = true)
        viewModelScope.launch {
            restore.awaitAccount()
            if (entry.file != _selectedCurriculumFile.value) return@launch
            fetchCurriculumDetailInternal(entry, forceRefresh = false)
        }
    }

    private suspend fun fetchCurriculumIndexInternal(): CurriculumIndex? {
        curriculumIndex.update { it.copy(loading = true, error = null) }
        return try {
            val fetched = app.curricula.fetchIndex()
            curriculumIndex.value = Load(fetched, updatedAt = System.currentTimeMillis())
            fetched
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            val cached = app.curricula.loadCachedIndex()
            curriculumIndex.value = Load(
                data = cached ?: curriculumIndex.value.data,
                error = "获取培养方案目录失败：${e.message ?: e.javaClass.simpleName}",
                fromCache = cached != null,
                updatedAt = app.curricula.indexUpdatedAt(),
            )
            cached
        }
    }

    private suspend fun fetchCurriculumDetailInternal(entry: CurriculumIndexEntry, forceRefresh: Boolean) {
        curriculumDetail.update { it.copy(loading = true, error = null) }
        try {
            val detail = app.curricula.fetchDetail(entry, forceRefresh = forceRefresh)
            if (_selectedCurriculumFile.value != entry.file) return
            curriculumDetail.value = Load(detail, updatedAt = System.currentTimeMillis())
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            if (_selectedCurriculumFile.value != entry.file) return
            val cached = app.curricula.loadCachedDetail(entry.file)
            curriculumDetail.value = Load(
                data = cached ?: curriculumDetail.value.data,
                error = "获取培养方案详情失败：${e.message ?: e.javaClass.simpleName}",
                fromCache = cached != null,
                updatedAt = app.curricula.detailUpdatedAt(entry.file),
            )
        }
    }

    fun submitEvaluation(
        form: EvaluationForm,
        formFields: Map<String, String>,
        onSuccess: () -> Unit,
    ) {
        if (_evaluationSubmitting.value) return
        viewModelScope.launch {
            _evaluationSubmitting.value = true
            try {
                val resp = client.post(form.submitAction, formFields, ajax = false)
                val err = EvaluationParser.detectSubmissionError(resp)
                if (err != null) {
                    throw IOException(err)
                }
                val sid = formFields["semester.id"]?.takeIf { it.isNotBlank() } ?: _semesterId.value
                val cacheKey = "eval_${sid ?: DEFAULT_TERM_KEY}"
                if (resp.contains("gridtable")) {
                    runCatching { EvaluationParser.parseEvaluationList(resp) }
                        .onSuccess { parsed ->
                            cache.put(cacheKey, resp)
                            evaluations.value = Load(parsed, updatedAt = System.currentTimeMillis())
                        }
                        .onFailure {
                            loadEvaluations(sid)
                        }
                } else {
                    loadEvaluations(sid)
                }
                _evaluationSubmitMessage.value = "评教提交成功"
                clearEvaluationForm()
                onSuccess()
            } catch (e: Throwable) {
                _evaluationSubmitMessage.value = "提交失败：${handle(e)}"
            } finally {
                _evaluationSubmitting.value = false
            }
        }
    }

    // ------------------------------------------------------------------ app updates & cloud notice

    private val updateCheckLock = Mutex()

    fun checkForUpdates(manual: Boolean) {
        if (manual && (_updateState.value.checking || _updateState.value.downloading)) return
        viewModelScope.launch {
            updateCheckLock.withLock { runUpdateCheck(manual) }
        }
    }

    private suspend fun runUpdateCheck(manual: Boolean) {
        _updateState.update {
            it.copy(
                checking = true,
                statusMessage = if (manual) null else it.statusMessage,
            )
        }
        try {
            updater.fetchUpdateInfo().fold(
                onSuccess = { info ->
                    val notice = info.notice?.takeIf {
                        it.message.isNotBlank() && it.id != prefs.dismissedNoticeId
                    }
                    val shouldPrompt = UpdateLogic.shouldPromptUpdate(
                        currentVersionCode = currentVersionCode,
                        ignoredVersionCode = prefs.ignoredUpdateVersionCode,
                        info = info,
                        manual = manual,
                    )
                    _updateState.update { state ->
                        val sameApk = state.available?.let {
                            it.versionCode == info.versionCode && it.sha256 == info.sha256
                        } == true
                        if (state.downloading) {
                            state.copy(checking = false, activeNotice = notice)
                        } else if (shouldPrompt) {
                            state.copy(
                                checking = false,
                                available = info,
                                forced = UpdateLogic.isForced(currentVersionCode, info),
                                error = state.error.takeIf { sameApk },
                                downloadedApkPath = state.downloadedApkPath.takeIf { sameApk },
                                downloadedBytes = if (sameApk) state.downloadedBytes else 0L,
                                totalBytes = if (sameApk) state.totalBytes else 0L,
                                statusMessage = null,
                                activeNotice = notice,
                            )
                        } else {
                            state.copy(
                                checking = false,
                                statusMessage = if (manual) "当前已是最新版本 v$currentVersionName" else state.statusMessage,
                                activeNotice = notice,
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _updateState.update { state ->
                        state.copy(
                            checking = false,
                            statusMessage = if (manual) {
                                "检查更新失败：${err.message ?: err.javaClass.simpleName}"
                            } else {
                                state.statusMessage
                            },
                        )
                    }
                },
            )
        } finally {
            _updateState.update { if (it.checking) it.copy(checking = false) else it }
        }
    }

    fun startUpdateDownload() {
        val info = _updateState.value.available ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            _updateState.update {
                it.copy(
                    downloading = true,
                    error = null,
                    downloadedBytes = 0L,
                    totalBytes = info.sizeBytes.coerceAtLeast(0L),
                    downloadedApkPath = null,
                )
            }
            try {
                updater.downloadApk(app, info) { dl, total ->
                    _updateState.update { it.copy(downloadedBytes = dl, totalBytes = total) }
                }.fold(
                    onSuccess = { file ->
                        _updateState.update {
                            it.copy(
                                downloading = false,
                                downloadedApkPath = file.absolutePath,
                                error = null,
                            )
                        }
                    },
                    onFailure = { e ->
                        _updateState.update {
                            it.copy(
                                downloading = false,
                                error = e.message ?: "下载失败，请尝试浏览器下载",
                            )
                        }
                    },
                )
            } catch (e: CancellationException) {
                _updateState.update { it.copy(downloading = false) }
                throw e
            }
        }
    }

    fun dismissUpdateDialog() {
        if (_updateState.value.forced) return
        updateJob?.cancel()
        updateJob = null
        _updateState.update {
            it.copy(
                available = null,
                forced = false,
                downloading = false,
                error = null,
                downloadedApkPath = null,
                downloadedBytes = 0L,
                totalBytes = 0L,
            )
        }
    }

    fun ignoreCurrentUpdate() {
        val state = _updateState.value
        if (state.forced) return
        state.available?.versionCode?.let { prefs.ignoredUpdateVersionCode = it }
        dismissUpdateDialog()
    }

    fun dismissCloudNotice() {
        _updateState.value.activeNotice?.id?.takeIf { it.isNotBlank() }?.let {
            prefs.dismissedNoticeId = it
        }
        _updateState.update { it.copy(activeNotice = null) }
    }

    fun clearUpdateStatusMessage() {
        _updateState.update { it.copy(statusMessage = null) }
    }

    // ------------------------------------------------------------------ weeks & schedule config

    fun currentWeek(today: LocalDate = LocalDate.now()): Int? {
        val start = _termStart.value ?: return null
        val days = today.toEpochDay() - start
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
        _weekPromptKey.value = null
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun setShowWeekend(show: Boolean) {
        prefs.showWeekend = show
        _showWeekend.value = show
    }

    fun refreshOnForeground() {
        checkForUpdates(manual = false)
        viewModelScope.launch {
            if (app.schedules.refresh() && prefs.liveNotifyEnabled) {
                LiveClassNotifier.refreshFromCache(app)
            }
        }
    }

    fun setPeriod(day: Int, period: PeriodTime) {
        updateScheduleConfig(scheduleConfig.value.withPeriod(day, period))
    }

    fun resetDayPeriods(day: Int) {
        val config = scheduleConfig.value
        updateScheduleConfig(config.copy(overrides = config.overrides - day))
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

    /**
     * Applies one or two (in a 2-course swap) course rescheduling adjustments for the active semester.
     * When modifying an existing [AdjustmentScope.THIS_WEEK_ONLY] adjustment via a follow-up single-week
     * drag/edit, rebases onto its original source slot (and removes the rule if moved back to origin).
     */
    fun applyCourseAdjustments(
        newItems: List<CourseAdjustment>,
        replaceAdjustmentId: String? = null,
        originalRoom: String? = null,
    ) {
        if (newItems.isEmpty()) return
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        val current = _courseAdjustments.value
        val next: List<CourseAdjustment> = if (replaceAdjustmentId != null && newItems.size == 1) {
            val old = current.firstOrNull { it.id == replaceAdjustmentId }
            val incoming = newItems[0]
            if (old != null &&
                old.scope == AdjustmentScope.THIS_WEEK_ONLY &&
                incoming.scope == AdjustmentScope.THIS_WEEK_ONLY &&
                (if (old.targetWeek > 0) old.targetWeek else old.fromWeek) == incoming.fromWeek
            ) {
                val rebased = incoming.copy(
                    id = old.id,
                    courseName = old.courseName,
                    lessonNo = old.lessonNo,
                    teachers = old.teachers,
                    fromWeek = old.fromWeek,
                    sourceDay = old.sourceDay,
                    sourceStartUnit = old.sourceStartUnit,
                    sourceEndUnit = old.sourceEndUnit,
                    createdAt = old.createdAt,
                )
                val backToOrigin = rebased.action == AdjustmentAction.MOVE &&
                    rebased.targetWeek == old.fromWeek &&
                    rebased.targetDay == old.sourceDay &&
                    rebased.targetStartUnit == old.sourceStartUnit &&
                    rebased.targetEndUnit == old.sourceEndUnit &&
                    (rebased.targetRoom.isBlank() || rebased.targetRoom == originalRoom) &&
                    rebased.customStartTime.isBlank() &&
                    rebased.customEndTime.isBlank() &&
                    rebased.targetCourseName.isBlank() &&
                    rebased.targetTeachers.isBlank()
                if (backToOrigin) {
                    current.filterNot { it.id == old.id }
                } else {
                    current.map { if (it.id == old.id) rebased else it }
                }
            } else if (old != null &&
                incoming.scope == AdjustmentScope.CUSTOM_WEEKS &&
                (old.scope == AdjustmentScope.CUSTOM_WEEKS || old.scope == AdjustmentScope.THIS_AND_FUTURE_WEEKS)
            ) {
                val rebased = incoming.copy(
                    id = old.id,
                    courseName = old.courseName,
                    lessonNo = old.lessonNo,
                    teachers = old.teachers,
                    fromWeek = old.fromWeek,
                    sourceDay = old.sourceDay,
                    sourceStartUnit = old.sourceStartUnit,
                    sourceEndUnit = old.sourceEndUnit,
                    createdAt = old.createdAt,
                )
                current.map { if (it.id == old.id) rebased else it }
            } else {
                current + newItems
            }
        } else {
            current + newItems
        }
        prefs.setCourseAdjustments(key, next)
        _courseAdjustments.value = next
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun removeCourseAdjustment(id: String) {
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        val next = _courseAdjustments.value.filterNot { it.id == id }
        prefs.setCourseAdjustments(key, next)
        _courseAdjustments.value = next
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun clearCourseAdjustments() {
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        prefs.setCourseAdjustments(key, emptyList())
        _courseAdjustments.value = emptyList()
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun saveCustomCourses(items: List<CustomCourse>) {
        if (items.isEmpty()) return
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        val next = _customCourses.value.toMutableList()
        for (item in items) {
            val idx = next.indexOfFirst { it.id == item.id }
            if (idx >= 0) next[idx] = item else next += item
        }
        prefs.setCustomCourses(key, next)
        _customCourses.value = next
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun saveCustomCourse(item: CustomCourse) = saveCustomCourses(listOf(item))

    fun deleteCustomCourse(id: String) {
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        val nextCourses = _customCourses.value.filterNot { it.id == id }
        val nextAdj = _courseAdjustments.value.filterNot { it.lessonNo == "custom:$id" }
        prefs.setCustomCourses(key, nextCourses)
        _customCourses.value = nextCourses
        if (nextAdj.size != _courseAdjustments.value.size) {
            prefs.setCourseAdjustments(key, nextAdj)
            _courseAdjustments.value = nextAdj
        }
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
    }

    fun syncHolidays() {
        if (_holidaySyncing.value) return
        viewModelScope.launch {
            _holidaySyncing.value = true
            _holidaySyncMessage.value = null
            try {
                val curYear = LocalDate.now().year
                val (updated, err) = app.holidays.syncYears(listOf(curYear, curYear + 1))
                restore.awaitTimetable()
                readHolidays()
                _holidaySyncMessage.value = if (updated.isNotEmpty()) {
                    "已同步 ${updated.joinToString("、")} 年法定节假日数据"
                } else {
                    err ?: "节假日同步失败，请稍后重试"
                }
            } finally {
                _holidaySyncing.value = false
                if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
            }
        }
    }

    fun debugDump(): String = buildString {
        appendLine("长大教务 诊断日志（已不含个人缓存正文，URL 参数已脱敏）")
        appendLine("semesterId=${_semesterId.value}, hasIds=${prefs.studentIds != null}, cachedFiles=${cache.keys().sorted().joinToString(",")}")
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
