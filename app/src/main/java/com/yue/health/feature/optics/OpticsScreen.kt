package com.yue.health.feature.optics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthTopBar
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton

/**
 * 眼镜主页（方案 §4.2 / §6）：
 * 顶部两张同尺寸大卡——墨色「当前佩戴」眼镜卡（左右眼大号度数 + 散光 / 轴位，底部瞳距 · 折射率 · 重量，标题为配镜日期）
 * 与白色「最近验光」卡（同样结构显示最新一次验光，卡片内不重复显示日期）；
 * 两张卡都整卡点击：有记录进对应列表页、无记录直接进新增；卡片上不再有「编辑 / 查看」文字按钮。
 * 底部保留「＋ 新增眼镜」「＋ 新增验光」两个新增入口；「验光记录」「眼镜记录」两个列表入口已移除。
 */
@Composable
fun OpticsScreen(
    onOpenSettings: () -> Unit,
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
        HealthTopBar(title = "眼镜", onOpenSettings = onOpenSettings)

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
                HealthCard(onClick = onAddGlasses) {
                    Text("还没有眼镜记录", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "点此新增一副眼镜；也可以先新增验光记录，再一键带入度数与瞳距。",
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
                    left = shown.left,
                    right = shown.right,
                    meta = buildList {
                        add("瞳距 ${formatPd(shown.pd)} mm")
                        add("折射率 ${shown.refractiveIndex?.let(::formatIndex) ?: "—"}")
                        add("重量 ${formatWeight(shown.weightG)} g")
                        shown.frameParams?.takeIf { it.isNotBlank() }?.let { add("镜框 $it") }
                    }.joinToString(" · "),
                    primary = scheme.surface,
                    secondary = scheme.surface.copy(alpha = 0.82f),
                    background = scheme.onSurface,
                    dividerColor = scheme.surface.copy(alpha = 0.18f),
                    border = null,
                    onClick = onOpenGlassesRecords
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---- 最近验光大卡（白色，与眼镜卡同尺寸同结构）----
            RxBigCard(
                label = "最近验光",
                title = latestExam?.examDate?.toString() ?: "还没有验光记录",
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
        }
    }
}

/**
 * 眼镜 / 验光通用大卡：顶部标签 + 标题，左右眼两栏大号度数，底部一行信息；整卡可点击。
 * 两张卡使用同一套 18dp 内边距与结构，保证尺寸一致；仅通过配色区分墨色（当前佩戴）与白色（最近验光）。
 */
@Composable
private fun RxBigCard(
    label: String,
    title: String,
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
