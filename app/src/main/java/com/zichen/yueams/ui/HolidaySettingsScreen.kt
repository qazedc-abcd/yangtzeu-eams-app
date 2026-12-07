package com.zichen.yueams.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zichen.yueams.data.DayOverride
import com.zichen.yueams.data.OverrideType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidaySettingsScreen(vm: AppViewModel, onClose: () -> Unit) {
    val holidays by vm.holidays.collectAsState()
    val years by vm.holidayYears.collectAsState()
    val syncing by vm.holidaySyncing.collectAsState()
    val syncMsg by vm.holidaySyncMessage.collectAsState()
    val overrides by vm.dayOverrides.collectAsState()
    val overrideMap = remember(overrides) { overrides.associateBy { it.date } }

    var editing by remember { mutableStateOf<DayOverride?>(null) }
    var creating by remember { mutableStateOf(false) }

    val makeupDays = remember(holidays) {
        val cutoff = LocalDate.now().minusMonths(2).toString()
        holidays.values
            .filter { !it.isOffDay && it.date >= cutoff }
            .sortedBy { it.date }
    }

    BackHandler { onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("节假日与调休调课") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                },
                actions = {
                    IconButton(onClick = { vm.syncHolidays() }, enabled = !syncing) {
                        Icon(Icons.Default.Refresh, "同步法定节假日")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Default.Add, "新增调课或停课")
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "法定节假日库（NateScarlet/holiday-cn）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (years.isEmpty()) "尚未同步法定节假日数据，点击右上角或下方按钮拉取当年与次年安排（离线缓存）。"
                                else "已离线缓存：${years.joinToString("、")} 年（共 ${holidays.size} 条法定放假/调休记录）。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (syncMsg != null) {
                                Text(syncMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            OutlinedButton(onClick = { vm.syncHolidays() }, enabled = !syncing) {
                                Text(if (syncing) "正在同步…" else "立即同步当年/次年法定节假日")
                            }
                        }
                    }
                }

                if (makeupDays.isNotEmpty()) {
                    item {
                        Text(
                            "法定调休补班日（点此指定补哪天的课）",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                makeupDays.forEachIndexed { idx, h ->
                                    if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                    val existing = overrideMap[h.date]
                                    val wd = runCatching { WEEKDAY_LABELS[LocalDate.parse(h.date).dayOfWeek.value - 1] }.getOrDefault("")
                                    val sub = when {
                                        existing == null -> "${h.name}调休补班 · 未指定补课映射"
                                        existing.type == OverrideType.HOLIDAY -> "已设为停课（${existing.note.ifBlank { "放假" }}）"
                                        existing.sourceDate.isNotBlank() -> "已设为补上 ${existing.sourceDate} 的课"
                                        else -> "已设为按 ${WEEKDAY_LABELS[existing.sourceDayOfWeek]} 课表上课"
                                    }
                                    ListItem(
                                        modifier = Modifier.clickable {
                                            editing = existing ?: DayOverride(
                                                date = h.date,
                                                type = OverrideType.SWAP,
                                                sourceDayOfWeek = 0,
                                                note = "${h.name}调休",
                                            )
                                        },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        headlineContent = { Text("${h.date}（$wd）") },
                                        supportingContent = { Text(sub) },
                                        trailingContent = {
                                            Text(
                                                if (existing == null) "设置" else "修改",
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "已生效的调课与停课规则（${overrides.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (overrides.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "暂无自定义调课/停课规则。点右下角 + 号可为任意日期设置“补上某天/某星期几的课”或“临时停课（如校运会）”。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(overrides, key = { it.date }) { o ->
                        val wd = runCatching { WEEKDAY_LABELS[LocalDate.parse(o.date).dayOfWeek.value - 1] }.getOrDefault("")
                        val desc = when {
                            o.type == OverrideType.HOLIDAY -> "放假 / 停课" + if (o.note.isNotBlank()) " · ${o.note}" else ""
                            o.sourceDate.isNotBlank() -> {
                                val srcWd = runCatching { WEEKDAY_LABELS[LocalDate.parse(o.sourceDate).dayOfWeek.value - 1] }.getOrDefault("")
                                "调休补课：按 ${o.sourceDate}（$srcWd）课表上课"
                            }
                            else -> "调休补课：按 ${WEEKDAY_LABELS[o.sourceDayOfWeek]} 课表上课"
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth().clickable { editing = o },
                        ) {
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                headlineContent = { Text("${o.date}（$wd）", fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text(desc) },
                                trailingContent = {
                                    IconButton(onClick = { vm.removeDayOverride(o.date) }) {
                                        Icon(Icons.Default.Delete, "删除", tint = MaterialTheme.colorScheme.error)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        OverrideEditDialog(
            initial = DayOverride(date = LocalDate.now().toString(), type = OverrideType.SWAP),
            onDismiss = { creating = false },
            onSave = { vm.upsertDayOverride(it); creating = false },
        )
    }

    editing?.let { current ->
        OverrideEditDialog(
            initial = current,
            onDismiss = { editing = null },
            onSave = { vm.upsertDayOverride(it); editing = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OverrideEditDialog(
    initial: DayOverride,
    onDismiss: () -> Unit,
    onSave: (DayOverride) -> Unit,
) {
    var targetDate by remember { mutableStateOf(initial.date) }
    var type by remember { mutableStateOf(initial.type) }
    var useExactSourceDate by remember { mutableStateOf(initial.sourceDate.isNotBlank()) }
    var sourceDate by remember { mutableStateOf(initial.sourceDate.ifBlank { LocalDate.now().toString() }) }
    var sourceDayOfWeek by remember { mutableIntStateOf(initial.sourceDayOfWeek) }
    var note by remember { mutableStateOf(initial.note) }
    var pickingTarget by remember { mutableStateOf(false) }
    var pickingSource by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配置调课 / 停课规则") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pickingTarget = true }, modifier = Modifier.fillMaxWidth()) {
                    val wd = runCatching { WEEKDAY_LABELS[LocalDate.parse(targetDate).dayOfWeek.value - 1] }.getOrDefault("")
                    Text("生效日期：$targetDate（$wd）")
                }

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = type == OverrideType.SWAP,
                        onClick = { type = OverrideType.SWAP },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("调休补课") }
                    SegmentedButton(
                        selected = type == OverrideType.HOLIDAY,
                        onClick = { type = OverrideType.HOLIDAY },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("放假停课") }
                }

                if (type == OverrideType.SWAP) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useExactSourceDate,
                            onClick = { useExactSourceDate = false },
                            label = { Text("按星期几") },
                        )
                        FilterChip(
                            selected = useExactSourceDate,
                            onClick = { useExactSourceDate = true },
                            label = { Text("按指定日期") },
                        )
                    }
                    if (useExactSourceDate) {
                        OutlinedButton(onClick = { pickingSource = true }, modifier = Modifier.fillMaxWidth()) {
                            val wd = runCatching { WEEKDAY_LABELS[LocalDate.parse(sourceDate).dayOfWeek.value - 1] }.getOrDefault("")
                            Text("补上该日课程：$sourceDate（$wd）")
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            WEEKDAY_LABELS.forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = sourceDayOfWeek == idx,
                                    onClick = { sourceDayOfWeek = idx },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("备注标签（选填，如 校运会）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    DayOverride(
                        date = targetDate,
                        type = type,
                        sourceDate = if (type == OverrideType.SWAP && useExactSourceDate) sourceDate else "",
                        sourceDayOfWeek = sourceDayOfWeek,
                        note = note.trim(),
                    )
                )
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (pickingTarget) {
        SimpleDatePickerDialog(initial = targetDate, onDismiss = { pickingTarget = false }) {
            targetDate = it; pickingTarget = false
        }
    }
    if (pickingSource) {
        SimpleDatePickerDialog(initial = sourceDate, onDismiss = { pickingSource = false }) {
            sourceDate = it; pickingSource = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleDatePickerDialog(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val initDate = runCatching { LocalDate.parse(initial) }.getOrDefault(LocalDate.now())
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms ->
                    val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    onPick(picked.toString())
                } ?: onDismiss()
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        DatePicker(state = state)
    }
}
