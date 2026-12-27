package com.yue.health.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yue.health.HealthTab
import com.yue.health.core.data.NavBarConfig
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.design.HealthCard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val NavRowHeight = 56.dp

/**
 * 底栏导航设置（v1.17.0）：拖动左侧手柄调整顺序，开关控制标签是否显示在底栏。
 * 顺序与隐藏状态即时保存到 DataStore，AppRoot 实时生效。
 */
@Composable
fun NavBarSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    // 本地状态先同步更新界面，再异步落库（拖动换位时界面无需等 DataStore 回流）。
    val configState = remember { mutableStateOf<NavBarConfig?>(null) }

    LaunchedEffect(Unit) {
        configState.value = store.navBarConfig.first()
    }

    fun update(next: NavBarConfig) {
        if (next == configState.value) return
        configState.value = next
        scope.launch { store.saveNavBarConfig(next) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(text = "底栏导航", style = MaterialTheme.typography.titleLarge)
        }

        val config = configState.value ?: return@Column
        val scheme = MaterialTheme.colorScheme
        val rows = config.order.mapNotNull { id -> HealthTab.entries.firstOrNull { it.route == id } }
        val rowHeightPx = with(LocalDensity.current) { NavRowHeight.toPx() }
        var draggingRoute by remember { mutableStateOf<String?>(null) }
        var dragOffsetPx by remember { mutableFloatStateOf(0f) }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "拖动左侧手柄调整底栏顺序；关闭开关可隐藏标签。至少保留 1 个标签显示在底栏。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            HealthCard(contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
                rows.forEachIndexed { index, tab ->
                    key(tab.route) {
                        val isHidden = tab.route in config.hidden
                        val isDragging = draggingRoute == tab.route
                        val rowModifier = if (isDragging) {
                            Modifier
                                .zIndex(1f)
                                .graphicsLayer { translationY = dragOffsetPx }
                                .shadow(8.dp, RoundedCornerShape(14.dp))
                                .background(scheme.surface, RoundedCornerShape(14.dp))
                        } else {
                            Modifier
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(NavRowHeight)
                                .then(rowModifier)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .pointerInput(tab.route) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingRoute = tab.route
                                                dragOffsetPx = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val current = configState.value ?: return@detectDragGestures
                                                dragOffsetPx += dragAmount.y
                                                val from = current.order.indexOf(tab.route)
                                                if (from < 0) return@detectDragGestures
                                                val to = when {
                                                    dragOffsetPx > rowHeightPx / 2f && from < current.order.lastIndex -> from + 1
                                                    dragOffsetPx < -rowHeightPx / 2f && from > 0 -> from - 1
                                                    else -> -1
                                                }
                                                if (to >= 0) {
                                                    dragOffsetPx -= (to - from) * rowHeightPx
                                                    update(current.move(from, to))
                                                }
                                            },
                                            onDragEnd = {
                                                draggingRoute = null
                                                dragOffsetPx = 0f
                                            },
                                            onDragCancel = {
                                                draggingRoute = null
                                                dragOffsetPx = 0f
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "拖动排序",
                                    tint = scheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = tab.accent.copy(alpha = if (isHidden) 0.35f else 1f),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isHidden) scheme.onSurface.copy(alpha = 0.4f) else scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = !isHidden,
                                // 已隐藏的随时可重新打开；可见标签在只剩最后一个时不允许关闭
                                enabled = isHidden || config.visible.size > 1,
                                onCheckedChange = { shown -> update(config.setVisible(tab.route, shown)) }
                            )
                        }
                        if (index < rows.lastIndex) {
                            HorizontalDivider(
                                color = scheme.outlineVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { update(NavBarConfig.DEFAULT) },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("恢复默认")
            }
        }
    }
}
