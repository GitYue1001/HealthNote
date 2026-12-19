package com.yue.health.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 各主页面统一顶栏：标题 + 可选右侧操作（如身体页「＋ 记录」）+ 右上角设置齿轮。
 * 齿轮固定为 48dp 点击区 / 24dp 图标，距屏幕右侧 8dp、距顶部 8dp；所有主页面共用，
 * 避免各页内边距不同导致齿轮位置或大小不一致。
 * [centered] 为 true 时标题居中（可带 [subtitle]，如经期页月份下拉），齿轮仍钉在同一坐标。
 */
@Composable
fun HealthTopBar(
    title: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    subtitle: (@Composable () -> Unit)? = null
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (centered) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp, start = 64.dp, end = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
                subtitle?.invoke()
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                actions()
                SettingsGearButton(onOpenSettings)
            }
        }
        if (centered) {
            Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp)) {
                SettingsGearButton(onOpenSettings)
            }
        }
    }
}

@Composable
private fun SettingsGearButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "设置",
            modifier = Modifier.size(24.dp)
        )
    }
}
