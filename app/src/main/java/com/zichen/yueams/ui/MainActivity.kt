package com.zichen.yueams.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zichen.yueams.App
import com.zichen.yueams.ui.theme.YuTheme
import com.zichen.yueams.update.UpdateInfo
import com.zichen.yueams.update.UpdateLogic
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YuTheme {
                MainRoot()
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

private val TABS = listOf(
    NavTab("课表", Icons.Default.DateRange),
    NavTab("成绩", Icons.Default.Star),
    NavTab("考试", Icons.Default.Edit),
    NavTab("设置", Icons.Default.Settings),
    NavTab("我的", Icons.Default.Person),
)

@Composable
private fun MainRoot(vm: AppViewModel = viewModel()) {
    val showOnboarding by vm.showOnboarding.collectAsState()
    val needLogin by vm.needLogin.collectAsState()
    val sessionExpired by vm.sessionExpired.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()
    val updateState by vm.updateState.collectAsState()
    var showPortal by rememberSaveable { mutableStateOf(false) }
    var reopenPortalAfterLogin by rememberSaveable { mutableStateOf(false) }
    var showEvaluations by rememberSaveable { mutableStateOf(false) }
    var reopenEvaluationsAfterLogin by rememberSaveable { mutableStateOf(false) }
    var showCurriculum by rememberSaveable { mutableStateOf(false) }
    var showHolidaySettings by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val ctx = LocalContext.current

    LaunchedEffect(Unit) {
        vm.checkForUpdates(manual = false)
    }

    LaunchedEffect(updateState.statusMessage) {
        updateState.statusMessage?.let { msg ->
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            vm.clearUpdateStatusMessage()
        }
    }

    when {
        showOnboarding -> OnboardingScreen(vm)
        needLogin -> LoginScreen(
            canCancel = true,
            onCancel = {
                reopenPortalAfterLogin = false
                reopenEvaluationsAfterLogin = false
                vm.cancelLogin()
            },
            onLoggedIn = {
                val reopenPortal = reopenPortalAfterLogin
                val reopenEval = reopenEvaluationsAfterLogin || showEvaluations
                reopenPortalAfterLogin = false
                reopenEvaluationsAfterLogin = false
                vm.onLoggedIn(refreshAll = !reopenPortal && !reopenEval)
                if (reopenPortal) {
                    showPortal = true
                } else if (reopenEval) {
                    showEvaluations = true
                    vm.reloadEvaluationAfterLogin()
                }
            },
        )
        showPortal -> PortalScreen(
            onClose = { showPortal = false },
            onSessionExpired = {
                showPortal = false
                reopenPortalAfterLogin = true
                vm.markSessionExpiredAndRequestLogin()
            },
        )
        showEvaluations -> EvaluationScreen(
            vm = vm,
            onClose = {
                vm.clearEvaluationForm()
                showEvaluations = false
            },
            onRequestLogin = {
                reopenEvaluationsAfterLogin = true
                vm.requestLogin()
            },
        )
        showCurriculum -> CurriculumScreen(
            vm = vm,
            onClose = { showCurriculum = false },
        )
        showHolidaySettings -> HolidaySettingsScreen(vm, onClose = { showHolidaySettings = false })
        else -> {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        TABS.forEachIndexed { i, item ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { Icon(item.icon, item.label) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                },
            ) { pad ->
                Column(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
                    if (sessionExpired) {
                        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "登录已过期，当前显示离线缓存",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { vm.requestLogin() }) { Text("重新登录") }
                            }
                        }
                    }
                    if (syncMessage != null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                syncMessage!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                    }
                    updateState.activeNotice?.let { notice ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Notifications,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    if (notice.title.isNotBlank()) {
                                        Text(
                                            notice.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                    if (notice.message.isNotBlank()) {
                                        Text(
                                            notice.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                                if (UpdateLogic.isValidHttpsUrl(notice.url)) {
                                    TextButton(onClick = {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(notice.url)))
                                        }
                                    }) { Text("查看") }
                                }
                                IconButton(onClick = { vm.dismissCloudNotice() }) {
                                    Icon(Icons.Default.Close, "关闭公告")
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            0 -> ScheduleScreen(vm, onOpenSettings = { tab = 3 })
                            1 -> GradesScreen(vm)
                            2 -> ExamsScreen(vm)
                            3 -> ScheduleSettingsScreen(
                                vm = vm,
                                onClose = null,
                                onOpenHolidays = { showHolidaySettings = true },
                            )
                            else -> ProfileScreen(
                                vm = vm,
                                onOpenEvaluations = {
                                    if (sessionExpired && vm.evaluations.value.data == null) {
                                        reopenEvaluationsAfterLogin = true
                                        vm.requestLogin()
                                    } else {
                                        showEvaluations = true
                                    }
                                },
                                onOpenCurriculum = { showCurriculum = true },
                                onOpenPortal = {
                                    if (sessionExpired) {
                                        reopenPortalAfterLogin = true
                                        vm.requestLogin()
                                    } else {
                                        showPortal = true
                                    }
                                },
                                onOpenScheduleSettings = { tab = 3 },
                            )
                        }
                    }
                }
            }

            updateState.available?.let { info ->
                UpdateDialog(
                    info = info,
                    state = updateState,
                    onStartDownload = { vm.startUpdateDownload() },
                    onDismiss = { vm.dismissUpdateDialog() },
                    onIgnore = { vm.ignoreCurrentUpdate() },
                )
            }
        }
    }
}

@Composable
private fun UpdateDialog(
    info: UpdateInfo,
    state: UpdateState,
    onStartDownload: () -> Unit,
    onDismiss: () -> Unit,
    onIgnore: () -> Unit,
) {
    val ctx = LocalContext.current
    val browserUrl = UpdateLogic.selectDownloadUrls(info).firstOrNull()
    val sizeText = UpdateLogic.formatByteSize(info.sizeBytes)

    AlertDialog(
        onDismissRequest = {
            if (!state.forced && !state.downloading) onDismiss()
        },
        title = {
            Text(if (state.forced) "发现重要更新 v${info.versionName}" else "发现新版本 v${info.versionName}")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (sizeText.isNotBlank()) {
                    Text(
                        "安装包大小：$sizeText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (info.releaseNotes.isNotBlank()) {
                    Text(info.releaseNotes, style = MaterialTheme.typography.bodyMedium)
                }
                if (state.downloading) {
                    Spacer(Modifier.height(4.dp))
                    if (state.totalBytes > 0L) {
                        val progress = (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        val dlText = UpdateLogic.formatByteSize(state.downloadedBytes).ifBlank { "0 B" }
                        val totalText = UpdateLogic.formatByteSize(state.totalBytes)
                        Text(
                            "正在下载：$dlText / $totalText (${(progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        val dlText = UpdateLogic.formatByteSize(state.downloadedBytes)
                        Text(
                            if (dlText.isNotBlank()) "正在下载：$dlText" else "正在下载更新包…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (state.downloadedApkPath != null) {
                    Text(
                        "安装包已下载完成，点击“立即安装”即可更新。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (!state.error.isNullOrBlank()) {
                    Text(
                        state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            val path = state.downloadedApkPath
            if (path != null) {
                Button(onClick = {
                    val updater = App.instance.updater
                    if (!updater.canInstallPackages(ctx)) {
                        Toast.makeText(
                            ctx,
                            "请先允许安装未知应用，开启后返回再点击立即安装",
                            Toast.LENGTH_LONG,
                        ).show()
                        runCatching { ctx.startActivity(updater.buildInstallPermissionIntent(ctx)) }
                    } else {
                        runCatching {
                            ctx.startActivity(updater.buildInstallApkIntent(ctx, File(path)))
                        }.onFailure {
                            Toast.makeText(ctx, "无法调起安装器，请尝试浏览器下载", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("立即安装") }
            } else if (!state.downloading) {
                Button(onClick = onStartDownload) { Text("立即下载") }
            }
        },
        dismissButton = {
            if (browserUrl != null) {
                TextButton(onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browserUrl)))
                    }
                }) { Text("浏览器下载") }
            }
            if (!state.forced && !state.downloading) {
                TextButton(onClick = onIgnore) { Text("忽略此版本") }
                TextButton(onClick = onDismiss) { Text("稍后再说") }
            }
        },
    )
}
