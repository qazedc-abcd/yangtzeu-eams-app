package com.zichen.yueams.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    vm: AppViewModel,
    onOpenEvaluations: () -> Unit,
    onOpenCurriculum: () -> Unit,
    onOpenPortal: () -> Unit,
    onOpenScheduleSettings: () -> Unit,
) {
    val profile by vm.profile.collectAsState()
    val plan by vm.plan.collectAsState()
    val evaluations by vm.evaluations.collectAsState()
    val curriculumDetail by vm.curriculumDetail.collectAsState()
    var showDetail by remember { mutableStateOf(false) }

    val infoMap = remember(profile.data) { profile.data.orEmpty().toMap() }
    val name = infoMap["姓名"].orEmpty()
    val stdNo = infoMap["学号"].orEmpty()
    val dept = listOf(infoMap["院系"], infoMap["专业"], infoMap["所属班级"])
        .filter { !it.isNullOrBlank() }.joinToString(" · ")

    val evalSubtitle = remember(evaluations.data) {
        val list = evaluations.data
        when {
            list == null || list.totalCount == 0 -> "查看本学期评教进度并在线填写提交"
            list.pendingCount == 0 -> "本学期 ${list.totalCount} 门课程已全部完成评教"
            else -> "已完成 ${list.completedCount} / ${list.totalCount} 门 · 还有 ${list.pendingCount} 门待评教"
        }
    }

    val curriculumSubtitle = remember(curriculumDetail.data) {
        val d = curriculumDetail.data
        if (d != null) {
            val ed = d.meta.edition.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
            "当前：${d.meta.major}$ed · 共 ${d.courses.size} 门课程"
        } else {
            "查看各专业学分结构、学期课表路线并与成绩对照"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("我的") },
                actions = {
                    IconButton(onClick = { vm.refreshAllCache() }) {
                        Icon(Icons.Default.Refresh, "刷新全部数据")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (profile.loading || plan.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            LoadNotice(profile) { vm.refreshAllCache() }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. 学生名片
                item {
                    Card(
                        onClick = { if (!profile.data.isNullOrEmpty()) showDetail = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Person,
                                null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    name.ifBlank { if (vm.hasAnyCache()) "已同步学生" else "离线模式（未登录）" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                if (stdNo.isNotBlank()) {
                                    Text(
                                        stdNo,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    )
                                }
                                if (dept.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        dept,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                            }
                            if (!profile.data.isNullOrEmpty()) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "查看学籍信息",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }
                }

                // 2. 教务服务
                item {
                    ProfileSectionCard("教务服务") {
                        ProfileActionRow(
                            icon = Icons.Default.Edit,
                            title = "量化评教",
                            subtitle = evalSubtitle,
                            onClick = onOpenEvaluations,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ProfileActionRow(
                            icon = Icons.Default.Star,
                            title = "培养方案",
                            subtitle = curriculumSubtitle,
                            onClick = onOpenCurriculum,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ProfileActionRow(
                            icon = Icons.Default.Refresh,
                            title = "刷新缓存数据",
                            subtitle = "一键按安全间隔同步课表、成绩、历史成绩、考试与学籍",
                            onClick = { vm.refreshAllCache() },
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ProfileActionRow(
                            icon = Icons.Default.Info,
                            title = "完整网页版教务",
                            subtitle = "选课、站内消息等其他网页端功能",
                            onClick = onOpenPortal,
                        )
                    }
                }

                // 3. 计划完成概览
                val planData = plan.data.orEmpty().filter { it.second.isNotBlank() }
                if (planData.isNotEmpty()) {
                    item {
                        ProfileSectionCard("计划完成概览") {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                planData.take(8).forEach { (k, v) -> InfoRow(k, v) }
                            }
                        }
                    }
                }

                // 4. 更多（精简底栏，具体应用与账号设置统一收纳在「设置」）
                item {
                    ProfileSectionCard("更多") {
                        ProfileActionRow(
                            icon = Icons.Default.Lock,
                            title = "登录 / 切换账号",
                            subtitle = "aTrust 统一认证与教务系统登录（支持短信验证）",
                            onClick = { vm.requestLogin() },
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ProfileActionRow(
                            icon = Icons.Default.Settings,
                            title = "更多设置",
                            subtitle = "课表与显示、动态通知、检查更新、缓存与退出登录",
                            onClick = onOpenScheduleSettings,
                        )
                    }
                }
            }
        }
    }

    if (showDetail) {
        AlertDialog(
            onDismissRequest = { showDetail = false },
            title = { Text("学籍信息") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    profile.data.orEmpty().filter { it.second.isNotBlank() }.forEach { (k, v) ->
                        item { InfoRow(k, v) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDetail = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun ProfileSectionCard(title: String, content: @Composable () -> Unit) {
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

@Composable
private fun ProfileActionRow(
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
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        },
    )
}
