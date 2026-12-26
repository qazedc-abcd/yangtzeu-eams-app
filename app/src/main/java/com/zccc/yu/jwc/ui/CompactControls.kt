package com.zccc.yu.jwc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zccc.yu.jwc.R

private val tabs = listOf(
    "课表" to R.drawable.ic_compact_calendar,
    "成绩" to R.drawable.ic_compact_chart,
    "考试" to R.drawable.ic_compact_exam,
    "我的" to R.drawable.ic_compact_user,
)

@Composable
internal fun CompactDock(selected: Int, onSelect: (Int) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEachIndexed { index, (label, icon) ->
                    val active = index == selected
                    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .selectable(active, role = Role.Tab, onClick = { onSelect(index) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) Box(Modifier.align(Alignment.TopCenter).width(36.dp).height(3.dp)
                            .background(color, RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(painterResource(icon), null, Modifier.size(19.dp), tint = color)
                            Text(label, fontSize = 13.sp, color = color, maxLines = 1,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SyncAllButton(vm: AppViewModel) {
    val message by vm.syncMessage.collectAsState()
    val expired by vm.sessionExpired.collectAsState()
    var details by remember { mutableStateOf(false) }
    val progress = message?.substringAfter("(")?.substringBefore(")")
    TextButton(
        onClick = {
            when {
                message != null -> details = true
                expired -> vm.requestLogin()
                else -> vm.refreshAllCache()
            }
        },
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
        if (progress == null) Icon(Icons.Default.Refresh, null, Modifier.size(17.dp))
        else CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(4.dp))
        Text(when {
            progress != null -> "同步 $progress"
            expired -> "登录同步"
            else -> "同步全部"
        }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (details) SyncDetails(vm) { details = false }
}

@Composable
internal fun SyncDetails(vm: AppViewModel, onDismiss: () -> Unit) {
    val message by vm.syncMessage.collectAsState()
    val expired by vm.sessionExpired.collectAsState()
    val course by vm.course.collectAsState()
    val grades by vm.grades.collectAsState()
    val history by vm.history.collectAsState()
    val exams by vm.exams.collectAsState()
    val batches by vm.examBatches.collectAsState()
    val profile by vm.profile.collectAsState()
    val plan by vm.plan.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("同步记录") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val status = message ?: if (expired) "登录已过期，已保存的数据仍可查看。" else "各项数据最近一次保存时间"
                Text(status, style = MaterialTheme.typography.bodySmall)
                listOf(
                    "课表" to course, "学期成绩" to grades, "历史成绩" to history,
                    "考试批次" to batches, "考试安排" to exams, "学籍" to profile, "培养计划" to plan,
                ).forEach { (name, state) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f))
                        Text(when {
                            state.loading -> "读取中"
                            state.updatedAt > 0 -> formatTime(state.updatedAt)
                            else -> "暂无数据"
                        }, style = MaterialTheme.typography.bodySmall)
                    }
                    state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        dismissButton = {
            if (message == null) TextButton(onClick = {
                onDismiss()
                if (expired) vm.requestLogin() else vm.refreshAllCache()
            }) { Text(if (expired) "重新登录并同步" else "同步全部") }
        },
    )
}
