package com.yue.health.feature.optics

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton

/**
 * 验光记录列表（方案 §4.2）：按日期倒序，每条显示日期、左右眼度数 / 散光 / 轴位、瞳距；
 * 点击编辑，删除二次确认（来源为该记录的眼镜保留，仅解除来源关联）。
 */
@Composable
fun ExamListScreen(
    onBack: () -> Unit,
    onAddExam: () -> Unit,
    onOpenExam: (Long) -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<RefractionExam?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        OpticsTopBar(
            title = "验光记录",
            onBack = onBack
        ) {
            TextButton(onClick = onAddExam) {
                Text("＋ 新增", style = MaterialTheme.typography.labelLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.loading && state.exams.isEmpty()) {
                item {
                    HealthCard {
                        Text("还没有验光记录", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "记录一次验光（日期、左右眼球镜 / 柱镜 / 轴位、瞳距），保存后可一键带着度数新建一副眼镜。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(state.exams, key = { it.id }) { exam ->
                ExamCard(
                    exam = exam,
                    onClick = { onOpenExam(exam.id) },
                    onDelete = { pendingDelete = exam }
                )
            }
            item {
                InkPillButton(
                    text = "＋ 新增验光",
                    onClick = onAddExam,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除 ${del.examDate} 的验光记录？") },
            text = { Text("删除后无法恢复；由该记录生成的眼镜会保留，只解除来源关联。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteExam(del.id)
                    pendingDelete = null
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ExamCard(
    exam: RefractionExam,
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
                    text = exam.examDate.toString(),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "左眼  ${rxDetail(exam.left)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "右眼  ${rxDetail(exam.right)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(4.dp))
                val extra = buildList {
                    add("瞳距 ${formatPd(exam.pd)} mm")
                    exam.leftPd?.let { add("左单眼 ${formatPd(it)}") }
                    exam.rightPd?.let { add("右单眼 ${formatPd(it)}") }
                }.joinToString(" · ")
                Text(
                    text = extra,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                val who = listOfNotNull(
                    exam.org?.takeIf { it.isNotBlank() },
                    exam.optometrist?.takeIf { it.isNotBlank() }?.let { "验光师 $it" }
                ).joinToString(" · ")
                if (who.isNotEmpty()) {
                    Text(
                        text = who,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除验光记录",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
