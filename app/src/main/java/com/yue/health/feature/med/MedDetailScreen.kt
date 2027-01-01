package com.yue.health.feature.med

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.yue.health.core.design.MedAmber
import com.yue.health.core.design.bindField
import com.yue.health.core.design.enterKeyAsFormAction
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 药物详情页（1.8.0）：药物信息、批次管理（增 / 改 / 删）、记一次用药、日志列表。
 */
@Composable
fun MedDetailScreen(
    medicationId: Long,
    onBack: () -> Unit,
    onEditMedication: (Long) -> Unit
) {
    val vm: MedViewModel = viewModel()
    val defaultDays by vm.defaultRemindDays.collectAsStateWithLifecycle()
    val batches by vm.observeBatches(medicationId).collectAsStateWithLifecycle(initialValue = emptyList())
    val logs by vm.observeLogs(medicationId).collectAsStateWithLifecycle(initialValue = emptyList())
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    val medication = uiState.box.firstOrNull { it.medication.id == medicationId }?.medication
    var editingBatch by remember { mutableStateOf<MedicationBatch?>(null) }
    var addingBatch by remember { mutableStateOf(false) }
    var deletingBatch by remember { mutableStateOf<MedicationBatch?>(null) }
    var loggingDose by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = medication?.name ?: "药物详情",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = medication?.let { medicationSummary(it) }.orEmpty()
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { onEditMedication(medicationId) }) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑药物")
            }
        }
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            item {
                if (medication != null) {
                    MedInfoCard(medication)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InkPillButton(text = "记一次", onClick = { loggingDose = true }, modifier = Modifier.weight(1f))
                    InkPillButton(text = "添加批次", onClick = { addingBatch = true }, modifier = Modifier.weight(1f))
                }
            }
            item {
                Text("批次 · ${batches.size}", style = MaterialTheme.typography.labelLarge, color = MedAmber)
            }
            items(batches.size, key = { "batch_${batches[it].id}" }) { index ->
                val batch = batches[index]
                val status = expiryStatus(batch.expiryDate, LocalDate.now(), effectiveRemindDays(batch, defaultDays))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = expiryNoticeText("本批次", batch.expiryDate, LocalDate.now()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = when (status) {
                                    ExpiryStatus.EXPIRED -> scheme.error
                                    ExpiryStatus.SOON -> MedAmber
                                    ExpiryStatus.VALID -> scheme.onSurface
                                }
                            )
                            Spacer(Modifier.height(3.dp))
                            val meta = buildString {
                                if (batch.quantity > 0) {
                                    append("剩 ${formatQuantity(batch.quantity)}${batch.unit}")
                                }
                                if (batch.storageLocation.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(batch.storageLocation)
                                }
                                append(" · 提前 ${effectiveRemindDays(batch, defaultDays)} 天提醒")
                                if (batch.note.isNotBlank()) {
                                    append(" · ${batch.note}")
                                }
                            }
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { editingBatch = batch }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "编辑批次", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { deletingBatch = batch }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除批次", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            item {
                Text("用药日志 · ${logs.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            }
            if (logs.isEmpty()) {
                item {
                    Text(
                        "还没有记录；点上方「记一次」可留档（可选功能）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else {
                items(logs.size, key = { "log_${logs[it].id}" }) { index ->
                    val log = logs[index]
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.takenAtMillis.atLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (log.dose.isNotBlank() || log.note.isNotBlank()) {
                                Text(
                                    text = listOf(log.dose, log.note).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { vm.deleteLog(log.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除日志", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // 批次编辑弹窗
    if (addingBatch || editingBatch != null) {
        BatchEditDialog(
            initial = editingBatch,
            medicationId = medicationId,
            defaultRemindDays = defaultDays,
            onDismiss = { addingBatch = false; editingBatch = null },
            onConfirm = { batch ->
                vm.saveBatch(batch)
                addingBatch = false
                editingBatch = null
            }
        )
    }

    deletingBatch?.let { batch ->
        AlertDialog(
            onDismissRequest = { deletingBatch = null },
            title = { Text("删除这个批次？") },
            text = { Text("有效期 ${batch.expiryDate} 的批次删除后不可恢复（用药日志保留）。") },
            confirmButton = {
                TextButton(onClick = { vm.deleteBatch(batch.id); deletingBatch = null }) {
                    Text("删除", color = scheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingBatch = null }) { Text("取消") } }
        )
    }

    // 记一次：剂量弹窗
    if (loggingDose) {
        var dose by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { loggingDose = false },
            title = { Text("记一次用药") },
            text = {
                // 弹窗内创建：回车顺序 剂量(0) → 备注(1)
                val form = rememberFormFocus()
                val doseForm = form.bindField(0)
                val noteForm = form.bindField(1)
                Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = dose, onValueChange = { dose = it },
                        label = { Text("剂量（如 1 粒 / 10ml）") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().formField(doseForm),
                        keyboardOptions = formImeOptions(doseForm),
                        keyboardActions = formImeActions(doseForm)
                    )
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("备注（可选）") },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).formField(noteForm).enterKeyAsFormAction(noteForm),
                        keyboardOptions = formImeOptions(noteForm),
                        keyboardActions = formImeActions(noteForm)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.addLog(medicationId, 0L, System.currentTimeMillis(), dose, note)
                    loggingDose = false
                }) { Text("记录") }
            },
            dismissButton = { TextButton(onClick = { loggingDose = false }) { Text("取消") } }
        )
    }
}

/** 药物信息卡（1.18.0）：显示在「记一次 / 添加批次」上方；标签与内容垂直居中，未填写显示灰色占位。 */
@Composable
private fun MedInfoCard(med: Medication) {
    HealthCard(contentPadding = PaddingValues(16.dp)) {
        Text("药物信息", style = MaterialTheme.typography.labelLarge, color = MedAmber)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MedInfoRow("通用名", med.genericName)
            MedInfoRow("用途", med.usageDesc)
            MedInfoRow("用量", med.dosage)
            MedInfoRow("剂型", med.dosageForm)
            MedInfoRow("备注", med.note)
        }
    }
}

@Composable
private fun MedInfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
        Text(
            text = value.ifBlank { "未填写" },
            style = MaterialTheme.typography.bodyMedium,
            color = if (value.isBlank()) scheme.onSurfaceVariant.copy(alpha = 0.6f) else scheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatQuantity(q: Double): String =
    if (q == q.toLong().toDouble()) q.toLong().toString() else q.toString()

private fun Long.atLocalDateTime(): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneId.systemDefault())

@Composable
private fun BatchEditDialog(
    initial: MedicationBatch?,
    medicationId: Long,
    defaultRemindDays: Int,
    onDismiss: () -> Unit,
    onConfirm: (MedicationBatch) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var quantity by remember { mutableStateOf(initial?.let { formatQuantity(it.quantity) } ?: "1") }
    var unit by remember { mutableStateOf(initial?.unit ?: "盒") }
    var expiryText by remember { mutableStateOf(initial?.expiryDate?.toString() ?: "") }
    var purchaseText by remember { mutableStateOf(initial?.purchaseDate?.toString() ?: "") }
    var storage by remember { mutableStateOf(initial?.storageLocation ?: "") }
    var remindDays by remember { mutableStateOf(initial?.remindDaysBefore?.takeIf { it > 0 } ?: defaultRemindDays) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var showExpiryPicker by remember { mutableStateOf(false) }
    var showPurchasePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加批次" else "编辑批次") },
        text = {
            // 弹窗内创建：回车顺序 数量(0) → 单位(1) → 有效期(2) → 购买日期(3) → 存放位置(4) → 备注(5)
            val form = rememberFormFocus()
            val quantityForm = form.bindField(0)
            val unitForm = form.bindField(1)
            val expiryForm = form.bindField(2)
            val purchaseForm = form.bindField(3)
            val storageForm = form.bindField(4)
            val noteForm = form.bindField(5)
            Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity, onValueChange = { quantity = it },
                        label = { Text("数量") }, singleLine = true,
                        modifier = Modifier.weight(1f).formField(quantityForm),
                        keyboardOptions = formImeOptions(quantityForm),
                        keyboardActions = formImeActions(quantityForm)
                    )
                    OutlinedTextField(
                        value = unit, onValueChange = { unit = it },
                        label = { Text("单位") }, singleLine = true,
                        modifier = Modifier.weight(1f).formField(unitForm),
                        keyboardOptions = formImeOptions(unitForm),
                        keyboardActions = formImeActions(unitForm)
                    )
                }
                OutlinedTextField(
                    value = expiryText, onValueChange = { expiryText = it; error = null },
                    label = { Text("有效期（必填）") }, singleLine = true,
                    isError = error != null,
                    trailingIcon = {
                        IconButton(onClick = { showExpiryPicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "选择有效期")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).formField(expiryForm),
                    keyboardOptions = formImeOptions(expiryForm),
                    keyboardActions = formImeActions(expiryForm)
                )
                OutlinedTextField(
                    value = purchaseText, onValueChange = { purchaseText = it; error = null },
                    label = { Text("购买日期（可选）") }, singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { showPurchasePicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = "选择购买日期")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().formField(purchaseForm),
                    keyboardOptions = formImeOptions(purchaseForm),
                    keyboardActions = formImeActions(purchaseForm)
                )
                Text(
                    text = "支持 2026-03-01 / 2026.3.1 / 20260301 / 2026年3月 等",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = storage, onValueChange = { storage = it },
                    label = { Text("存放位置（可选）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).formField(storageForm),
                    keyboardOptions = formImeOptions(storageForm),
                    keyboardActions = formImeActions(storageForm)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Text(
                        text = "临期提醒提前",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { remindDays = (remindDays - 5).coerceAtLeast(1) }) { Text("−") }
                    Text("$remindDays 天", style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { remindDays = (remindDays + 5).coerceAtMost(365) }) { Text("+") }
                }
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).formField(noteForm).enterKeyAsFormAction(noteForm),
                    keyboardOptions = formImeOptions(noteForm),
                    keyboardActions = formImeActions(noteForm)
                )
                if (error != null) {
                    Text(error!!, color = scheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val expiry = parseFlexibleDate(expiryText)
                if (expiry == null) {
                    error = "日期无法识别，可输入 2026-03-01 / 20260301 / 2026年3月 等"
                } else {
                    val qty = quantity.trim().toDoubleOrNull() ?: 0.0
                    val purchaseTextTrimmed = purchaseText.trim()
                    val purchase = if (purchaseTextTrimmed.isEmpty()) {
                        null
                    } else {
                        parseFlexibleDate(purchaseTextTrimmed)
                    }
                    if (purchaseTextTrimmed.isNotEmpty() && purchase == null) {
                        error = "购买日期无法识别，可输入 2026-03-01 / 20260301 等"
                    } else {
                        onConfirm(
                            MedicationBatch(
                                id = initial?.id ?: 0L,
                                medicationId = medicationId,
                                quantity = qty,
                                unit = unit.trim(),
                                expiryDate = expiry,
                                purchaseDate = purchase,
                                storageLocation = storage.trim(),
                                remindDaysBefore = remindDays,
                                note = note.trim()
                            )
                        )
                    }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )

    // 有效期日历：允许选未来日期
    if (showExpiryPicker) {
        com.yue.health.core.design.HealthDatePickerDialog(
            initial = parseFlexibleDate(expiryText) ?: LocalDate.now(),
            allowFuture = true,
            onDismiss = { showExpiryPicker = false },
            onConfirm = {
                expiryText = it.toString()
                error = null
                showExpiryPicker = false
            }
        )
    }

    // 购买日期日历：只允许选过去
    if (showPurchasePicker) {
        com.yue.health.core.design.HealthDatePickerDialog(
            initial = parseFlexibleDate(purchaseText),
            allowFuture = false,
            onDismiss = { showPurchasePicker = false },
            onConfirm = {
                purchaseText = it.toString()
                error = null
                showPurchasePicker = false
            }
        )
    }
}
