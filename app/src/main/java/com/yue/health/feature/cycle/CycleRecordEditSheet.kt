package com.yue.health.feature.cycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.ChoiceChip
import com.yue.health.core.design.HealthDatePickerDialog
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.SelectableRow
import java.time.LocalDate

/**
 * 经期记录编辑弹层（开始日期、结束日期、流量、备注），新增与编辑共用。
 * 保存校验由 Repository 做（重叠 / 间隔不足 15 天 / 未来日期），错误文案显示在按钮上方。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleRecordEditSheet(
    record: PeriodRecord?,
    onDismiss: () -> Unit,
    onSave: (start: LocalDate, end: LocalDate?, flow: String?, note: String?, onResult: (String?) -> Unit) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    var startDate by remember(record) { mutableStateOf(record?.startDate ?: LocalDate.now()) }
    var endDate by remember(record) { mutableStateOf(record?.endDate) }
    var flow by remember(record) { mutableStateOf(record?.flow) }
    var note by remember(record) { mutableStateOf(record?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = if (record == null) "新增经期记录" else "编辑经期记录",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(12.dp))
            SelectableRow(
                label = "开始日期",
                value = startDate.toString(),
                onClick = { showStartPicker = true }
            )
            HorizontalDivider(color = scheme.outlineVariant)
            SelectableRow(
                label = "结束日期",
                value = endDate?.toString() ?: "未填写（进行中）",
                onClick = { showEndPicker = true },
                valueColor = if (endDate == null) scheme.onSurfaceVariant else scheme.onSurface
            )
            if (endDate != null) {
                TextButton(
                    onClick = { endDate = null; error = null },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("清除结束日期（设为进行中）", style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(color = scheme.outlineVariant)

            Spacer(Modifier.height(14.dp))
            Text(text = "流量", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("LIGHT" to "少", "MEDIUM" to "中", "HEAVY" to "多").forEach { (value, label) ->
                    ChoiceChip(
                        label = label,
                        selected = flow == value,
                        onClick = { flow = if (flow == value) null else value },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(text = "备注", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 200) note = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("可选，最多 200 字") },
                shape = RoundedCornerShape(12.dp),
                minLines = 2,
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.onSurface,
                    unfocusedBorderColor = scheme.outline
                )
            )

            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error!!,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = { showDeleteConfirm = true }) {
                        Text(text = "删除", color = scheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                InkPillButton(
                    text = "保存",
                    onClick = {
                        onSave(startDate, endDate, flow, note) { err ->
                            error = err
                            if (err == null) onDismiss()
                        }
                    }
                )
            }
        }
    }

    if (showStartPicker) {
        HealthDatePickerDialog(
            initial = startDate,
            onDismiss = { showStartPicker = false },
            onConfirm = { picked ->
                startDate = picked
                val currentEnd = endDate
                if (currentEnd != null && currentEnd < picked) endDate = null
                showStartPicker = false
            }
        )
    }
    if (showEndPicker) {
        HealthDatePickerDialog(
            initial = endDate ?: startDate,
            onDismiss = { showEndPicker = false },
            onConfirm = {
                endDate = it
                showEndPicker = false
            },
            minDate = startDate
        )
    }
    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这次经期记录？") },
            text = { Text("${record?.startDate?.fmtMd()} 的经期记录删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }
}
