package com.yue.health.feature.lab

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.yue.health.core.design.PlainField
import java.io.File

/**
 * 报告详情：上半为内置 PDF 查看器（缩放 / 翻页 / 跳页），下半为提取结果对照列表
 * （待确认 / 已确认状态；可编辑、删除误识别项、手动添加）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDetailScreen(
    reportId: Long,
    initialPage: Int,
    onBack: () -> Unit
) {
    val vm: LabViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val indicators by vm.observeIndicators(reportId).collectAsStateWithLifecycle(initialValue = emptyList())
    val scheme = MaterialTheme.colorScheme

    val report = uiState.reports.firstOrNull { it.id == reportId }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var jumpSerial by remember { mutableIntStateOf(if (initialPage > 0) 1 else 0) }
    var jumpPage by remember { mutableIntStateOf(initialPage) }
    var editing by remember { mutableStateOf<LabIndicator?>(null) } // null 编辑已有项
    var adding by remember { mutableStateOf(false) }
    var deletingIndicator by remember { mutableStateOf<LabIndicator?>(null) }

    LaunchedEffect(reportId) {
        vm.openPlainPdf(reportId) { pdfFile = it }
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
                Text(
                    text = report?.orgName?.ifBlank { report.fileName } ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (report != null) {
                    Text(
                        text = "报告日期 ${report.reportDate} · ${report.pageCount} 页",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            val pending = indicators.count { it.status == "PENDING" }
            if (pending > 0) {
                TextButton(onClick = { vm.confirmAll(reportId) }) {
                    Text("全部确认（$pending）")
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        PdfViewer(
            plainFile = pdfFile,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            jumpSerial = jumpSerial,
            jumpPage = jumpPage,
            onRelease = { vm.releasePlainPdf(reportId) }
        )
        Spacer(Modifier.height(10.dp))

        when (report?.parseStatus) {
            "SCANNED" -> ParseBanner(
                text = "未检测到文本层（可能是扫描件），自动提取不可用；请手动添加指标。本地 OCR 识别将在后续版本提供。"
            )
            "PARSE_FAILED" -> ParseBanner(
                text = "自动解析未得到指标，请在下方手动添加（原始 PDF 仍可正常查看）。"
            )
            else -> {}
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "指标（${indicators.size}，待确认 ${indicators.count { it.status == "PENDING" }}）",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { adding = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("手动添加")
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(indicators, key = { it.id }) { ind ->
                IndicatorRow(
                    indicator = ind,
                    onClick = { editing = ind },
                    onJumpSource = {
                        ind.sourcePage?.let { p ->
                            jumpPage = (p - 1).coerceAtLeast(0)
                            jumpSerial++
                        }
                    },
                    onDelete = { deletingIndicator = ind }
                )
            }
            if (indicators.isEmpty()) {
                item {
                    Text(
                        text = "还没有指标。解析成功的话它们会出现在这里（待确认状态）；扫描件或解析失败时可手动添加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 编辑 / 手动添加共用底部弹层
    val sheetTarget = editing ?: if (adding) LabIndicator(
        id = 0, reportId = reportId, standardKey = null, rawName = "", value = 0.0,
        unit = "", refLow = null, refHigh = null, refText = null, abnormalFlag = null,
        abnormalInferred = false, category = "", status = "PENDING", sourcePage = null,
        rawSnippet = null, confidence = null
    ) else null

    sheetTarget?.let { target ->
        IndicatorEditSheet(
            initial = target,
            isNew = adding,
            onDismiss = {
                editing = null
                adding = false
            },
            onSave = { draft ->
                if (adding || target.id == 0L) {
                    vm.addManual(reportId, draft)
                } else {
                    vm.updateIndicator(target.id, draft)
                }
                editing = null
                adding = false
            }
        )
    }

    deletingIndicator?.let { ind ->
        AlertDialog(
            onDismissRequest = { deletingIndicator = null },
            title = { Text("删除这条指标？") },
            text = { Text("「${ind.rawName} ${ind.textValue ?: formatLabValue(ind.value)} ${ind.unit}」将被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteIndicator(ind)
                    deletingIndicator = null
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingIndicator = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ParseBanner(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun IndicatorRow(
    indicator: LabIndicator,
    onClick: () -> Unit,
    onJumpSource: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isAbnormal = indicator.abnormalFlag == true ||
        (indicator.abnormalFlag == null && indicator.abnormalInferred)
    val isLow = indicator.abnormalFlag == false
    val valueColor = when {
        isAbnormal -> scheme.error
        indicator.abnormalInferred -> MaterialTheme.colorScheme.tertiary
        else -> scheme.onSurface
    }
    HealthCard(
        onClick = onClick,
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = indicator.rawName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (indicator.standardKey != null) {
                        Spacer(Modifier.size(6.dp))
                        Surface(shape = CircleShape, color = scheme.surfaceVariant.copy(alpha = 0.6f)) {
                            Text(
                                text = "已归一",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (indicator.status == "PENDING") {
                        Spacer(Modifier.size(6.dp))
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)) {
                            Text(
                                text = "待确认",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("参考 ")
                        append(
                            formatRefRange(indicator.refLow, indicator.refHigh, indicator.refText)
                                ?: "未记录"
                        )
                        indicator.sourcePage?.let { append(" · 第 $it 页") }
                        indicator.category.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildString {
                            if (indicator.textValue != null) {
                                append(indicator.textValue)
                            } else {
                                append(formatLabValue(indicator.value))
                                if (indicator.unit.isNotBlank()) append(" ${indicator.unit}")
                            }
                            if (isAbnormal) append(" ↑")
                            if (isLow) append(" ↓")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = valueColor
                    )
                }
                if (isAbnormal && indicator.abnormalFlag == null) {
                    Text(
                        text = "按参考范围推断",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Row {
                    indicator.sourcePage?.let {
                        TextButton(onClick = onJumpSource, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("看原文", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "删除指标",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/** 指标编辑 / 手动添加底部弹层。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndicatorEditSheet(
    initial: LabIndicator,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (IndicatorDraft) -> Unit
) {
    var name by remember { mutableStateOf(initial.rawName) }
    var value by remember { mutableStateOf(formatLabValue(initial.value).takeIf { initial.rawName.isNotBlank() } ?: "") }
    var unit by remember { mutableStateOf(initial.unit) }
    var refLow by remember { mutableStateOf(initial.refLow?.let { formatLabValue(it) } ?: "") }
    var refHigh by remember { mutableStateOf(initial.refHigh?.let { formatLabValue(it) } ?: "") }
    var refText by remember { mutableStateOf(initial.refText ?: "") }
    var flag by remember { mutableStateOf(initial.abnormalFlag) }
    var category by remember { mutableStateOf(initial.category) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var valueError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = if (isNew) "手动添加指标" else "编辑指标（保存后标记为已确认）",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))
            PlainField(label = "指标名", value = name, onChange = { name = it }, error = nameError, placeholder = "如 空腹血糖 / ALT")
            PlainField(
                label = "数值",
                value = value,
                onChange = { value = it.replace(",", ".") },
                error = valueError,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                unit = null
            )
            PlainField(label = "单位", value = unit, onChange = { unit = it }, placeholder = "mmol/L")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlainField(
                    label = "参考下限",
                    value = refLow,
                    onChange = { refLow = it.replace(",", ".") },
                    modifier = Modifier.weight(1f),
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                )
                PlainField(
                    label = "参考上限",
                    value = refHigh,
                    onChange = { refHigh = it.replace(",", ".") },
                    modifier = Modifier.weight(1f),
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                )
            }
            PlainField(
                label = "参考范围原文（可选）",
                value = refText,
                onChange = { refText = it },
                placeholder = "如 3.9-6.1 mmol/L"
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("异常标记", style = MaterialTheme.typography.bodyMedium)
                ChoiceChip("按报告 / 推断", flag == null, onClick = { flag = null })
                ChoiceChip("偏高", flag == true, onClick = { flag = true })
                ChoiceChip("偏低", flag == false, onClick = { flag = false })
            }
            PlainField(label = "分类（可选）", value = category, onChange = { v -> category = v }, maxLength = 30)
            Spacer(Modifier.height(12.dp))
            InkPillButton(
                text = "保存",
                onClick = {
                    val v = value.trim().toDoubleOrNull()
                    if (name.trim().length < 2) {
                        nameError = "请填写指标名"
                    } else if (v == null) {
                        valueError = "请填写数值"
                    } else {
                        onSave(
                            IndicatorDraft(
                                rawName = name.trim(),
                                value = v,
                                unit = unit.trim(),
                                refLow = refLow.trim().toDoubleOrNull(),
                                refHigh = refHigh.trim().toDoubleOrNull(),
                                refText = refText,
                                abnormalFlag = flag,
                                category = category.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
