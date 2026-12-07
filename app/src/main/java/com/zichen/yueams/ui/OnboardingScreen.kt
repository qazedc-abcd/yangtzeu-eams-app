package com.zichen.yueams.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    val pager = rememberPagerState(initialPage = 0) { 3 }
    val scope = rememberCoroutineScope()
    val config by vm.scheduleConfig.collectAsState()

    Scaffold { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { vm.finishOnboarding(openLogin = false) }) {
                    Text("跳过，先离线体验")
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> WelcomeStep()
                    1 -> LoginGuideStep()
                    else -> QuickPrefsStep(
                        morningEnabled = config.morningStudy.enabled,
                        eveningEnabled = config.eveningStudy.enabled,
                        onMorningChange = {
                            vm.updateScheduleConfig(config.copy(morningStudy = config.morningStudy.copy(enabled = it)))
                        },
                        onEveningChange = {
                            vm.updateScheduleConfig(config.copy(eveningStudy = config.eveningStudy.copy(enabled = it)))
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(3) { idx ->
                        val active = pager.currentPage == idx
                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }
                if (pager.currentPage < 2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (pager.currentPage > 0) {
                            OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                                Text("上一步")
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                            Text("下一步")
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.finishOnboarding(openLogin = true) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("前往登录并同步课表")
                        }
                        OutlinedButton(
                            onClick = { vm.finishOnboarding(openLogin = false) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("先进入离线界面（稍后再登录）")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.DateRange,
            null,
            Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(20.dp))
        Text("欢迎使用长大教务", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "为长江大学教务系统（aTrust + EAMS）打造的轻量离线优先客户端。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        GuideCard(
            title = "离线优先，夜间可用",
            body = "启动默认直接展示本地缓存，不自动抓全量。即使在晚上 23:00 后服务器关闭，依然可以随时查看课表。需要更新数据时，到「我的 → 刷新缓存数据」手动同步即可。",
        )
    }
}

@Composable
private fun LoginGuideStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            Icons.Default.Lock,
            null,
            Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text("登录前的小提示", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        GuideCard(
            title = "aTrust 统一身份认证（单点直达）",
            body = "使用学校统一身份认证登录（如遇短信验证请按提示完成，不可跳过）。登录后会自动通过 aTrust 门户里的「教务系统」免密进入，一般无需第二道密码。",
        )
        GuideCard(
            title = "偶发教务独立登录（备用）",
            body = "若单点跳转偶发进入教务独立登录页，App 会自动弹出原生登录表单。注意教务独立密码与统一认证不同，初始密码请查看辅导员通知。",
        )
    }
}

@Composable
private fun QuickPrefsStep(
    morningEnabled: Boolean,
    eveningEnabled: Boolean,
    onMorningChange: (Boolean) -> Unit,
    onEveningChange: (Boolean) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(
            Icons.Default.Info,
            null,
            Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text("作息与自习设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "已内置长江大学 5 大节默认上课时间（08:00 起），进入后可随时在课表设置里自定义每节课时间与第一周日期。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("开启早自习（大一常用）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("默认 周一至周五 07:20-07:55", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = morningEnabled, onCheckedChange = onMorningChange)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("开启晚自习（大一常用）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("默认 周日、周一至周四 19:00-21:00（与课程冲突时以课程为主）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = eveningEnabled, onCheckedChange = onEveningChange)
                }
            }
        }
    }
}

@Composable
private fun GuideCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
