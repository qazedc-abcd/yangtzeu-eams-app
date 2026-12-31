package com.zccc.yu.jwc.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zccc.yu.jwc.App
import com.zccc.yu.jwc.data.CourseAdjustmentEngine
import com.zccc.yu.jwc.data.PeriodTime
import com.zccc.yu.jwc.data.ScheduleConfig
import com.zccc.yu.jwc.data.StudySessionConfig
import com.zccc.yu.jwc.notify.LiveClassNotifier
import com.zccc.yu.jwc.ui.theme.AppPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val SHORT_DAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleSettingsScreen(
    vm: AppViewModel,
    onClose: (() -> Unit)? = null,
    onOpenHolidays: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val config by vm.scheduleConfig.collectAsState()
    val termStart by vm.termStart.collectAsState()
    val showWeekend by vm.showWeekend.collectAsState()
    val liveNotify by vm.liveNotifyEnabled.collectAsState()
    val hideDuringClass by vm.hideDuringClass.collectAsState()
    val autoSkipHoliday by vm.autoSkipHoliday.collectAsState()
    val holidayYears by vm.holidayYears.collectAsState()
    val holidaySyncing by vm.holidaySyncing.collectAsState()
    val holidaySyncMsg by vm.holidaySyncMessage.collectAsState()
    val dayOverrides by vm.dayOverrides.collectAsState()
    val courseAdjustments by vm.courseAdjustments.collectAsState()
    val updateState by vm.updateState.collectAsState()

    var showDatePicker by remember { mutableStateOf(false) }
    var periodDay by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value - 1) }
    var editingPeriod by remember { mutableStateOf<PeriodTime?>(null) }
    var editingMorning by remember { mutableStateOf(false) }
    var editingEvening by remember { mutableStateOf(false) }
    var showAdjustmentsDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var pendingDemoAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            pendingDemoAction?.invoke()
            pendingDemoAction = null
        } else {
            Toast.makeText(ctx, "需要通知权限才能显示实时动态通知", Toast.LENGTH_SHORT).show()
            pendingDemoAction = null
        }
    }

    fun runWithNotifyPermission(action: () -> Unit) {
        if (LiveClassNotifier.hasNotificationPermission(ctx)) {
            action()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingDemoAction = action
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (onClose != null) BackHandler { onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    if (onClose != null) {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. 学期与显示（置顶）
            item {
                SectionCard("学期与显示") {
                    val palette by vm.palette.collectAsState()
                    val showNext by vm.showNextClass.collectAsState()
                    Text("配色", Modifier.padding(start = 16.dp, top = 14.dp, bottom = 3.dp))
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppPalette.entries.forEach { option ->
                            FilterChip(
                                selected = option == palette,
                                onClick = { vm.setPalette(option) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                leadingIcon = {
                                    if (option == palette) Icon(Icons.Default.Check, null)
                                    else Text("●", color = if (androidx.compose.foundation.isSystemInDarkTheme()) option.nightPrimary else option.primary)
                                },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("下节课提示") },
                        trailingContent = { Switch(checked = showNext, onCheckedChange = vm::setShowNextClass) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    val startLabel = termStart?.let { LocalDate.ofEpochDay(it).toString() + "（第 1 周周一）" } ?: "未设置"
                    ListItem(
                        modifier = Modifier.clickable { showDatePicker = true },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("自定义学期第一周日期") },
                        supportingContent = { Text("当前：$startLabel（选择第一周内任意一天将自动对齐到周一）") },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("始终显示周末") },
                        supportingContent = { Text("关闭后仅当周末有课或晚自习时显示") },
                        trailingContent = {
                            Switch(checked = showWeekend, onCheckedChange = { vm.setShowWeekend(it) })
                        },
                    )
                }
            }

            // 2. 法定节假日与调休调课
            item {
                SectionCard("法定节假日与调休调课") {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("隐藏法定放假日的课程") },
                        supportingContent = { Text("开启后隐藏当天常规课程和自习，并暂停对应提醒。手动安排的补课仍会显示。") },
                        trailingContent = {
                            Switch(checked = autoSkipHoliday, onCheckedChange = vm::setAutoSkipHoliday)
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        modifier = Modifier.clickable { onOpenHolidays() },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("管理调休补课与停课安排") },
                        supportingContent = {
                            val yearInfo = if (holidayYears.isEmpty()) "尚未同步节假日库" else "已同步 ${holidayYears.joinToString("、")} 年"
                            Text("$yearInfo · 已设 ${dayOverrides.size} 条调课/停课规则")
                        },
                        trailingContent = { Text("管理", color = MaterialTheme.colorScheme.primary) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        modifier = Modifier.clickable { showAdjustmentsDialog = true },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("单节课程调课与停课记录") },
                        supportingContent = {
                            Text("已设 ${courseAdjustments.size} 条单课调课 · 可在课表页长按课程方块拖动，或点右上角菜单管理")
                        },
                        trailingContent = {
                            if (courseAdjustments.isNotEmpty()) {
                                TextButton(onClick = { vm.clearCourseAdjustments() }) {
                                    Text("清空", color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                Text("说明", color = MaterialTheme.colorScheme.primary)
                            }
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (holidaySyncMsg != null) {
                            Text(holidaySyncMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        FilledTonalButton(onClick = { vm.syncHolidays() }, enabled = !holidaySyncing) {
                            Text(if (holidaySyncing) "正在同步法定节假日…" else "同步当年/次年法定节假日")
                        }
                    }
                }
            }

            // 3. 早晚自习设置
            item {
                SectionCard("早晚自习（大一常用）") {
                    StudyEditorBlock(
                        title = "早自习",
                        subtitle = "默认 07:20-07:55 · 周一至周五",
                        cfg = config.morningStudy,
                        onToggle = {
                            vm.updateScheduleConfig(config.copy(morningStudy = config.morningStudy.copy(enabled = it)))
                        },
                        onEditTime = { editingMorning = true },
                        onToggleDay = { d ->
                            val next = config.morningStudy.days.toMutableSet().apply { if (!add(d)) remove(d) }
                            vm.updateScheduleConfig(config.copy(morningStudy = config.morningStudy.copy(days = next)))
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    StudyEditorBlock(
                        title = "晚自习",
                        subtitle = "默认 19:00-21:00 · 周日、周一至周四（与课程冲突时以课程为主）",
                        cfg = config.eveningStudy,
                        onToggle = {
                            vm.updateScheduleConfig(config.copy(eveningStudy = config.eveningStudy.copy(enabled = it)))
                        },
                        onEditTime = { editingEvening = true },
                        onToggleDay = { d ->
                            val next = config.eveningStudy.days.toMutableSet().apply { if (!add(d)) remove(d) }
                            vm.updateScheduleConfig(config.copy(eveningStudy = config.eveningStudy.copy(days = next)))
                        },
                    )
                }
            }

            // 4. 按星期设置作息
            item {
                SectionCard("作息时间") {
                    val periods = config.periodsFor(periodDay)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            "打开应用或回到前台时自动更新云端作息，离线时使用上次缓存。手动修改仅对所选星期生效。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SHORT_DAYS.forEachIndexed { day, label ->
                                FilterChip(
                                    selected = periodDay == day,
                                    onClick = { periodDay = day },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    periods.forEachIndexed { idx, p ->
                        val overridden = config.isOverridden(periodDay, p.index)
                        if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ListItem(
                            modifier = Modifier.clickable { editingPeriod = p },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("第 ${p.index} 大节") },
                            supportingContent = {
                                Text("${p.start} - ${p.end}" + if (overridden) " · 本地修改" else "")
                            },
                            trailingContent = { Text("编辑", color = MaterialTheme.colorScheme.primary) },
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        OutlinedButton(
                            onClick = { vm.resetDayPeriods(periodDay) },
                            enabled = periods.any { config.isOverridden(periodDay, it.index) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("恢复${SHORT_DAYS[periodDay]}云端作息")
                        }
                        TextButton(
                            onClick = { vm.resetScheduleConfig() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("重置全部作息与自习设置")
                        }
                    }
                }
            }

            // 5. 上课与考试实时动态通知（类灵动岛 / Android 16 Live Updates）
            item {
                SectionCard("上课与考试动态通知（实时胶囊）") {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("开启上课与考试动态通知") },
                        supportingContent = {
                            Text("课前 20 分钟、考前 60 分钟自动提示（离线读取课表与考试缓存）")
                        },
                        trailingContent = {
                            Switch(
                                checked = liveNotify,
                                onCheckedChange = { wantOn ->
                                    if (wantOn) {
                                        runWithNotifyPermission { vm.setLiveNotifyEnabled(true) }
                                    } else {
                                        vm.setLiveNotifyEnabled(false)
                                    }
                                },
                            )
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("上课后自动隐藏") },
                        supportingContent = {
                            Text(
                                if (hideDuringClass) "仅在课前 20 分钟倒计时提醒，打铃上课后自动收起"
                                else "上课时继续在动态通知中显示“上课中 · 剩余时间”"
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = hideDuringClass,
                                onCheckedChange = { vm.setHideDuringClass(it) },
                            )
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            LiveClassNotifier.statusSummary(ctx),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (Build.VERSION.SDK_INT >= 36 && !LiveClassNotifier.canPostPromoted(ctx)) {
                            TextButton(onClick = { LiveClassNotifier.openPromotedSettings(ctx) }) {
                                Text("去系统设置开启“实时更新”胶囊权限")
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(onClick = {
                                runWithNotifyPermission {
                                    LiveClassNotifier.postDemo(ctx, isExam = false)
                                    Toast.makeText(ctx, "已发送上课演示动态通知", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("测试上课胶囊") }
                            FilledTonalButton(onClick = {
                                runWithNotifyPermission {
                                    LiveClassNotifier.postDemo(ctx, isExam = true)
                                    Toast.makeText(ctx, "已发送考试演示动态通知", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("测试考试胶囊") }
                            TextButton(onClick = {
                                LiveClassNotifier.cancel(ctx)
                                Toast.makeText(ctx, "已清除动态通知", Toast.LENGTH_SHORT).show()
                            }) { Text("清除通知") }
                        }
                    }
                }
            }

            // 6. 更多（更新、账号、缓存与诊断）
            item {
                SectionCard("更多") {
                    SettingsActionRow(
                        icon = Icons.Default.Info,
                        title = "检查更新",
                        subtitle = if (updateState.checking) "正在检查云端更新…" else "当前版本 v${vm.currentVersionName} · 点击检查新版",
                        onClick = { vm.checkForUpdates(manual = true) },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Default.Info,
                        title = "查看使用向导",
                        subtitle = "重新浏览离线说明、双层登录与自习快捷设置",
                        onClick = { vm.reopenOnboarding() },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Default.Lock,
                        title = "登录 / 切换账号",
                        subtitle = "aTrust 统一认证与教务系统登录（支持短信验证）",
                        onClick = { vm.requestLogin() },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Default.Delete,
                        title = "清除已保存的教务密码与缓存",
                        subtitle = "仅清除本机离线缓存与自动填充记录",
                        onClick = {
                            App.instance.creds.clear()
                            App.instance.prefs.rememberEamsPassword = false
                            vm.clearCache()
                            Toast.makeText(ctx, "已清除本机缓存与保存的教务密码", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.Default.Share,
                        title = "导出调试数据（含请求日志）",
                        subtitle = "如遇连接或解析异常，可导出日志与响应排查",
                        onClick = {
                            val dump = vm.debugDump()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "长大教务调试数据")
                                putExtra(Intent.EXTRA_TEXT, dump.take(200_000))
                            }
                            ctx.startActivity(Intent.createChooser(send, "分享调试数据"))
                        },
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    SettingsActionRow(
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        title = "退出登录",
                        subtitle = "清空会话 Cookie 与离线数据",
                        onClick = { showLogoutConfirm = true },
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        WeekOneDateDialog(
            title = "设置第一周",
            initialDay = termStart,
            onSave = { date ->
                vm.setTermStartDate(date)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    editingPeriod?.let { p ->
        val periods = config.periodsFor(periodDay)
        val currentIndex = periods.indexOfFirst { it.index == p.index }
        TimeRangeDialog(
            title = "${SHORT_DAYS[periodDay]}第 ${p.index} 大节",
            initialStart = p.start,
            initialEnd = p.end,
            previousEnd = periods.getOrNull(currentIndex - 1)?.end,
            nextStart = periods.getOrNull(currentIndex + 1)?.start,
            periodAvailable = currentIndex >= 0,
            onDismiss = { editingPeriod = null },
            onSave = { s, e ->
                vm.setPeriod(periodDay, p.copy(start = s, end = e))
                editingPeriod = null
            },
        )
    }

    if (editingMorning) {
        StudyConfigDialog(
            title = "自定义早自习时间与教室",
            cfg = config.morningStudy,
            isMorning = true,
            onDismiss = { editingMorning = false },
            onSave = { updated ->
                vm.updateScheduleConfig(config.copy(morningStudy = updated))
                editingMorning = false
            },
        )
    }

    if (editingEvening) {
        StudyConfigDialog(
            title = "自定义晚自习时间与教室",
            cfg = config.eveningStudy,
            isMorning = false,
            onDismiss = { editingEvening = false },
            onSave = { updated ->
                vm.updateScheduleConfig(config.copy(eveningStudy = updated))
                editingEvening = false
            },
        )
    }

    if (showAdjustmentsDialog) {
        AlertDialog(
            onDismissRequest = { showAdjustmentsDialog = false },
            title = { Text("单课调课记录 (${courseAdjustments.size})") },
            text = {
                if (courseAdjustments.isEmpty()) {
                    Text(
                        "当前没有单课调课记录。\n在「课表」页面长按任意课程方块并拖动到目标格，或点击课程详情中的“调课”，即可设置单周调课、后续周次调课、改教室或两课互换。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        courseAdjustments.forEach { adj ->
                            Card(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                Row(
                                    Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(adj.courseName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            CourseAdjustmentEngine.describe(adj),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { vm.removeCourseAdjustment(adj.id) }) {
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
                    if (courseAdjustments.isNotEmpty()) {
                        TextButton(onClick = { vm.clearCourseAdjustments() }) {
                            Text("清空全部", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showAdjustmentsDialog = false }) { Text("关闭") }
                }
            },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("退出登录？") },
            text = { Text("会清空当前会话 Cookie 和本机缓存，下次同步需要重新经过 aTrust 登录。") },
            confirmButton = {
                TextButton(onClick = { showLogoutConfirm = false; vm.logout() }) {
                    Text("退出", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showLogoutConfirm = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = tint) },
        headlineContent = {
            Text(title, color = if (tint == MaterialTheme.colorScheme.error) tint else Color.Unspecified)
        },
        supportingContent = { Text(subtitle) },
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column { content() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyEditorBlock(
    title: String,
    subtitle: String,
    cfg: StudySessionConfig,
    onToggle: (Boolean) -> Unit,
    onEditTime: () -> Unit,
    onToggleDay: (Int) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = cfg.enabled, onCheckedChange = onToggle)
        }
        if (cfg.enabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("时间：${cfg.start} - ${cfg.end}", style = MaterialTheme.typography.bodyMedium)
                    val roomDesc = buildList {
                        if (cfg.followFirstClass) add("早八有课时沿用早八教室")
                        if (cfg.location.isNotBlank()) add("默认 ${cfg.location}")
                        if (cfg.dayLocations.isNotEmpty()) add("已单独设置 ${cfg.dayLocations.size} 天")
                    }.joinToString(" · ").ifBlank { "未设置教室（点击右侧编辑）" }
                    Text(
                        "教室：$roomDesc",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onEditTime) { Text("编辑") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SHORT_DAYS.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = idx in cfg.days,
                        onClick = { onToggleDay(idx) },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyConfigDialog(
    title: String,
    cfg: StudySessionConfig,
    isMorning: Boolean,
    onDismiss: () -> Unit,
    onSave: (StudySessionConfig) -> Unit,
) {
    var start by remember { mutableStateOf(cfg.start) }
    var end by remember { mutableStateOf(cfg.end) }
    var defaultLoc by remember { mutableStateOf(cfg.location) }
    var followFirst by remember { mutableStateOf(cfg.followFirstClass) }
    val dayLocMap = remember {
        mutableStateOf(cfg.dayLocations.toMutableMap())
    }
    var err by remember { mutableStateOf<String?>(null) }

    val orderedDays = remember(cfg.days) {
        val base = if (cfg.days.isNotEmpty()) cfg.days.sorted() else listOf(0, 1, 2, 3, 4)
        base
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = start,
                        onValueChange = { start = it; err = null },
                        label = { Text("开始") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = end,
                        onValueChange = { end = it; err = null },
                        label = { Text("结束") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (isMorning) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("早八有课时沿用早八教室", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "开启后，早八有课的日子自动使用第 1 大节教室",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = followFirst, onCheckedChange = { followFirst = it })
                    }
                }

                OutlinedTextField(
                    value = defaultLoc,
                    onValueChange = { defaultLoc = it },
                    label = {
                        Text(
                            if (isMorning) "默认教室（早八无课时使用）"
                            else "默认固定教室（如 东12-301）"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    "按星期单独设置（选填，留空则按上述规则）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )

                orderedDays.forEach { dayIdx ->
                    val currentVal = dayLocMap.value[dayIdx].orEmpty()
                    OutlinedTextField(
                        value = currentVal,
                        onValueChange = { v ->
                            val next = dayLocMap.value.toMutableMap()
                            if (v.isBlank()) next.remove(dayIdx) else next[dayIdx] = v
                            dayLocMap.value = next
                        },
                        label = { Text("${SHORT_DAYS[dayIdx]} 专属教室") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (err != null) {
                    Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ns = ScheduleConfig.normalizeTime(start)
                val ne = ScheduleConfig.normalizeTime(end)
                val ms = ns?.let(ScheduleConfig::parseMinutes)
                val me = ne?.let(ScheduleConfig::parseMinutes)
                when {
                    ns == null || ne == null -> err = "时间格式不正确，请使用 HH:mm（如 07:20）"
                    ms!! >= me!! -> err = "结束时间必须晚于开始时间"
                    else -> {
                        val cleaned = dayLocMap.value.mapValues { it.value.trim() }.filterValues { it.isNotBlank() }
                        onSave(
                            cfg.copy(
                                start = ns,
                                end = ne,
                                location = defaultLoc.trim(),
                                followFirstClass = followFirst,
                                dayLocations = cleaned,
                            )
                        )
                    }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun TimeRangeDialog(
    title: String,
    initialStart: String,
    initialEnd: String,
    previousEnd: String?,
    nextStart: String?,
    periodAvailable: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("请输入 24 小时制时间，例如 08:00", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it; err = null },
                    label = { Text("开始时间") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it; err = null },
                    label = { Text("结束时间") },
                    singleLine = true,
                )
                if (err != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ns = ScheduleConfig.normalizeTime(start)
                val ne = ScheduleConfig.normalizeTime(end)
                val ms = ScheduleConfig.parseMinutes(start)
                val me = ScheduleConfig.parseMinutes(end)
                val earliest = previousEnd?.let(ScheduleConfig::parseMinutes)
                val latest = nextStart?.let(ScheduleConfig::parseMinutes)
                when {
                    !periodAvailable -> err = "当前作息已更新，请关闭后重新选择节次"
                    ns == null || ne == null || ms == null || me == null ->
                        err = "格式不正确，请使用 HH:mm（如 08:00）"
                    ms >= me -> err = "结束时间必须晚于开始时间"
                    earliest != null && ms < earliest -> err = "开始时间不能早于上一大节结束时间 $previousEnd"
                    latest != null && me > latest -> err = "结束时间不能晚于下一大节开始时间 $nextStart"
                    else -> onSave(ns, ne)
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeekOneDateDialog(
    title: String,
    initialDay: Long?,
    onSave: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    firstPrompt: Boolean = false,
) {
    // Material date pickers represent calendar days at UTC midnight.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDay?.let {
            LocalDate.ofEpochDay(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        },
    )
    val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = picked != null, onClick = { picked?.let(onSave) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (firstPrompt) "稍后设置" else "取消") }
        },
    ) {
        DatePicker(
            state = state,
            title = {
                Text(title, Modifier.padding(start = 20.dp, end = 12.dp, top = 15.dp),
                    style = MaterialTheme.typography.titleMedium)
            },
            headline = {
                Text(
                    if (picked == null) "选择第一周内任意一天，自动对齐到周一"
                    else "第一周周一为 ${picked.with(java.time.DayOfWeek.MONDAY)}",
                    modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}
