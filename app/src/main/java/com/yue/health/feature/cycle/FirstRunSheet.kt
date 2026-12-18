package com.yue.health.feature.cycle

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.HealthDatePickerDialog
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.SelectableRow
import com.yue.health.core.design.StepperRow
import java.time.LocalDate

/** 首次引导：最近一次经期开始日 + 经期天数 + 周期长度（默认 28 / 5）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstRunSheet(
    onDismiss: () -> Unit,
    onSave: (start: LocalDate, periodLength: Int, cycleLength: Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var periodLength by remember { mutableIntStateOf(5) }
    var cycleLength by remember { mutableIntStateOf(28) }
    var showStartPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(text = "填写最近一次经期", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "保存后会按经期天数补上结束日并立即生成首轮预测，之后可在月历上随时修改。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            SelectableRow(
                label = "最近一次经期开始日",
                value = startDate.toString(),
                onClick = { showStartPicker = true }
            )
            HorizontalDivider(color = scheme.outlineVariant)
            StepperRow(
                label = "经期天数",
                valueText = "$periodLength 天",
                canMinus = periodLength > 2,
                canPlus = periodLength < 10,
                onMinus = { periodLength-- },
                onPlus = { periodLength++ },
                supporting = "2–10 天"
            )
            StepperRow(
                label = "周期长度",
                valueText = "$cycleLength 天",
                canMinus = cycleLength > 21,
                canPlus = cycleLength < 45,
                onMinus = { cycleLength-- },
                onPlus = { cycleLength++ },
                supporting = "21–45 天，默认 28"
            )
            Spacer(Modifier.height(16.dp))
            InkPillButton(
                text = "保存并开始预测",
                onClick = { onSave(startDate, periodLength, cycleLength) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showStartPicker) {
        HealthDatePickerDialog(
            initial = startDate,
            onDismiss = { showStartPicker = false },
            onConfirm = {
                startDate = it
                showStartPicker = false
            }
        )
    }
}
