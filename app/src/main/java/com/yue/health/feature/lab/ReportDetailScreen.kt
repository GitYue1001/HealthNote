package com.yue.health.feature.lab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import java.io.File

/**
 * 报告浏览（1.7.0 归档模式）：只展示原始 PDF，支持翻页 / 缩放 / 跳页，
 * 并提供「对比」入口进入双份 PDF 对比；不再有指标列表与手动录入。
 */
@Composable
fun ReportDetailScreen(
    reportId: Long,
    initialPage: Int,
    onBack: () -> Unit,
    onOpenCompare: (Long) -> Unit
) {
    val vm: LabViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    val report = uiState.reports.firstOrNull { it.id == reportId }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var jumpSerial by remember { mutableIntStateOf(if (initialPage > 0) 1 else 0) }
    var jumpPage by remember { mutableIntStateOf(initialPage) }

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
                    text = report?.orgName?.ifBlank { report.fileName } ?: "报告浏览",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (report != null) {
                    Text(
                        text = "体检日期 ${report.reportDate} · ${report.pageCount} 页",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = { onOpenCompare(reportId) }) { Text("对比") }
        }
        Spacer(Modifier.height(8.dp))

        PdfViewer(
            plainFile = pdfFile,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp),
            jumpSerial = jumpSerial,
            jumpPage = jumpPage,
            onRelease = { vm.releasePlainPdf(reportId) }
        )
    }
}
