package com.yue.health.feature.optics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus
import androidx.compose.material3.OutlinedTextField
import java.time.LocalDate
import kotlin.math.abs

/**
 * 眼镜编辑页（方案 §4.2）：左右眼度数与瞳距（0.25 步进 + 手输，球镜填绝对值、每眼各带远视勾选）、
 * 折射率（预设 + 其他）、重量（2 位小数）、日期、镜架信息、是否设为当前佩戴；
 * 眼镜标题固定显示配镜日期、不可修改，故不提供名称输入。顶部「从验光记录带入」只回填左右眼与瞳距，
 * 不覆盖已填的折射率 / 重量 / 镜架 / 日期。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassesEditScreen(
    glassesId: Long,
    examId: Long,
    onBack: () -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val isNew = glassesId == 0L
    // 回车「下一项」顺序：左眼(0-2) → 右眼(3-5) → 双眼瞳距(6) → 左右单眼瞳距(7-8)
    // → 其他折射率(9，仅选「其他」时) → 重量(10) → 镜框宽/鼻梁宽/镜腿长(11-13) → 材质/品牌/备注(14-16)
    val form = rememberFormFocus()
    val pdForm = form.bindField(6)
    val leftPdForm = form.bindField(7)
    val rightPdForm = form.bindField(8)
    val weightForm = form.bindField(10)
    val frameWidthForm = form.bindField(11)
    val frameBridgeForm = form.bindField(12)
    val frameTempleForm = form.bindField(13)
    val frameMaterialForm = form.bindField(14)
    val frameNoteForm = form.bindField(15)
    val noteForm = form.bindField(16)

    var initialized by remember(glassesId, examId) { mutableStateOf(glassesId == 0L && examId == 0L) }
    var purchaseDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var isCurrent by remember { mutableStateOf(true) }
    var left by remember { mutableStateOf(EyeInput()) }
    var right by remember { mutableStateOf(EyeInput()) }
    var pd by remember { mutableStateOf("") }
    var leftPd by remember { mutableStateOf("") }
    var rightPd by remember { mutableStateOf("") }
    var indexPreset by remember { mutableStateOf<Double?>(null) }
    var indexOther by remember { mutableStateOf(false) }
    var indexOtherText by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var frameMaterial by remember { mutableStateOf("") }
    var frameNote by remember { mutableStateOf("") }
    var frameWidth by remember { mutableStateOf("") }
    var frameBridge by remember { mutableStateOf("") }
    var frameTemple by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sourceExamId by remember { mutableStateOf<Long?>(null) }
    var errors by remember { mutableStateOf<Map<OpticsField, String>>(emptyMap()) }
    var generalError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showExamPicker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun applyExam(exam: RefractionExam) {
        left = exam.left.toInput()
        right = exam.right.toInput()
        pd = formatPd(exam.pd)
        leftPd = exam.leftPd?.let(::formatPd).orEmpty()
        rightPd = exam.rightPd?.let(::formatPd).orEmpty()
        sourceExamId = exam.id
        errors = errors - setOf(
            OpticsField.LEFT_SPH, OpticsField.LEFT_CYL, OpticsField.LEFT_AXIS,
            OpticsField.RIGHT_SPH, OpticsField.RIGHT_CYL, OpticsField.RIGHT_AXIS,
            OpticsField.PD, OpticsField.LEFT_PD, OpticsField.RIGHT_PD
        )
        generalError = null
    }

    LaunchedEffect(state.loading, glassesId, examId, state.glasses, state.exams) {
        if (!state.loading && !initialized) {
            if (glassesId != 0L) {
                val g = state.glasses.firstOrNull { it.id == glassesId }
                if (g != null) {
                    purchaseDate = g.purchaseDate
                    isCurrent = g.isCurrent
                    left = g.left.toInput()
                    right = g.right.toInput()
                    pd = formatPd(g.pd)
                    leftPd = g.leftPd?.let(::formatPd).orEmpty()
                    rightPd = g.rightPd?.let(::formatPd).orEmpty()
                    weight = formatWeight(g.weightG)
                    frameMaterial = g.frameMaterial.orEmpty()
                    frameNote = g.frameNote.orEmpty()
                    splitFrameParams(g.frameParams).let { (w, b, t) ->
                        frameWidth = w
                        frameBridge = b
                        frameTemple = t
                    }
                    note = g.note.orEmpty()
                    sourceExamId = g.sourceExamId
                    val idx = g.refractiveIndex
                    if (idx != null) {
                        val presetMatch = REFRACTIVE_INDEX_PRESETS.firstOrNull { abs(it - idx) < 1e-6 }
                        if (presetMatch != null) {
                            indexPreset = presetMatch
                            indexOther = false
                        } else {
                            indexOther = true
                            indexOtherText = formatIndex(idx)
                        }
                    }
                }
            } else if (examId != 0L) {
                state.exams.firstOrNull { it.id == examId }?.let { applyExam(it) }
            }
            initialized = true
        }
    }

    fun clearErrors(vararg fields: OpticsField) {
        if (errors.isNotEmpty()) errors = errors - fields.toSet()
        generalError = null
    }

    val indexText = when {
        indexOther -> indexOtherText
        indexPreset != null -> formatIndex(indexPreset!!)
        else -> ""
    }
    val sourceExam = sourceExamId?.let { id -> state.exams.firstOrNull { it.id == id } }

    Column(modifier = Modifier.fillMaxSize()) {
        OpticsTopBar(
            title = if (isNew) "新增眼镜" else "编辑眼镜",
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
            // ---- 从验光记录带入 ----
            HealthCard(onClick = { showExamPicker = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "从验光记录带入",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (sourceExam != null) {
                                "已带入 ${sourceExam.examDate} 的验光：左右眼球镜 / 柱镜 / 轴位与瞳距"
                            } else {
                                "选择一条验光记录，回填左右眼度数与瞳距（不覆盖折射率、重量等已填内容）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HealthCard {
                Text("基本信息", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SelectableRow(
                        label = "配镜日期",
                        value = purchaseDate?.toString() ?: "未填写",
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (purchaseDate != null) {
                        TextButton(onClick = { purchaseDate = null }) {
                            Text("清除", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                Text("镜片与镜架", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                RefractiveIndexPicker(
                    preset = indexPreset,
                    otherSelected = indexOther,
                    otherText = indexOtherText,
                    error = errors[OpticsField.REFRACTIVE_INDEX],
                    onSelectPreset = {
                        indexPreset = it
                        indexOther = false
                        clearErrors(OpticsField.REFRACTIVE_INDEX)
                    },
                    onSelectOther = {
                        indexOther = true
                        indexPreset = null
                        clearErrors(OpticsField.REFRACTIVE_INDEX)
                    },
                    onOtherTextChange = {
                        indexOtherText = it
                        clearErrors(OpticsField.REFRACTIVE_INDEX)
                    },
                    formField = if (indexOther) form.bindField(9) else null
                )
                Spacer(Modifier.height(10.dp))
                PlainField(
                    label = "整副重量（必填）",
                    value = weight,
                    onChange = { t ->
                        if (acceptWeightText(t)) {
                            weight = t
                            clearErrors(OpticsField.WEIGHT)
                        }
                    },
                    unit = "g",
                    placeholder = "如 18.50",
                    error = errors[OpticsField.WEIGHT],
                    keyboardType = KeyboardType.Decimal,
                    supporting = "0 ~ 100 g，最多 2 位小数",
                    formField = weightForm
                )
                Spacer(Modifier.height(8.dp))
                Text("镜框尺寸（可选，mm）", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = frameWidth,
                        onValueChange = { if (acceptFrameNumber(it)) { frameWidth = it; clearErrors(OpticsField.FRAME_PARAMS) } },
                        label = { Text("镜框宽") },
                        singleLine = true,
                        keyboardOptions = formImeOptions(frameWidthForm),
                        keyboardActions = formImeActions(frameWidthForm),
                        modifier = Modifier.weight(1f).formField(frameWidthForm)
                    )
                    Text("□", style = MaterialTheme.typography.titleLarge, color = scheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = frameBridge,
                        onValueChange = { if (acceptFrameNumber(it)) { frameBridge = it; clearErrors(OpticsField.FRAME_PARAMS) } },
                        label = { Text("鼻梁宽") },
                        singleLine = true,
                        keyboardOptions = formImeOptions(frameBridgeForm),
                        keyboardActions = formImeActions(frameBridgeForm),
                        modifier = Modifier.weight(1f).formField(frameBridgeForm)
                    )
                    Text("−", style = MaterialTheme.typography.titleLarge, color = scheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = frameTemple,
                        onValueChange = { if (acceptFrameNumber(it)) { frameTemple = it; clearErrors(OpticsField.FRAME_PARAMS) } },
                        label = { Text("镜腿长") },
                        singleLine = true,
                        keyboardOptions = formImeOptions(frameTempleForm),
                        keyboardActions = formImeActions(frameTempleForm),
                        modifier = Modifier.weight(1f).formField(frameTempleForm)
                    )
                }
                Text(
                    text = "如 52□18-145：镜框宽 □ 鼻梁宽 - 镜腿长；可只填部分或留空",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (errors[OpticsField.FRAME_PARAMS] != null) {
                    Text(errors[OpticsField.FRAME_PARAMS]!!, color = scheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                PlainField(
                    label = "镜架材质（可选）",
                    value = frameMaterial,
                    onChange = { frameMaterial = it; clearErrors(OpticsField.FRAME_MATERIAL) },
                    placeholder = "如 钛 / TR90 / 板材",
                    error = errors[OpticsField.FRAME_MATERIAL],
                    maxLength = 40,
                    formField = frameMaterialForm
                )
                Spacer(Modifier.height(8.dp))
                PlainField(
                    label = "镜架品牌 / 型号（可选）",
                    value = frameNote,
                    onChange = { frameNote = it; clearErrors(OpticsField.FRAME_NOTE) },
                    placeholder = "如 品牌 + 型号",
                    error = errors[OpticsField.FRAME_NOTE],
                    maxLength = 60,
                    formField = frameNoteForm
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

            Spacer(Modifier.height(12.dp))
            HealthCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("设为当前佩戴", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "同一时间只有一副当前佩戴的眼镜",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isCurrent, onCheckedChange = { isCurrent = it })
                }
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
                    val input = GlassesFormInput(
                        purchaseDate = purchaseDate,
                        name = "",
                        left = left,
                        right = right,
                        pd = pd,
                        leftPd = leftPd,
                        rightPd = rightPd,
                        refractiveIndex = indexText,
                        weightG = weight,
                        frameMaterial = frameMaterial,
                        frameNote = frameNote,
                        frameWidth = frameWidth,
                        frameBridge = frameBridge,
                        frameTemple = frameTemple,
                        note = note,
                        isCurrent = isCurrent,
                        sourceExamId = sourceExamId
                    )
                    val result = validateGlassesInput(input)
                    errors = result.errors
                    if (result.draft == null) {
                        generalError = "请检查标红的字段"
                        return@InkPillButton
                    }
                    saving = true
                    generalError = null
                    vm.saveGlasses(if (isNew) null else glassesId, result.draft) { err ->
                        saving = false
                        if (err == null) onBack() else generalError = err
                    }
                }
            )
        }
    }

    if (showDatePicker) {
        HealthDatePickerDialog(
            initial = purchaseDate ?: LocalDate.now(),
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                purchaseDate = picked
                showDatePicker = false
            }
        )
    }

    if (showExamPicker) {
        ModalBottomSheet(
            onDismissRequest = { showExamPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = scheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("从验光记录带入", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "只会回填左右眼球镜 / 柱镜 / 轴位与瞳距，不会覆盖折射率、重量、镜架信息等已填内容。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (state.exams.isEmpty()) {
                    HealthCard {
                        Text(
                            text = "还没有验光记录。可以先去「验光记录」新增一条，再回来带入。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                } else {
                    state.exams.forEach { exam ->
                        HealthCard(
                            onClick = {
                                applyExam(exam)
                                showExamPicker = false
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = exam.examDate.toString(),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "左 ${rxCompact(exam.left)} ｜ 右 ${rxCompact(exam.right)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = examSummary(exam),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                                if (sourceExamId == exam.id) {
                                    Text(
                                        text = "当前来源",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
