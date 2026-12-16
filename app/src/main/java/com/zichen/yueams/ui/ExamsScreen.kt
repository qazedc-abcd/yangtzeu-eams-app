package com.zichen.yueams.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zichen.yueams.data.TableData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamsScreen(vm: AppViewModel) {
    val batches by vm.examBatches.collectAsState()
    val exams by vm.exams.collectAsState()
    val selectedBatch by vm.selectedBatch.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val semesterId by vm.semesterId.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("考试安排") },
                actions = {
                    IconButton(onClick = { vm.refreshAllCache() }) { Icon(Icons.Default.Refresh, "刷新") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (batches.loading || exams.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                semesters?.semesters?.let { SemesterChip(it, semesterId) { id -> vm.selectSemester(id) } }
            }
            val batchList = batches.data.orEmpty()
            if (batchList.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(batchList, key = { it.id }) { b ->
                        FilterChip(
                            selected = b.id == selectedBatch,
                            onClick = { vm.selectBatch(b.id) },
                            label = { Text(b.name) },
                        )
                    }
                }
            }
            LoadNotice(batches) { vm.refreshAllCache() }
            if (batches.error == null) LoadNotice(exams) { vm.refreshAllCache() }

            val t = exams.data
            if (t == null || t.rows.isEmpty()) {
                if (!batches.loading && !exams.loading) {
                    EmptyState(Icons.Default.Edit, "暂无考试安排", "考场信息发布后会在这里显示")
                }
            } else {
                ExamList(t)
            }
        }
    }
}

@Composable
private fun ExamList(t: TableData) {
    val nameCol = t.col("课程名称")
    val typeCol = t.col("考试类别", "考试形式")
    val dateCol = t.col("考试日期")
    val timeCol = t.col("考试安排", "考试时间")
    val roomCol = t.col("考试地点", "考场")
    val seatCol = t.col("考场座位号", "座位号")
    val statusCol = t.col("考试情况")
    val remarkCol = t.col("其它说明", "备注")

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(t.rows) { r ->
            val name = t.cell(r, nameCol).ifBlank { r.firstOrNull().orEmpty() }
            val date = t.cell(r, dateCol)
            val time = t.cell(r, timeCol)
            val room = t.cell(r, roomCol)
            val seat = t.cell(r, seatCol)
            val type = t.cell(r, typeCol)
            val status = t.cell(r, statusCol)
            val remark = t.cell(r, remarkCol)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (seat.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    "${seat}号座",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    val whenText = listOf(date, time).filter { it.isNotBlank() }.joinToString(" ")
                    if (whenText.isNotBlank()) {
                        Text(
                            whenText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (room.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Place,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.height(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(room, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    val meta = listOf(type, status, remark).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
