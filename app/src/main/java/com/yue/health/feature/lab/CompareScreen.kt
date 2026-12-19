package com.yue.health.feature.lab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File

/**
 * PDF 对比（1.7.x）：两栏各自独立浏览一份原始 PDF，竖屏上下排列、横屏左右排列。
 * 进入时左栏=当前报告，右栏由用户从弹层自选；每栏「更换」可随时替换
 * （例如先看 1 与 2，再把左栏换成 3 即变成 3 与 2）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
    reportId: Long,
    onBack: () -> Unit
) {
    val vm: LabViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val reports = uiState.reports

    var leftId by remember { mutableStateOf(reportId) }
    var rightId by remember { mutableStateOf(-1L) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true=左栏，false=右栏，null=不选

    // 进入对比页：左栏=当前报告，右栏空置并自动弹出选择列表，由用户自己挑对比文件。
    LaunchedEffect(Unit) {
        if (rightId == -1L) picking = false
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        val sideBySide = maxWidth > maxHeight
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("PDF 对比", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "竖屏上下 / 横屏左右 · 每栏可单独更换",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            val pane: @Composable (Long?, Boolean) -> Unit = { id, isLeft ->
                val report = reports.firstOrNull { it.id == id }
                key(id ?: -1L) {
                    ComparePane(
                        vm = vm,
                        report = report,
                        cacheTag = if (isLeft) "left" else "right",
                        onReplace = { picking = isLeft }
                    )
                }
            }

            if (sideBySide) {
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    BoxWithConstraints(modifier = Modifier.weight(1f)) {
                        pane(leftId, true)
                    }
                    Spacer(Modifier.width(8.dp))
                    BoxWithConstraints(modifier = Modifier.weight(1f)) {
                        pane(rightId, false)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    BoxWithConstraints(modifier = Modifier.weight(1f)) {
                        pane(leftId, true)
                    }
                    Spacer(Modifier.height(8.dp))
                    BoxWithConstraints(modifier = Modifier.weight(1f)) {
                        pane(rightId, false)
                    }
                }
            }
        }
    }

    picking?.let { isLeft ->
        val exclude = if (isLeft) rightId else leftId
        val sideName = if (isLeft) "左" else "右"
        ModalBottomSheet(onDismissRequest = { picking = null }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Text("选择$sideName 栏报告", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (reports.filter { it.id != exclude }.isEmpty()) {
                    Text(
                        text = "没有其他可对比的报告，请先导入另一份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                reports.filter { it.id != exclude }.forEach { r ->
                    Surface(
                        onClick = {
                            if (isLeft) leftId = r.id else rightId = r.id
                            picking = null
                        },
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${r.reportDate} · ${r.orgName.ifBlank { r.fileName }}（${r.pageCount} 页）",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparePane(
    vm: LabViewModel,
    report: LabReport?,
    cacheTag: String,
    onReplace: () -> Unit
) {
    var pdfFile by remember { mutableStateOf<File?>(null) }
    val reportId = report?.id ?: -1L

    LaunchedEffect(reportId, cacheTag) {
        pdfFile = null
        if (reportId > 0) vm.openPlainPdf(reportId, cacheTag) { pdfFile = it }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report?.orgName?.ifBlank { report.fileName } ?: "未选择报告",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = report?.let { "${it.reportDate} · ${it.pageCount} 页" } ?: "点上方更换选择一份",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onReplace) { Text("更换") }
        }
        Spacer(Modifier.height(4.dp))
        if (report != null) {
            PdfViewer(
                plainFile = pdfFile,
                modifier = Modifier.fillMaxWidth().weight(1f),
                onRelease = { vm.releasePlainPdf(reportId, cacheTag) }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f).clickable { onReplace() },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("还没有可对比的报告", style = MaterialTheme.typography.bodyMedium)
                    Text("点上方「更换」选择一份", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
