package com.zccc.yu.jwc.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zccc.yu.jwc.data.EvaluationForm
import com.zccc.yu.jwc.data.EvaluationLessonItem
import com.zccc.yu.jwc.data.EvaluationTarget
import com.zccc.yu.jwc.parse.EvaluationParser
import com.zccc.yu.jwc.parse.EvaluationValidationResult
import java.util.Locale

private enum class EvalFilter { ALL, PENDING, COMPLETED }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EvaluationScreen(
    vm: AppViewModel,
    onClose: () -> Unit,
    onRequestLogin: () -> Unit,
) {
    val evaluations by vm.evaluations.collectAsState()
    val formState by vm.evaluationForm.collectAsState()
    val activeLesson by vm.activeEvaluationLesson.collectAsState()
    val activeTarget by vm.activeEvaluationTarget.collectAsState()
    val sessionExpired by vm.sessionExpired.collectAsState()
    val submitting by vm.evaluationSubmitting.collectAsState()
    val submitMsg by vm.evaluationSubmitMessage.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val semesterId by vm.semesterId.collectAsState()
    val ctx = LocalContext.current

    var filter by remember { mutableStateOf(EvalFilter.ALL) }

    LaunchedEffect(submitMsg) {
        submitMsg?.let { msg ->
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            vm.clearEvaluationSubmitMessage()
        }
    }

    LaunchedEffect(semesterId) {
        vm.awaitSemesterCache()
        if (semesterId != vm.semesterId.value) return@LaunchedEffect
        val state = vm.evaluations.value
        if (state.data == null && !state.loading && state.error == null && !sessionExpired) {
            vm.refreshEvaluations(semesterId)
        }
    }

    val currentTarget = activeTarget
    if (currentTarget != null) {
        BackHandler(enabled = !submitting) {
            vm.clearEvaluationForm()
        }
        EvaluationFormScreen(
            lesson = activeLesson,
            target = currentTarget,
            formState = formState,
            sessionExpired = sessionExpired,
            submitting = submitting,
            onBack = {
                if (!submitting) vm.clearEvaluationForm()
            },
            onRetry = { vm.openEvaluationForm(currentTarget, activeLesson) },
            onRequestLogin = onRequestLogin,
            onSubmit = { form, fields ->
                vm.submitEvaluation(form, fields) {}
            },
        )
        return
    }

    BackHandler { onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("量化评教") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    semesters?.semesters?.takeIf { it.isNotEmpty() }?.let { list ->
                        SemesterChip(list, semesterId) { newId ->
                            vm.selectSemester(newId)
                        }
                    }
                    IconButton(
                        onClick = { vm.refreshEvaluations(semesterId) },
                        enabled = !evaluations.loading,
                    ) {
                        Icon(Icons.Default.Refresh, "刷新评教列表")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (sessionExpired) {
                SessionExpiredActionBar(onRequestLogin = onRequestLogin)
            }
            if (evaluations.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (evaluations.error != null) {
                if (sessionExpired) {
                    SessionExpiredNoticeCard(
                        message = evaluations.error!!,
                        fromCache = evaluations.fromCache,
                        updatedAt = evaluations.updatedAt,
                        onRequestLogin = onRequestLogin,
                    )
                } else {
                    LoadNotice(evaluations) { vm.refreshEvaluations(semesterId) }
                }
            }

            val data = evaluations.data
            if (data == null) {
                if (!evaluations.loading) {
                    if (sessionExpired) {
                        SessionExpiredEmptyState(
                            title = "登录已过期",
                            subtitle = "请重新登录后加载本学期量化评教任务",
                            onRequestLogin = onRequestLogin,
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Default.Edit,
                            title = "暂未加载评教列表",
                            subtitle = "点击右上角刷新按钮从教务系统获取本学期量化评教任务",
                        )
                    }
                }
            } else if (data.items.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.Info,
                    title = "当前学期暂无评教任务",
                    subtitle = data.notice ?: "教务系统当前未开放本学期评教，或所有评教尚未发布",
                )
            } else {
                val filtered = remember(data.items, filter) {
                    when (filter) {
                        EvalFilter.ALL -> data.items
                        EvalFilter.PENDING -> data.items.filter { !it.completed }
                        EvalFilter.COMPLETED -> data.items.filter { it.completed }
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        EvaluationSummaryCard(
                            semesterLabel = data.semesterLabel ?: vm.currentSemester?.label ?: "当前学期",
                            completed = data.completedCount,
                            total = data.totalCount,
                            fromCache = evaluations.fromCache,
                            updatedAt = evaluations.updatedAt,
                        )
                    }
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = filter == EvalFilter.ALL,
                                onClick = { filter = EvalFilter.ALL },
                                label = { Text("全部 (${data.totalCount})") },
                            )
                            FilterChip(
                                selected = filter == EvalFilter.PENDING,
                                onClick = { filter = EvalFilter.PENDING },
                                label = { Text("待评教 (${data.pendingCount})") },
                            )
                            FilterChip(
                                selected = filter == EvalFilter.COMPLETED,
                                onClick = { filter = EvalFilter.COMPLETED },
                                label = { Text("已完成 (${data.completedCount})") },
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                            ) {
                                Text(
                                    text = if (filter == EvalFilter.PENDING) "太棒了，本学期所有课程均已完成评教！" else "当前筛选条件下没有课程",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { "${it.lessonNo}_${it.courseName}_${it.teachers}" },
                        ) { item ->
                            EvaluationLessonCard(
                                item = item,
                                onStartEvaluate = { target ->
                                    vm.openEvaluationForm(target, item)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionExpiredActionBar(onRequestLogin: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "登录已过期，重新登录后将自动返回当前评教页面",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRequestLogin) { Text("去登录") }
        }
    }
}

@Composable
private fun SessionExpiredNoticeCard(
    message: String,
    fromCache: Boolean,
    updatedAt: Long,
    onRequestLogin: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Warning,
                null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                if (fromCache && updatedAt > 0) {
                    Text(
                        "显示的是 ${formatTime(updatedAt)} 的缓存",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            TextButton(onClick = onRequestLogin) { Text("去登录") }
        }
    }
}

@Composable
private fun SessionExpiredEmptyState(
    title: String,
    subtitle: String,
    onRequestLogin: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.Warning,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onRequestLogin) {
            Text("立即重新登录")
        }
    }
}

@Composable
private fun EvaluationSummaryCard(
    semesterLabel: String,
    completed: Int,
    total: Int,
    fromCache: Boolean,
    updatedAt: Long,
) {
    val progress = if (total > 0) (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val pending = (total - completed).coerceAtLeast(0)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = semesterLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    Text(
                        text = "已完成 $completed / $total 门",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (pending == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        text = if (pending == 0) "全部完成" else "待评 $pending 门",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pending == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            if (updatedAt > 0L) {
                Text(
                    text = if (fromCache) "离线缓存 · 更新于 ${formatTime(updatedAt)}" else "已同步 · ${formatTime(updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EvaluationLessonCard(
    item: EvaluationLessonItem,
    onStartEvaluate: (EvaluationTarget) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.courseName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val meta = listOf(item.lessonNo, item.courseCategory, item.teachers)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                if (item.completed) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "已完成",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Text(
                            text = "待评教",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (item.questionnaireName.isNotBlank()) {
                Text(
                    text = "问卷：${item.questionnaireName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (item.targets.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item.targets.forEach { target ->
                        val btnLabel = if (item.targets.size > 1 && target.teacherName.isNotBlank()) {
                            "${target.teacherName} · 去评教"
                        } else {
                            "去评教"
                        }
                        FilledTonalButton(onClick = { onStartEvaluate(target) }) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(btnLabel)
                        }
                    }
                }
            } else if (!item.completed && item.statusText.isNotBlank()) {
                Text(
                    text = item.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EvaluationFormScreen(
    lesson: EvaluationLessonItem?,
    target: EvaluationTarget,
    formState: Load<EvaluationForm>,
    sessionExpired: Boolean,
    submitting: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRequestLogin: () -> Unit,
    onSubmit: (EvaluationForm, Map<String, String>) -> Unit,
) {
    val form = formState.data
    val selectedOptions = remember(form) { mutableStateMapOf<Int, Int>() }
    val textAnswers = remember(form) { mutableStateMapOf<Int, String>() }
    var missingIds by remember(form) { mutableStateOf<Set<Int>>(emptySet()) }
    var conflictErrors by remember(form) { mutableStateOf<List<String>>(emptyList()) }
    var pendingValidFields by remember { mutableStateOf<Map<String, String>?>(null) }

    fun applyQuickFill(optionIndex: Int, varyLastQuestion: Boolean) {
        val f = form ?: return
        val objs = f.objectiveQuestions
        objs.forEachIndexed { idx, q ->
            val qid = q.id ?: return@forEachIndexed
            val targetIdx = if (varyLastQuestion && idx == objs.lastIndex && q.options.size > 1) {
                (optionIndex + 1).coerceAtMost(q.options.lastIndex)
            } else {
                optionIndex.coerceIn(0, (q.options.size - 1).coerceAtLeast(0))
            }
            val opt = q.options.getOrNull(targetIdx) ?: q.options.firstOrNull()
            if (opt != null) {
                selectedOptions[qid] = opt.index
            }
        }
        missingIds = emptySet()
        conflictErrors = emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(lesson?.courseName?.ifBlank { "填写评教" } ?: "填写评教") },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !submitting) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (sessionExpired) {
                SessionExpiredActionBar(onRequestLogin = onRequestLogin)
            }
            if (formState.loading || submitting) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (formState.error != null && !sessionExpired) {
                LoadNotice(formState, onRetry = onRetry)
            }

            if (form == null) {
                if (formState.loading) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("正在加载评教问卷…", style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (sessionExpired) {
                    SessionExpiredEmptyState(
                        title = "登录已过期",
                        subtitle = "重新登录后将自动回到「${lesson?.courseName?.ifBlank { "当前课程" } ?: "当前课程"}」并加载评教问卷",
                        onRequestLogin = onRequestLogin,
                    )
                } else {
                    EmptyState(
                        icon = Icons.Default.Warning,
                        title = "未能加载评教问卷",
                        subtitle = formState.error ?: "请检查网络或重新登录后重试",
                    )
                }
                return@Column
            }

            val objQuestions = form.objectiveQuestions
            val answeredObj = objQuestions.count { q -> q.id != null && selectedOptions.containsKey(q.id) }
            val currentScore = EvaluationParser.calculateTotalScore(form, selectedOptions.toMap())

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = form.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            val taskLine = form.taskSummary.ifBlank {
                                listOfNotNull(lesson?.lessonNo, lesson?.courseName)
                                    .filter { it.isNotBlank() }.joinToString(" ")
                            }
                            if (taskLine.isNotBlank()) {
                                Text(
                                    text = "评教任务：$taskLine",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            val teacherLine = form.teacherName.ifBlank { target.teacherName }
                            if (teacherLine.isNotBlank()) {
                                Text(
                                    text = "被评教师：$teacherLine",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "已选 $answeredObj / ${objQuestions.size} 题",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = String.format(Locale.US, "当前得分：%.1f 分", currentScore),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }

                // Quick-fill card
                if (objQuestions.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "一键快捷填充（填充后仍可逐题微调）",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AssistChip(
                                        onClick = { applyQuickFill(optionIndex = 0, varyLastQuestion = false) },
                                        label = { Text("全部非常满意") },
                                    )
                                    AssistChip(
                                        onClick = { applyQuickFill(optionIndex = 0, varyLastQuestion = true) },
                                        label = { Text("高分微调（末题次优）") },
                                    )
                                    AssistChip(
                                        onClick = { applyQuickFill(optionIndex = 1, varyLastQuestion = false) },
                                        label = { Text("全部比较满意") },
                                    )
                                }
                            }
                        }
                    }
                }

                // Questions
                items(
                    items = form.questions,
                    key = { "${it.type}_${it.orderNo}_${it.id ?: 0}" },
                ) { q ->
                    if (q.isSubtitle) {
                        Text(
                            text = if (q.sectionNo.isNotBlank()) "${q.sectionNo}. ${q.name}" else q.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                        )
                    } else if (q.id != null) {
                        val isMissing = q.id in missingIds
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            border = BorderStroke(
                                width = if (isMissing) 1.5.dp else 1.dp,
                                color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        if (q.required) append("* ")
                                        append(q.displayNumber)
                                        append("  ")
                                        append(q.name)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isMissing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                )

                                if (q.objective) {
                                    val chosen = selectedOptions[q.id]
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        q.options.forEach { opt ->
                                            val selected = chosen == opt.index
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    selectedOptions[q.id] = opt.index
                                                    if (q.id in missingIds) missingIds = missingIds - q.id
                                                    conflictErrors = emptyList()
                                                },
                                                leadingIcon = if (selected) {
                                                    { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                                                } else null,
                                                label = { Text(opt.name) },
                                            )
                                        }
                                    }
                                } else {
                                    val currentText = textAnswers[q.id].orEmpty()
                                    OutlinedTextField(
                                        value = currentText,
                                        onValueChange = { v ->
                                            if (v.length <= q.maxLength) {
                                                textAnswers[q.id] = v
                                                if (q.id in missingIds && v.isNotBlank()) missingIds = missingIds - q.id
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 2,
                                        maxLines = 5,
                                        placeholder = { Text("请输入评价内容（${if (q.required) "必填" else "选填"}）") },
                                        supportingText = { Text("${currentText.length} / ${q.maxLength}") },
                                    )
                                }
                            }
                        }
                    }
                }

                // Validation errors
                if (missingIds.isNotEmpty() || conflictErrors.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (missingIds.isNotEmpty()) {
                                    Text(
                                        text = "还有 ${missingIds.size} 道必答题未填写（已用红框标出）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                conflictErrors.forEach { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                // Submit button
                item {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            when (
                                val res = EvaluationParser.validateAndBuildSubmission(
                                    form = form,
                                    selectedOptions = selectedOptions.toMap(),
                                    textAnswers = textAnswers.toMap(),
                                )
                            ) {
                                is EvaluationValidationResult.Invalid -> {
                                    missingIds = res.missingQuestionIds
                                    conflictErrors = res.conflictMessages
                                }
                                is EvaluationValidationResult.Valid -> {
                                    missingIds = emptySet()
                                    conflictErrors = emptyList()
                                    pendingValidFields = res.formFields
                                }
                            }
                        },
                        enabled = !submitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (submitting) "正在提交评教…" else "提交评教")
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    pendingValidFields?.let { fields ->
        val teacher = form?.teacherName?.ifBlank { target.teacherName } ?: target.teacherName
        val courseLabel = lesson?.courseName?.ifBlank { form?.taskSummary.orEmpty() } ?: form?.taskSummary.orEmpty()
        val score = form?.let { EvaluationParser.calculateTotalScore(it, selectedOptions.toMap()) } ?: 0.0
        AlertDialog(
            onDismissRequest = { if (!submitting) pendingValidFields = null },
            title = { Text("确认提交评教？") },
            text = {
                Text(
                    buildString {
                        appendLine("课程：$courseLabel")
                        if (teacher.isNotBlank()) appendLine("教师：$teacher")
                        appendLine(String.format(Locale.US, "综合评分：%.1f 分", score))
                        append("\n提交问卷后答题结果不能修改，确认要继续吗？")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val f = form ?: return@Button
                        pendingValidFields = null
                        onSubmit(f, fields)
                    },
                    enabled = !submitting,
                ) {
                    Text("确认提交")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingValidFields = null },
                    enabled = !submitting,
                ) {
                    Text("再检查一下")
                }
            },
        )
    }
}
