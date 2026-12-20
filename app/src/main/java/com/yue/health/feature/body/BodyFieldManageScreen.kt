package com.yue.health.feature.body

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.ChoiceChip
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.bindField
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus

/**
 * 字段管理页（方案 §3.2）：
 * 列出 7 项预设字段与自定义字段；预设字段仅展示不可删除，自定义字段可新增 / 删除（删除会连同该字段全部历史数据）。
 */
@Composable
fun BodyFieldManageScreen(
    onBack: () -> Unit,
    vm: BodyViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<BodyField?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }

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
            Text(text = "字段管理", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "预设字段不可删除；可以新增自定义字段（如臂围、体脂率），自定义字段可随时删除，删除时会同时删除它的全部历史数据。首页卡片顺序可在身体主页长按卡片拖动调整。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            state.fields.forEach { field ->
                HealthCard(
                    contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = field.name, style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.size(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = scheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (field.isPreset) "预设" else "自定义",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "单位 ${field.unit} · ${decimalsLabel(field.decimals)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        if (!field.isPreset) {
                            IconButton(onClick = { pendingDelete = field }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除字段",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.size(12.dp))
                        }
                    }
                }
            }
            if (deleteError != null) {
                Text(
                    text = deleteError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
            }
            Spacer(Modifier.height(4.dp))
            InkPillButton(
                text = "＋ 新增字段",
                onClick = { showAddDialog = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showAddDialog) {
        AddFieldDialog(
            existingFields = state.fields,
            onDismiss = { showAddDialog = false },
            onAdd = { name, unit, decimals, onResult ->
                vm.addField(name, unit, decimals, onResult)
            },
            onSuccess = { showAddDialog = false }
        )
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除字段「${del.name}」？") },
            text = { Text("该字段的全部历史数据将一并删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    vm.deleteField(del.id) { err -> deleteError = err }
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

private fun decimalsLabel(decimals: Int): String = when (decimals) {
    0 -> "整数"
    1 -> "1 位小数"
    2 -> "2 位小数"
    else -> "$decimals 位小数"
}

@Composable
private fun AddFieldDialog(
    existingFields: List<BodyField>,
    onDismiss: () -> Unit,
    onAdd: (name: String, unit: String, decimals: Int, onResult: (String?) -> Unit) -> Unit,
    onSuccess: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var decimals by remember { mutableStateOf(1) }
    var error by remember { mutableStateOf<String?>(null) }
    val decimalsOptions = listOf(0 to "整数", 1 to "1 位小数", 2 to "2 位小数")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增字段") },
        text = {
            // 弹窗内创建：回车顺序 字段名称(0) → 单位(1)
            val form = rememberFormFocus()
            val nameForm = form.bindField(0)
            val unitForm = form.bindField(1)
            Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState())) {
                Text(
                    text = "名称和单位会显示在记录表单、指标卡和趋势图里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= CUSTOM_FIELD_MAX_NAME) {
                            name = it
                            error = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth().formField(nameForm),
                    singleLine = true,
                    label = { Text("字段名称") },
                    placeholder = { Text("如 臂围") },
                    keyboardOptions = formImeOptions(nameForm),
                    keyboardActions = formImeActions(nameForm),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = scheme.onSurface,
                        unfocusedBorderColor = scheme.outline
                    )
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = unit,
                    onValueChange = {
                        if (it.length <= CUSTOM_FIELD_MAX_UNIT) {
                            unit = it
                            error = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth().formField(unitForm),
                    singleLine = true,
                    label = { Text("单位") },
                    placeholder = { Text("如 cm、kg、%") },
                    keyboardOptions = formImeOptions(unitForm),
                    keyboardActions = formImeActions(unitForm),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = scheme.onSurface,
                        unfocusedBorderColor = scheme.outline
                    )
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "小数位",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    decimalsOptions.forEach { (value, label) ->
                        ChoiceChip(
                            label = label,
                            selected = decimals == value,
                            onClick = { decimals = value }
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val localError = validateNewField(name, unit, decimals, existingFields)
                if (localError != null) {
                    error = localError
                    return@TextButton
                }
                onAdd(name, unit, decimals) { err ->
                    if (err == null) onSuccess() else error = err
                }
            }) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
