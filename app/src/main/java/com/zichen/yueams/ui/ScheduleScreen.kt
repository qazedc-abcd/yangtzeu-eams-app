package com.zichen.yueams.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.widget.Toast
import com.zichen.yueams.data.AdjustmentAction
import com.zichen.yueams.data.AdjustmentScope
import com.zichen.yueams.data.CourseAdjustment
import com.zichen.yueams.data.CourseAdjustmentEngine
import com.zichen.yueams.data.CourseBlock
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.DayOverride
import com.zichen.yueams.data.HolidayDay
import com.zichen.yueams.data.HolidayScheduler
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.ui.theme.courseColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import kotlin.math.floor
import kotlin.math.roundToInt

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val CELL_H = 116.dp
private val MORNING_H = 50.dp
private val UNIT_COL_W = 44.dp

private data class StudyDetail(val title: String, val dayName: String, val time: String, val location: String, val note: String)

private data class AdjustRequest(
    val week: Int,
    val block: CourseBlock,
    val initialTargetDay: Int,
    val initialTargetStartUnit: Int,
    val initialTargetEndUnit: Int,
    val fromDrag: Boolean,
)

private data class DragCourseState(
    val block: CourseBlock,
    val startX: Float,
    val startY: Float,
    val blockWPx: Float,
    val span: Int,
    val totalDx: Float,
    val totalDy: Float,
    val targetDay: Int,
    val targetStartUnit: Int,
    val bg: Color,
    val fg: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val state by vm.course.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val semesterId by vm.semesterId.collectAsState()
    val termStart by vm.termStart.collectAsState()
    val showWeekendPref by vm.showWeekend.collectAsState()
    val config by vm.scheduleConfig.collectAsState()
    val holidays by vm.holidays.collectAsState()
    val overrides by vm.dayOverrides.collectAsState()
    val adjustments by vm.courseAdjustments.collectAsState()
    val autoSkipHoliday by vm.autoSkipHoliday.collectAsState()
    val overrideMap = remember(overrides) { overrides.associateBy { it.date } }
    val data = state.data
    val adjMaxWeek = adjustments.maxOfOrNull { maxOf(it.fromWeek, it.targetWeek) } ?: 1
    val maxWeek = maxOf(data?.maxWeek ?: 20, adjMaxWeek).coerceIn(1, 30)
    var today by remember { mutableStateOf(LocalDate.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = LocalDate.now()
                if (now != today) today = now
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val current = vm.currentWeek(today)
    val pager = rememberPagerState(initialPage = ((current ?: 1) - 1).coerceIn(0, maxWeek - 1)) { maxWeek }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var weekPicker by remember { mutableStateOf(false) }
    var setWeekDialog by remember { mutableStateOf(false) }
    var lessonsDialog by remember { mutableStateOf(false) }
    var adjustmentsDialog by remember { mutableStateOf(false) }
    var pickCourseForManualAdjust by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Pair<Int, CourseBlock>?>(null) }
    var studyDetail by remember { mutableStateOf<StudyDetail?>(null) }
    var adjustRequest by remember { mutableStateOf<AdjustRequest?>(null) }
    var isDraggingCourse by remember { mutableStateOf(false) }

    LaunchedEffect(termStart, maxWeek, today) {
        vm.currentWeek(today)?.let { pager.scrollToPage((it - 1).coerceIn(0, maxWeek - 1)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { weekPicker = true }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("第 ${pager.currentPage + 1} 周" + if (current == pager.currentPage + 1) " · 本周" else "")
                            Text(
                                vm.currentSemester?.label ?: "离线课表",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                },
                actions = {
                    if (current != null && current - 1 != pager.currentPage && current in 1..maxWeek) {
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(current - 1) } }) { Text("回到本周") }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "课表设置") }
                    IconButton(onClick = { vm.refreshAllCache() }) { Icon(Icons.Default.Refresh, "刷新全部数据") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "更多") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("课表与作息设置") }, onClick = { menu = false; onOpenSettings() })
                            DropdownMenuItem(text = { Text("快捷设置当前周") }, onClick = { menu = false; setWeekDialog = true })
                            DropdownMenuItem(
                                text = {
                                    Text(if (adjustments.isEmpty()) "手动调课与规则管理" else "课程调课管理 (${adjustments.size})")
                                },
                                onClick = { menu = false; adjustmentsDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("显示周末") },
                                trailingIcon = { Checkbox(checked = showWeekendPref, onCheckedChange = null) },
                                onClick = { vm.setShowWeekend(!showWeekendPref) },
                            )
                            DropdownMenuItem(text = { Text("课程列表") }, onClick = { menu = false; lessonsDialog = true })
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                semesters?.semesters?.let { SemesterChip(it, semesterId) { id -> vm.selectSemester(id) } }
                Spacer(Modifier.weight(1f))
                if (state.updatedAt > 0) {
                    val stale = System.currentTimeMillis() - state.updatedAt > 14L * 24 * 3600 * 1000
                    Text(
                        text = if (stale) "缓存较旧 · ${formatTime(state.updatedAt)}" else "同步于 ${formatTime(state.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (termStart == null) {
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { setWeekDialog = true }) { Text("设置第 1 周") }
                }
            }
            if (current != null && (current < 1 || current > maxWeek)) {
                val hint = if (current < 1) {
                    "当前日期在设置的第 1 周之前，如已开学请校准当前周次"
                } else {
                    "当前日期已超出本学期第 1–$maxWeek 周范围（第 $current 周），请检查学期或周次设置"
                }
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            hint,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        TextButton(onClick = { setWeekDialog = true }) { Text("校准周次") }
                    }
                }
            }
            LoadNotice(state) { vm.refreshAllCache() }

            if (data == null && !config.morningStudy.enabled && !config.eveningStudy.enabled) {
                if (!state.loading) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.DateRange, null, tint = MaterialTheme.colorScheme.outline)
                            Text("还没有离线课表", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "先登录同步一次课表，以后随时可以离线查看（也可先点右上角设置作息与早晚自习）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(onClick = { vm.requestLogin() }) { Text("登录教务系统同步课表") }
                        }
                    }
                }
                return@Column
            }

            // Even without synced courses, allow previewing the grid + morning/evening study sessions.
            val effectiveData = data ?: CourseTableData(unitCount = 5, activities = emptyList(), lessons = null)
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !isDraggingCourse,
            ) { page ->
                val pageWeek = page + 1
                WeekGrid(
                    data = effectiveData,
                    config = config,
                    week = pageWeek,
                    today = today,
                    termStart = termStart,
                    showWeekend = showWeekendPref,
                    holidays = holidays,
                    overrides = overrideMap,
                    adjustments = adjustments,
                    autoSkipHoliday = autoSkipHoliday,
                    onDraggingChange = { isDraggingCourse = it },
                    onClickCourse = { detail = pageWeek to it },
                    onDropCourse = { block, dropWeek, targetDay, targetStartUnit ->
                        val span = (block.endUnit - block.startUnit).coerceAtLeast(0)
                        adjustRequest = AdjustRequest(
                            week = dropWeek,
                            block = block,
                            initialTargetDay = targetDay,
                            initialTargetStartUnit = targetStartUnit,
                            initialTargetEndUnit = targetStartUnit + span,
                            fromDrag = true,
                        )
                    },
                    onClickStudy = { studyDetail = it },
                )
            }
        }
    }

    if (weekPicker) {
        WeekGridDialog(title = "跳转到", maxWeek = maxWeek, highlight = current, onDismiss = { weekPicker = false }) {
            weekPicker = false; scope.launch { pager.animateScrollToPage(it - 1) }
        }
    }
    if (setWeekDialog) {
        WeekGridDialog(title = "本周是第几教学周？", maxWeek = maxWeek, highlight = current, onDismiss = { setWeekDialog = false }) {
            setWeekDialog = false; vm.setCurrentWeek(it)
        }
    }
    detail?.let { (w, b) ->
        CourseDetailDialog(
            b = b,
            config = config,
            onDismiss = { detail = null },
            onAdjust = {
                detail = null
                adjustRequest = AdjustRequest(
                    week = w,
                    block = b,
                    initialTargetDay = b.day,
                    initialTargetStartUnit = b.startUnit,
                    initialTargetEndUnit = b.endUnit,
                    fromDrag = false,
                )
            },
            onRevert = b.adjustmentId?.let { adjId ->
                {
                    vm.removeCourseAdjustment(adjId)
                    detail = null
                    Toast.makeText(ctx, "已恢复该课程原有安排", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    adjustRequest?.let { req ->
        val allBlocks = remember(data) { data?.blocks().orEmpty() }
        val maxUsedUnit = data?.activities?.flatMap { it.slots }?.maxOfOrNull { it.second } ?: 4
        val periodCount = (maxUsedUnit + 1).coerceAtLeast(5)
        CourseAdjustDialog(
            req = req,
            maxWeek = maxWeek,
            periodCount = periodCount,
            config = config,
            allBlocks = allBlocks,
            termStart = termStart,
            holidays = holidays,
            overrides = overrideMap,
            adjustments = adjustments,
            autoSkipHoliday = autoSkipHoliday,
            onDismiss = { adjustRequest = null },
            onConfirm = { newItems, replaceId, origRoom ->
                vm.applyCourseAdjustments(newItems, replaceAdjustmentId = replaceId, originalRoom = origRoom)
                adjustRequest = null
                val first = newItems.firstOrNull()
                val msg = when {
                    first == null -> "已保存调课"
                    first.action == AdjustmentAction.CANCEL -> "已标记停课/取消"
                    first.scope == AdjustmentScope.THIS_WEEK_ONLY && first.targetWeek != req.week ->
                        "已调至第 ${first.targetWeek} 周 ${CourseAdjustmentEngine.dayLabel(first.targetDay)}"
                    newItems.size > 1 -> "已保存两门课程互换"
                    else -> "已保存调课安排"
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            },
        )
    }
    if (adjustmentsDialog) {
        CourseAdjustmentsDialog(
            adjustments = adjustments,
            onAddManual = {
                adjustmentsDialog = false
                pickCourseForManualAdjust = true
            },
            onDelete = { vm.removeCourseAdjustment(it) },
            onClearAll = { vm.clearCourseAdjustments() },
            onDismiss = { adjustmentsDialog = false },
        )
    }
    if (pickCourseForManualAdjust) {
        val curPageWeek = pager.currentPage + 1
        val allBlocks = remember(data) { data?.blocks().orEmpty() }
        PickCourseForAdjustDialog(
            week = curPageWeek,
            allBlocks = allBlocks,
            adjustments = adjustments,
            onPick = { pickedBlock ->
                pickCourseForManualAdjust = false
                adjustRequest = AdjustRequest(
                    week = curPageWeek,
                    block = pickedBlock,
                    initialTargetDay = pickedBlock.day,
                    initialTargetStartUnit = pickedBlock.startUnit,
                    initialTargetEndUnit = pickedBlock.endUnit,
                    fromDrag = false,
                )
            },
            onDismiss = { pickCourseForManualAdjust = false },
        )
    }
    studyDetail?.let { s ->
        AlertDialog(
            onDismissRequest = { studyDetail = null },
            title = { Text(s.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("星期", s.dayName)
                    InfoRow("时间", s.time)
                    if (s.location.isNotBlank()) InfoRow("地点", s.location)
                    InfoRow("说明", s.note)
                }
            },
            confirmButton = {
                TextButton(onClick = { studyDetail = null; onOpenSettings() }) { Text("修改设置") }
            },
            dismissButton = {
                TextButton(onClick = { studyDetail = null }) { Text("关闭") }
            },
        )
    }
    if (lessonsDialog) LessonsDialog(data) { lessonsDialog = false }
}

@Composable
private fun WeekGrid(
    data: CourseTableData,
    config: ScheduleConfig,
    week: Int,
    today: LocalDate,
    termStart: Long?,
    showWeekend: Boolean,
    holidays: Map<String, HolidayDay>,
    overrides: Map<String, DayOverride>,
    adjustments: List<CourseAdjustment>,
    autoSkipHoliday: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onClickCourse: (CourseBlock) -> Unit,
    onDropCourse: (block: CourseBlock, week: Int, targetDay: Int, targetStartUnit: Int) -> Unit,
    onClickStudy: (StudyDetail) -> Unit,
) {
    val allBlocks = remember(data) { data.blocks() }
    val monday = termStart?.let { LocalDate.ofEpochDay(it).plusWeeks((week - 1).toLong()) }
    val resolvedDays = remember(allBlocks, week, monday, termStart, holidays, overrides, adjustments, autoSkipHoliday) {
        (0 until 7).map { d ->
            HolidayScheduler.resolveDay(
                date = monday?.plusDays(d.toLong()),
                week = week,
                dayIndex = d,
                termStartEpochDay = termStart,
                allBlocks = allBlocks,
                holidays = holidays,
                overrides = overrides,
                autoSkipStatutoryHoliday = autoSkipHoliday,
                adjustments = adjustments,
            )
        }
    }
    val hasWeekendCourse = (5..6).any { resolvedDays[it].blocks.isNotEmpty() || resolvedDays[it].badge != null }
    val hasWeekendStudy = (5..6).any { d ->
        val sd = resolvedDays[d].effectiveStudyDay
        sd != null && ((config.morningStudy.enabled && sd in config.morningStudy.days) ||
            (config.eveningStudy.enabled && sd in config.eveningStudy.days))
    }
    val days = if (showWeekend || hasWeekendCourse || hasWeekendStudy) 7 else 5
    val maxUsedUnit = maxOf(
        data.activities.flatMap { it.slots }.maxOfOrNull { it.second } ?: 4,
        resolvedDays.flatMap { it.blocks }.maxOfOrNull { it.endUnit } ?: 4,
    )
    val periodCount = (maxUsedUnit + 1).coerceAtLeast(5)
    val dark = isSystemInDarkTheme()
    val eveningRange = remember(config, periodCount) { config.eveningUnitRange(periodCount) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var dragState by remember { mutableStateOf<DragCourseState?>(null) }
    val latestOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val latestOnDropCourse by rememberUpdatedState(onDropCourse)

    DisposableEffect(Unit) {
        onDispose { latestOnDraggingChange(false) }
    }

    Column(Modifier.fillMaxSize()) {
        // Day header
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Box(Modifier.width(UNIT_COL_W), contentAlignment = Alignment.Center) {
                Text(monday?.let { "${it.monthValue}月" } ?: "", style = MaterialTheme.typography.labelSmall)
            }
            for (d in 0 until days) {
                val date = monday?.plusDays(d.toLong())
                val isToday = date == today
                val daySched = resolvedDays[d]
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        DAY_NAMES[d],
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    )
                    if (date != null) {
                        Text(
                            "${date.monthValue}/${date.dayOfMonth}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (daySched.badge != null) {
                        Text(
                            daySched.badge,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (daySched.badgeIsOff) Color(0xFF2E7D32) else Color(0xFFD84315),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        HorizontalDivider()

        Column(Modifier.fillMaxSize().verticalScroll(scrollState, enabled = dragState == null)) {
            // Optional Morning Study Row
            if (config.morningStudy.enabled) {
                Row(Modifier.fillMaxWidth().height(MORNING_H), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(UNIT_COL_W), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("早", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary)
                        Text(config.morningStudy.start, fontSize = 9.sp, lineHeight = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    for (d in 0 until days) {
                        Box(Modifier.weight(1f).height(MORNING_H).padding(1.5.dp)) {
                            val daySched = resolvedDays[d]
                            val studyDay = daySched.effectiveStudyDay
                            if (studyDay != null && studyDay in config.morningStudy.days) {
                                val loc = config.morningStudy.resolveLocation(studyDay, daySched.blocks)
                                StudyCell(
                                    title = "早自习",
                                    sub = if (loc.isNotBlank()) "@$loc"
                                    else "${config.morningStudy.start}-${config.morningStudy.end}",
                                    modifier = Modifier.fillMaxSize(),
                                    onClick = {
                                        onClickStudy(
                                            StudyDetail(
                                                "早自习",
                                                DAY_NAMES[d],
                                                "${config.morningStudy.start} - ${config.morningStudy.end}",
                                                loc,
                                                "支持早八有课时自动沿用早八教室，也可按星期单独设置",
                                            )
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            // Main timetable grid
            Row(Modifier.fillMaxWidth()) {
                // Left time axis (big periods 1..5+)
                Column(Modifier.width(UNIT_COL_W)) {
                    for (u in 0 until periodCount) {
                        val label = config.unitTimeLabel(u)
                        Column(
                            Modifier.height(CELL_H).fillMaxWidth().padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                label?.first.orEmpty(),
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "${u + 1}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                label?.second.orEmpty(),
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Unified day columns grid so dragged course cards can move cleanly across day boundaries
                BoxWithConstraints(Modifier.weight(1f).height(CELL_H * periodCount)) {
                    val colW = maxWidth / days
                    val colWPx = with(density) { colW.toPx() }
                    val cellHPx = with(density) { CELL_H.toPx() }

                    // Subtle slot grid lines shown while dragging
                    if (dragState != null) {
                        val gridLine = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        for (u in 1 until periodCount) {
                            Box(
                                Modifier
                                    .offset(x = 0.dp, y = CELL_H * u)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(gridLine)
                            )
                        }
                        for (d in 1 until days) {
                            Box(
                                Modifier
                                    .offset(x = colW * d, y = 0.dp)
                                    .width(1.dp)
                                    .height(CELL_H * periodCount)
                                    .background(gridLine)
                            )
                        }
                    }

                    // Evening study blocks
                    for (d in 0 until days) {
                        val daySched = resolvedDays[d]
                        val dayBlocks = daySched.blocks
                        val studyDay = daySched.effectiveStudyDay
                        val showEveningHere = studyDay != null &&
                            config.eveningStudy.enabled &&
                            studyDay in config.eveningStudy.days &&
                            !config.eveningConflictsWith(dayBlocks)
                        if (showEveningHere) {
                            val (eStart, eEnd) = eveningRange
                            val loc = config.eveningStudy.resolveLocation(studyDay!!, dayBlocks)
                            StudyCell(
                                title = "晚自习",
                                sub = if (loc.isNotBlank()) "@$loc\n${config.eveningStudy.start}-${config.eveningStudy.end}"
                                else "${config.eveningStudy.start}\n${config.eveningStudy.end}",
                                modifier = Modifier
                                    .offset(x = colW * d, y = CELL_H * eStart)
                                    .width(colW)
                                    .height(CELL_H * (eEnd - eStart + 1))
                                    .padding(1.5.dp),
                                onClick = {
                                    onClickStudy(
                                        StudyDetail(
                                            "晚自习",
                                            DAY_NAMES[d],
                                            "${config.eveningStudy.start} - ${config.eveningStudy.end}",
                                            loc,
                                            "默认使用固定教室，可按星期单独覆盖；与晚间课程冲突时自动以课程为主",
                                        )
                                    )
                                },
                            )
                        }
                    }

                    // Target drop zone highlight while dragging
                    dragState?.let { ds ->
                        val targetEnd = (ds.targetStartUnit + ds.span - 1).coerceAtMost(periodCount - 1)
                        val unitLabel = CourseAdjustmentEngine.unitRangeText(ds.targetStartUnit, targetEnd)
                        Box(
                            modifier = Modifier
                                .offset(x = colW * ds.targetDay, y = CELL_H * ds.targetStartUnit)
                                .width(colW)
                                .height(CELL_H * ds.span)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${DAY_NAMES[ds.targetDay]}\n$unitLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // Official & adjusted courses (long-press any card to drag & reschedule)
                    for (d in 0 until days) {
                        val dayBlocks = resolvedDays[d].blocks
                        for (b in dayBlocks) {
                            val overlap = dayBlocks.filter { it.startUnit <= b.endUnit && b.startUnit <= it.endUnit }
                                .sortedBy { it.activity.courseName }
                            val n = overlap.size
                            val i = overlap.indexOf(b)
                            val (bg, fg) = courseColor(b.activity.courseName, dark)
                            val span = (b.endUnit - b.startUnit + 1).coerceAtLeast(1)
                            val baseXPx = colWPx * d + colWPx / n * i
                            val baseYPx = cellHPx * b.startUnit
                            val blockWPx = colWPx / n
                            val isBeingDragged = dragState?.block === b

                            CourseCell(
                                block = b,
                                bg = bg,
                                fg = fg,
                                modifier = Modifier
                                    .offset(x = colW * d + colW / n * i, y = CELL_H * b.startUnit)
                                    .width(colW / n)
                                    .height(CELL_H * span)
                                    .padding(1.5.dp)
                                    .alpha(if (isBeingDragged) 0.22f else 1f)
                                    .pointerInput(b, week, days, periodCount, colWPx, cellHPx, span, baseXPx, baseYPx, blockWPx) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                latestOnDraggingChange(true)
                                                dragState = DragCourseState(
                                                    block = b,
                                                    startX = baseXPx,
                                                    startY = baseYPx,
                                                    blockWPx = blockWPx,
                                                    span = span,
                                                    totalDx = 0f,
                                                    totalDy = 0f,
                                                    targetDay = b.day.coerceIn(0, days - 1),
                                                    targetStartUnit = b.startUnit.coerceIn(0, (periodCount - span).coerceAtLeast(0)),
                                                    bg = bg,
                                                    fg = fg,
                                                )
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val s = dragState ?: return@detectDragGesturesAfterLongPress
                                                val newDx = s.totalDx + dragAmount.x
                                                val newDy = s.totalDy + dragAmount.y
                                                val centerX = s.startX + s.blockWPx * 0.5f + newDx
                                                val firstUnitCenterY = s.startY + cellHPx * 0.5f + newDy
                                                val newDay = floor(centerX / colWPx).toInt().coerceIn(0, days - 1)
                                                val maxStart = (periodCount - s.span).coerceAtLeast(0)
                                                val newStart = floor(firstUnitCenterY / cellHPx).toInt().coerceIn(0, maxStart)
                                                dragState = s.copy(
                                                    totalDx = newDx,
                                                    totalDy = newDy,
                                                    targetDay = newDay,
                                                    targetStartUnit = newStart,
                                                )
                                            },
                                            onDragEnd = {
                                                val s = dragState
                                                dragState = null
                                                latestOnDraggingChange(false)
                                                if (s != null && (s.targetDay != s.block.day || s.targetStartUnit != s.block.startUnit)) {
                                                    latestOnDropCourse(s.block, week, s.targetDay, s.targetStartUnit)
                                                }
                                            },
                                            onDragCancel = {
                                                dragState = null
                                                latestOnDraggingChange(false)
                                            },
                                        )
                                    },
                                onClick = { if (dragState == null) onClickCourse(b) },
                            )
                        }
                    }

                    // Floating dragged card rendered on top
                    dragState?.let { ds ->
                        CourseCell(
                            block = ds.block,
                            bg = ds.bg,
                            fg = ds.fg,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (ds.startX + ds.totalDx).roundToInt(),
                                        (ds.startY + ds.totalDy).roundToInt(),
                                    )
                                }
                                .width(colW)
                                .height(CELL_H * ds.span)
                                .padding(1.5.dp)
                                .graphicsLayer {
                                    scaleX = 1.04f
                                    scaleY = 1.04f
                                    shadowElevation = 14f
                                    alpha = 0.94f
                                },
                            onClick = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyCell(title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        onClick = onClick,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CourseCell(block: CourseBlock, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = bg, onClick = onClick) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.padding(horizontal = 5.dp, vertical = 6.dp)) {
                Text(
                    block.activity.courseName,
                    color = fg,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (block.activity.room.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "@" + block.activity.room,
                        color = fg.copy(alpha = 0.88f),
                        fontSize = 10.sp,
                        lineHeight = 12.5.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (block.isAdjusted) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = fg.copy(alpha = 0.16f),
                ) {
                    Text(
                        "调",
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        color = fg,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekGridDialog(title: String, maxWeek: Int, highlight: Int?, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (w in 1..maxWeek) {
                    FilterChip(selected = w == highlight, onClick = { onPick(w) }, label = {
                        Text("$w", Modifier.width(22.dp), textAlign = TextAlign.Center)
                    })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun CourseDetailDialog(
    b: CourseBlock,
    config: ScheduleConfig,
    onDismiss: () -> Unit,
    onAdjust: () -> Unit,
    onRevert: (() -> Unit)?,
) {
    val a = b.activity
    val startStr = config.periods.getOrNull(b.startUnit)?.start
    val endStr = config.periods.getOrNull(b.endUnit)?.end
    val clock = if (startStr != null && endStr != null) " ($startStr-$endStr)" else ""
    val unitRange = if (b.startUnit == b.endUnit) "第 ${b.startUnit + 1} 大节" else "第 ${b.startUnit + 1}-${b.endUnit + 1} 大节"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(a.courseName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("时间", "${DAY_NAMES.getOrElse(b.day) { "" }} $unitRange$clock")
                InfoRow("地点", a.room.ifBlank { "—" })
                InfoRow("教师", a.teachers.ifBlank { "—" })
                InfoRow("周次", a.weekText.ifBlank { "—" })
                if (a.lessonNo.isNotBlank()) InfoRow("课程序号", a.lessonNo)
                if (b.originalSummary != null) InfoRow("调课来源", b.originalSummary)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onRevert != null) {
                    TextButton(onClick = onRevert) { Text("恢复原课") }
                }
                TextButton(onClick = onAdjust) { Text("调课") }
                TextButton(onClick = onDismiss) { Text("好") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseAdjustDialog(
    req: AdjustRequest,
    maxWeek: Int,
    periodCount: Int,
    config: ScheduleConfig,
    allBlocks: List<CourseBlock>,
    termStart: Long?,
    holidays: Map<String, HolidayDay>,
    overrides: Map<String, DayOverride>,
    adjustments: List<CourseAdjustment>,
    autoSkipHoliday: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (items: List<CourseAdjustment>, replaceId: String?, originalRoom: String?) -> Unit,
) {
    val b = req.block
    val a = b.activity
    val span = (b.endUnit - b.startUnit).coerceAtLeast(0)
    var action by remember { mutableStateOf(AdjustmentAction.MOVE) }
    var scope by remember { mutableStateOf(AdjustmentScope.THIS_WEEK_ONLY) }
    var targetWeek by remember { mutableIntStateOf(req.week) }
    var targetDay by remember { mutableIntStateOf(req.initialTargetDay) }
    var targetStart by remember { mutableIntStateOf(req.initialTargetStartUnit) }
    var targetEnd by remember { mutableIntStateOf(req.initialTargetEndUnit.coerceIn(req.initialTargetStartUnit, periodCount - 1)) }
    var targetRoom by remember { mutableStateOf(a.room) }
    var swapOther by remember { mutableStateOf(false) }

    val effectiveTargetWeek = if (scope == AdjustmentScope.THIS_WEEK_ONLY) targetWeek else req.week
    val weekPickerMax = (maxWeek + 2).coerceAtMost(30)

    val conflicts = remember(effectiveTargetWeek, targetDay, targetStart, targetEnd, allBlocks, adjustments, holidays, overrides, termStart, autoSkipHoliday) {
        if (action == AdjustmentAction.CANCEL) {
            emptyList()
        } else {
            val monday = termStart?.let { LocalDate.ofEpochDay(it).plusWeeks((effectiveTargetWeek - 1).toLong()) }
            val dayBlocks = HolidayScheduler.resolveDay(
                date = monday?.plusDays(targetDay.toLong()),
                week = effectiveTargetWeek,
                dayIndex = targetDay,
                termStartEpochDay = termStart,
                allBlocks = allBlocks,
                holidays = holidays,
                overrides = overrides,
                autoSkipStatutoryHoliday = autoSkipHoliday,
                adjustments = adjustments,
            ).blocks
            dayBlocks.filter { other ->
                other.startUnit <= targetEnd && targetStart <= other.endUnit &&
                    !(other.day == b.day && other.startUnit == b.startUnit && other.endUnit == b.endUnit &&
                        other.activity.courseName == a.courseName && other.activity.lessonNo == a.lessonNo)
            }
        }
    }

    val swapCandidate = remember(conflicts, scope, effectiveTargetWeek, req.week) {
        if (conflicts.size == 1 && effectiveTargetWeek == req.week) {
            val c = conflicts.first()
            if (c.activity.courseName != a.courseName || c.activity.lessonNo != a.lessonNo) c else null
        } else {
            null
        }
    }

    LaunchedEffect(swapCandidate) {
        if (swapCandidate == null) swapOther = false
    }

    val noChange = action == AdjustmentAction.MOVE &&
        effectiveTargetWeek == req.week &&
        targetDay == b.day &&
        targetStart == b.startUnit &&
        targetEnd == b.endUnit &&
        targetRoom.trim() == a.room.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整课程：${a.courseName}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val srcDesc = "第${req.week}周 ${DAY_NAMES[b.day]} ${CourseAdjustmentEngine.unitRangeText(b.startUnit, b.endUnit)}"
                Text(
                    if (req.fromDrag) {
                        "已拖动至 ${DAY_NAMES[targetDay]} ${CourseAdjustmentEngine.unitRangeText(targetStart, targetEnd)}（原 $srcDesc）"
                    } else {
                        "当前位置：$srcDesc" + if (a.room.isNotBlank()) " @${a.room}" else ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = action == AdjustmentAction.MOVE,
                        onClick = { action = AdjustmentAction.MOVE },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("调时间/教室") }
                    SegmentedButton(
                        selected = action == AdjustmentAction.CANCEL,
                        onClick = { action = AdjustmentAction.CANCEL },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("停课 / 取消") }
                }

                Text("生效范围", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScopeOptionCard(
                        selected = scope == AdjustmentScope.THIS_WEEK_ONLY,
                        title = "只换第 ${req.week} 周这一节",
                        subtitle = if (action == AdjustmentAction.MOVE) "仅调整本周该节课（可跨周），其他周次不变" else "仅本周停课一次，后续周次照常上课",
                        onClick = { scope = AdjustmentScope.THIS_WEEK_ONLY },
                    )
                    ScopeOptionCard(
                        selected = scope == AdjustmentScope.THIS_AND_FUTURE_WEEKS,
                        title = "从第 ${req.week} 周起，以后都这样换",
                        subtitle = "第 ${req.week} 周及之后所有周次的该节课同步生效（更早周次不变）",
                        onClick = { scope = AdjustmentScope.THIS_AND_FUTURE_WEEKS },
                    )
                }

                if (action == AdjustmentAction.MOVE) {
                    if (scope == AdjustmentScope.THIS_WEEK_ONLY) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("目标周次", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = { if (targetWeek > 1) targetWeek-- },
                                enabled = targetWeek > 1,
                            ) { Text("-") }
                            Text(
                                "第 $targetWeek 周",
                                Modifier.padding(horizontal = 12.dp),
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedButton(
                                onClick = { if (targetWeek < weekPickerMax) targetWeek++ },
                                enabled = targetWeek < weekPickerMax,
                            ) { Text("+") }
                        }
                    }

                    Text("目标星期", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DAY_NAMES.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = targetDay == idx,
                                onClick = { targetDay = idx },
                                label = { Text(label) },
                            )
                        }
                    }

                    Text("目标节次（开始 / 结束）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (u in 0 until periodCount) {
                            val selected = u in targetStart..targetEnd
                            val timeHint = config.periods.getOrNull(u)?.start?.let { " $it" }.orEmpty()
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    targetStart = u
                                    targetEnd = (u + span).coerceAtMost(periodCount - 1)
                                },
                                label = { Text("第${u + 1}节$timeHint") },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("连堂结束：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        for (e in targetStart until periodCount) {
                            FilterChip(
                                selected = targetEnd == e,
                                onClick = { targetEnd = e },
                                label = { Text("至第${e + 1}节") },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = targetRoom,
                        onValueChange = { targetRoom = it },
                        label = { Text("上课教室（可保留原教室或修改）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (conflicts.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "目标时段已有课程：${conflicts.joinToString("、") { it.activity.courseName }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (swapCandidate != null) {
                                    Row(
                                        Modifier.fillMaxWidth().clickable { swapOther = !swapOther },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = swapOther, onCheckedChange = { swapOther = it })
                                        Text(
                                            "同时将《${swapCandidate.activity.courseName}》互换至原时段（${DAY_NAMES[b.day]} ${CourseAdjustmentEngine.unitRangeText(b.startUnit, b.endUnit)}）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                } else {
                                    Text(
                                        "保存后将与目标时段现有课程并列显示",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !noChange,
                onClick = {
                    val nowTs = System.currentTimeMillis()
                    val cleanRoom = targetRoom.trim()
                    val mainAdj = CourseAdjustment(
                        id = UUID.randomUUID().toString(),
                        courseName = a.courseName,
                        lessonNo = a.lessonNo,
                        teachers = a.teachers,
                        fromWeek = req.week,
                        sourceDay = b.day,
                        sourceStartUnit = b.startUnit,
                        sourceEndUnit = b.endUnit,
                        scope = scope,
                        action = action,
                        targetWeek = if (scope == AdjustmentScope.THIS_WEEK_ONLY) targetWeek else req.week,
                        targetDay = if (action == AdjustmentAction.MOVE) targetDay else b.day,
                        targetStartUnit = if (action == AdjustmentAction.MOVE) targetStart else b.startUnit,
                        targetEndUnit = if (action == AdjustmentAction.MOVE) targetEnd else b.endUnit,
                        targetRoom = if (action == AdjustmentAction.MOVE) cleanRoom else "",
                        createdAt = nowTs,
                    )
                    val items = if (action == AdjustmentAction.MOVE && swapOther && swapCandidate != null) {
                        val otherAdj = CourseAdjustment(
                            id = UUID.randomUUID().toString(),
                            courseName = swapCandidate.activity.courseName,
                            lessonNo = swapCandidate.activity.lessonNo,
                            teachers = swapCandidate.activity.teachers,
                            fromWeek = req.week,
                            sourceDay = swapCandidate.day,
                            sourceStartUnit = swapCandidate.startUnit,
                            sourceEndUnit = swapCandidate.endUnit,
                            scope = scope,
                            action = AdjustmentAction.MOVE,
                            targetWeek = req.week,
                            targetDay = b.day,
                            targetStartUnit = b.startUnit,
                            targetEndUnit = b.endUnit,
                            targetRoom = swapCandidate.activity.room,
                            createdAt = nowTs + 1,
                        )
                        listOf(mainAdj, otherAdj)
                    } else {
                        listOf(mainAdj)
                    }
                    val replaceId = if (items.size == 1 && b.adjustmentId != null) b.adjustmentId else null
                    val origAdj = replaceId?.let { id -> adjustments.firstOrNull { it.id == id } }
                    val origRoom = if (origAdj != null) {
                        allBlocks.firstOrNull {
                            it.day == origAdj.sourceDay &&
                                it.startUnit == origAdj.sourceStartUnit &&
                                it.endUnit == origAdj.sourceEndUnit &&
                                it.activity.courseName == origAdj.courseName &&
                                (origAdj.lessonNo.isBlank() || it.activity.lessonNo == origAdj.lessonNo)
                        }?.activity?.room ?: a.room
                    } else {
                        a.room
                    }
                    onConfirm(items, replaceId, origRoom)
                },
            ) { Text(if (noChange) "未更改" else "保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ScopeOptionCard(selected: Boolean, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CourseAdjustmentsDialog(
    adjustments: List<CourseAdjustment>,
    onAddManual: () -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("课程调课管理 (${adjustments.size})") },
        text = {
            if (adjustments.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "当前没有手动调课记录。你可以：",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "1. 在课表网格中长按任意课程方块并拖动到目标格，松手后选择“仅换这一周”或“以后都这样换”。\n" +
                            "2. 点击下方“选择课程手动调课”或点开任意课程详情 → 点“调课”。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(adjustments, key = { it.id }) { adj ->
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(adj.courseName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        CourseAdjustmentEngine.describe(adj),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDelete(adj.id) }) {
                                    Icon(Icons.Default.Delete, "恢复原课", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (adjustments.isNotEmpty()) {
                    TextButton(onClick = onClearAll) { Text("清空全部", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onAddManual) { Text("手动调一门课") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}

@Composable
private fun PickCourseForAdjustDialog(
    week: Int,
    allBlocks: List<CourseBlock>,
    adjustments: List<CourseAdjustment>,
    onPick: (CourseBlock) -> Unit,
    onDismiss: () -> Unit,
) {
    val weekBlocks = remember(allBlocks, week, adjustments) {
        CourseAdjustmentEngine.resolveBlocksForWeek(allBlocks, week, adjustments)
            .sortedWith(compareBy({ it.day }, { it.startUnit }, { it.activity.courseName }))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择第 $week 周要调整的课程") },
        text = {
            if (weekBlocks.isEmpty()) {
                Text("第 $week 周暂无排课，可先切换教学周再手动调课。", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(weekBlocks) { b ->
                        Card(
                            Modifier.fillMaxWidth().clickable { onPick(b) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    b.activity.courseName + if (b.isAdjusted) "（已调）" else "",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                val room = if (b.activity.room.isNotBlank()) " · @${b.activity.room}" else ""
                                Text(
                                    "${DAY_NAMES[b.day]} ${CourseAdjustmentEngine.unitRangeText(b.startUnit, b.endUnit)}$room",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun InfoRow(label: String, value: String) {
    Row {
        Text(label, Modifier.width(72.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LessonsDialog(data: CourseTableData?, onDismiss: () -> Unit) {
    val t = data?.lessons
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("课程列表") },
        text = {
            if (t == null || t.rows.isEmpty()) {
                Text("没有课程列表数据")
            } else {
                val name = t.col("课程名称"); val credit = t.col("学分"); val teacher = t.col("教师")
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(t.rows) { r ->
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(t.cell(r, name), fontWeight = FontWeight.SemiBold)
                                val sub = listOfNotNull(
                                    t.cell(r, credit).takeIf { it.isNotBlank() }?.let { "$it 学分" },
                                    t.cell(r, teacher).takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
