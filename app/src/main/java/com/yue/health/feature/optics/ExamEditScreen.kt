package com.yue.health.feature.optics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.PlainField
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.HealthDatePickerDialog
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.SelectableRow
import com.yue.health.core.design.bindField
import com.yue.health.core.design.rememberFormFocus
import java.time.LocalDate

/**
 * 验光编辑页（方案 §4.2）：日期（不晚于今天）、左右眼球镜 / 柱镜 / 轴位（步进 + 手输）、
 * 双眼瞳距（必填）与可选单眼瞳距、验光机构 / 验光师 / 备注。
 * 新增保存后弹出「是否据此新建一副眼镜？」，可一键带着度数进入眼镜页面。
 */
@Composable
fun ExamEditScreen(
    examId: Long,
    onBack: () -> Unit,
    onCreateGlasses: (Long) -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val isNew = examId == 0L
    // 回车「下一项」顺序：左眼球镜/柱镜/轴位(0-2) → 右眼(3-5) → 双眼瞳距(6) → 左右单眼瞳距(7-8) → 机构/验光师/备注(9-11)
    val form = rememberFormFocus()
    val pdForm = form.bindField(6)
    val leftPdForm = form.bindField(7)
    val rightPdForm = form.bindField(8)
    val orgForm = form.bindField(9)
    val optometristForm = form.bindField(10)
    val noteForm = form.bindField(11)

    var initialized by remember(examId) { mutableStateOf(isNew) }
    var date by remember(examId) { mutableStateOf(LocalDate.now()) }
    var left by remember(examId) { mutableStateOf(EyeInput()) }
    var right by remember(examId) { mutableStateOf(EyeInput()) }
    var pd by remember(examId) { mutableStateOf("") }
    var leftPd by remember(examId) { mutableStateOf("") }
    var rightPd by remember(examId) { mutableStateOf("") }
    var org by remember(examId) { mutableStateOf("") }
    var optometrist by remember(examId) { mutableStateOf("") }
    var note by remember(examId) { mutableStateOf("") }
    var errors by remember(examId) { mutableStateOf<Map<OpticsField, String>>(emptyMap()) }
    var generalError by remember(examId) { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var createdExamId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(state.loading, examId, state.exams) {
        if (!state.loading && !initialized) {
            val e = state.exams.firstOrNull { it.id == examId }
            if (e != null) {
                date = e.examDate
                left = e.left.toInput()
                right = e.right.toInput()
                pd = formatPd(e.pd)
                leftPd = e.leftPd?.let(::formatPd).orEmpty()
                rightPd = e.rightPd?.let(::formatPd).orEmpty()
                org = e.org.orEmpty()
                optometrist = e.optometrist.orEmpty()
                note = e.note.orEmpty()
            }
            initialized = true
        }
    }

    fun clearErrors(vararg fields: OpticsField) {
        if (errors.isNotEmpty()) errors = errors - fields.toSet()
        generalError = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OpticsTopBar(
            title = if (isNew) "新增验光记录" else "编辑验光记录",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            SelectableRow(
                label = "验光日期",
                value = date.toString(),
                onClick = { showDatePicker = true }
            )
            if (errors[OpticsField.DATE] != null) {
                Text(
                    text = errors[OpticsField.DATE]!!,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            HorizontalDivider(color = scheme.outlineVariant)
            Spacer(Modifier.height(12.dp))

            EyeRxCard(
                title = "左眼 L",
                input = left,
                sphField = OpticsField.LEFT_SPH,
                cylField = OpticsField.LEFT_CYL,
                axisField = OpticsField.LEFT_AXIS,
                errors = errors,
                onChange = {
                    left = it
                    clearErrors(OpticsField.LEFT_SPH, OpticsField.LEFT_CYL, OpticsField.LEFT_AXIS)
                },
                form = form,
                orderBase = 0
            )
            Spacer(Modifier.height(12.dp))
            EyeRxCard(
                title = "右眼 R",
                input = right,
                sphField = OpticsField.RIGHT_SPH,
                cylField = OpticsField.RIGHT_CYL,
                axisField = OpticsField.RIGHT_AXIS,
                errors = errors,
                onChange = {
                    right = it
                    clearErrors(OpticsField.RIGHT_SPH, OpticsField.RIGHT_CYL, OpticsField.RIGHT_AXIS)
                },
                form = form,
                orderBase = 3
            )

            Spacer(Modifier.height(12.dp))
            HealthCard {
                Text("瞳距", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                StepField(
                    label = "双眼",
                    text = pd,
                    unit = "mm",
                    error = errors[OpticsField.PD],
                    placeholder = "40–80",
                    onTextChange = { t ->
                        if (acceptPdText(t)) {
                            pd = t
                            clearErrors(OpticsField.PD, OpticsField.LEFT_PD, OpticsField.RIGHT_PD)
                        }
                    },
                    onStep = { d ->
                        pd = stepPd(pd, d)
                        clearErrors(OpticsField.PD)
                    },
                    formField = pdForm
                )
                Spacer(Modifier.height(4.dp))
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    PlainField(
                        label = "左眼单眼瞳距（可选）",
                        value = leftPd,
                        onChange = { t ->
                            if (acceptPdText(t)) {
                                leftPd = t
                                clearErrors(OpticsField.LEFT_PD)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        unit = "mm",
                        placeholder = "20–45",
                        error = errors[OpticsField.LEFT_PD],
                        keyboardType = KeyboardType.Decimal,
                        formField = leftPdForm
                    )
                    PlainField(
                        label = "右眼单眼瞳距（可选）",
                        value = rightPd,
                        onChange = { t ->
                            if (acceptPdText(t)) {
                                rightPd = t
                                clearErrors(OpticsField.RIGHT_PD)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        unit = "mm",
                        placeholder = "20–45",
                        error = errors[OpticsField.RIGHT_PD],
                        keyboardType = KeyboardType.Decimal,
                        formField = rightPdForm
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HealthCard {
                Text("验光信息", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                PlainField(
                    label = "验光机构（可选）",
                    value = org,
                    onChange = { org = it; clearErrors(OpticsField.ORG) },
                    placeholder = "如 医院眼科 / 眼镜店",
                    error = errors[OpticsField.ORG],
                    maxLength = 60,
                    formField = orgForm
                )
                Spacer(Modifier.height(8.dp))
                PlainField(
                    label = "验光师（可选）",
                    value = optometrist,
                    onChange = { optometrist = it; clearErrors(OpticsField.OPTOMETRIST) },
                    placeholder = "姓名",
                    error = errors[OpticsField.OPTOMETRIST],
                    maxLength = 30,
                    formField = optometristForm
                )
                Spacer(Modifier.height(8.dp))
                PlainField(
                    label = "备注（可选）",
                    value = note,
                    onChange = { note = it; clearErrors(OpticsField.NOTE) },
                    placeholder = "最多 200 字",
                    error = errors[OpticsField.NOTE],
                    singleLine = false,
                    maxLines = 3,
                    maxLength = 200,
                    formField = noteForm
                )
            }

            if (generalError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = generalError!!,
                    color = scheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(18.dp))
            InkPillButton(
                text = if (saving) "保存中…" else "保存",
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val input = ExamFormInput(
                        examDate = date,
                        left = left,
                        right = right,
                        pd = pd,
                        leftPd = leftPd,
                        rightPd = rightPd,
                        org = org,
                        optometrist = optometrist,
                        note = note
                    )
                    val result = validateExamInput(input, LocalDate.now())
                    errors = result.errors
                    if (result.draft == null) {
                        generalError = "请检查标红的字段"
                        return@InkPillButton
                    }
                    saving = true
                    generalError = null
                    vm.saveExam(if (isNew) null else examId, result.draft) { savedId, err ->
                        saving = false
                        if (err != null) {
                            generalError = err
                        } else if (isNew) {
                            createdExamId = savedId
                        } else {
                            onBack()
                        }
                    }
                }
            )
        }
    }

    if (showDatePicker) {
        HealthDatePickerDialog(
            initial = date,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                date = picked
                clearErrors(OpticsField.DATE)
                showDatePicker = false
            }
        )
    }

    val createdId = createdExamId
    if (createdId != null) {
        AlertDialog(
            onDismissRequest = {
                createdExamId = null
                onBack()
            },
            title = { Text("验光记录已保存") },
            text = { Text("是否据此新建一副眼镜？会带入左右眼度数与瞳距，再补充折射率和重量即可保存并设为当前佩戴。") },
            confirmButton = {
                TextButton(onClick = {
                    createdExamId = null
                    onCreateGlasses(createdId)
                }) { Text("新建眼镜") }
            },
            dismissButton = {
                TextButton(onClick = {
                    createdExamId = null
                    onBack()
                }) { Text("暂不") }
            }
        )
    }
}
