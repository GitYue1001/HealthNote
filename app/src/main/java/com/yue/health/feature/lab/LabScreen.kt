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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.HealthTopBar
import com.yue.health.core.design.InkPillButton
import com.yue.health.feature.lock.AppLock
import com.yue.health.core.design.PlainField
import com.yue.health.core.design.bindField
import com.yue.health.core.design.rememberFormFocus
import java.time.LocalDate

/**
 * 体检报告归档主页：按体检日期由早到晚展示报告卡片，点卡片进入纯 PDF 浏览。
 */
@Composable
fun LabScreen(
    onOpenSettings: () -> Unit,
    onOpenReport: (Long) -> Unit
) {
    val vm: LabViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locked by AppLock.locked.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFileName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<LabReport?>(null) }
    var editing by remember { mutableStateOf<LabReport?>(null) }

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

    Column(modifier = Modifier.fillMaxSize()) {
        HealthTopBar(title = "体检", onOpenSettings = onOpenSettings)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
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
                    onEdit = { editing = report },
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
                                text = "点下方按钮从文件选择器导入体检报告 PDF。" +
                                    "原始文件只保存在本应用内并加密存储，按体检日期由早到晚归档；" +
                                    "点开报告可浏览原件，并在浏览页选择另一份对比。",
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

    // 锁定时不渲染弹窗：应用锁覆层无法盖住独立 Dialog 窗口，
    // 从文件选择器返回上锁时避免「报告信息」弹窗浮在锁屏之上；解锁后 pendingUri 仍在，自动弹出。
    if (!locked) {
    // 导入元信息弹窗（体检日期手动填写 / 机构 / 备注）
    pendingUri?.let { uri ->
        ReportMetaDialog(
            title = "报告信息",
            intro = "已选择 PDF，补充报告信息（原始文件将加密保存在本应用内）：",
            confirmLabel = "导入",
            onDismiss = { pendingUri = null },
            onConfirm = { date, org, note ->
                vm.importReport(uri, pendingFileName, date, org, note) { msg ->
                    message = msg ?: "导入完成：报告已按体检日期归档"
                    pendingUri = null
                }
            }
        )
    }

    // 编辑报告元信息弹窗（预填当前值）
    editing?.let { report ->
        ReportMetaDialog(
            title = "编辑报告信息",
            intro = "修改体检日期 / 机构 / 备注，PDF 文件不变，列表按新日期重新排序：",
            confirmLabel = "保存",
            initialDate = report.reportDate,
            initialOrg = report.orgName,
            initialNote = report.note,
            onDismiss = { editing = null },
            onConfirm = { date, org, note ->
                vm.updateReportMeta(report.id, date, org, note)
                editing = null
                message = "报告信息已更新"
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
                        "原始 PDF 将一并删除，且不可恢复。",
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
    }
}

/**
 * 报告元信息弹窗：导入时填写、编辑时预填（日期必填，带日期选择器）。
 */
@Composable
private fun ReportMetaDialog(
    title: String,
    intro: String,
    confirmLabel: String,
    initialDate: LocalDate? = null,
    initialOrg: String = "",
    initialNote: String = "",
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var dateText by remember { mutableStateOf(initialDate?.toString() ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var org by remember { mutableStateOf(initialOrg) }
    var note by remember { mutableStateOf(initialNote) }
    var dateError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // 弹窗内创建：回车顺序 体检日期(0) → 体检机构(1) → 备注(2)
            val form = rememberFormFocus()
            val dateForm = form.bindField(0)
            val orgForm = form.bindField(1)
            val noteForm = form.bindField(2)
            Column(modifier = Modifier.imePadding().verticalScroll(rememberScrollState())) {
                Text(
                    text = intro,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                PlainField(
                    label = "体检日期（必填，用于归档排序）",
                    value = dateText,
                    onChange = { dateText = it },
                    error = dateError,
                    placeholder = "yyyy-MM-dd",
                    formField = dateForm
                )
                TextButton(onClick = { showDatePicker = true }) { Text("选择日期…") }
                PlainField(
                    label = "体检机构（可选）",
                    value = org,
                    onChange = { org = it },
                    maxLength = 60,
                    formField = orgForm
                )
                PlainField(
                    label = "备注（可选）",
                    value = note,
                    onChange = { note = it },
                    maxLength = 200,
                    formField = noteForm
                )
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
            }) { Text(confirmLabel) }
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
    onEdit: () -> Unit,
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
                    text = report.reportDate.toString(),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${report.orgName.ifBlank { report.fileName }} · ${report.pageCount} 页",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (report.note.isNotBlank()) {
                    Text(
                        text = report.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "编辑报告信息",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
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

private fun queryDisplayName(context: android.content.Context, uri: Uri): String =
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else ""
        } ?: ""
    } catch (_: Exception) {
        ""
    }
