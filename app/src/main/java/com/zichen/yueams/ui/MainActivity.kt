package com.zichen.yueams.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zichen.yueams.ui.theme.YuTheme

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
    var showPortal by rememberSaveable { mutableStateOf(false) }
    var showHolidaySettings by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    when {
        showOnboarding -> OnboardingScreen(vm)
        needLogin -> LoginScreen(
            canCancel = true,
            onCancel = { vm.cancelLogin() },
            onLoggedIn = { vm.onLoggedIn() },
        )
        showPortal -> PortalScreen(onClose = { showPortal = false })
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
                Column(Modifier.padding(pad).fillMaxSize()) {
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
                                onOpenPortal = { showPortal = true },
                                onOpenScheduleSettings = { tab = 3 },
                            )
                        }
                    }
                }
            }
        }
    }
}
