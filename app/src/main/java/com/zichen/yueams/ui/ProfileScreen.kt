package com.zichen.yueams.ui

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zichen.yueams.App

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(vm: AppViewModel, onOpenPortal: () -> Unit, onOpenScheduleSettings: () -> Unit) {
    val profile by vm.profile.collectAsState()
    val plan by vm.plan.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val ctx = LocalContext.current
    var showDetail by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(updateState.statusMessage) {
        updateState.statusMessage?.let { msg ->
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            vm.clearUpdateStatusMessage()
        }
    }

    val infoMap = remember(profile.data) { profile.data.orEmpty().toMap() }
    val name = infoMap["姓名"].orEmpty()
    val stdNo = infoMap["学号"].orEmpty()
    val dept = listOf(infoMap["院系"], infoMap["专业"], infoMap["所属班级"])
        .filter { !it.isNullOrBlank() }.joinToString(" · ")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("我的") },
                actions = {
                    IconButton(onClick = { vm.refreshAllCache() }) { Icon(Icons.Default.Refresh, "刷新全部数据") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (profile.loading || plan.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            LoadNotice(profile) { vm.refreshAllCache() }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                        }
                    }
                }

                val planData = plan.data.orEmpty().filter { it.second.isNotBlank() }
                if (planData.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("计划完成概览", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                planData.take(8).forEach { (k, v) -> InfoRow(k, v) }
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column {
                            ActionRow(
                                icon = Icons.Default.Refresh,
                                title = "刷新缓存数据",
                                subtitle = "一键按安全间隔同步课表、成绩、历史成绩、考试与学籍（启动默认不联网）",
                                onClick = { vm.refreshAllCache() },
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
                                icon = Icons.Default.Settings,
                                title = "课表与作息设置",
                                subtitle = "自定义学期第一周、5 大节时间、早晚自习开关与时间",
                                onClick = onOpenScheduleSettings,
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
                                icon = Icons.Default.Lock,
                                title = "登录 / 切换账号",
                                subtitle = "aTrust 统一认证与教务系统登录（支持短信验证）",
                                onClick = { vm.requestLogin() },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
                                icon = Icons.Default.Info,
                                title = "完整网页版教务",
                                subtitle = "选课、评教、培养方案、站内消息等其他功能",
                                onClick = onOpenPortal,
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
                                icon = Icons.Default.Info,
                                title = "查看使用向导",
                                subtitle = "重新浏览离线说明、双层登录与自习快捷设置",
                                onClick = { vm.reopenOnboarding() },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
                                icon = Icons.Default.Info,
                                title = "检查更新",
                                subtitle = if (updateState.checking) "正在检查云端更新…" else "当前版本 v${vm.currentVersionName} · 点击检查新版",
                                onClick = { vm.checkForUpdates(manual = true) },
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            ActionRow(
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
                            ActionRow(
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
                            ActionRow(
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
private fun ActionRow(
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
        headlineContent = { Text(title, color = if (tint == MaterialTheme.colorScheme.error) tint else Color.Unspecified) },
        supportingContent = { Text(subtitle) },
    )
}
