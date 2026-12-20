package com.yue.health.feature.body

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.FormFieldSpec
import com.yue.health.core.design.HealthDatePickerDialog
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.SelectableRow
import com.yue.health.core.design.bindField
import com.yue.health.core.design.enterKeyAsFormAction
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus
import java.time.LocalDate

private fun inputPattern(decimals: Int): Regex =
    if (decimals <= 0) Regex("^\\d{0,5}$") else Regex("^\\d{0,5}(\\.\\d{0,$decimals})?$")

/**
 * 身体数据记录弹层（按天编辑）：日期 + 字段输入框 + 备注。
 * - [onlyFieldId] 非空（身体界面点某个指标卡 / 趋势页「＋ 记录一次」）：只显示并只提交该指标；
 * - [onlyFieldId] 为空（首页右上角「＋ 记录」）：显示全部字段（7 项预设 + 自定义）；
 * - 选择已有数据的日期时自动带入当天可见字段的数值与备注（字段之间相互独立）；
 * - 全部字段模式：清空某一项并保存只会删除该字段当天的数据，其他字段不受影响；
 * - 所有可见字段均留空时不允许保存。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyRecordEditSheet(
    fields: List<BodyField>,
    values: List<BodyValue>,
    initialDate: LocalDate,
    onlyFieldId: Long? = null,
    onDismiss: () -> Unit,
    onSave: (date: LocalDate, inputs: Map<Long, Double?>, note: String?, onResult: (String?) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val activeFields = remember(fields, onlyFieldId) { bodySheetFields(fields, onlyFieldId) }
    val singleName = activeFields.singleOrNull()?.takeIf { onlyFieldId != null }?.name
    var date by remember(initialDate) { mutableStateOf(initialDate) }
    var texts by remember(initialDate) { mutableStateOf(bodySheetPrefill(fields, values, initialDate, onlyFieldId)) }
    var note by remember(initialDate) { mutableStateOf(bodySheetNote(fields, values, initialDate, onlyFieldId)) }
    var fieldErrors by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var generalError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val latestByField = remember(fields, values) { latestValuesByField(fields, values) }
    val hasExisting = remember(values, date) { bodySheetHasExisting(fields, values, date, onlyFieldId) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface
    ) {
        // 在弹层窗口内创建，回车顺序：可见字段 0..n-1 → 备注(1000)
        val form = rememberFormFocus()
        val noteForm = form.bindField(1000)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = if (singleName != null) "记录 · $singleName" else "记录身体数据",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(8.dp))
            SelectableRow(
                label = "测量日期",
                value = date.toString(),
                onClick = { showDatePicker = true }
            )
            HorizontalDivider(color = scheme.outlineVariant)
            if (hasExisting) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (singleName != null) {
                        "该日期已有「$singleName」记录，已带入原有数值；保存只更新这一项，同天其它指标不受影响。"
                    } else {
                        "该日期已有记录，已带入原有数值；清空某一项并保存，只会删除该字段当天的数据。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))

            activeFields.forEachIndexed { index, field ->
                val placeholder = when {
                    hasExisting && fieldErrors[field.id] == null -> "未填写"
                    latestByField[field.id] != null -> "上次：${field.format(latestByField[field.id]!!)}"
                    else -> "未填写"
                }
                key(field.id) {
                    val fieldForm = form.bindField(index)
                    FieldInputRow(
                        field = field,
                        text = texts[field.id].orEmpty(),
                        placeholder = placeholder,
                        error = fieldErrors[field.id],
                        formField = fieldForm,
                        onChange = { newText ->
                            if (newText.length <= 8 && inputPattern(field.decimals).matches(newText)) {
                                texts = texts + (field.id to newText)
                                if (fieldErrors.containsKey(field.id)) {
                                    fieldErrors = fieldErrors - field.id
                                }
                                generalError = null
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "备注（可选）",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 200) note = it },
                modifier = Modifier.fillMaxWidth().formField(noteForm).enterKeyAsFormAction(noteForm),
                placeholder = { Text("最多 200 字") },
                shape = RoundedCornerShape(12.dp),
                minLines = 2,
                maxLines = 3,
                keyboardOptions = formImeOptions(noteForm),
                keyboardActions = formImeActions(noteForm),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.onSurface,
                    unfocusedBorderColor = scheme.outline
                )
            )

            if (generalError != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = generalError!!,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                InkPillButton(
                    text = "保存",
                    onClick = {
                        val parsed = mutableMapOf<Long, Double?>()
                        val errors = mutableMapOf<Long, String>()
                        activeFields.forEach { field ->
                            val (value, error) = parseFieldInput(field, texts[field.id].orEmpty())
                            if (error != null) errors[field.id] = error else parsed[field.id] = value
                        }
                        fieldErrors = errors
                        if (errors.isNotEmpty()) {
                            generalError = null
                            return@InkPillButton
                        }
                        if (parsed.values.all { it == null }) {
                            generalError = bodySheetBlankError(fields, onlyFieldId)
                            return@InkPillButton
                        }
                        onSave(date, parsed, note) { err ->
                            if (err == null) onDismiss() else generalError = err
                        }
                    }
                )
            }
        }
    }

    if (showDatePicker) {
        HealthDatePickerDialog(
            initial = date,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                date = picked
                texts = bodySheetPrefill(fields, values, picked, onlyFieldId)
                note = bodySheetNote(fields, values, picked, onlyFieldId)
                fieldErrors = emptyMap()
                generalError = null
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun FieldInputRow(
    field: BodyField,
    text: String,
    placeholder: String,
    error: String?,
    formField: FormFieldSpec?,
    onChange: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = field.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .width(72.dp)
                .padding(top = 16.dp, end = 4.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                value = text,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().formField(formField),
                singleLine = true,
                isError = error != null,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                suffix = {
                    Text(
                        text = field.unit,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = formField?.imeAction ?: ImeAction.Default
                ),
                keyboardActions = if (formField != null) {
                    KeyboardActions(onNext = { formField.onImeAction() })
                } else {
                    KeyboardActions.Default
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.onSurface,
                    unfocusedBorderColor = scheme.outline
                )
            )
            if (error != null) {
                Text(
                    text = error,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp)
                )
            }
        }
    }
}
