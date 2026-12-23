package com.zichen.yueams.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zichen.yueams.data.CourseProgressMatch
import com.zichen.yueams.data.CurriculumCourse
import com.zichen.yueams.data.CurriculumCourseStatus
import com.zichen.yueams.data.CurriculumDetail
import com.zichen.yueams.data.CurriculumIndex
import com.zichen.yueams.data.CurriculumIndexEntry
import com.zichen.yueams.data.CurriculumProgressSummary
import com.zichen.yueams.data.ModuleProgressStat
import com.zichen.yueams.parse.CurriculumParser
import java.util.Locale
import kotlin.math.round

private enum class CurriculumViewMode(val label: String) {
    CREDIT_STRUCTURE("学分结构"),
    BY_TERM("按学期"),
    ALL_COURSES("全部课程"),
}

private enum class CourseStatusFilter(val label: String) {
    ALL("全部"),
    REQUIRED("必修"),
    ELECTIVE("选修"),
    NOT_TAKEN("未修"),
    IN_PROGRESS("在修"),
    PASSED("已修"),
    CORE("核心课"),
}

private data class CourseWithMatch(
    val index: Int,
    val course: CurriculumCourse,
    val match: CourseProgressMatch,
) {
    fun matchesStatusFilter(filter: CourseStatusFilter): Boolean = when (filter) {
        CourseStatusFilter.ALL -> true
        CourseStatusFilter.REQUIRED -> course.category.contains("必")
        CourseStatusFilter.ELECTIVE -> course.category.contains("选")
        CourseStatusFilter.NOT_TAKEN -> match.status == CurriculumCourseStatus.NOT_TAKEN
        CourseStatusFilter.IN_PROGRESS -> match.status == CurriculumCourseStatus.IN_PROGRESS
        CourseStatusFilter.PASSED -> match.status == CurriculumCourseStatus.PASSED
        CourseStatusFilter.CORE -> course.isCore
    }
}

private fun fmtCredits(v: Double): String {
    val rounded = round(v * 10.0) / 10.0
    return if (rounded % 1.0 == 0.0) {
        "${rounded.toInt()}"
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

@Composable
fun CurriculumScreen(vm: AppViewModel, onClose: () -> Unit) {
    val indexState by vm.curriculumIndex.collectAsState()
    val detailState by vm.curriculumDetail.collectAsState()
    val selectedFile by vm.selectedCurriculumFile.collectAsState()
    val historyState by vm.history.collectAsState()
    val gradesState by vm.grades.collectAsState()
    val courseState by vm.course.collectAsState()
    val profileState by vm.profile.collectAsState()

    var pickerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.ensureCurriculumLoaded()
    }

    val showPicker = pickerOpen || (detailState.data == null && indexState.data != null && !detailState.loading)

    BackHandler {
        if (pickerOpen && detailState.data != null) {
            pickerOpen = false
        } else {
            onClose()
        }
    }

    if (showPicker) {
        val recommended = remember(indexState.data, profileState.data) {
            vm.recommendedCurriculumEntry()
        }
        MajorPickerView(
            indexState = indexState,
            selectedFile = selectedFile,
            recommended = recommended,
            onBack = {
                if (pickerOpen && detailState.data != null) {
                    pickerOpen = false
                } else {
                    onClose()
                }
            },
            onRefresh = { vm.refreshCurriculum(true) },
            onSelectEntry = { entry ->
                vm.selectCurriculumEntry(entry)
                pickerOpen = false
            },
        )
        return
    }

    val detailData = detailState.data
    val progress = remember(detailData, historyState.data, gradesState.data, courseState.data) {
        detailData?.let {
            CurriculumParser.matchProgress(it, historyState.data, gradesState.data, courseState.data)
        }
    }

    CurriculumDetailView(
        indexState = indexState,
        detailState = detailState,
        progress = progress,
        onBack = onClose,
        onOpenPicker = { pickerOpen = true },
        onRefresh = { vm.refreshCurriculum(true) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MajorPickerView(
    indexState: Load<CurriculumIndex>,
    selectedFile: String?,
    recommended: CurriculumIndexEntry?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectEntry: (CurriculumIndexEntry) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedEdition by remember { mutableStateOf<String?>(null) }

    val index = indexState.data
    val filteredEntries = remember(index, searchQuery, selectedEdition) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        index?.entries.orEmpty().filter { entry ->
            val editionOk = selectedEdition == null || entry.edition == selectedEdition
            val queryOk = q.isBlank() ||
                entry.major.lowercase(Locale.ROOT).contains(q) ||
                entry.college.lowercase(Locale.ROOT).contains(q) ||
                entry.majorCode.orEmpty().lowercase(Locale.ROOT).contains(q)
            editionOk && queryOk
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("选择培养方案") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !indexState.loading) {
                        Icon(Icons.Default.Refresh, "刷新目录")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (indexState.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LoadNotice(indexState, onRetry = onRefresh)

            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("搜索专业名称、学院或专业代码") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "清除搜索")
                            }
                        }
                    } else null,
                )

                val editions = index?.editions.orEmpty()
                if (editions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedEdition == null,
                            onClick = { selectedEdition = null },
                            label = { Text("全部") },
                        )
                        editions.forEach { edition ->
                            FilterChip(
                                selected = selectedEdition == edition,
                                onClick = {
                                    selectedEdition = if (selectedEdition == edition) null else edition
                                },
                                label = { Text(edition) },
                            )
                        }
                    }
                }
            }

            if (index == null) {
                if (!indexState.loading) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = "暂未获取到培养方案目录",
                        subtitle = "请检查网络后点击右上角刷新重试",
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (recommended != null && searchQuery.isBlank() &&
                        (selectedEdition == null || recommended.edition == selectedEdition)
                    ) {
                        item(key = "recommended_${recommended.file}") {
                            RecommendedEntryCard(
                                entry = recommended,
                                onUse = { onSelectEntry(recommended) },
                            )
                        }
                    }

                    if (filteredEntries.isEmpty()) {
                        item(key = "empty_picker") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                            ) {
                                Text(
                                    text = "没有找到匹配的培养方案，请尝试调整关键词或版本筛选",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        items(filteredEntries, key = { it.file }) { entry ->
                            MajorEntryCard(
                                entry = entry,
                                isSelected = entry.file == selectedFile,
                                onClick = { onSelectEntry(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedEntryCard(
    entry: CurriculumIndexEntry,
    onUse: () -> Unit,
) {
    Card(
        onClick = onUse,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "根据学籍信息推荐",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                if (entry.edition.isNotBlank()) {
                    EditionPill(
                        text = entry.edition,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            Text(
                text = entry.major,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            val subLine = listOfNotNull(
                entry.college.takeIf { it.isNotBlank() },
                entry.majorCode?.let { "代码 $it" },
                "${entry.coursesCount} 门课",
            ).joinToString(" · ")
            if (subLine.isNotBlank()) {
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilledTonalButton(onClick = onUse) {
                    Text("立即使用")
                }
            }
        }
    }
}

@Composable
private fun MajorEntryCard(
    entry: CurriculumIndexEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = entry.major,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.edition.isNotBlank()) {
                        EditionPill(
                            text = entry.edition,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                val meta = listOfNotNull(
                    entry.college.takeIf { it.isNotBlank() },
                    entry.majorCode?.let { "代码 $it" },
                    "${entry.coursesCount} 门课",
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (isSelected) {
                Spacer(Modifier.width(10.dp))
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "当前已选",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CurriculumDetailView(
    indexState: Load<CurriculumIndex>,
    detailState: Load<CurriculumDetail>,
    progress: CurriculumProgressSummary?,
    onBack: () -> Unit,
    onOpenPicker: () -> Unit,
    onRefresh: () -> Unit,
) {
    val detailData = detailState.data

    var viewMode by remember { mutableStateOf(CurriculumViewMode.CREDIT_STRUCTURE) }
    var statusFilter by remember { mutableStateOf(CourseStatusFilter.ALL) }
    var selectedTerm by remember(detailData) { mutableStateOf<Int?>(null) }
    var showUnscheduledOnly by remember(detailData) { mutableStateOf(false) }
    var selectedModule by remember(detailData) { mutableStateOf<String?>(null) }
    var courseQuery by remember(detailData) { mutableStateOf("") }

    var selectedCoursePair by remember { mutableStateOf<CourseWithMatch?>(null) }
    var showGraduationDialog by remember { mutableStateOf(false) }
    var showWarningsDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("培养方案") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    TextButton(onClick = onOpenPicker) {
                        Text("切换专业")
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !indexState.loading && !detailState.loading,
                    ) {
                        Icon(Icons.Default.Refresh, "刷新")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (indexState.loading || detailState.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (detailState.error != null) {
                LoadNotice(detailState, onRetry = onRefresh)
            } else if (indexState.error != null) {
                LoadNotice(indexState, onRetry = onRefresh)
            }

            if (detailData == null || progress == null) {
                if (!indexState.loading && !detailState.loading) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = "暂未加载培养方案",
                        subtitle = "请点击右上角「切换专业」或刷新重试",
                    )
                }
                return@Column
            }

            val allCourseItems = remember(detailData, progress) {
                detailData.courses.mapIndexed { idx, course ->
                    CourseWithMatch(
                        index = idx,
                        course = course,
                        match = progress.courseMatches.getOrElse(idx) {
                            CourseProgressMatch(CurriculumCourseStatus.NOT_TAKEN)
                        },
                    )
                }
            }

            val availableTerms = remember(detailData) {
                detailData.courses.flatMap { it.recommendedTerms }.distinct().sorted()
            }
            val hasUnscheduled = remember(detailData) {
                detailData.courses.any { it.recommendedTerms.isEmpty() }
            }

            val filteredByTerm = remember(allCourseItems, selectedTerm, showUnscheduledOnly, statusFilter) {
                allCourseItems.filter { item ->
                    val termOk = when {
                        showUnscheduledOnly -> item.course.recommendedTerms.isEmpty()
                        selectedTerm != null -> selectedTerm in item.course.recommendedTerms
                        else -> true
                    }
                    termOk && item.matchesStatusFilter(statusFilter)
                }
            }

            val filteredAllCourses = remember(allCourseItems, selectedModule, courseQuery, statusFilter) {
                val q = courseQuery.trim().lowercase(Locale.ROOT)
                allCourseItems.filter { item ->
                    val modOk = selectedModule == null || item.course.moduleName == selectedModule
                    val queryOk = q.isBlank() ||
                        item.course.courseName.lowercase(Locale.ROOT).contains(q) ||
                        item.course.courseCode.orEmpty().lowercase(Locale.ROOT).contains(q) ||
                        item.course.moduleName.lowercase(Locale.ROOT).contains(q) ||
                        item.course.subModuleName.orEmpty().lowercase(Locale.ROOT).contains(q)
                    modOk && queryOk && item.matchesStatusFilter(statusFilter)
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "summary_header") {
                    CurriculumSummaryCard(
                        detail = detailData,
                        progress = progress,
                        onShowGraduationNotes = { showGraduationDialog = true },
                        onShowWarnings = { showWarningsDialog = true },
                    )
                }

                item(key = "view_mode_switcher") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CurriculumViewMode.entries.forEach { mode ->
                            val icon = when (mode) {
                                CurriculumViewMode.CREDIT_STRUCTURE -> Icons.Default.Star
                                CurriculumViewMode.BY_TERM -> Icons.Default.DateRange
                                CurriculumViewMode.ALL_COURSES -> Icons.AutoMirrored.Filled.List
                            }
                            FilterChip(
                                selected = viewMode == mode,
                                onClick = { viewMode = mode },
                                leadingIcon = {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }

                when (viewMode) {
                    CurriculumViewMode.CREDIT_STRUCTURE -> {
                        if (progress.moduleStats.isEmpty()) {
                            item(key = "no_modules") {
                                EmptyFilterCard("当前培养方案暂无学分结构说明")
                            }
                        } else {
                            itemsIndexed(
                                items = progress.moduleStats,
                                key = { idx, stat -> "mod_${idx}_${stat.requirement.moduleName}" },
                            ) { _, stat ->
                                ModuleStatCard(
                                    stat = stat,
                                    onClick = {
                                        selectedModule = stat.requirement.moduleName
                                        statusFilter = CourseStatusFilter.ALL
                                        courseQuery = ""
                                        viewMode = CurriculumViewMode.ALL_COURSES
                                    },
                                )
                            }
                        }
                    }

                    CurriculumViewMode.BY_TERM -> {
                        item(key = "term_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = selectedTerm == null && !showUnscheduledOnly,
                                        onClick = {
                                            selectedTerm = null
                                            showUnscheduledOnly = false
                                        },
                                        label = { Text("全部") },
                                    )
                                    availableTerms.forEach { term ->
                                        FilterChip(
                                            selected = selectedTerm == term && !showUnscheduledOnly,
                                            onClick = {
                                                selectedTerm = term
                                                showUnscheduledOnly = false
                                            },
                                            label = { Text("第${term}学期") },
                                        )
                                    }
                                    if (hasUnscheduled) {
                                        FilterChip(
                                            selected = showUnscheduledOnly,
                                            onClick = {
                                                selectedTerm = null
                                                showUnscheduledOnly = true
                                            },
                                            label = { Text("弹性/未指定") },
                                        )
                                    }
                                }
                                StatusFilterRow(
                                    selected = statusFilter,
                                    onSelect = { statusFilter = it },
                                )
                                Text(
                                    text = "共 ${filteredByTerm.size} 门课程",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (filteredByTerm.isEmpty()) {
                            item(key = "empty_term_courses") {
                                EmptyFilterCard("当前学期与筛选条件下暂无课程")
                            }
                        } else {
                            items(filteredByTerm, key = { "term_c_${it.index}" }) { item ->
                                CurriculumCourseCard(
                                    course = item.course,
                                    match = item.match,
                                    onClick = { selectedCoursePair = item },
                                )
                            }
                        }
                    }

                    CurriculumViewMode.ALL_COURSES -> {
                        item(key = "all_course_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = courseQuery,
                                    onValueChange = { courseQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    placeholder = { Text("搜索课程名称、代码或所属模块") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    trailingIcon = if (courseQuery.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { courseQuery = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = "清除搜索")
                                            }
                                        }
                                    } else null,
                                )
                                val activeModule = selectedModule
                                if (activeModule != null) {
                                    InputChip(
                                        selected = true,
                                        onClick = { selectedModule = null },
                                        label = { Text("模块：$activeModule") },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "清除模块筛选",
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                    )
                                }
                                StatusFilterRow(
                                    selected = statusFilter,
                                    onSelect = { statusFilter = it },
                                )
                                Text(
                                    text = "共 ${filteredAllCourses.size} 门课程",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (filteredAllCourses.isEmpty()) {
                            item(key = "empty_all_courses") {
                                EmptyFilterCard("没有匹配的课程，请调整关键词或筛选条件")
                            }
                        } else {
                            items(filteredAllCourses, key = { "all_c_${it.index}" }) { item ->
                                CurriculumCourseCard(
                                    course = item.course,
                                    match = item.match,
                                    onClick = { selectedCoursePair = item },
                                )
                            }
                        }
                    }
                }

                item(key = "disclaimer_footer") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        ),
                    ) {
                        Text(
                            text = "注：结构化培养方案数据经自动清洗生成，修读进度按课程代码与名称自动匹配教务缓存，仅供学习规划参考，最终以学校教务处官方文件为准。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
        }
    }

    selectedCoursePair?.let { pair ->
        CourseDetailDialog(
            course = pair.course,
            match = pair.match,
            onDismiss = { selectedCoursePair = null },
        )
    }

    if (showGraduationDialog && detailData != null) {
        TextListDialog(
            title = "毕业要求",
            items = detailData.meta.graduationNotes,
            onDismiss = { showGraduationDialog = false },
        )
    }

    if (showWarningsDialog && detailData != null) {
        TextListDialog(
            title = "数据提醒",
            items = detailData.warnings,
            onDismiss = { showWarningsDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurriculumSummaryCard(
    detail: CurriculumDetail,
    progress: CurriculumProgressSummary,
    onShowGraduationNotes: () -> Unit,
    onShowWarnings: () -> Unit,
) {
    val meta = detail.meta
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = meta.major,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                if (meta.edition.isNotBlank()) {
                    EditionPill(
                        text = meta.edition,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }

            val subtitle = listOfNotNull(
                meta.college.takeIf { it.isNotBlank() },
                meta.degree,
                meta.durationYears?.let { "${it}年" },
                meta.majorCode?.let { "代码 $it" },
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }

            val totalRequired = meta.totalRequiredCredits
            if (totalRequired != null) {
                Text(
                    text = "已修匹配 ${fmtCredits(progress.earnedCredits)} / ${fmtCredits(totalRequired)} 学分",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (totalRequired > 0.0) {
                    LinearProgressIndicator(
                        progress = { (progress.earnedCredits / totalRequired).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Text(
                    text = "已修匹配 ${fmtCredits(progress.earnedCredits)} 学分",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            val statsText = buildString {
                append("已修 ${progress.passedCount} 门")
                if (progress.inProgressCount > 0) {
                    append(" · 在修 ${progress.inProgressCount} 门（${fmtCredits(progress.inProgressCredits)} 学分）")
                }
                if (progress.failedCount > 0) {
                    append(" · 待重修 ${progress.failedCount} 门")
                }
            }
            Text(
                text = statsText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
            )

            if (!progress.hasGradeData) {
                Text(
                    text = "暂无教务成绩缓存，同步历史/学期成绩后将自动匹配已修课程",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }

            if (meta.graduationNotes.isNotEmpty() || detail.warnings.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (meta.graduationNotes.isNotEmpty()) {
                        AssistChip(
                            onClick = onShowGraduationNotes,
                            leadingIcon = {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("毕业要求") },
                        )
                    }
                    if (detail.warnings.isNotEmpty()) {
                        AssistChip(
                            onClick = onShowWarnings,
                            leadingIcon = {
                                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("数据提醒 (${detail.warnings.size})") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleStatCard(
    stat: ModuleProgressStat,
    onClick: () -> Unit,
) {
    val req = stat.requirement
    val reqCredits = req.requiredCredits
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = req.moduleName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (req.category.isNotBlank()) {
                            EditionPill(
                                text = req.category,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "查看模块课程",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val creditText = if (reqCredits != null) {
                buildString {
                    append("已修 ${fmtCredits(stat.earnedCredits)} / 需修 ${fmtCredits(reqCredits)} 学分")
                    if (stat.inProgressCredits > 0.0) {
                        append(" · 在修 ${fmtCredits(stat.inProgressCredits)} 学分")
                    }
                }
            } else {
                buildString {
                    append("共 ${stat.totalCourses} 门课")
                    if (stat.passedCount > 0 || stat.earnedCredits > 0.0) {
                        append(" · 已修 ${stat.passedCount} 门（${fmtCredits(stat.earnedCredits)} 学分）")
                    }
                }
            }
            Text(
                text = creditText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (reqCredits != null && reqCredits > 0.0) {
                LinearProgressIndicator(
                    progress = { (stat.earnedCredits / reqCredits).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (req.subModules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    req.subModules.forEach { sub ->
                        val line = buildString {
                            append("• ")
                            append(sub.subModuleName)
                            if (sub.requiredCredits != null) {
                                append("（需修 ${fmtCredits(sub.requiredCredits)} 学分）")
                            }
                            if (!sub.notes.isNullOrBlank()) {
                                append("：${sub.notes}")
                            }
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!req.notes.isNullOrBlank()) {
                Text(
                    text = req.notes,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusFilterRow(
    selected: CourseStatusFilter,
    onSelect: (CourseStatusFilter) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CourseStatusFilter.entries.forEach { filter ->
            val isSelected = selected == filter
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(filter) },
                leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                label = { Text(filter.label) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurriculumCourseCard(
    course: CurriculumCourse,
    match: CourseProgressMatch,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = course.courseName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                CourseStatusBadge(match)
            }

            if (course.category.isNotBlank() || course.isCore) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (course.category.isNotBlank()) {
                        CourseCategoryBadge(course.category)
                    }
                    if (course.isCore) {
                        EditionPill(
                            text = "核心课",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            val metaLine = listOfNotNull(
                course.courseCode,
                course.credits?.let { "${fmtCredits(it)} 学分" },
                course.recommendedTerms.takeIf { it.isNotEmpty() }?.let { terms ->
                    "第${terms.joinToString("/")}学期"
                },
                course.examType,
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val moduleLine = listOfNotNull(
                course.moduleName.takeIf { it.isNotBlank() },
                course.subModuleName,
            ).joinToString(" · ")
            if (moduleLine.isNotBlank()) {
                Text(
                    text = moduleLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!course.notes.isNullOrBlank()) {
                Text(
                    text = course.notes,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun CourseCategoryBadge(category: String) {
    val (bg, fg) = when {
        category.contains("任选") ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        category.contains("限选") || category.contains("选") ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        category.contains("实践") ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else ->
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    EditionPill(text = category, containerColor = bg, contentColor = fg)
}

@Composable
private fun CourseStatusBadge(match: CourseProgressMatch) {
    val (bg, fg, text) = when (match.status) {
        CurriculumCourseStatus.PASSED -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            match.scoreText?.let { "已修 · $it" } ?: "已修",
        )
        CurriculumCourseStatus.IN_PROGRESS -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "在修",
        )
        CurriculumCourseStatus.FAILED -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            match.scoreText?.let { "待重修 · $it" } ?: "待重修",
        )
        CurriculumCourseStatus.NOT_TAKEN -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "未修",
        )
    }
    EditionPill(text = text, containerColor = bg, contentColor = fg)
}

@Composable
private fun EditionPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun EmptyFilterCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

@Composable
private fun CourseDetailDialog(
    course: CurriculumCourse,
    match: CourseProgressMatch,
    onDismiss: () -> Unit,
) {
    val statusText = when (match.status) {
        CurriculumCourseStatus.PASSED -> "已修通过"
        CurriculumCourseStatus.IN_PROGRESS -> "本学期在修"
        CurriculumCourseStatus.FAILED -> "待重修"
        CurriculumCourseStatus.NOT_TAKEN -> "未修读"
    }
    val scoreTermText = listOfNotNull(match.scoreText, match.termText)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ")

    val rows = listOfNotNull(
        course.courseCode?.let { "课程代码" to it },
        course.moduleName.takeIf { it.isNotBlank() }?.let { "所属模块" to it },
        course.subModuleName?.let { "子模块" to it },
        course.category.takeIf { it.isNotBlank() }?.let { "课程类别" to it },
        course.credits?.let { "学分" to fmtCredits(it) },
        course.totalHours?.let { "总学时" to "$it 学时" },
        course.lectureHours?.let { "讲课学时" to "${fmtCredits(it)} 学时" },
        course.labOrPracticeHours?.let { "实验/实践学时" to "${fmtCredits(it)} 学时" },
        course.recommendedTerms.takeIf { it.isNotEmpty() }?.let { terms ->
            "建议学期" to terms.joinToString("、") { "第${it}学期" }
        },
        course.examType?.let { "考核方式" to it },
        "核心课程" to if (course.isCore) "是" else "否",
        course.notes?.let { "备注" to it },
        "当前修读状态" to statusText,
        scoreTermText?.let { "成绩/学期" to it },
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(course.courseName) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(rows, key = { idx, item -> "${idx}_${item.first}" }) { idx, (label, value) ->
                    if (idx > 0 && label == "当前修读状态") {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                    DetailInfoRow(label = label, value = value)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            modifier = Modifier.width(104.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun TextListDialog(
    title: String,
    items: List<String>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(items, key = { idx, _ -> idx }) { idx, line ->
                    Text(
                        text = "${idx + 1}. $line",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}
