package com.yue.health.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton

/** 经期记录列表（⋮ → 经期记录）：按开始日倒序，点击编辑，底部新增。 */
@Composable
fun CycleRecordListScreen(
    onBack: () -> Unit,
    vm: CycleViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var sheetOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PeriodRecord?>(null) }
    val records = remember(state.records) { state.records.sortedByDescending { it.startDate } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(text = "经期记录", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.loading && records.isEmpty()) {
                item {
                    Text(
                        text = "还没有经期记录，点下方「新增记录」添加一次。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            items(records, key = { it.id }) { record ->
                HealthCard(onClick = { editing = record; sheetOpen = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (record.endDate == null) {
                                    "${record.startDate.fmtMd()} 起"
                                } else {
                                    "${record.startDate.fmtMd()} ~ ${record.endDate!!.fmtMd()}"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(3.dp))
                            val sub = buildList {
                                add(
                                    if (record.endDate == null) "进行中（未填结束日）"
                                    else "持续 ${record.durationDays(state.settings.periodLength)} 天"
                                )
                                flowLabel(record.flow)?.let { add("流量 $it") }
                            }.joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                            record.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                InkPillButton(
                    text = "新增记录",
                    onClick = { editing = null; sheetOpen = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (sheetOpen) {
        val current = editing
        CycleRecordEditSheet(
            record = current,
            onDismiss = { sheetOpen = false },
            onSave = { start, end, flow, note, onResult ->
                vm.saveRecord(current?.id, start, end, flow, note, onResult)
            },
            onDelete = current?.let { rec ->
                {
                    vm.deleteRecord(rec.id)
                    sheetOpen = false
                }
            }
        )
    }
}
