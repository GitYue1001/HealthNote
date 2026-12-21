package com.yue.health.feature.med

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.bindField
import com.yue.health.core.design.enterKeyAsFormAction
import com.yue.health.core.design.formField
import com.yue.health.core.design.formImeActions
import com.yue.health.core.design.formImeOptions
import com.yue.health.core.design.rememberFormFocus

/** 剂型选项。 */
private val DOSAGE_FORMS = listOf("片剂", "胶囊", "颗粒", "液体", "外用", "其他")

/**
 * 药物编辑页（1.8.0）：新建 / 编辑药物条目；与过敏原做匹配提示（不阻止保存）。
 */
@Composable
fun MedEditScreen(
    medicationId: Long,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit = {}
) {
    val vm: MedViewModel = viewModel()
    val allergies by vm.allergies.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    var name by remember { mutableStateOf("") }
    var genericName by remember { mutableStateOf("") }
    var brandName by remember { mutableStateOf("") }
    var usageDesc by remember { mutableStateOf("") }
    var dosageForm by remember { mutableStateOf(DOSAGE_FORMS.first()) }
    var note by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(medicationId <= 0L) }
    var nameError by remember { mutableStateOf<String?>(null) }

    // 回车顺序：名称(0) → 通用名(1) → 商品名(2) → 病症用途(3) → 备注(4)
    val form = rememberFormFocus()
    val nameForm = form.bindField(0)
    val genericNameForm = form.bindField(1)
    val brandNameForm = form.bindField(2)
    val usageDescForm = form.bindField(3)
    val noteForm = form.bindField(4)

    LaunchedEffect(medicationId) {
        if (medicationId > 0) {
            vm.observeBatches(medicationId) // 预热（详情页另有数据源）
        }
    }

    // 编辑时取当前值：从 uiState 的药箱列表里找
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(medicationId, uiState.loading) {
        if (!loaded && medicationId > 0) {
            uiState.box.firstOrNull { it.medication.id == medicationId }?.let { entry ->
                name = entry.medication.name
                genericName = entry.medication.genericName
                brandName = entry.medication.brandName
                usageDesc = entry.medication.usageDesc
                dosageForm = entry.medication.dosageForm.ifBlank { DOSAGE_FORMS.first() }
                note = entry.medication.note
                loaded = true
            }
        }
    }

    // 过敏原匹配提示（纯字符串匹配，命中不阻止保存）；任一文本字段非空即参与匹配
    val hits = if (listOf(name, genericName, brandName, usageDesc).any { it.isNotBlank() }) {
        matchAllergens(listOf(name, genericName, brandName, usageDesc), allergies.map { it.allergen })
    } else emptyList()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = if (medicationId > 0) "编辑药物" else "添加药物",
                style = MaterialTheme.typography.titleLarge
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hits.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⚠ 可能与过敏史「${hits.joinToString("、")}」相关，请自行核对",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            OutlinedTextField(
                value = name, onValueChange = { name = it; nameError = null },
                label = { Text("药物名称（必填）") }, singleLine = true,
                isError = nameError != null,
                modifier = Modifier.fillMaxWidth().formField(nameForm),
                keyboardOptions = formImeOptions(nameForm),
                keyboardActions = formImeActions(nameForm)
            )
            OutlinedTextField(
                value = genericName, onValueChange = { genericName = it },
                label = { Text("通用名（可选）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().formField(genericNameForm),
                keyboardOptions = formImeOptions(genericNameForm),
                keyboardActions = formImeActions(genericNameForm)
            )
            OutlinedTextField(
                value = brandName, onValueChange = { brandName = it },
                label = { Text("商品名（可选）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().formField(brandNameForm),
                keyboardOptions = formImeOptions(brandNameForm),
                keyboardActions = formImeActions(brandNameForm)
            )
            OutlinedTextField(
                value = usageDesc, onValueChange = { usageDesc = it },
                label = { Text("病症用途（可选，如「细菌感染」）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().formField(usageDescForm),
                keyboardOptions = formImeOptions(usageDescForm),
                keyboardActions = formImeActions(usageDescForm)
            )
            Text("剂型", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DOSAGE_FORMS.take(3).forEach { form ->
                    com.yue.health.core.design.ChoiceChip(label = form, selected = dosageForm == form, onClick = { dosageForm = form })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DOSAGE_FORMS.drop(3).forEach { form ->
                    com.yue.health.core.design.ChoiceChip(label = form, selected = dosageForm == form, onClick = { dosageForm = form })
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text("备注（可选）") },
                modifier = Modifier.fillMaxWidth().formField(noteForm).enterKeyAsFormAction(noteForm),
                keyboardOptions = formImeOptions(noteForm),
                keyboardActions = formImeActions(noteForm)
            )
            if (nameError != null) {
                Text(nameError!!, color = scheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
        }

        InkPillButton(
            text = "保存",
            onClick = {
                if (name.isBlank()) {
                    nameError = "请填写药物名称"
                } else {
                    vm.saveMedication(medicationId, name, genericName, brandName, usageDesc, dosageForm, note) { savedId ->
                        // 新增药品保存后跳详情页（编辑已有药品保持原样返回）
                        if (medicationId <= 0L) onSaved(savedId) else onBack()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        )
    }
}
