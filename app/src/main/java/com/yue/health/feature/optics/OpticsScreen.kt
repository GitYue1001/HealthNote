package com.yue.health.feature.optics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.OpticsBlue

/**
 * 眼镜主页（方案 §4.2 / §6）：
 * 墨色「当前佩戴」主卡（左右眼两栏大号度数 + 散光 / 轴位，底部瞳距 · 折射率 · 重量 · 配镜日期，右上编辑）；
 * 未设当前且有眼镜时展示最新一副并标注「未设为当前」；
 * 「全部眼镜」列表（当前标签、设为当前、删除二次确认）；最近验光入口；
 * 底部「＋ 新增眼镜」「＋ 新增验光」（无需进验光记录列表即可直接新增）「验光记录」。
 */
@Composable
fun OpticsScreen(
    onOpenSettings: () -> Unit,
    onOpenGlassesEdit: (Long) -> Unit,
    onAddGlasses: () -> Unit,
    onAddExam: () -> Unit,
    onOpenExams: () -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<Glasses?>(null) }

    val current = state.glasses.firstOrNull { it.isCurrent }
    val shown = current ?: state.glasses.firstOrNull()
    val latestExam = state.exams.firstOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        OpticsTopBar(title = "眼镜") {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            if (state.loading) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "加载中…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            } else if (shown == null) {
                HealthCard {
                    Text("还没有眼镜记录", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "新增验光记录后可一键带入度数与瞳距生成眼镜草稿，也可以直接手动新增一副眼镜。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else {
                // ---- 当前佩戴主卡（墨色）----
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.onSurface
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (current != null) "当前佩戴" else "最近一副",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.surface.copy(alpha = 0.68f)
                                    )
                                    if (current == null) {
                                        Spacer(Modifier.size(8.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = scheme.surface.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "未设为当前",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.surface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = shown.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.surface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { onOpenGlassesEdit(shown.id) },
                                colors = ButtonDefaults.textButtonColors(contentColor = scheme.surface)
                            ) {
                                Text("编辑", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            EyeBigBlock(
                                label = "左眼 L",
                                eye = shown.left,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.size(12.dp))
                            EyeBigBlock(
                                label = "右眼 R",
                                eye = shown.right,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = scheme.surface.copy(alpha = 0.18f))
                        Spacer(Modifier.height(10.dp))
                        val meta = buildList {
                            add("瞳距 ${formatPd(shown.pd)} mm")
                            add("折射率 ${shown.refractiveIndex?.let(::formatIndex) ?: "—"}")
                            add("重量 ${formatWeight(shown.weightG)} g")
                            shown.purchaseDate?.let { add("${it} 配镜") }
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.surface.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // ---- 最近验光入口 ----
            HealthCard(onClick = onOpenExams) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "验光记录",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(2.dp))
                        if (latestExam != null) {
                            Text(
                                text = "最近验光 ${latestExam.examDate}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = examSummary(latestExam),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "还没有验光记录，点击查看或新增",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (state.glasses.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "全部眼镜",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "共 ${state.glasses.size} 副",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.glasses.forEach { g ->
                        GlassesListCard(
                            glasses = g,
                            onClick = { onOpenGlassesEdit(g.id) },
                            onSetCurrent = { vm.setCurrentGlasses(g.id) },
                            onDelete = { pendingDelete = g }
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InkPillButton(
                    text = "＋ 新增眼镜",
                    onClick = onAddGlasses,
                    modifier = Modifier.weight(1f)
                )
                InkPillButton(
                    text = "＋ 新增验光",
                    onClick = onAddExam,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenExams,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, scheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface)
            ) {
                Text("验光记录", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除眼镜「${del.displayName}」？") },
            text = { Text("删除后无法恢复；如果它是当前佩戴，删除后将不再有当前佩戴眼镜。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteGlasses(del.id)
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
private fun EyeBigBlock(
    label: String,
    eye: EyeRx,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.surface.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatSigned(eye.sph),
                style = MaterialTheme.typography.headlineMedium,
                color = scheme.surface
            )
            Spacer(Modifier.size(3.dp))
            Text(
                text = "D",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.surface.copy(alpha = 0.75f),
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (eye.cyl == 0.0 || eye.axis == null) {
                "无散光"
            } else {
                "散光 ${formatSigned(eye.cyl)}D · 轴位 ${eye.axis}°"
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.surface.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun GlassesListCard(
    glasses: Glasses,
    onClick: () -> Unit,
    onSetCurrent: () -> Unit,
    onDelete: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    HealthCard(
        onClick = onClick,
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = glasses.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (glasses.isCurrent) {
                        Spacer(Modifier.size(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = OpticsBlue.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "当前",
                                style = MaterialTheme.typography.labelSmall,
                                color = OpticsBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                val dateText = glasses.purchaseDate?.let { "${it} 配镜" } ?: "未填写配镜日期"
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "左 ${rxCompact(glasses.left)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "右 ${rxCompact(glasses.right)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "瞳距 ${formatPd(glasses.pd)} mm" +
                        (glasses.refractiveIndex?.let { " · 折射率 ${formatIndex(it)}" } ?: "") +
                        " · ${formatWeight(glasses.weightG)} g",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除眼镜",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!glasses.isCurrent) {
                    TextButton(
                        onClick = onSetCurrent,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "设为当前",
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
