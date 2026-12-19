package com.yue.health.feature.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.InkPillButton

/**
 * 多报告比较：勾选 2~3 份报告，按标准指标对齐出「指标 × 报告日期」矩阵；
 * 单位统一（显示换算说明）、缺失显示「未检测」、异常高亮；点单元格跳转原始 PDF 页码。
 * 固定展示「仅供个人健康记录，不构成医疗诊断或建议」。
 */
@Composable
fun CompareScreen(
    onBack: () -> Unit,
    onOpenCell: (reportId: Long, page0: Int) -> Unit
) {
    val vm: LabViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var matrix by remember { mutableStateOf<CompareMatrix?>(null) }
    var anyConverted by remember { mutableStateOf(false) }

    LaunchedEffect(selected) {
        if (selected.size >= 2) {
            vm.buildCompare(selected.toList()) { m ->
                matrix = m
                anyConverted = m?.rows?.any { row -> row.cells.values.any { it.converted } } ?: false
            }
        } else {
            matrix = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("报告比较", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "已选 ${selected.size} / 最多 3 份（至少 2 份）",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // 报告勾选
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            uiState.reports.forEach { report ->
                val checked = report.id in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = if (checked) selected - report.id
                            else if (selected.size < 3) selected + report.id else selected
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Text(
                        text = "${report.reportDate} · ${report.orgName.ifBlank { report.fileName }}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (anyConverted) {
            Text(
                text = "部分数值已换算到统一单位后比较。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            matrix?.let { m ->
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.width(150.dp)) {
                        CompareCellBox(header = true, text = "指标")
                        m.rows.forEach { row ->
                            CompareCellBox(
                                text = row.label + (row.canonicalUnit?.takeIf { it.isNotBlank() }
                                    ?.let { "\n（$it）" } ?: ""),
                                subText = row.category.takeIf { it.isNotBlank() }
                            )
                        }
                    }
                    m.columns.forEach { col ->
                        Column(modifier = Modifier.width(110.dp)) {
                            CompareCellBox(header = true, text = col.reportDate.toString())
                            m.rows.forEach { row ->
                                val cell = row.cells[col.id]
                                if (cell == null) {
                                    CompareCellBox(text = "未检测", muted = true, onClick = null)
                                } else {
                                    CompareCellBox(
                                        text = cell.textValue ?: formatLabValue(cell.value),
                                        abnormal = cell.abnormal == true,
                                        abnormalNote = when {
                                            cell.abnormal == true && cell.abnormalInferred -> "偏高（推断）"
                                            cell.abnormal == true -> "偏高"
                                            cell.abnormal == false -> null
                                            else -> null
                                        },
                                        onClick = {
                                            // 跳转到该报告的来源页（无页码信息时到第 1 页）
                                            val page = 0
                                            onOpenCell(cell.reportId, page)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } ?: run {
                Text(
                    text = if (selected.size < 2) "先勾选 2~3 份报告开始比较。" else "正在计算…",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = scheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        ) {
            Text(
                text = "仅供个人健康记录，不构成医疗诊断或建议。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun CompareCellBox(
    text: String,
    subText: String? = null,
    header: Boolean = false,
    muted: Boolean = false,
    abnormal: Boolean = false,
    abnormalNote: String? = null,
    onClick: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val bg = when {
        header -> scheme.surfaceVariant.copy(alpha = 0.5f)
        abnormal -> scheme.error.copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (header) 44.dp else 56.dp)
            .background(bg)
            .border(0.5.dp, scheme.outlineVariant)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
            color = when {
                abnormal -> scheme.error
                muted -> scheme.onSurfaceVariant
                header -> scheme.onSurface
                else -> scheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subText != null || abnormalNote != null) {
            Text(
                text = abnormalNote ?: subText ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = if (abnormalNote != null) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
