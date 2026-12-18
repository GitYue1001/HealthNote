package com.yue.health.feature.band

import androidx.compose.runtime.Composable
import com.yue.health.ModulePlaceholder
import com.yue.health.core.design.BodyTeal

@Composable
fun BandScreen(onOpenSettings: () -> Unit) {
    ModulePlaceholder(
        title = "手环",
        headline = "小米手环数据",
        description = "通过 Health Connect 读取小米运动健康写入的步数、心率、静息心率、血氧、睡眠、卡路里与距离，本地缓存后展示今日概览与趋势。",
        milestone = "M4",
        accent = BodyTeal,
        onOpenSettings = onOpenSettings
    )
}
