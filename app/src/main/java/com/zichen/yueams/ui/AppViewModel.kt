package com.zichen.yueams.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zichen.yueams.App
import com.zichen.yueams.data.AdjustmentAction
import com.zichen.yueams.data.AdjustmentScope
import com.zichen.yueams.data.CourseAdjustment
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.CurriculumDetail
import com.zichen.yueams.data.CurriculumIndex
import com.zichen.yueams.data.CurriculumIndexEntry
import com.zichen.yueams.data.CustomCourse
import com.zichen.yueams.data.DayOverride
import com.zichen.yueams.data.EvaluationForm
import com.zichen.yueams.data.EvaluationLessonItem
import com.zichen.yueams.data.EvaluationListData
import com.zichen.yueams.data.EvaluationTarget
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
import com.zichen.yueams.parse.CurriculumParser
import com.zichen.yueams.parse.EamsParser
import com.zichen.yueams.parse.EvaluationParser
import com.zichen.yueams.update.CloudNotice
import com.zichen.yueams.update.UpdateInfo
import com.zichen.yueams.update.UpdateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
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

    private val _courseAdjustments = MutableStateFlow<List<CourseAdjustment>>(emptyList())
    val courseAdjustments: StateFlow<List<CourseAdjustment>> = _courseAdjustments.asStateFlow()

    private val _customCourses = MutableStateFlow<List<CustomCourse>>(emptyList())
    val customCourses: StateFlow<List<CustomCourse>> = _customCourses.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateState())
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var syncJob: Job? = null
    private var updateJob: Job? = null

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
        _courseAdjustments.value = emptyList()
        _customCourses.value = emptyList()
    }

    /** Isolates previous account's offline files & in-memory data when switching accounts. */
    private fun clearPreviousAccountData() {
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

    fun clearCache() {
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
                course.update { if (it.loading) it.copy(loading = false) else it }
                if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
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
                _syncMessage.value = null
                course.update { if (it.loading) it.copy(loading = false) else it }
                if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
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
            val parsed = parse(raw)
            // Persist only after validation & parsing succeed so corrupt HTML never overwrites valid cache.
            cache.put(key, raw)
            state.value = Load(parsed, updatedAt = System.currentTimeMillis())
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
        val key = _semesterId.value ?: DEFAULT_TERM_KEY
        _termStart.value = prefs.termStart(key)
        _courseAdjustments.value = prefs.courseAdjustments(key)
        _customCourses.value = prefs.customCourses(key)
        loadFromCacheForSemester()
        fromCache(history, KEY_HISTORY, EamsParser::parseGradeHistory)
        fromCache(profile, KEY_PROFILE) { EamsParser.parseKeyValues(it) }
        fromCache(plan, KEY_PLAN) { EamsParser.parseKeyValues(it, "table.infoTable") }
        loadCurriculumFromCache()
    }

    private fun loadCurriculumFromCache() {
        val repo = app.curricula
        val cachedIdx = repo.loadCachedIndex()
        if (cachedIdx != null) {
            curriculumIndex.value = Load(cachedIdx, fromCache = true, updatedAt = repo.indexUpdatedAt())
        }
        val selectedFile = prefs.selectedCurriculumFile
        _selectedCurriculumFile.value = selectedFile
        if (!selectedFile.isNullOrBlank()) {
            val cachedDetail = repo.loadCachedDetail(selectedFile)
            if (cachedDetail != null) {
                curriculumDetail.value = Load(
                    cachedDetail,
                    fromCache = true,
                    updatedAt = repo.detailUpdatedAt(selectedFile),
                )
            }
        }
    }

    private fun loadFromCacheForSemester() {
        val sid = _semesterId.value ?: return
        fromCache(course, "course_$sid", EamsParser::parseCourseTable)
        fromCache(grades, "grades_$sid", EamsParser::parseGrades)
        fromCache(examBatches, "exambatch_$sid", EamsParser::parseExamBatches)
        val batch = examBatches.value.data?.let { pickBatch(sid, it) }
        _selectedBatch.value = batch
        if (batch != null) fromCache(exams, "exam_$batch", EamsParser::parseExams) else exams.value = Load()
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
        _selectedBatch.value = id
        _semesterId.value?.let { prefs.setSelectedExamBatch(it, id) }
        fromCache(exams, "exam_$id", EamsParser::parseExams)
        if (cache.get("exam_$id") == null) {
            viewModelScope.launch {
                loadExams(id)
                if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
            }
        } else if (prefs.liveNotifyEnabled) {
            LiveClassNotifier.refreshFromCache(app)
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
        viewModelScope.launch {
            loadEvaluations(targetSemesterId)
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
        val cached = app.curricula.loadCachedDetail(entry.file)
        if (cached != null) {
            curriculumDetail.value = Load(
                cached,
                fromCache = true,
                updatedAt = app.curricula.detailUpdatedAt(entry.file),
            )
        }
        viewModelScope.launch {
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
            curriculumDetail.value = Load(detail, updatedAt = System.currentTimeMillis())
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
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

    fun checkForUpdates(manual: Boolean) {
        val current = _updateState.value
        if (current.checking || current.downloading) return
        if (!manual && System.currentTimeMillis() - prefs.lastUpdateCheckAt < UpdateLogic.CHECK_COOLDOWN_MS) {
            return
        }
        viewModelScope.launch {
            _updateState.update {
                it.copy(
                    checking = true,
                    statusMessage = if (manual) null else it.statusMessage,
                )
            }
            try {
                updater.fetchUpdateInfo().fold(
                    onSuccess = { info ->
                        prefs.lastUpdateCheckAt = System.currentTimeMillis()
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
                            val nextNotice = notice ?: state.activeNotice
                            if (shouldPrompt) {
                                state.copy(
                                    checking = false,
                                    available = info,
                                    forced = UpdateLogic.isForced(currentVersionCode, info),
                                    error = null,
                                    downloadedApkPath = null,
                                    downloadedBytes = 0L,
                                    totalBytes = 0L,
                                    statusMessage = null,
                                    activeNotice = nextNotice,
                                )
                            } else {
                                state.copy(
                                    checking = false,
                                    statusMessage = if (manual) "当前已是最新版本 v$currentVersionName" else state.statusMessage,
                                    activeNotice = nextNotice,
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
        if (prefs.liveNotifyEnabled) LiveClassNotifier.refreshFromCache(app)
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
                _holidays.value = app.holidays.loadAll()
                _holidayYears.value = app.holidays.cachedYears()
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
