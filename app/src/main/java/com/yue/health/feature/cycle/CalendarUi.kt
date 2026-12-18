package com.yue.health.feature.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.FertileCyan
import com.yue.health.core.design.OnOvulation
import com.yue.health.core.design.OnPeriod
import com.yue.health.core.design.OvulationAmber
import com.yue.health.core.design.PeriodPink
import java.time.LocalDate
import java.time.YearMonth

/** 月历单格高度；月历总高 = 行数 × 此值。 */
val CALENDAR_ROW_HEIGHT = 46.dp

/** 当月占几周（4–6 行）：1 号前的偏移 + 当月天数，向上取整。 */
fun rowsOf(month: YearMonth): Int {
    val leading = month.atDay(1).dayOfWeek.value - 1 // 周一 = 0
    return (leading + month.lengthOfMonth() + 6) / 7
}

/** 当月网格格数 = 行数 × 7；首行前导、末行尾部由上月 / 下月日期补满。 */
fun cellsOf(month: YearMonth): Int = rowsOf(month) * 7

/** 月历网格第一格（周一）的日期。 */
fun gridStartOf(month: YearMonth): LocalDate {
    val first = month.atDay(1)
    return first.minusDays((first.dayOfWeek.value - 1).toLong())
}

/** 日期类型圆形色块：实心粉圆 = 经期；实心琥珀橙圆 = 排卵日；粉 / 青斜纹圆 = 预测经期 / 排卵期。 */
@Composable
fun MarkCircle(type: DayType, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val alpha = if (dimmed) 0.38f else 1f
    Canvas(modifier = modifier) {
        when (type) {
            DayType.ACTUAL_PERIOD -> drawCircle(color = PeriodPink.copy(alpha = alpha))
            DayType.PREDICTED_PERIOD -> drawStripedCircle(PeriodPink.copy(alpha = alpha), 0.14f)
            DayType.OVULATION -> drawCircle(color = OvulationAmber.copy(alpha = alpha))
            DayType.FERTILE -> drawStripedCircle(FertileCyan.copy(alpha = alpha), 0.24f)
            DayType.SAFE -> Unit
        }
    }
}

private fun DrawScope.drawStripedCircle(color: Color, baseAlpha: Float) {
    val radius = size.minDimension / 2f
    val circle = Path().apply {
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    clipPath(circle) {
        drawRect(color = color.copy(alpha = baseAlpha))
        val spacing = 5.dp.toPx()
        val stroke = 1.8.dp.toPx()
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(
                color = color,
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = stroke
            )
            x += spacing
        }
    }
}

@Composable
fun CycleLegendItem(type: DayType, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MarkCircle(type = type, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 月历单格：点选即选中（墨色外圈）；今天未选中时数字下方有小圆点。
 * [inCurrentMonth] 为 false 时是上月 / 下月补位日期：色块照常画，数字换灰以区分。
 */
@Composable
fun CalendarDayCell(
    date: LocalDate,
    markType: DayType,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inCurrentMonth: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val textColor = when {
        !inCurrentMonth && markType == DayType.ACTUAL_PERIOD -> OnPeriod.copy(alpha = 0.8f)
        !inCurrentMonth && markType == DayType.OVULATION -> OnOvulation.copy(alpha = 0.6f)
        !inCurrentMonth -> scheme.onSurfaceVariant.copy(alpha = 0.55f)
        markType == DayType.ACTUAL_PERIOD -> OnPeriod
        markType == DayType.OVULATION -> OnOvulation
        else -> scheme.onSurface
    }
    Box(
        modifier = modifier
            .height(CALENDAR_ROW_HEIGHT)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(
                    if (selected) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                MarkCircle(type = markType, modifier = Modifier.matchParentSize())
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
            }
        }
        if (isToday && !selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 1.dp)
                    .size(4.dp)
                    .background(scheme.onSurfaceVariant, CircleShape)
            )
        }
    }
}

/**
 * 单月网格：行数按当月实际周数（4–6 行，见 [rowsOf]），首行前导空位填上月末尾日期、
 * 末行尾随空位填下月初日期。[marks] 需覆盖整张网格 [cellsOf] 天（由调用方按 [gridStartOf] 起计算）。
 * （全屏月份选择页见 core/design/MonthPicker.kt，经期与日期选择弹窗共用。）
 */
@Composable
fun MonthGrid(
    month: YearMonth,
    marks: Map<LocalDate, DayMark>,
    selectedDate: LocalDate,
    today: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridStart = remember(month) { gridStartOf(month) }
    val rows = remember(month) { rowsOf(month) }
    Column(modifier = modifier.fillMaxWidth()) {
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val date = gridStart.plusDays((row * 7 + col).toLong())
                    CalendarDayCell(
                        date = date,
                        markType = marks[date]?.type ?: DayType.SAFE,
                        selected = date == selectedDate,
                        isToday = date == today,
                        inCurrentMonth = YearMonth.from(date) == month,
                        onClick = { onSelectDate(date) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
