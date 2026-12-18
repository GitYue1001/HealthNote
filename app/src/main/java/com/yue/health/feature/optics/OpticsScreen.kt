package com.yue.health.feature.optics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton

/**
 * 眼镜主页（方案 §4.2 / §6）：
 * 顶部两张同尺寸大卡——墨色「当前佩戴」眼镜卡（左右眼大号度数 + 散光 / 轴位，底部瞳距 · 折射率 · 重量，标题为配镜日期）
 * 与白色「最近验光」卡（同样结构显示最新一次验光，卡片内不重复显示日期）；
 * 底部「＋ 新增眼镜」「＋ 新增验光」与「验光记录」「眼镜记录」两个列表入口。
 * 全部眼镜列表已移至「眼镜记录」页，主页不再内联展示。
 */
@Composable
fun OpticsScreen(
    onOpenSettings: () -> Unit,
    onOpenGlassesEdit: (Long) -> Unit,
    onAddGlasses: () -> Unit,
    onAddExam: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGlassesRecords: () -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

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
                // ---- 当前佩戴大卡（墨色）----
                RxBigCard(
                    label = if (current != null) "当前佩戴" else "最近一副",
                    badge = if (current == null) "未设为当前" else null,
                    title = shown.displayName,
                    actionText = "编辑",
                    onAction = { onOpenGlassesEdit(shown.id) },
                    left = shown.left,
                    right = shown.right,
                    meta = listOf(
                        "瞳距 ${formatPd(shown.pd)} mm",
                        "折射率 ${shown.refractiveIndex?.let(::formatIndex) ?: "—"}",
                        "重量 ${formatWeight(shown.weightG)} g"
                    ).joinToString(" · "),
                    primary = scheme.surface,
                    secondary = scheme.surface.copy(alpha = 0.82f),
                    background = scheme.onSurface,
                    dividerColor = scheme.surface.copy(alpha = 0.18f),
                    border = null
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---- 最近验光大卡（白色，与眼镜卡同尺寸同结构）----
            RxBigCard(
                label = "最近验光",
                title = latestExam?.examDate?.toString() ?: "还没有验光记录",
                actionText = if (latestExam != null) "查看" else "新增",
                onAction = if (latestExam != null) onOpenExams else onAddExam,
                left = latestExam?.left,
                right = latestExam?.right,
                meta = if (latestExam != null) {
                    buildList {
                        add("瞳距 ${formatPd(latestExam.pd)} mm")
                        latestExam.leftPd?.let { add("左单眼 ${formatPd(it)}") }
                        latestExam.rightPd?.let { add("右单眼 ${formatPd(it)}") }
                        latestExam.org?.takeIf { it.isNotBlank() }?.let(::add)
                        latestExam.optometrist?.takeIf { it.isNotBlank() }?.let { add("验光师 $it") }
                    }.joinToString(" · ")
                } else {
                    "点击新增一条验光记录"
                },
                primary = scheme.onSurface,
                secondary = scheme.onSurfaceVariant,
                background = scheme.surface,
                dividerColor = scheme.outlineVariant,
                border = BorderStroke(1.dp, scheme.outline),
                onClick = if (latestExam != null) onOpenExams else onAddExam
            )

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
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenGlassesRecords,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, scheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface)
            ) {
                Text("眼镜记录", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * 眼镜 / 验光通用大卡：顶部标签 + 标题 + 操作文字按钮，左右眼两栏大号度数，底部一行信息。
 * 两张卡使用同一套 18dp 内边距与结构，保证尺寸一致；仅通过配色区分墨色（当前佩戴）与白色（最近验光）。
 */
@Composable
private fun RxBigCard(
    label: String,
    title: String,
    actionText: String,
    onAction: () -> Unit,
    left: EyeRx?,
    right: EyeRx?,
    meta: String,
    primary: Color,
    secondary: Color,
    background: Color,
    dividerColor: Color,
    border: BorderStroke?,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(20.dp)
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = secondary
                        )
                        if (badge != null) {
                            Spacer(Modifier.size(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = secondary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = primary)
                ) {
                    Text(actionText, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                EyeBigBlock(
                    label = "左眼 L",
                    eye = left,
                    primary = primary,
                    secondary = secondary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(12.dp))
                EyeBigBlock(
                    label = "右眼 R",
                    eye = right,
                    primary = primary,
                    secondary = secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = dividerColor)
            Spacer(Modifier.height(10.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = background,
            border = border
        ) { content() }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = background,
            border = border
        ) { content() }
    }
}

@Composable
private fun EyeBigBlock(
    label: String,
    eye: EyeRx?,
    primary: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = secondary
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = eye?.let { formatSigned(it.sph) } ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                color = primary
            )
            if (eye != null) {
                Spacer(Modifier.size(3.dp))
                Text(
                    text = "D",
                    style = MaterialTheme.typography.bodySmall,
                    color = secondary,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = eye?.let {
                if (it.cyl == 0.0 || it.axis == null) "无散光"
                else "散光 ${formatSigned(it.cyl)}D · 轴位 ${it.axis}°"
            } ?: "暂无数据",
            style = MaterialTheme.typography.bodySmall,
            color = secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
