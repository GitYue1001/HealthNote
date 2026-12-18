package com.yue.health.feature.optics

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.ChoiceChip
import com.yue.health.core.design.HealthCard

/** 眼镜模块统一顶栏：返回（可选）+ 标题 + 右侧操作。 */
@Composable
fun OpticsTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

/**
 * 数字输入 + 左右 ± 步进按钮（度数 / 轴位 / 瞳距用）。单位作为输入框后缀。
 */
@Composable
fun StepField(
    label: String,
    text: String,
    unit: String,
    error: String?,
    onTextChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Decimal
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.width(42.dp)
            )
            IconButton(
                onClick = { onStep(-1) },
                enabled = enabled,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "减小$label",
                    tint = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                singleLine = true,
                isError = error != null,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                suffix = {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.onSurface,
                    unfocusedBorderColor = scheme.outline
                )
            )
            IconButton(
                onClick = { onStep(1) },
                enabled = enabled,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "增大$label",
                    tint = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (error != null) {
            Text(
                text = error,
                color = scheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 42.dp, top = 2.dp, end = 4.dp)
            )
        }
    }
}

/** 普通文本 / 数字输入框（带单位后缀、可选说明与错误提示）。 */
@Composable
fun PlainField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    placeholder: String? = null,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    supporting: String? = null,
    enabled: Boolean = true,
    maxLength: Int = 200
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onChange(it) },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = singleLine,
            isError = error != null,
            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
            placeholder = placeholder?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
            suffix = unit?.let { { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) } },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.onSurface,
                unfocusedBorderColor = scheme.outline
            )
        )
        if (supporting != null) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp)
            )
        }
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

/**
 * 单只眼的度数输入卡：球镜 / 柱镜 / 轴位（各带 ± 步进与手输）。
 * 柱镜为 0 或未填时轴位禁用并清空。
 */
@Composable
fun EyeRxCard(
    title: String,
    input: EyeInput,
    sphField: OpticsField,
    cylField: OpticsField,
    axisField: OpticsField,
    errors: Map<OpticsField, String>,
    onChange: (EyeInput) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme

    fun update(next: EyeInput) {
        val cylValue = next.cyl.trim().replace('−', '-').replace('，', '.').replace(',', '.').toDoubleOrNull()
        val cleaned = if (cylValue == null || cylValue == 0.0) next.copy(axis = "") else next
        onChange(cleaned)
    }

    val cylValue = input.cyl.trim().replace('−', '-').toDoubleOrNull()
    val axisEnabled = cylValue != null && cylValue != 0.0

    HealthCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            Text(
                text = "球镜 / 柱镜 / 轴位",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(6.dp))
        StepField(
            label = "球镜",
            text = input.sph,
            unit = "D",
            error = errors[sphField],
            placeholder = "-1.25",
            onTextChange = { t -> if (acceptSignedText(t)) update(input.copy(sph = t)) },
            onStep = { d -> update(input.copy(sph = stepSph(input.sph, d))) }
        )
        StepField(
            label = "柱镜",
            text = input.cyl,
            unit = "D",
            error = errors[cylField],
            placeholder = "-0.50",
            onTextChange = { t -> if (acceptSignedText(t)) update(input.copy(cyl = t)) },
            onStep = { d -> update(input.copy(cyl = stepCyl(input.cyl, d))) }
        )
        StepField(
            label = "轴位",
            text = if (axisEnabled) input.axis else "",
            unit = "°",
            error = errors[axisField],
            enabled = axisEnabled,
            placeholder = if (axisEnabled) "1–180" else "无散光",
            keyboardType = KeyboardType.Number,
            onTextChange = { t -> if (acceptAxisText(t)) update(input.copy(axis = t)) },
            onStep = { d -> update(input.copy(axis = stepAxis(input.axis, d))) }
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "无散光柱镜填 0（轴位自动清空）；若验光单为正柱镜，保存时会自动换算为负柱镜并转置轴位。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }
}

/** 折射率选择：预设 1.50 / 1.56 / 1.60 / 1.67 / 1.74 +「其他」手填。 */
@Composable
fun RefractiveIndexPicker(
    preset: Double?,
    otherSelected: Boolean,
    otherText: String,
    error: String?,
    onSelectPreset: (Double?) -> Unit,
    onSelectOther: () -> Unit,
    onOtherTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "折射率（可选）",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            REFRACTIVE_INDEX_PRESETS.forEach { v ->
                val selected = !otherSelected && preset != null && kotlin.math.abs(preset - v) < 1e-6
                ChoiceChip(
                    label = formatIndex(v),
                    selected = selected,
                    onClick = { onSelectPreset(if (selected) null else v) }
                )
            }
            ChoiceChip(
                label = "其他",
                selected = otherSelected,
                onClick = onSelectOther
            )
        }
        if (otherSelected) {
            Spacer(Modifier.height(2.dp))
            PlainField(
                label = "其他折射率",
                value = otherText,
                onChange = { t -> if (acceptIndexText(t)) onOtherTextChange(t) },
                unit = null,
                placeholder = "1.40–1.90",
                error = error,
                keyboardType = KeyboardType.Decimal,
                supporting = "范围 1.40 ~ 1.90，步进 0.01"
            )
        }
    }
}
