package com.zccc.yu.jwc.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zccc.yu.jwc.R
import com.zccc.yu.jwc.data.AdjustmentAction
import com.zccc.yu.jwc.data.AdjustmentScope
import com.zccc.yu.jwc.data.CourseAdjustment
import com.zccc.yu.jwc.data.CourseAdjustmentEngine
import com.zccc.yu.jwc.data.CourseBlock
import com.zccc.yu.jwc.data.CourseTableData
import com.zccc.yu.jwc.data.CustomCourse
import com.zccc.yu.jwc.data.DayOverride
import com.zccc.yu.jwc.data.HolidayDay
import com.zccc.yu.jwc.data.HolidayScheduler
import com.zccc.yu.jwc.data.ScheduleConfig
import com.zccc.yu.jwc.data.booleanArrayToWeekSet
import com.zccc.yu.jwc.data.classAtOrAfter
import com.zccc.yu.jwc.data.compressWeeks
import com.zccc.yu.jwc.data.weeksToBooleanArray
import com.zccc.yu.jwc.ui.theme.courseColor
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val MORNING_H = 50.dp
private val UNIT_COL_W = 39.dp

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
    val cardH: Dp,
    val span: Int,
    val totalDx: Float,
    val totalDy: Float,
    val targetDay: Int,
    val targetStartUnit: Int,
    val bg: Color,
    val fg: Color,
)

private sealed interface CustomCourseEditorState {
    data class Create(
        val initialDay: Int,
        val initialStartUnit: Int,
        val initialEndUnit: Int,
        val initialWeeks: Set<Int>,
    ) : CustomCourseEditorState

    data class Edit(
        val course: CustomCourse,
    ) : CustomCourseEditorState
}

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
    val customCourses by vm.customCourses.collectAsState()
    val autoSkipHoliday by vm.autoSkipHoliday.collectAsState()
    val overrideMap = remember(overrides) { overrides.associateBy { it.date } }
    val data = state.data
    val adjustedMax = remember(adjustments, customCourses) {
        CourseAdjustmentEngine.maxAdjustedWeek(adjustments, customCourses)
    }
    val effectiveData = data ?: if (customCourses.isNotEmpty()) CourseTableData(config.week.maxOf { it.size }, emptyList(), null) else null
    val maxWeek = maxOf(effectiveData?.maxWeek ?: 20, adjustedMax, 1).coerceIn(1, 30)
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = LocalDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    val today = now.toLocalDate()
    val showNext by vm.showNextClass.collectAsState()
    val expired by vm.sessionExpired.collectAsState()
    var syncDetails by remember { mutableStateOf(false) }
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
    var customCourseEditor by remember { mutableStateOf<CustomCourseEditorState?>(null) }
    var isDraggingCourse by remember { mutableStateOf(false) }

    fun openNewCustomCourse(day: Int = 0, unit: Int = 0) {
        val curWeek = (pager.currentPage + 1).coerceIn(1, maxWeek)
        customCourseEditor = CustomCourseEditorState.Create(
            initialDay = day.coerceIn(0, 6),
            initialStartUnit = unit.coerceAtLeast(0),
            initialEndUnit = unit.coerceAtLeast(0),
            initialWeeks = setOf(curWeek),
        )
    }

    // A restored pager should not jump back to today after visiting settings or another tab.
    val anchor = "$semesterId:$termStart:$today"
    var lastAnchor by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(anchor, maxWeek, state.loading) {
        if (!state.loading && lastAnchor != anchor) {
            pager.scrollToPage(((current ?: 1) - 1).coerceIn(0, maxWeek - 1))
            lastAnchor = anchor
        }
    }
    if (syncDetails) SyncDetails(vm) { syncDetails = false }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 345.dp && LocalDensity.current.fontScale <= 1.15f
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp)).clickable { weekPicker = true }
                                .heightIn(min = 48.dp).padding(start = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("第 ${pager.currentPage + 1} 周", fontSize = if (wide) 20.sp else 17.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1)
                            Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                        }
                        if (wide) {
                            for (step in listOf(-1, 1)) {
                                val target = pager.currentPage + step
                                IconButton(
                                    onClick = { scope.launch { pager.animateScrollToPage(target) } },
                                    enabled = target in 0 until maxWeek,
                                    modifier = Modifier.width(38.dp),
                                ) {
                                    Icon(painterResource(if (step < 0) R.drawable.ic_compact_left else R.drawable.ic_compact_right),
                                        if (step < 0) "上一周" else "下一周", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    SyncAllButton(vm)
                    IconButton(onClick = { openNewCustomCourse() }, modifier = Modifier.width(40.dp)) {
                        Icon(Icons.Default.Add, "添加课程", Modifier.size(22.dp))
                    }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.width(40.dp)) {
                            Icon(painterResource(R.drawable.ic_compact_more), "更多", Modifier.size(21.dp))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (state.updatedAt == 0L) "同步记录" else "同步记录 · ${formatTime(state.updatedAt)}") },
                                onClick = { menu = false; syncDetails = true },
                            )
                            DropdownMenuItem(
                                text = { Text("下节课提示") },
                                trailingIcon = { Checkbox(checked = showNext, onCheckedChange = null) },
                                onClick = { vm.setShowNextClass(!showNext) },
                            )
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
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (state.loading && state.data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            val stale = state.updatedAt > 0 && System.currentTimeMillis() - state.updatedAt > 14L * 24 * 3600 * 1000
            if (termStart == null && effectiveData != null) {
                TextButton(onClick = { setWeekDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("校准当前周次，显示日期和下节课")
                }
            } else if (stale && state.error == null) {
                Text("课表已超过 14 天未更新 · ${formatTime(state.updatedAt)}",
                    Modifier.padding(horizontal = 12.dp).clickable { syncDetails = true },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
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
            if (!expired || state.data == null) LoadNotice(state) { if (expired) vm.requestLogin() else vm.refreshAllCache() }

            if (effectiveData == null && !config.morningStudy.enabled && !config.eveningStudy.enabled) {
                if (!state.loading) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.DateRange, null, tint = MaterialTheme.colorScheme.outline)
                            Text("还没有离线课表", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "先登录同步一次课表，以后随时可以离线查看（也可直接添加自定义课程或设置作息）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(onClick = { vm.requestLogin() }) { Text("登录教务系统同步课表") }
                            OutlinedButton(onClick = { openNewCustomCourse() }) { Text("直接添加自定义课程") }
                        }
                    }
                }
                return@Column
            }

            // Even without synced courses, allow previewing the grid + morning/evening study sessions.
            val gridData = effectiveData ?: CourseTableData(unitCount = config.week.maxOf { it.size }, activities = emptyList(), lessons = null)
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !isDraggingCourse,
            ) { page ->
                val pageWeek = page + 1
                WeekGrid(
                    data = gridData,
                    customCourses = customCourses,
                    config = config,
                    week = pageWeek,
                    today = today,
                    minute = now.hour * 60 + now.minute,
                    showNext = showNext,
                    termStart = termStart,
                    showWeekend = showWeekendPref,
                    holidays = holidays,
                    overrides = overrideMap,
                    adjustments = adjustments,
                    autoSkipHoliday = autoSkipHoliday,
                    onDraggingChange = { isDraggingCourse = it },
                    onClickCourse = { detail = pageWeek to it },
                    onClickEmptySlot = { day, unit ->
                        customCourseEditor = CustomCourseEditorState.Create(
                            initialDay = day,
                            initialStartUnit = unit,
                            initialEndUnit = unit,
                            initialWeeks = setOf(pageWeek),
                        )
                    },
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
        WeekGridDialog(title = "学期与周次", maxWeek = maxWeek, highlight = pager.currentPage + 1,
            onDismiss = { weekPicker = false },
            header = {
                semesters?.semesters?.let { list ->
                    SemesterChip(list, semesterId) { id ->
                        weekPicker = false
                        vm.selectSemester(id)
                    }
                }
                Row {
                    if (current != null && current in 1..maxWeek) {
                        TextButton(onClick = {
                            weekPicker = false
                            scope.launch { pager.animateScrollToPage(current - 1) }
                        }) { Text("回到本周 · $current") }
                    }
                    TextButton(onClick = { weekPicker = false; setWeekDialog = true }) { Text("校准周次") }
                }
            },
        ) {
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
            onEditCustom = if (b.isCustomCourse) {
                {
                    val found = customCourses.firstOrNull { it.id == b.customCourseId }
                    detail = null
                    if (found != null) {
                        customCourseEditor = CustomCourseEditorState.Edit(found)
                    } else {
                        Toast.makeText(ctx, "未找到该自定义课程记录", Toast.LENGTH_SHORT).show()
                    }
                }
            } else null,
            onDeleteCustom = b.customCourseId?.takeIf { b.isCustomCourse }?.let { cid ->
                {
                    vm.deleteCustomCourse(cid)
                    detail = null
                    Toast.makeText(ctx, "已删除自定义课程", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    customCourseEditor?.let { editor ->
        val maxUsedUnit = maxOf(
            data?.activities?.flatMap { it.slots }?.maxOfOrNull { it.second } ?: 4,
            customCourses.maxOfOrNull { it.endUnit } ?: 4,
        )
        val periodCount = maxOf(maxUsedUnit + 1, config.week.maxOf { it.size })
        CustomCourseDialog(
            editor = editor,
            maxWeek = maxWeek,
            currentViewWeek = (pager.currentPage + 1).coerceIn(1, maxWeek),
            periodCount = periodCount,
            config = config,
            onDismiss = { customCourseEditor = null },
            onConfirm = { savedList ->
                vm.saveCustomCourses(savedList)
                customCourseEditor = null
                val msg = if (editor is CustomCourseEditorState.Edit) "已更新自定义课程" else "已添加自定义课程"
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            },
        )
    }
    adjustRequest?.let { req ->
        val allBlocks = remember(data, customCourses) {
            data?.blocks().orEmpty() + customCourses.map { it.toCourseBlock() }
        }
        val maxUsedUnit = maxOf(
            data?.activities?.flatMap { it.slots }?.maxOfOrNull { it.second } ?: 4,
            customCourses.maxOfOrNull { it.endUnit } ?: 4,
        )
        val periodCount = maxOf(maxUsedUnit + 1, config.week.maxOf { it.size })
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
                    first.scope == AdjustmentScope.CUSTOM_WEEKS -> "已保存自定义周次/时间调整"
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
        val allBlocks = remember(data, customCourses) {
            data?.blocks().orEmpty() + customCourses.map { it.toCourseBlock() }
        }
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

private fun computeBlockBoundsDp(
    b: CourseBlock,
    config: ScheduleConfig,
    cellH: Dp,
): Pair<Dp, Dp> {
    val fallbackTop = cellH * b.startUnit
    val fallbackH = cellH * (b.endUnit - b.startUnit + 1).coerceAtLeast(1)
    if (!b.hasCustomTime) return fallbackTop to fallbackH
    val sm = b.customStartTime?.let { ScheduleConfig.parseMinutes(it) } ?: return fallbackTop to fallbackH
    val em = b.customEndTime?.let { ScheduleConfig.parseMinutes(it) } ?: return fallbackTop to fallbackH
    if (em <= sm) return fallbackTop to fallbackH

    val periodRanges = config.periodsFor(b.day).map { p ->
        val ps = ScheduleConfig.parseMinutes(p.start) ?: return fallbackTop to fallbackH
        val pe = ScheduleConfig.parseMinutes(p.end) ?: return fallbackTop to fallbackH
        ps to pe
    }
    val periodCount = periodRanges.size
    if (periodCount == 0) return fallbackTop to fallbackH

    fun pos(m: Int): Float {
        val firstStart = periodRanges.first().first
        val lastEnd = periodRanges.last().second
        if (m <= firstStart) return 0f
        if (m >= lastEnd) return periodCount.toFloat()
        for (u in 0 until periodCount) {
            val (ps, pe) = periodRanges[u]
            if (m in ps..pe) {
                return (u + (m - ps).toFloat() / (pe - ps).coerceAtLeast(1).toFloat())
                    .coerceIn(0f, periodCount.toFloat())
            }
            if (u + 1 < periodCount && m in (pe + 1) until periodRanges[u + 1].first) {
                return (u + 1).toFloat()
            }
        }
        return periodCount.toFloat()
    }

    val rawTop = cellH * pos(sm)
    val rawBottom = cellH * pos(em)
    val minCardH = 48.dp
    val totalH = cellH * periodCount
    return if (rawBottom - rawTop < minCardH) {
        val mid = (rawTop + rawBottom) / 2
        val top = (mid - minCardH / 2).coerceIn(0.dp, (totalH - minCardH).coerceAtLeast(0.dp))
        top to minCardH
    } else {
        val top = rawTop.coerceIn(0.dp, (totalH - minCardH).coerceAtLeast(0.dp))
        val h = (rawBottom - top).coerceIn(minCardH, (totalH - top).coerceAtLeast(minCardH))
        top to h
    }
}

@Composable
private fun WeekGrid(
    data: CourseTableData,
    customCourses: List<CustomCourse>,
    config: ScheduleConfig,
    week: Int,
    today: LocalDate,
    minute: Int,
    showNext: Boolean,
    termStart: Long?,
    showWeekend: Boolean,
    holidays: Map<String, HolidayDay>,
    overrides: Map<String, DayOverride>,
    adjustments: List<CourseAdjustment>,
    autoSkipHoliday: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onClickCourse: (CourseBlock) -> Unit,
    onClickEmptySlot: (day: Int, unit: Int) -> Unit,
    onDropCourse: (block: CourseBlock, week: Int, targetDay: Int, targetStartUnit: Int) -> Unit,
    onClickStudy: (StudyDetail) -> Unit,
) {
    val allBlocks = remember(data, customCourses) {
        data.blocks() + customCourses.map { it.toCourseBlock() }
    }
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
        customCourses.maxOfOrNull { it.endUnit } ?: 4,
        resolvedDays.flatMap { it.blocks }.maxOfOrNull { it.endUnit } ?: 4,
    )
    val periodCount = maxOf(maxUsedUnit + 1, config.week.maxOf { it.size })
    val colors = remember(allBlocks) {
        allBlocks.map { it.activity.courseName }.distinct().withIndex().associate { it.value to it.index }
    }
    // A shared time label is only accurate if all visible days agree.
    val sharedPeriods = remember(config, days, periodCount) {
        List(periodCount) { u ->
            (0 until days).map { config.periodsFor(it).getOrNull(u) }.distinct().singleOrNull()
        }
    }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var dragState by remember { mutableStateOf<DragCourseState?>(null) }
    val latestOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val latestOnDropCourse by rememberUpdatedState(onDropCourse)

    DisposableEffect(Unit) {
        onDispose { latestOnDraggingChange(false) }
    }

    Column(Modifier.fillMaxSize().padding(start = 3.dp, end = 6.dp, bottom = 5.dp)) {
        val todayIndex = monday?.let { (today.toEpochDay() - it.toEpochDay()).toInt() }
        if (showNext && todayIndex != null && todayIndex in resolvedDays.indices) {
            config.classAtOrAfter(resolvedDays[todayIndex].blocks, minute)?.let { preview ->
                val activity = preview.block.activity
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 2.dp)
                        .clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onClickCourse(preview.block) }.heightIn(min = 40.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val accent = MaterialTheme.colorScheme.onPrimaryContainer
                    Icon(painterResource(R.drawable.ic_compact_clock), null, Modifier.size(16.dp), tint = accent)
                    Text(if (preview.inProgress) "上课中" else "下节", fontSize = 12.sp, color = accent)
                    Text(preview.start, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(activity.courseName, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (activity.room.isNotBlank()) {
                        Text(activity.room, Modifier.widthIn(max = 90.dp), maxLines = 1,
                            fontSize = 12.sp, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(painterResource(R.drawable.ic_compact_right), null, Modifier.size(15.dp), tint = accent)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(UNIT_COL_W), contentAlignment = Alignment.Center) {
                Text(monday?.let { "${it.monthValue}月" } ?: "", style = MaterialTheme.typography.labelSmall)
            }
            for (d in 0 until days) {
                val date = monday?.plusDays(d.toLong())
                val isToday = date == today
                val daySched = resolvedDays[d]
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(DAY_NAMES[d], style = MaterialTheme.typography.labelMedium,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium)
                    if (date != null) {
                        val newMonth = date.dayOfMonth == 1 && d > 0
                        Text(
                            if (newMonth) "${date.monthValue}/1" else date.dayOfMonth.toString(),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .widthIn(min = 26.dp).padding(horizontal = 2.dp, vertical = 1.dp),
                            color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center, fontSize = if (newMonth) 12.sp else 15.sp,
                            lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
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
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val morning = if (config.morningStudy.enabled) MORNING_H + 1.dp else 0.dp
            val minimum = 62.dp * density.fontScale.coerceAtLeast(1f)
            val cellHeight = with(density) {
                // Use whole pixels so rows, hit targets and drag offsets stay aligned.
                ((maxHeight - morning).roundToPx() / periodCount).toDp().coerceAtLeast(minimum)
            }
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
                    // Left time axis
                    Column(Modifier.width(UNIT_COL_W)) {
                        for (u in 0 until periodCount) {
                            val label = sharedPeriods[u]
                            Column(
                                Modifier.height(cellHeight).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("${u + 1}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (label != null) {
                                    Text(label.start + "\n" + label.end, fontSize = 10.sp, lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }

                    // Unified day columns grid so dragged course cards can move cleanly across day boundaries
                    BoxWithConstraints(Modifier.weight(1f).height(cellHeight * periodCount)) {
                        val colW = maxWidth / days
                        val colWPx = with(density) { colW.toPx() }
                        val cellHPx = with(density) { cellHeight.toPx() }

                        // Clickable empty slots at lowest layer
                        for (d in 0 until days) {
                            for ((u, period) in config.periodsFor(d).withIndex()) {
                                Box(
                                    Modifier
                                        .offset(x = colW * d, y = cellHeight * u)
                                        .width(colW)
                                        .height(cellHeight)
                                        .padding(1.5.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .clickable(enabled = dragState == null) { onClickEmptySlot(d, u) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (sharedPeriods[u] == null) {
                                        Text("${period.start}\n${period.end}", fontSize = 10.sp, lineHeight = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                    }
                                }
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
                                val (eStart, eEnd) = config.eveningUnitRange(d)
                                val loc = config.eveningStudy.resolveLocation(studyDay!!, dayBlocks)
                                StudyCell(
                                    title = "晚自习",
                                    sub = if (loc.isNotBlank()) "@$loc\n${config.eveningStudy.start}-${config.eveningStudy.end}"
                                    else "${config.eveningStudy.start}\n${config.eveningStudy.end}",
                                    modifier = Modifier
                                        .offset(x = colW * d, y = cellHeight * eStart)
                                        .width(colW)
                                        .height(cellHeight * (eEnd - eStart + 1))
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
                                    .offset(x = colW * ds.targetDay, y = cellHeight * ds.targetStartUnit)
                                    .width(colW)
                                    .height(cellHeight * ds.span)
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

                        // Official, custom & adjusted courses (long-press any card to drag & reschedule)
                        for (d in 0 until days) {
                            val dayBlocks = resolvedDays[d].blocks
                            val bounds = dayBlocks.map { computeBlockBoundsDp(it, config, cellHeight) }
                            for (idx in dayBlocks.indices) {
                                val b = dayBlocks[idx]
                                val (yTop, cardH) = bounds[idx]
                                val overlapIndices = dayBlocks.indices.filter { j ->
                                    val (otherTop, otherH) = bounds[j]
                                    otherTop < yTop + cardH - 2.dp && yTop < otherTop + otherH - 2.dp
                                }.sortedWith(compareBy({ bounds[it].first }, { dayBlocks[it].activity.courseName }, { it }))
                                val n = overlapIndices.size.coerceAtLeast(1)
                                val i = overlapIndices.indexOf(idx).coerceAtLeast(0)
                                val (bg, fg) = courseColor(colors[b.activity.courseName] ?: 0)
                                val span = (b.endUnit - b.startUnit + 1).coerceAtLeast(1)
                                val baseXPx = colWPx * d + colWPx / n * i
                                val baseYPx = with(density) { yTop.toPx() }
                                val blockWPx = colWPx / n
                                val isBeingDragged = dragState?.block === b

                                CourseCell(
                                    block = b,
                                    clock = if (b.hasCustomTime || (b.startUnit..b.endUnit).any { sharedPeriods.getOrNull(it) == null })
                                        config.resolveBlockClock(b) else null,
                                    bg = bg,
                                    fg = fg,
                                    modifier = Modifier
                                        .offset(x = colW * d + colW / n * i, y = yTop)
                                        .width(colW / n)
                                        .height(cardH)
                                        .padding(1.5.dp)
                                        .alpha(if (isBeingDragged) 0.22f else 1f)
                                        .pointerInput(b, week, days, config, periodCount, colWPx, cellHPx, span, baseXPx, baseYPx, blockWPx, cardH) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    latestOnDraggingChange(true)
                                                    dragState = DragCourseState(
                                                        block = b,
                                                        startX = baseXPx,
                                                        startY = baseYPx,
                                                        blockWPx = blockWPx,
                                                        cardH = cardH,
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
                                                    val maxStart = (config.periodsFor(newDay).size - s.span).coerceAtLeast(0)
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
                                    .height(ds.cardH)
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
private fun CourseCell(
    block: CourseBlock, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit,
    clock: Pair<String, String>? = null,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = bg, onClick = onClick) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val badge = when {
                block.isCustomCourse && block.isAdjusted -> "自·调"
                block.isCustomCourse -> "自"
                block.isAdjusted -> "调"
                else -> null
            }
            val scale = LocalDensity.current.fontScale
            val space = maxHeight / scale
            val wide = maxWidth / scale >= 56.dp
            val room = if (wide) block.activity.room else block.activity.room.replace("校区", "")
            val teacher = block.activity.teachers
            val showTeacher = teacher.isNotBlank() && wide && space >= 106.dp
            val showClock = clock != null && space >= 48.dp
            val splitClock = maxWidth / scale < 60.dp
            val roomLines = if (space >= 87.dp) 2 else 1
            val reserved = (if (badge != null) 14 else 0) + (if (!showClock) 0 else if (splitClock) 24 else 13) +
                (if (room.isNotBlank()) roomLines * 13 + 2 else 0) + (if (showTeacher) 15 else 0)
            val lines = ((space.value - reserved - 4) / 15).toInt().coerceIn(1, 4)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (showClock) {
                    val separator = if (splitClock) "\n" else "–"
                    Text(clock.first + separator + clock.second, color = fg, fontSize = 9.sp,
                        textAlign = TextAlign.Center, lineHeight = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(block.activity.courseName, color = fg, fontSize = if (wide) 13.sp else 11.sp,
                    style = MaterialTheme.typography.labelMedium.copy(lineBreak = LineBreak.Heading, letterSpacing = 0.sp),
                    fontWeight = FontWeight.SemiBold, lineHeight = 15.sp,
                    textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis)
                if (room.isNotBlank()) {
                    Text(room, color = fg, fontSize = if (wide) 11.sp else 10.sp, lineHeight = 13.sp,
                        letterSpacing = 0.sp, textAlign = TextAlign.Center, maxLines = roomLines,
                        overflow = if (roomLines == 1) TextOverflow.StartEllipsis else TextOverflow.Ellipsis)
                }
                if (showTeacher) {
                    Text(teacher, color = fg.copy(alpha = .86f), fontSize = 10.sp, lineHeight = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (badge != null) {
                    Text(badge, Modifier.background(fg.copy(alpha = .12f), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
                        color = fg, fontSize = 9.sp, lineHeight = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekGridDialog(
    title: String, maxWeek: Int, highlight: Int?, onDismiss: () -> Unit,
    header: @Composable () -> Unit = {}, onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                header()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (w in 1..maxWeek) {
                        FilterChip(selected = w == highlight, onClick = { onPick(w) }, label = {
                            Text("$w", Modifier.width(22.dp), textAlign = TextAlign.Center)
                        })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseDetailDialog(
    b: CourseBlock,
    config: ScheduleConfig,
    onDismiss: () -> Unit,
    onAdjust: () -> Unit,
    onRevert: (() -> Unit)?,
    onEditCustom: (() -> Unit)?,
    onDeleteCustom: (() -> Unit)?,
) {
    val a = b.activity
    val dayStr = DAY_NAMES.getOrElse(b.day) { "" }
    val timeText = if (b.hasCustomTime) {
        "$dayStr 自定义时间 ${b.customStartTime}-${b.customEndTime}"
    } else {
        val clock = config.resolveBlockClock(b)?.let { (start, end) -> " ($start-$end)" }.orEmpty()
        val unitRange = if (b.startUnit == b.endUnit) "第 ${b.startUnit + 1} 大节" else "第 ${b.startUnit + 1}-${b.endUnit + 1} 大节"
        "$dayStr $unitRange$clock"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(a.courseName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("时间", timeText)
                InfoRow("地点", a.room.ifBlank { "—" })
                InfoRow("教师", a.teachers.ifBlank { "—" })
                InfoRow("周次", a.weekText.ifBlank { "—" })
                if (b.isCustomCourse) {
                    InfoRow("类型", "自定义课程 / 日程")
                } else if (a.lessonNo.isNotBlank()) {
                    InfoRow("课程序号", a.lessonNo)
                }
                if (b.originalSummary != null) InfoRow("调课来源", b.originalSummary)
            }
        },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (b.isCustomCourse) {
                    if (onDeleteCustom != null) {
                        TextButton(onClick = onDeleteCustom) {
                            Text("删除", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (onRevert != null) {
                        TextButton(onClick = onRevert) { Text("恢复") }
                    }
                    TextButton(onClick = onAdjust) { Text("临时调课") }
                    if (onEditCustom != null) {
                        TextButton(onClick = onEditCustom) { Text("编辑") }
                    }
                    TextButton(onClick = onDismiss) { Text("好") }
                } else {
                    if (onRevert != null) {
                        TextButton(onClick = onRevert) { Text("恢复原课") }
                    }
                    TextButton(onClick = onAdjust) { Text("编辑/调课") }
                    TextButton(onClick = onDismiss) { Text("好") }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekRangeSelector(
    selectedWeeks: Set<Int>,
    onWeeksChange: (Set<Int>) -> Unit,
    maxWeek: Int,
    currentViewWeek: Int,
) {
    val clampedViewWeek = currentViewWeek.coerceIn(1, 30)
    var rangeStart by remember { mutableIntStateOf((selectedWeeks.minOrNull() ?: clampedViewWeek).coerceIn(1, 30)) }
    var rangeEnd by remember { mutableIntStateOf((selectedWeeks.maxOrNull() ?: rangeStart).coerceIn(rangeStart, 30)) }
    var expanded30 by remember { mutableStateOf((selectedWeeks.maxOrNull() ?: 0) > 20 || maxWeek > 20) }
    val displayMaxWeek = if (expanded30) 30 else maxOf(maxWeek, selectedWeeks.maxOrNull() ?: 0, 20).coerceAtMost(30)
    val summary = compressWeeks(weeksToBooleanArray(selectedWeeks)).ifBlank { "未选择" }
    val fullEnd = maxWeek.coerceAtMost(20).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "已选周次：$summary",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("起始", style = MaterialTheme.typography.labelMedium)
            OutlinedButton(
                onClick = {
                    if (rangeStart > 1) {
                        rangeStart--
                        if (rangeEnd > 20) expanded30 = true
                        onWeeksChange((rangeStart..rangeEnd).toSet())
                    }
                },
                enabled = rangeStart > 1,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) { Text("-") }
            Text("$rangeStart", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = {
                    if (rangeStart < 30) {
                        rangeStart++
                        if (rangeEnd < rangeStart) rangeEnd = rangeStart
                        if (rangeEnd > 20) expanded30 = true
                        onWeeksChange((rangeStart..rangeEnd).toSet())
                    }
                },
                enabled = rangeStart < 30,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) { Text("+") }
            Text("~ 结束", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp))
            OutlinedButton(
                onClick = {
                    if (rangeEnd > 1) {
                        rangeEnd--
                        if (rangeStart > rangeEnd) rangeStart = rangeEnd
                        if (rangeEnd > 20) expanded30 = true
                        onWeeksChange((rangeStart..rangeEnd).toSet())
                    }
                },
                enabled = rangeEnd > 1,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) { Text("-") }
            Text("$rangeEnd", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = {
                    if (rangeEnd < 30) {
                        rangeEnd++
                        if (rangeEnd > 20) expanded30 = true
                        onWeeksChange((rangeStart..rangeEnd).toSet())
                    }
                },
                enabled = rangeEnd < 30,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp),
            ) { Text("+") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AssistChip(
                onClick = {
                    rangeStart = 1
                    rangeEnd = fullEnd
                    onWeeksChange((1..fullEnd).toSet())
                },
                label = { Text("全周(1-$fullEnd)") },
            )
            AssistChip(
                onClick = {
                    if (rangeEnd > 20) expanded30 = true
                    onWeeksChange((rangeStart..rangeEnd).filter { it % 2 == 1 }.toSet())
                },
                label = { Text("单周") },
            )
            AssistChip(
                onClick = {
                    if (rangeEnd > 20) expanded30 = true
                    onWeeksChange((rangeStart..rangeEnd).filter { it % 2 == 0 }.toSet())
                },
                label = { Text("双周") },
            )
            AssistChip(
                onClick = {
                    rangeStart = clampedViewWeek
                    rangeEnd = clampedViewWeek
                    if (clampedViewWeek > 20) expanded30 = true
                    onWeeksChange(setOf(clampedViewWeek))
                },
                label = { Text("仅第${clampedViewWeek}周") },
            )
            AssistChip(
                onClick = { onWeeksChange(emptySet()) },
                label = { Text("清空") },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (w in 1..displayMaxWeek) {
                FilterChip(
                    selected = w in selectedWeeks,
                    onClick = {
                        onWeeksChange(if (w in selectedWeeks) selectedWeeks - w else selectedWeeks + w)
                    },
                    label = { Text("$w", textAlign = TextAlign.Center) },
                )
            }
            if (displayMaxWeek < 30) {
                AssistChip(
                    onClick = { expanded30 = true },
                    label = { Text("+ 更多周") },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTimePickerDialog(
    title: String,
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val initMins = ScheduleConfig.parseMinutes(initialTime) ?: (8 * 60)
    val state = rememberTimePickerState(
        initialHour = initMins / 60,
        initialMinute = initMins % 60,
        is24Hour = true,
    )
    var useKeyboardInput by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (useKeyboardInput) {
                    TimeInput(state = state)
                } else {
                    TimePicker(state = state)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                    Text(if (useKeyboardInput) "表盘选择" else "键盘输入")
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm("%02d:%02d".format(state.hour, state.minute))
                },
            ) { Text("确定") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CustomTimeInputs(
    useCustomTime: Boolean,
    onUseCustomTimeChange: (Boolean) -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    endTime: String,
    onEndTimeChange: (String) -> Unit,
    config: ScheduleConfig,
    days: Set<Int>,
    selectedStartUnit: Int,
    selectedEndUnit: Int,
    onUnitRangeChange: (Int, Int) -> Unit,
) {
    var pickStartClock by remember { mutableStateOf(false) }
    var pickEndClock by remember { mutableStateOf(false) }
    val span = (selectedEndUnit - selectedStartUnit).coerceAtLeast(0)
    val times = days.ifEmpty { setOf(0) }.map(config::periodsFor)
    val periodCount = times.minOf { it.size }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !useCustomTime,
                onClick = { onUseCustomTimeChange(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("按课表节次") }
            SegmentedButton(
                selected = useCustomTime,
                onClick = {
                    if (!useCustomTime && selectedEndUnit < periodCount) {
                        onStartTimeChange(times.first()[selectedStartUnit].start)
                        onEndTimeChange(times.first()[selectedEndUnit].end)
                    }
                    onUseCustomTimeChange(true)
                },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("自定义时间") }
        }

        if (!useCustomTime) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (u in 0 until periodCount) {
                    val selected = u in selectedStartUnit..selectedEndUnit
                    val timeHint = times.map { it[u].start }.distinct().singleOrNull()?.let { " $it" }.orEmpty()
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val nextEnd = (u + span).coerceAtMost(periodCount - 1)
                            onUnitRangeChange(u, nextEnd)
                        },
                        label = { Text("第${u + 1}节$timeHint") },
                    )
                }
            }
            if (selectedEndUnit >= periodCount) {
                Text("所选星期没有该节次，请重新选择", color = MaterialTheme.colorScheme.error)
            } else {
                days.sorted().groupBy { day ->
                    val periods = config.periodsFor(day)
                    "${periods[selectedStartUnit].start}–${periods[selectedEndUnit].end}"
                }.forEach { (time, matchingDays) ->
                    Text(matchingDays.joinToString("、") { DAY_NAMES[it] } + "  $time", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "连堂结束：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (e in selectedStartUnit until periodCount) {
                    FilterChip(
                        selected = selectedEndUnit == e,
                        onClick = { onUnitRangeChange(selectedStartUnit, e) },
                        label = { Text("至第${e + 1}节") },
                    )
                }
            }
        } else {
            val normStart = ScheduleConfig.normalizeTime(startTime)
            val normEnd = ScheduleConfig.normalizeTime(endTime)
            val sMin = normStart?.let { ScheduleConfig.parseMinutes(it) }
            val eMin = normEnd?.let { ScheduleConfig.parseMinutes(it) }
            val timeValid = normStart != null && normEnd != null && sMin != null && eMin != null && sMin < eMin

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { pickStartClock = true },
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "开始时间",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            normStart ?: startTime.ifBlank { "08:00" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (timeValid) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.error,
                    ),
                    onClick = { pickEndClock = true },
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "结束时间",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            normEnd ?: endTime.ifBlank { "09:35" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (timeValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            if (!timeValid) {
                Text(
                    "结束时间须晚于开始时间",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (pickStartClock) {
        MaterialTimePickerDialog(
            title = "选择开始时间",
            initialTime = startTime,
            onDismiss = { pickStartClock = false },
            onConfirm = { picked ->
                onStartTimeChange(picked)
                val newStartMin = ScheduleConfig.parseMinutes(picked)
                val curEndMin = ScheduleConfig.parseMinutes(endTime)
                if (newStartMin != null && (curEndMin == null || curEndMin <= newStartMin)) {
                    val bumped = (newStartMin + 60).coerceAtMost(23 * 60 + 59)
                    if (bumped > newStartMin) {
                        onEndTimeChange("%02d:%02d".format(bumped / 60, bumped % 60))
                    }
                }
                pickStartClock = false
            },
        )
    }
    if (pickEndClock) {
        MaterialTimePickerDialog(
            title = "选择结束时间",
            initialTime = endTime,
            onDismiss = { pickEndClock = false },
            onConfirm = { picked ->
                onEndTimeChange(picked)
                pickEndClock = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomCourseDialog(
    editor: CustomCourseEditorState,
    maxWeek: Int,
    currentViewWeek: Int,
    periodCount: Int,
    config: ScheduleConfig,
    onDismiss: () -> Unit,
    onConfirm: (List<CustomCourse>) -> Unit,
) {
    val editing = (editor as? CustomCourseEditorState.Edit)?.course
    val create = editor as? CustomCourseEditorState.Create
    val initStartUnit = (editing?.startUnit ?: create?.initialStartUnit ?: 0).coerceIn(0, periodCount - 1)
    val initEndUnit = (editing?.endUnit ?: create?.initialEndUnit ?: initStartUnit).coerceIn(initStartUnit, periodCount - 1)

    var courseName by remember { mutableStateOf(editing?.courseName ?: "") }
    var room by remember { mutableStateOf(editing?.room ?: "") }
    var teachers by remember { mutableStateOf(editing?.teachers ?: "") }
    var selectedDays by remember {
        mutableStateOf(
            if (editing != null) setOf(editing.day.coerceIn(0, 6))
            else setOf((create?.initialDay ?: 0).coerceIn(0, 6))
        )
    }
    var selectedDaySingle by remember { mutableIntStateOf((editing?.day ?: 0).coerceIn(0, 6)) }
    val targetDays = if (editing == null) selectedDays else setOf(selectedDaySingle)
    val initialPeriods = config.periodsFor(editing?.day ?: create?.initialDay ?: 0)
    var useCustomTime by remember { mutableStateOf(editing?.hasCustomTime == true) }
    var startTime by remember {
        mutableStateOf(
            editing?.customStartTime?.takeIf { it.isNotBlank() }
                ?: initialPeriods.getOrNull(initStartUnit)?.start
                ?: "08:00"
        )
    }
    var endTime by remember {
        mutableStateOf(
            editing?.customEndTime?.takeIf { it.isNotBlank() }
                ?: initialPeriods.getOrNull(initEndUnit)?.end
                ?: "09:35"
        )
    }
    var startUnit by remember { mutableIntStateOf(initStartUnit) }
    var endUnit by remember { mutableIntStateOf(initEndUnit) }
    var selectedWeeks by remember {
        mutableStateOf(
            editing?.weeks ?: create?.initialWeeks ?: setOf(currentViewWeek.coerceIn(1, 30))
        )
    }

    val normStart = ScheduleConfig.normalizeTime(startTime)
    val normEnd = ScheduleConfig.normalizeTime(endTime)
    val sMin = normStart?.let { ScheduleConfig.parseMinutes(it) }
    val eMin = normEnd?.let { ScheduleConfig.parseMinutes(it) }
    val timeValid = !useCustomTime || (normStart != null && normEnd != null && sMin != null && eMin != null && sMin < eMin)
    val dayValid = if (editing != null) selectedDaySingle in 0..6 else selectedDays.isNotEmpty()
    val canSave = courseName.trim().isNotBlank() && selectedWeeks.isNotEmpty() && dayValid && timeValid &&
        (useCustomTime || targetDays.all { endUnit in config.periodsFor(it).indices })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) "添加自定义课程 / 日程" else "编辑自定义课程") },
        text = {
            Column(
                Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it },
                    label = { Text("课程 / 事项名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("上课地点 / 教室（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = teachers,
                    onValueChange = { teachers = it },
                    label = { Text("教师 / 备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    if (editing == null) "星期（可多选）" else "星期",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DAY_NAMES.forEachIndexed { idx, label ->
                        val isSel = if (editing != null) selectedDaySingle == idx else idx in selectedDays
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                if (editing != null) {
                                    selectedDaySingle = idx
                                } else {
                                    selectedDays = if (idx in selectedDays) selectedDays - idx else selectedDays + idx
                                }
                            },
                            label = { Text(label) },
                        )
                    }
                }
                if (!dayValid) {
                    Text("请至少选择一天", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }

                Text("时间设置", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                CustomTimeInputs(
                    useCustomTime = useCustomTime,
                    onUseCustomTimeChange = { useCustomTime = it },
                    startTime = startTime,
                    onStartTimeChange = { startTime = it },
                    endTime = endTime,
                    onEndTimeChange = { endTime = it },
                    days = targetDays,
                    config = config,
                    selectedStartUnit = startUnit,
                    selectedEndUnit = endUnit,
                    onUnitRangeChange = { s, e ->
                        startUnit = s
                        endUnit = e
                    },
                )

                Text("周数范围", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                WeekRangeSelector(
                    selectedWeeks = selectedWeeks,
                    onWeeksChange = { selectedWeeks = it },
                    maxWeek = maxWeek,
                    currentViewWeek = currentViewWeek,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val cleanName = courseName.trim()
                    val cleanRoom = room.trim()
                    val cleanTeachers = teachers.trim()
                    fun rangeFor(day: Int) = if (useCustomTime) {
                        CourseAdjustmentEngine.inferUnitRangeFromClock(normStart!!, normEnd!!, config, day)
                    } else {
                        startUnit to endUnit
                    }
                    val customStart = if (useCustomTime) normStart!! else ""
                    val customEnd = if (useCustomTime) normEnd!! else ""
                    if (editing != null) {
                        val (finalStartUnit, finalEndUnit) = rangeFor(selectedDaySingle)
                        onConfirm(
                            listOf(
                                editing.copy(
                                    courseName = cleanName,
                                    room = cleanRoom,
                                    teachers = cleanTeachers,
                                    weeks = selectedWeeks,
                                    day = selectedDaySingle,
                                    startUnit = finalStartUnit,
                                    endUnit = finalEndUnit,
                                    customStartTime = customStart,
                                    customEndTime = customEnd,
                                )
                            )
                        )
                    } else {
                        val now = System.currentTimeMillis()
                        val list = selectedDays.sorted().mapIndexed { index, d ->
                            val (finalStartUnit, finalEndUnit) = rangeFor(d)
                            CustomCourse(
                                id = UUID.randomUUID().toString(),
                                courseName = cleanName,
                                room = cleanRoom,
                                teachers = cleanTeachers,
                                weeks = selectedWeeks,
                                day = d,
                                startUnit = finalStartUnit,
                                endUnit = finalEndUnit,
                                customStartTime = customStart,
                                customEndTime = customEnd,
                                createdAt = now + index,
                            )
                        }
                        onConfirm(list)
                    }
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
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
    val origAdj = remember(b.adjustmentId, adjustments) {
        b.adjustmentId?.let { id -> adjustments.firstOrNull { it.id == id } }
    }
    val origWeeks = remember(a.weeks) { booleanArrayToWeekSet(a.weeks) }
    var action by remember { mutableStateOf(AdjustmentAction.MOVE) }
    var scope by remember {
        mutableStateOf(
            if (!req.fromDrag && origAdj?.scope == AdjustmentScope.CUSTOM_WEEKS) {
                AdjustmentScope.CUSTOM_WEEKS
            } else {
                AdjustmentScope.THIS_WEEK_ONLY
            }
        )
    }
    var targetWeek by remember { mutableIntStateOf(req.week) }
    var customWeeks by remember {
        mutableStateOf(
            if (!req.fromDrag && origAdj?.scope == AdjustmentScope.CUSTOM_WEEKS && origAdj.customWeeks.isNotEmpty()) {
                origAdj.customWeeks
            } else {
                origWeeks.ifEmpty { setOf(req.week) }
            }
        )
    }
    var targetDay by remember { mutableIntStateOf(req.initialTargetDay) }
    var targetStart by remember { mutableIntStateOf(req.initialTargetStartUnit) }
    var targetEnd by remember { mutableIntStateOf(req.initialTargetEndUnit.coerceIn(req.initialTargetStartUnit, periodCount - 1)) }
    var useCustomTime by remember {
        mutableStateOf(b.hasCustomTime && (!req.fromDrag || req.initialTargetStartUnit == b.startUnit))
    }
    var customStartInput by remember {
        mutableStateOf(
            b.customStartTime?.takeIf { it.isNotBlank() }
                ?: config.periodsFor(targetDay).getOrNull(targetStart)?.start
                ?: "08:00"
        )
    }
    var customEndInput by remember {
        mutableStateOf(
            b.customEndTime?.takeIf { it.isNotBlank() }
                ?: config.periodsFor(targetDay).getOrNull(targetEnd)?.end
                ?: "09:35"
        )
    }
    var targetRoom by remember { mutableStateOf(a.room) }
    var targetCourseName by remember { mutableStateOf(a.courseName) }
    var targetTeachers by remember { mutableStateOf(a.teachers) }
    var swapOther by remember { mutableStateOf(false) }

    val effectiveTargetWeek = if (scope == AdjustmentScope.THIS_WEEK_ONLY) targetWeek else req.week
    val weekPickerMax = (maxWeek + 2).coerceAtMost(30)

    val normStart = ScheduleConfig.normalizeTime(customStartInput)
    val normEnd = ScheduleConfig.normalizeTime(customEndInput)
    val sMin = normStart?.let { ScheduleConfig.parseMinutes(it) }
    val eMin = normEnd?.let { ScheduleConfig.parseMinutes(it) }
    val customTimeValid = !useCustomTime || (normStart != null && normEnd != null && sMin != null && eMin != null && sMin < eMin)

    val (effStart, effEnd) = if (useCustomTime && normStart != null && normEnd != null && sMin != null && eMin != null && sMin < eMin) {
        CourseAdjustmentEngine.inferUnitRangeFromClock(normStart, normEnd, config, targetDay)
    } else {
        targetStart to targetEnd
    }

    val proposed = b.copy(
        day = targetDay, startUnit = effStart, endUnit = effEnd,
        customStartTime = normStart.takeIf { useCustomTime },
        customEndTime = normEnd.takeIf { useCustomTime },
    )
    val conflicts = remember(effectiveTargetWeek, proposed, config, allBlocks, adjustments, holidays, overrides, termStart, autoSkipHoliday, action) {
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
                config.overlaps(proposed, other) &&
                    !(other.day == b.day && other.startUnit == b.startUnit && other.endUnit == b.endUnit &&
                        other.activity.courseName == a.courseName && other.activity.lessonNo == a.lessonNo)
            }
        }
    }

    val swapCandidate = remember(conflicts, scope, effectiveTargetWeek, req.week) {
        if (conflicts.size == 1 && effectiveTargetWeek == req.week && scope != AdjustmentScope.CUSTOM_WEEKS) {
            val c = conflicts.first()
            if (c.activity.courseName != a.courseName || c.activity.lessonNo != a.lessonNo) c else null
        } else {
            null
        }
    }

    LaunchedEffect(swapCandidate) {
        if (swapCandidate == null) swapOther = false
    }

    val baseWeeks = remember(origAdj, origWeeks) {
        if (!req.fromDrag && origAdj?.scope == AdjustmentScope.CUSTOM_WEEKS && origAdj.customWeeks.isNotEmpty()) {
            origAdj.customWeeks
        } else {
            origWeeks
        }
    }
    val weeksChanged = scope == AdjustmentScope.CUSTOM_WEEKS && customWeeks != baseWeeks
    val timeChanged = useCustomTime != b.hasCustomTime ||
        (useCustomTime && (normStart != b.customStartTime || normEnd != b.customEndTime)) ||
        (!useCustomTime && (targetStart != b.startUnit || targetEnd != b.endUnit))
    val metaChanged = targetRoom.trim() != a.room.trim() ||
        targetCourseName.trim() != a.courseName.trim() ||
        targetTeachers.trim() != a.teachers.trim()
    val noChange = action == AdjustmentAction.MOVE &&
        !weeksChanged &&
        !timeChanged &&
        !metaChanged &&
        effectiveTargetWeek == req.week &&
        targetDay == b.day
    val canSave = !noChange &&
        (action == AdjustmentAction.CANCEL || (customTimeValid && (useCustomTime || targetEnd in config.periodsFor(targetDay).indices))) &&
        (scope != AdjustmentScope.CUSTOM_WEEKS || customWeeks.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整课程：${a.courseName}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val srcTimeStr = if (b.hasCustomTime) {
                    "${b.customStartTime}-${b.customEndTime}"
                } else {
                    CourseAdjustmentEngine.unitRangeText(b.startUnit, b.endUnit)
                }
                val srcDesc = "第${req.week}周 ${DAY_NAMES[b.day]} $srcTimeStr"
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
                        title = "从第 ${req.week} 周起后续原定周",
                        subtitle = "第 ${req.week} 周及之后原定周次的该节课同步生效（更早周次不变）",
                        onClick = { scope = AdjustmentScope.THIS_AND_FUTURE_WEEKS },
                    )
                    ScopeOptionCard(
                        selected = scope == AdjustmentScope.CUSTOM_WEEKS,
                        title = if (action == AdjustmentAction.MOVE) "自定义周次范围（可加周/改起止周）" else "按自定义周次批量停课",
                        subtitle = if (action == AdjustmentAction.MOVE) {
                            "自由增减周次（例如 12-18周 扩展为 12-19周 或单双周调整）"
                        } else {
                            "仅在下方选中的周次停课，未选中的原定周次照常上课"
                        },
                        onClick = { scope = AdjustmentScope.CUSTOM_WEEKS },
                    )
                }

                if (scope == AdjustmentScope.CUSTOM_WEEKS && action == AdjustmentAction.MOVE) {
                    WeekRangeSelector(
                        selectedWeeks = customWeeks,
                        onWeeksChange = { customWeeks = it },
                        maxWeek = maxWeek,
                        currentViewWeek = req.week,
                    )
                } else if (scope == AdjustmentScope.CUSTOM_WEEKS && action == AdjustmentAction.CANCEL) {
                    WeekRangeSelector(
                        selectedWeeks = customWeeks,
                        onWeeksChange = { customWeeks = it },
                        maxWeek = maxWeek,
                        currentViewWeek = req.week,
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

                    Text("目标时间（节次或自定义时间）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    CustomTimeInputs(
                        useCustomTime = useCustomTime,
                        onUseCustomTimeChange = { useCustomTime = it },
                        startTime = customStartInput,
                        onStartTimeChange = { customStartInput = it },
                        endTime = customEndInput,
                        onEndTimeChange = { customEndInput = it },
                        days = setOf(targetDay),
                        config = config,
                        selectedStartUnit = targetStart,
                        selectedEndUnit = targetEnd,
                        onUnitRangeChange = { s, e ->
                            targetStart = s
                            targetEnd = e
                        },
                    )

                    OutlinedTextField(
                        value = targetRoom,
                        onValueChange = { targetRoom = it },
                        label = { Text("上课教室（可保留原教室或修改）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = targetCourseName,
                        onValueChange = { targetCourseName = it },
                        label = { Text("课程名称（可选修改）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = targetTeachers,
                        onValueChange = { targetTeachers = it },
                        label = { Text("教师 / 备注（可选修改）") },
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
                enabled = canSave,
                onClick = {
                    val nowTs = System.currentTimeMillis()
                    val cleanRoom = targetRoom.trim()
                    val replaceId = if (!(action == AdjustmentAction.MOVE && swapOther && swapCandidate != null) && b.adjustmentId != null) {
                        b.adjustmentId
                    } else {
                        null
                    }
                    val replaceOrigAdj = replaceId?.let { id -> adjustments.firstOrNull { it.id == id } }
                    val baseCourseName = replaceOrigAdj?.courseName ?: a.courseName
                    val baseTeachers = replaceOrigAdj?.teachers ?: a.teachers
                    val cleanTargetName = targetCourseName.trim()
                    val cleanTargetTeachers = targetTeachers.trim()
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
                        targetStartUnit = if (action == AdjustmentAction.MOVE) effStart else b.startUnit,
                        targetEndUnit = if (action == AdjustmentAction.MOVE) effEnd else b.endUnit,
                        targetRoom = if (action == AdjustmentAction.MOVE) cleanRoom else "",
                        targetCourseName = if (action == AdjustmentAction.MOVE && cleanTargetName != baseCourseName) cleanTargetName else "",
                        targetTeachers = if (action == AdjustmentAction.MOVE && cleanTargetTeachers != baseTeachers) cleanTargetTeachers else "",
                        customWeeks = if (scope == AdjustmentScope.CUSTOM_WEEKS) customWeeks else emptySet(),
                        customStartTime = if (action == AdjustmentAction.MOVE && useCustomTime) normStart!! else "",
                        customEndTime = if (action == AdjustmentAction.MOVE && useCustomTime) normEnd!! else "",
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
                    val finalReplaceId = if (items.size == 1) replaceId else null
                    val finalOrigAdj = finalReplaceId?.let { id -> adjustments.firstOrNull { it.id == id } }
                    val origRoom = if (finalOrigAdj != null) {
                        allBlocks.firstOrNull {
                            it.day == finalOrigAdj.sourceDay &&
                                it.startUnit == finalOrigAdj.sourceStartUnit &&
                                it.endUnit == finalOrigAdj.sourceEndUnit &&
                                it.activity.courseName == finalOrigAdj.courseName &&
                                (finalOrigAdj.lessonNo.isBlank() || it.activity.lessonNo == finalOrigAdj.lessonNo)
                        }?.activity?.room ?: a.room
                    } else {
                        a.room
                    }
                    onConfirm(items, finalReplaceId, origRoom)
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
                                    val title = if (adj.targetCourseName.isNotBlank() && adj.targetCourseName != adj.courseName) {
                                        "${adj.courseName} → ${adj.targetCourseName}"
                                    } else {
                                        adj.courseName
                                    }
                                    Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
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
