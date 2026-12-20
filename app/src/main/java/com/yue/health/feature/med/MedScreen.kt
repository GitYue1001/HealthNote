package com.yue.health.feature.med

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.yue.health.core.design.HealthTopBar
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.MedAmber
import com.yue.health.core.design.bindField
import com.yue.health.core.design.enterKeyAsFormAction
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus

/**
 * 药品 Tab（1.8.0）：顶部「药箱 / 过敏」分段；
 * 药箱 = 搜索 + 已过期 / 临期 / 有效分组卡片；过敏 = 类型筛选 + 重度置顶列表。
 */
@Composable
fun MedScreen(
    onOpenSettings: () -> Unit,
    onOpenMedication: (Long) -> Unit,
    onAddMedication: () -> Unit
) {
    val vm: MedViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val inBox by vm.section.collectAsStateWithLifecycle()
    val allergies by vm.allergies.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

    var editingAllergy by remember { mutableStateOf<AllergyRecord?>(null) }
    var addingAllergy by remember { mutableStateOf(false) }
    var deletingAllergy by remember { mutableStateOf<AllergyRecord?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        HealthTopBar(title = "药品", onOpenSettings = onOpenSettings)
        Column(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                ChoiceChip(label = "药箱", selected = inBox, modifier = Modifier.fillMaxWidth(), onClick = { vm.section.value = true })
            }
            Box(modifier = Modifier.weight(1f)) {
                ChoiceChip(label = "过敏", selected = !inBox, modifier = Modifier.fillMaxWidth(), onClick = { vm.section.value = false })
            }
        }
        Spacer(Modifier.height(10.dp))

        if (inBox) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索药名 / 通用名 / 病症用途", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors()
            )
            Spacer(Modifier.height(10.dp))

            if (state.box.isEmpty() && !state.loading) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("药箱还是空的", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "点下方「添加药物」录入家庭药箱；按有效期分组并提醒临期 / 过期批次。" +
                                "过敏记录在顶部「过敏」里维护，录入药物时会自动做过敏原提示。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                val groups = listOf(
                    ExpiryStatus.EXPIRED to "已过期",
                    ExpiryStatus.SOON to "临期",
                    ExpiryStatus.VALID to "有效"
                )
                groups.forEach { (status, label) ->
                    val items = state.box.filter { it.status == status }
                    if (items.isNotEmpty()) {
                        item(key = "header_$status") {
                            Text(
                                text = "$label · ${items.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = when (status) {
                                    ExpiryStatus.EXPIRED -> MaterialTheme.colorScheme.error
                                    ExpiryStatus.SOON -> MedAmber
                                    ExpiryStatus.VALID -> com.yue.health.core.design.BodyTeal
                                },
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(items.size, key = { items[it].medication.id }) { index ->
                            val entry = items[index]
                            MedBoxCard(
                                entry = entry,
                                onClick = { onOpenMedication(entry.medication.id) }
                            )
                        }
                    }
                }
            }

            InkPillButton(
                text = "添加药物",
                onClick = onAddMedication,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            )
        } else {
            // ---- 过敏 ----
            val drugAllergies = allergies.filter { it.type == AllergyType.DRUG }
                .sortedWith(compareByDescending<AllergyRecord> { it.severity.rank }.thenByDescending { it.confirmedDate })
            val otherAllergies = allergies.filter { it.type != AllergyType.DRUG }
                .sortedWith(compareByDescending<AllergyRecord> { it.severity.rank }.thenByDescending { it.confirmedDate })

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                if (allergies.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Text("还没有过敏记录", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "记录药物 / 食物 / 环境过敏原与反应；重度置顶高亮，供日常自查。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (drugAllergies.isNotEmpty()) {
                    item { Text("药物过敏 · ${drugAllergies.size}", style = MaterialTheme.typography.labelLarge, color = MedAmber) }
                    items(drugAllergies.size, key = { drugAllergies[it].id }) { i ->
                        AllergyCard(drugAllergies[i], onEdit = { editingAllergy = it }, onDelete = { deletingAllergy = it })
                    }
                }
                if (otherAllergies.isNotEmpty()) {
                    item { Text("其他过敏 · ${otherAllergies.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(otherAllergies.size, key = { otherAllergies[it].id }) { i ->
                        AllergyCard(otherAllergies[i], onEdit = { editingAllergy = it }, onDelete = { deletingAllergy = it })
                    }
                }
            }

            InkPillButton(
                text = "添加过敏记录",
                onClick = { addingAllergy = true },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            )
        }
        }
    }

    // 过敏编辑弹窗
    if (addingAllergy || editingAllergy != null) {
        AllergyEditDialog(
            initial = editingAllergy,
            onDismiss = { addingAllergy = false; editingAllergy = null },
            onConfirm = { id, type, allergen, reaction, severity, date, note ->
                vm.saveAllergy(id, type, allergen, reaction, severity, date, note)
                addingAllergy = false
                editingAllergy = null
            }
        )
    }

    deletingAllergy?.let { record ->
        AlertDialog(
            onDismissRequest = { deletingAllergy = null },
            title = { Text("删除这条过敏记录？") },
            text = { Text("「${record.allergen}」（${record.severity.label}）删除后不可恢复。") },
            confirmButton = {
                TextButton(onClick = { vm.deleteAllergy(record.id); deletingAllergy = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingAllergy = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun MedBoxCard(entry: MedBoxEntry, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val med = entry.medication
    val nearest = entry.batches.minByOrNull { it.expiryDate }
    HealthCard(onClick = onClick, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(med.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val subtitle = buildString {
                    if (med.dosageForm.isNotBlank()) append(med.dosageForm)
                    if (med.usageDesc.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(med.usageDesc)
                    }
                }
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = when {
                        nearest == null -> "暂无批次"
                        else -> expiryNoticeText("最近批次", nearest.expiryDate, java.time.LocalDate.now())
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (entry.status) {
                        ExpiryStatus.EXPIRED -> scheme.error
                        ExpiryStatus.SOON -> MedAmber
                        ExpiryStatus.VALID -> scheme.onSurfaceVariant
                    }
                )
            }
            Text(
                text = "${entry.batches.size} 批",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AllergyCard(
    record: AllergyRecord,
    onEdit: (AllergyRecord) -> Unit,
    onDelete: (AllergyRecord) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val severe = record.severity.rank >= AllergySeverity.SEVERE.rank
    Surface(
        onClick = { },
        shape = RoundedCornerShape(20.dp),
        color = if (severe) scheme.errorContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(record.allergen, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = if (severe) scheme.error.copy(alpha = 0.15f) else scheme.surfaceVariant) {
                        Text(
                            text = record.severity.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (severe) scheme.error else scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                val meta = buildString {
                    append(record.type.label)
                    if (record.reaction.isNotBlank()) append(" · ${record.reaction}")
                    if (record.confirmedDate != null) append(" · ${record.confirmedDate} 确认")
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { onEdit(record) }) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { onDelete(record) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun AllergyEditDialog(
    initial: AllergyRecord?,
    onDismiss: () -> Unit,
    onConfirm: (Long, AllergyType, String, String, AllergySeverity, java.time.LocalDate?, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var type by remember { mutableStateOf(initial?.type ?: AllergyType.DRUG) }
    var severity by remember { mutableStateOf(initial?.severity ?: AllergySeverity.MILD) }
    var allergen by remember { mutableStateOf(initial?.allergen ?: "") }
    var reaction by remember { mutableStateOf(initial?.reaction ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var dateText by remember { mutableStateOf(initial?.confirmedDate?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加过敏记录" else "编辑过敏记录") },
        text = {
            // 弹窗内创建：回车顺序 过敏原(0) → 反应(1) → 确认时间(2) → 备注(3)
            val form = rememberFormFocus()
            val allergenForm = form.bindField(0)
            val reactionForm = form.bindField(1)
            val dateForm = form.bindField(2)
            val noteForm = form.bindField(3)
            Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState())) {
                Text("类型", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    AllergyType.entries.forEach { t ->
                        ChoiceChip(label = t.label, selected = type == t, onClick = { type = t })
                    }
                }
                Text("严重程度", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    AllergySeverity.entries.forEach { s ->
                        ChoiceChip(label = s.label, selected = severity == s, onClick = { severity = s })
                    }
                }
                OutlinedTextField(
                    value = allergen, onValueChange = { allergen = it },
                    label = { Text("过敏原（必填）") }, singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth().formField(allergenForm),
                    keyboardOptions = formImeOptions(allergenForm),
                    keyboardActions = formImeActions(allergenForm)
                )
                OutlinedTextField(
                    value = reaction, onValueChange = { reaction = it },
                    label = { Text("反应（如皮疹 / 腹泻）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).formField(reactionForm),
                    keyboardOptions = formImeOptions(reactionForm),
                    keyboardActions = formImeActions(reactionForm)
                )
                OutlinedTextField(
                    value = dateText, onValueChange = { dateText = it },
                    label = { Text("确认时间（可选，yyyy-MM-dd）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).formField(dateForm),
                    keyboardOptions = formImeOptions(dateForm),
                    keyboardActions = formImeActions(dateForm)
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).formField(noteForm).enterKeyAsFormAction(noteForm),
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
                if (allergen.isBlank()) {
                    error = "请填写过敏原"
                } else {
                    val date = dateText.trim().takeIf { it.isNotEmpty() }?.let {
                        runCatching { java.time.LocalDate.parse(it) }.getOrNull()
                    }
                    if (!dateText.trim().isEmpty() && date == null) {
                        error = "日期格式应为 yyyy-MM-dd"
                    } else {
                        error = null
                        onConfirm(initial?.id ?: 0L, type, allergen, reaction, severity, date, note)
                    }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
