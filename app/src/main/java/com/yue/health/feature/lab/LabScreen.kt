package com.yue.health.feature.lab

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.LabPurple
import com.yue.health.core.design.PlainField
import java.time.LocalDate

/**
 * 体检报告主页：报告卡片列表（机构 / 日期 / 页数 / 解析状态）+ 导入 + 比较入口。
 */
@Composable
fun LabScreen(
    onOpenSettings: () -> Unit,
    onOpenReport: (Long) -> Unit,
    onOpenCompare: () -> Unit
) {
    val vm: LabViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFileName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<LabReport?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            pendingFileName = queryDisplayName(context, uri)
            pendingUri = uri
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "体检", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { importLauncher.launch(arrayOf("application/pdf")) }) {
                Icon(Icons.Rounded.Add, contentDescription = "导入体检报告 PDF")
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置")
            }
        }
        Spacer(Modifier.height(12.dp))

        if (message != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = message!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { message = null }) { Text("知道了") }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(state.reports, key = { it.id }) { report ->
                LabReportCard(
                    report = report,
                    onClick = { onOpenReport(report.id) },
                    onDelete = { deleting = report }
                )
            }
            if (state.reports.isEmpty() && !state.loading) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text("还没有体检报告", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "点右上角 ＋ 从文件选择器导入体检报告 PDF。" +
                                    "原始文件只保存在本应用内并加密存储；" +
                                    "文本型报告会自动提取指标（待确认），扫描件可手动录入。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        InkPillButton(
            text = "导入体检报告 PDF",
            onClick = { importLauncher.launch(arrayOf("application/pdf")) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )
    }

    // 导入元信息弹窗（报告日期自动从 PDF 读取 / 机构 / 备注）
    pendingUri?.let { uri ->
        var peekedDate by remember(uri) { mutableStateOf<LocalDate?>(null) }
        var peeking by remember(uri) { mutableStateOf(true) }
        LaunchedEffect(uri) {
            vm.peekReportDate(uri) { d ->
                peekedDate = d
                peeking = false
            }
        }
        ImportMetaDialog(
            autoDate = peekedDate,
            dateLoading = peeking,
            onDismiss = { pendingUri = null },
            onConfirm = { date, org, note ->
                vm.importReport(uri, pendingFileName, date, org, note) { msg ->
                    message = msg ?: "导入完成：指标已提取为待确认状态（无提取结果的请在报告详情手动添加）"
                    pendingUri = null
                }
            }
        )
    }

    // 删除报告二次确认
    deleting?.let { report ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这份报告？") },
            text = {
                Text(
                    text = "「${report.orgName.ifBlank { report.fileName }}」（${report.reportDate}）的" +
                        "结构化指标与原始 PDF 将一并删除，且不可恢复。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteReport(report.id)
                    deleting = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ImportMetaDialog(
    autoDate: LocalDate?,
    dateLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var dateText by remember(autoDate) { mutableStateOf(autoDate?.toString() ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var org by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dateError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("报告信息") },
        text = {
            Column {
                Text(
                    text = "已选择 PDF，补充报告信息（原始文件将加密保存在本应用内）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                PlainField(
                    label = "报告日期" + if (dateLoading) "（读取中…）" else if (autoDate != null) "（已从报告读取）" else "（未识别，请手动填写）",
                    value = dateText,
                    onChange = { dateText = it },
                    error = dateError,
                    placeholder = "yyyy-MM-dd"
                )
                TextButton(onClick = { showDatePicker = true }) { Text("选择日期…") }
                PlainField(label = "体检机构（可选）", value = org, onChange = { org = it }, maxLength = 60)
                PlainField(label = "备注（可选）", value = note, onChange = { note = it }, maxLength = 200)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                if (date == null) {
                    dateError = "日期格式应为 yyyy-MM-dd"
                } else {
                    dateError = null
                    onConfirm(date, org, note)
                }
            }) { Text("导入") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showDatePicker) {
        com.yue.health.core.design.HealthDatePickerDialog(
            initial = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull() ?: LocalDate.now(),
            allowFuture = true,
            onDismiss = { showDatePicker = false },
            onConfirm = {
                dateText = it.toString()
                dateError = null
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun LabReportCard(
    report: LabReport,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    HealthCard(
        onClick = onClick,
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.orgName.ifBlank { report.fileName },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "报告日期 ${report.reportDate} · ${report.pageCount} 页",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (report.parseStatus) {
                        "TEXT_OK" -> StatusChip("已提取指标", LabPurple)
                        "SCANNED" -> StatusChip("扫描件 · 待手动录入", scheme.onSurfaceVariant)
                        "PARSE_FAILED" -> StatusChip("自动解析失败 · 手动录入", scheme.error)
                        else -> StatusChip("处理中", scheme.onSurfaceVariant)
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除报告",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String =
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else ""
        } ?: ""
    } catch (_: Exception) {
        ""
    }
