package com.zichen.yueams.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zichen.yueams.data.CourseBlock
import com.zichen.yueams.data.CourseTableData
import com.zichen.yueams.data.DayOverride
import com.zichen.yueams.data.HolidayDay
import com.zichen.yueams.data.HolidayScheduler
import com.zichen.yueams.data.ScheduleConfig
import com.zichen.yueams.ui.theme.courseColor
import kotlinx.coroutines.launch
import java.time.LocalDate

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val CELL_H = 116.dp
private val MORNING_H = 50.dp
private val UNIT_COL_W = 44.dp

private data class StudyDetail(val title: String, val dayName: String, val time: String, val location: String, val note: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: AppViewModel, onOpenSettings: () -> Unit) {
    val state by vm.course.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val semesterId by vm.semesterId.collectAsState()
    val termStart by vm.termStart.collectAsState()
    val showWeekendPref by vm.showWeekend.collectAsState()
    val config by vm.scheduleConfig.collectAsState()
    val holidays by vm.holidays.collectAsState()
    val overrides by vm.dayOverrides.collectAsState()
    val autoSkipHoliday by vm.autoSkipHoliday.collectAsState()
    val overrideMap = remember(overrides) { overrides.associateBy { it.date } }
    val data = state.data
    val maxWeek = (data?.maxWeek ?: 20).coerceIn(1, 30)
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
    var detail by remember { mutableStateOf<CourseBlock?>(null) }
    var studyDetail by remember { mutableStateOf<StudyDetail?>(null) }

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
                    IconButton(onClick = { vm.refreshCourse() }) { Icon(Icons.Default.Refresh, "刷新课表") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "更多") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("课表与作息设置") }, onClick = { menu = false; onOpenSettings() })
                            DropdownMenuItem(text = { Text("快捷设置当前周") }, onClick = { menu = false; setWeekDialog = true })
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
            LoadNotice(state) { vm.refreshCourse() }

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
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                WeekGrid(
                    data = effectiveData,
                    config = config,
                    week = page + 1,
                    today = today,
                    termStart = termStart,
                    showWeekend = showWeekendPref,
                    holidays = holidays,
                    overrides = overrideMap,
                    autoSkipHoliday = autoSkipHoliday,
                    onClickCourse = { detail = it },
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
    detail?.let { b -> CourseDetailDialog(b, config) { detail = null } }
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
    autoSkipHoliday: Boolean,
    onClickCourse: (CourseBlock) -> Unit,
    onClickStudy: (StudyDetail) -> Unit,
) {
    val allBlocks = remember(data) { data.blocks() }
    val monday = termStart?.let { LocalDate.ofEpochDay(it).plusWeeks((week - 1).toLong()) }
    val resolvedDays = remember(allBlocks, week, monday, termStart, holidays, overrides, autoSkipHoliday) {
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
    val maxUsedUnit = data.activities.flatMap { it.slots }.maxOfOrNull { it.second } ?: 4
    val periodCount = (maxUsedUnit + 1).coerceAtLeast(5)
    val dark = isSystemInDarkTheme()
    val eveningRange = remember(config, periodCount) { config.eveningUnitRange(periodCount) }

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

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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

                // Day columns
                for (d in 0 until days) {
                    val daySched = resolvedDays[d]
                    val dayBlocks = daySched.blocks
                    val studyDay = daySched.effectiveStudyDay
                    val showEveningHere = studyDay != null &&
                        config.eveningStudy.enabled &&
                        studyDay in config.eveningStudy.days &&
                        !config.eveningConflictsWith(dayBlocks)

                    BoxWithConstraints(Modifier.weight(1f).height(CELL_H * periodCount)) {
                        val colW = maxWidth

                        // Evening study block (only when no conflicting course on this day)
                        if (showEveningHere) {
                            val (eStart, eEnd) = eveningRange
                            val loc = config.eveningStudy.resolveLocation(studyDay!!, dayBlocks)
                            StudyCell(
                                title = "晚自习",
                                sub = if (loc.isNotBlank()) "@$loc\n${config.eveningStudy.start}-${config.eveningStudy.end}"
                                else "${config.eveningStudy.start}\n${config.eveningStudy.end}",
                                modifier = Modifier
                                    .offset(x = 0.dp, y = CELL_H * eStart)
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

                        // Official courses
                        for (b in dayBlocks) {
                            val overlap = dayBlocks.filter { it.startUnit <= b.endUnit && b.startUnit <= it.endUnit }
                                .sortedBy { it.activity.courseName }
                            val n = overlap.size
                            val i = overlap.indexOf(b)
                            val (bg, fg) = courseColor(b.activity.courseName, dark)
                            CourseCell(
                                block = b,
                                bg = bg, fg = fg,
                                modifier = Modifier
                                    .offset(x = colW / n * i, y = CELL_H * b.startUnit)
                                    .width(colW / n)
                                    .height(CELL_H * (b.endUnit - b.startUnit + 1))
                                    .padding(1.5.dp),
                                onClick = { onClickCourse(b) },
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
private fun CourseCell(block: CourseBlock, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier, shape = RoundedCornerShape(10.dp), color = bg, onClick = onClick) {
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
private fun CourseDetailDialog(b: CourseBlock, config: ScheduleConfig, onDismiss: () -> Unit) {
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
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("好") } },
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
