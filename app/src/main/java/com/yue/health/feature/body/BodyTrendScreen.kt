package com.yue.health.feature.body

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.ChoiceChip
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton
import java.time.format.DateTimeFormatter

private val MD = DateTimeFormatter.ofPattern("MM-dd")
private val FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 身体指标趋势页（方案 §3.2）：顶部字段 chips（预设 + 自定义）+ 范围（30 天 / 90 天 / 1 年 / 全部）
 * + 折线图（点按数据点显示数值）+ 该字段的历史记录列表。
 * 历史列表的删除只会删除该字段当天的数值，不影响同一天的其他字段。
 */
@Composable
fun BodyTrendScreen(
    initialFieldId: Long,
    onBack: () -> Unit,
    vm: BodyViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val today = state.today
    var selectedFieldId by rememberSaveable { mutableStateOf(initialFieldId) }
    val field = state.fields.firstOrNull { it.id == selectedFieldId } ?: state.fields.firstOrNull()
    var rangeName by rememberSaveable { mutableStateOf(TrendRange.D30.name) }
    val range = remember(rangeName) { TrendRange.valueOf(rangeName) }
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetDate by remember { mutableStateOf(today) }
    var pendingDelete by remember { mutableStateOf<BodyValue?>(null) }

    if (field == null) {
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
                Text(text = "身体趋势", style = MaterialTheme.typography.titleLarge)
            }
        }
        return
    }

    var selectedIndex by remember(field.id, range) { mutableStateOf<Int?>(null) }

    val points = remember(state.values, field.id, range, today) {
        trendPoints(state.values, field.id, today, range)
    }
    val history = remember(state.values, field.id, range, today) {
        trendValues(state.values, field.id, today, range)
    }
    val effectiveIndex = selectedIndex?.takeIf { it in points.indices } ?: (points.size - 1).takeIf { it >= 0 }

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
            Text(text = "身体趋势", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // 字段 chips（预设 + 自定义，可横向滚动）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.fields.forEach { f ->
                        ChoiceChip(
                            label = f.name,
                            selected = f.id == field.id,
                            onClick = { selectedFieldId = f.id }
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrendRange.entries.forEach { r ->
                        ChoiceChip(
                            label = r.label,
                            selected = r == range,
                            onClick = { rangeName = r.name }
                        )
                    }
                }
            }
            item {
                HealthCard {
                    if (points.isEmpty()) {
                        Text(
                            text = "该时间范围内还没有${field.name}记录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    } else {
                        val selectedPoint = effectiveIndex?.let { points.getOrNull(it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = field.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                if (selectedPoint != null) {
                                    Text(
                                        text = "${field.format(selectedPoint.value)} ${field.unit}",
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                    Text(
                                        text = selectedPoint.date.format(
                                            if (selectedPoint.date.year == today.year) MD else FULL
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                            val values = points.map { it.value }
                            Text(
                                text = "最高 ${field.format(values.max())} · 最低 ${field.format(values.min())}\n共 ${points.size} 次记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        BodyLineChart(
                            points = points,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            selectedIndex = effectiveIndex,
                            interactive = true,
                            showDots = points.size <= 40,
                            onSelect = { selectedIndex = it }
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = points.first().date.format(MD),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = points.last().date.format(MD),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "点图上的数据点查看当天数值",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (history.isNotEmpty()) {
                item {
                    Text(
                        text = "历史记录（${history.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                items(history, key = { it.id }) { value ->
                    HealthCard(
                        onClick = { sheetDate = value.date; sheetOpen = true },
                        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = value.date.format(
                                        if (value.date.year == today.year) MD else FULL
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                value.note?.takeIf { it.isNotBlank() }?.let { note ->
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = "${field.format(value.value)} ${field.unit}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(onClick = { pendingDelete = value }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
            item {
                InkPillButton(
                    text = "＋ 记录一次",
                    onClick = { sheetDate = today; sheetOpen = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (sheetOpen) {
        BodyRecordEditSheet(
            fields = state.fields,
            values = state.values,
            initialDate = sheetDate,
            onlyFieldId = field.id,
            onDismiss = { sheetOpen = false },
            onSave = { date, inputs, note, onResult ->
                vm.saveDay(date, inputs, note, onResult)
            }
        )
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这条${field.name}记录？") },
            text = { Text("将只删除 ${del.date} 的「${field.name}」数据，当天其他字段不受影响，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteValue(field.id, del.date)
                    pendingDelete = null
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}
