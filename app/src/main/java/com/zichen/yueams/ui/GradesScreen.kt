package com.zichen.yueams.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zichen.yueams.data.TableData

private val SCORE_COLS = arrayOf("最终", "最终成绩", "总评成绩", "总评", "成绩")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradesScreen(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val grades by vm.grades.collectAsState()
    val history by vm.history.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val semesterId by vm.semesterId.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()

    LaunchedEffect(tab) {
        if (tab == 1 && history.data == null && !history.loading && syncMessage == null) vm.refreshHistory()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("成绩") },
                actions = {
                    IconButton(onClick = { vm.refreshAllCache() }) {
                        Icon(Icons.Default.Refresh, "刷新")
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf("按学期", "全部学期").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = tab == i, onClick = { tab = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(label) }
                }
            }
            if (tab == 0) {
                Row(Modifier.padding(horizontal = 16.dp)) {
                    semesters?.semesters?.let { SemesterChip(it, semesterId) { id -> vm.selectSemester(id) } }
                }
                if (grades.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LoadNotice(grades) { vm.refreshAllCache() }
                val t = grades.data
                if (t == null || t.rows.isEmpty()) {
                    if (!grades.loading) EmptyState(Icons.Default.Star, "该学期暂无成绩", "成绩发布后点击右上角刷新即可看到")
                } else GradeList(t, PaddingValues(16.dp))
            } else {
                if (history.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                LoadNotice(history) { vm.refreshAllCache() }
                val h = history.data
                val rows = h?.grades?.rows.orEmpty()
                if (h == null || (rows.isEmpty() && (h.summary?.rows.isNullOrEmpty()))) {
                    if (!history.loading) EmptyState(Icons.Default.Star, "暂无历史成绩")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        h.summary?.takeIf { it.rows.isNotEmpty() }?.let { s ->
                            item { SummaryCard(s) }
                        }
                        h.grades?.let { g ->
                            val termCol = g.col("学年学期")
                            val groups = g.rows.groupBy { g.cell(it, termCol) }.toList().reversed()
                            groups.forEach { (term, list) ->
                                item(key = "h_$term") {
                                    Text(term.ifBlank { "未分组" }, style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                                }
                                items(list) { r -> GradeCard(g, r) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeList(t: TableData, padding: PaddingValues) {
    val credit = t.col("学分")
    val score = t.col(*SCORE_COLS)
    val gpa = t.col("绩点")
    val totalCredit = t.rows.sumOf { t.cell(it, credit).toDoubleOrNull() ?: 0.0 }
    val weighted = t.rows.mapNotNull { r ->
        val c = t.cell(r, credit).toDoubleOrNull(); val g = t.cell(r, gpa).toDoubleOrNull()
        if (c != null && g != null) c to g else null
    }
    val avgGpa = weighted.sumOf { it.first * it.second } / weighted.sumOf { it.first }.takeIf { it > 0 }.let { it ?: 1.0 }

    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceAround) {
                    Stat("课程", "${t.rows.size}")
                    Stat("总学分", "%.1f".format(totalCredit))
                    if (weighted.isNotEmpty()) Stat("学分加权绩点", "%.2f".format(avgGpa))
                    if (score < 0) Stat("成绩列", "未发布")
                }
            }
        }
        items(t.rows) { r -> GradeCard(t, r) }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun GradeCard(t: TableData, r: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    val name = t.cell(r, t.col("课程名称"))
    val category = t.cell(r, t.col("课程类别"))
    val credit = t.cell(r, t.col("学分"))
    val score = t.cell(r, t.col(*SCORE_COLS))
    val gpa = t.cell(r, t.col("绩点"))
    Card(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(listOf(category, credit.takeIf { it.isNotBlank() }?.let { "$it 学分" }, gpa.takeIf { it.isNotBlank() }?.let { "绩点 $it" })
                        .filter { !it.isNullOrBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                if (score.isNotBlank()) Text(score, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold, color = scoreColor(score))
            }
            if (expanded) {
                Spacer(Modifier.padding(top = 8.dp))
                t.headers.forEachIndexed { i, h -> if (h.isNotBlank()) InfoRow(h, t.cell(r, i).ifBlank { "—" }) }
            }
        }
    }
}

@Composable
private fun SummaryCard(s: TableData) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("学期汇总", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val y = s.col("学年度"); val term = s.col("学期"); val n = s.col("必修门数")
            val c = s.col("必修总学分"); val g = s.col("必修平均绩点", "绩点")
            s.rows.forEach { r ->
                Row {
                    Text("${s.cell(r, y)} ${s.cell(r, term)}".trim(), Modifier.weight(1.4f), style = MaterialTheme.typography.bodySmall)
                    Text(s.cell(r, n).let { if (it.isBlank()) "" else "${it}门" }, Modifier.weight(0.7f), style = MaterialTheme.typography.bodySmall)
                    Text(s.cell(r, c).let { if (it.isBlank()) "" else "${it}学分" }, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(s.cell(r, g).let { if (it.isBlank()) "" else "GPA $it" }, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun scoreColor(score: String): Color {
    val v = score.toDoubleOrNull()
    val text = score.trim()
    return when {
        v != null && v < 60 || text in setOf("不及格", "不合格", "F") -> MaterialTheme.colorScheme.error
        v != null && v >= 90 || text in setOf("优秀", "优", "A") -> Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.primary
    }
}
