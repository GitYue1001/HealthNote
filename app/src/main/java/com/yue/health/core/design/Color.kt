package com.yue.health.core.design

import androidx.compose.ui.graphics.Color

/**
 * 全部色值集中在这里，页面里不写死颜色。
 * 视觉方向：温暖克制的「健康手账」——暖米白纸感底 + 白卡片 + 墨色主按钮，
 * 颜色只用来标注状态和数据，不做装饰。
 */

// ---- 浅色 ----
val PaperLight = Color(0xFFFAF8F5)
val CardLight = Color(0xFFFFFFFF)
val InkLight = Color(0xFF23211F)
val InkSoftLight = Color(0xFF6F6A63)
val LineLight = Color(0xFFEAE5DE)
val LineSoftLight = Color(0xFFF1EDE7)
val FieldLight = Color(0xFFF3EFE9)
val ScrimLight = Color(0xFF000000)

// ---- 深色 ----
val PaperDark = Color(0xFF141312)
val CardDark = Color(0xFF1E1D1B)
val InkDark = Color(0xFFF2EFEA)
val InkSoftDark = Color(0xFFA39D94)
val LineDark = Color(0xFF2E2C29)
val LineSoftDark = Color(0xFF272522)
val FieldDark = Color(0xFF2A2825)
val ScrimDark = Color(0xFF000000)

// ---- 语义色（模块强调色，浅/深主题共用） ----
val PeriodPink = Color(0xFFEE5A86)       // 经期 / 预测经期
val OvulationAmber = Color(0xFFF29B38)   // 排卵日（实心琥珀橙，与青色斜纹的排卵期拉开区分）
val FertileCyan = Color(0xFF45BEDC)      // 排卵期
val BodyTeal = Color(0xFF3F9A8C)         // 身体图表
val OpticsBlue = Color(0xFF4C7FC4)       // 眼镜
val LabPurple = Color(0xFF8272AE)        // 体检报告
val MedAmber = Color(0xFFC97A2B)         // 药品（1.8.0）

// 状态色块内的文字颜色（反白）。青色底浅，用深墨字保证对比度。
val OnPeriod = Color(0xFFFFFFFF)
val OnOvulation = Color(0xFF3D2600)      // 琥珀橙底配深墨字
val OnFertile = Color(0xFF0E2A33)

// 警告（不规律 / 推迟 / 校验提示）
val WarnLight = Color(0xFFB5791F)
val WarnContainerLight = Color(0xFFFBEFD9)
val OnWarnContainerLight = Color(0xFF4A3308)
val WarnDark = Color(0xFFE2B25F)
val WarnContainerDark = Color(0xFF3A2E18)
val OnWarnContainerDark = Color(0xFFF5E3BD)

// 错误
val ErrorLight = Color(0xFFC0392B)
val ErrorContainerLight = Color(0xFFFBE4E1)
val OnErrorContainerLight = Color(0xFF5A1A12)
val ErrorDark = Color(0xFFFF8A80)
val ErrorContainerDark = Color(0xFF4A1F1A)
val OnErrorContainerDark = Color(0xFFFBD9D5)
