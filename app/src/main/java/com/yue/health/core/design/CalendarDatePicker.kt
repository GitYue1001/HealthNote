package com.yue.health.core.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** 日历弹窗单格高度；月历总高 = 当月行数 × 此值。 */
private val DAY_CELL_HEIGHT = 40.dp

/** 月历第一格（周一）的日期。 */
private fun gridStartOf(month: YearMonth): LocalDate {
    val first = month.atDay(1)
    return first.minusDays((first.dayOfWeek.value - 1).toLong())
}

/** 当月占几周（4–6 行）。 */
private fun weekRowsOf(month: YearMonth): Int {
    val leading = month.atDay(1).dayOfWeek.value - 1
    return (leading + month.lengthOfMonth() + 6) / 7
}

/**
 * 日期选择弹窗（自绘月历，替代系统 DatePicker）：
 * - 顶部「yyyy 年 M 月 ▾」可点，打开与经期主页一致的 [MonthPickerScreen] 全屏月份选择页（年份不限，可一直向上翻）；
 * - 月历支持左右滑动切换上下月（起始锚点 1900-01 或 minDate 所在月，在月份选择页选了更早的月份会自动向前扩展；上界为今天 / 允许未来时今天+5 年），也可点左右箭头或点选邻月日期切月；
 * - 行数按当月实际周数 4–6 行自适应，首尾用邻月日期补齐；邻月日期数字变灰但可选；
 * - 未来日期（默认）或早于 [minDate] 的日期置灰不可选；点选后按「确定」返回。
 */
@Composable
fun HealthDatePickerDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
    allowFuture: Boolean = false,
    minDate: LocalDate? = null
) {
    val scheme = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    val initialDate = remember(initial) { initial ?: today }
    var selected by remember(initialDate) { mutableStateOf(initialDate) }
    var showMonthPicker by remember { mutableStateOf(false) }

    fun selectable(date: LocalDate): Boolean {
        if (!allowFuture && date > today) return false
        if (minDate != null && date < minDate) return false
        return true
    }

    val maxMonth = remember(allowFuture, today) {
        if (allowFuture) YearMonth.from(today).plusYears(5) else YearMonth.from(today)
    }
    // 月历分页的起始月：默认 1900-01（或 minDate 所在月）；在月份选择页选到更早的月份时向前扩展，
    // 不设年份下限。扩展时页码整体后移，用 requestScrollToPage(0) 在下一帧测量前定位到新起始月。
    val initialStartMonth = remember(minDate) {
        minDate?.let { YearMonth.from(it) } ?: YearMonth.of(1900, 1)
    }
    var pagerStartMonth by remember { mutableStateOf(initialStartMonth) }
    val pageCount = (ChronoUnit.MONTHS.between(pagerStartMonth, maxMonth).toInt() + 1).coerceAtLeast(1)
    fun monthForPage(page: Int): YearMonth = pagerStartMonth.plusMonths(page.toLong())
    fun pageForMonth(month: YearMonth): Int =
        ChronoUnit.MONTHS.between(pagerStartMonth, month).toInt().coerceIn(0, pageCount - 1)

    val pagerState = rememberPagerState(
        initialPage = remember { pageForMonth(YearMonth.from(initialDate)) },
        pageCount = { pageCount }
    )
    val scope = rememberCoroutineScope()
    val displayedMonth = monthForPage(pagerState.currentPage)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surface,
            border = BorderStroke(1.dp, scheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp, bottom = 8.dp)
            ) {
                Text(
                    text = "选择日期",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp)
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val target = (pagerState.currentPage - 1).coerceIn(0, pageCount - 1)
                            scope.launch { pagerState.animateScrollToPage(target) }
                        },
                        enabled = displayedMonth > pagerStartMonth
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "上个月")
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showMonthPicker = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${displayedMonth.year} 年 ${displayedMonth.monthValue} 月",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "选择月份",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val target = (pagerState.currentPage + 1).coerceIn(0, pageCount - 1)
                            scope.launch { pagerState.animateScrollToPage(target) }
                        },
                        enabled = displayedMonth < maxMonth
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "下个月")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))

                // 左右滑动切月；行数随当月周数（4–6 行）变化
                val calendarHeight by animateDpAsState(
                    targetValue = DAY_CELL_HEIGHT * weekRowsOf(displayedMonth),
                    label = "dialogCalendarHeight"
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(calendarHeight),
                    beyondViewportPageCount = 1
                ) { page ->
                    val pageMonth = monthForPage(page)
                    val gridStart = remember(pageMonth) { gridStartOf(pageMonth) }
                    val rows = remember(pageMonth) { weekRowsOf(pageMonth) }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        for (row in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (col in 0 until 7) {
                                    val date = gridStart.plusDays((row * 7 + col).toLong())
                                    val inMonth = YearMonth.from(date) == pageMonth
                                    val enabled = selectable(date)
                                    val isSelected = date == selected
                                    val isToday = date == today
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(DAY_CELL_HEIGHT)
                                            .clickable(enabled = enabled) {
                                                selected = date
                                                if (!inMonth) {
                                                    val target = pageForMonth(YearMonth.from(date))
                                                    if (target != pagerState.currentPage) {
                                                        scope.launch { pagerState.animateScrollToPage(target) }
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .then(
                                                    when {
                                                        isSelected -> Modifier.background(scheme.onSurface, CircleShape)
                                                        isToday && enabled -> Modifier.border(1.dp, scheme.outline, CircleShape)
                                                        else -> Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = when {
                                                    isSelected -> scheme.surface
                                                    !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    !inMonth -> scheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                    else -> scheme.onSurface
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    TextButton(
                        onClick = { onConfirm(selected) },
                        enabled = selectable(selected)
                    ) { Text("确定") }
                }
            }
        }
    }

    if (showMonthPicker) {
        MonthPickerScreen(
            current = displayedMonth,
            todayMonth = YearMonth.from(today),
            maxMonth = maxMonth,
            onBack = { showMonthPicker = false },
            onSelect = { ym ->
                showMonthPicker = false
                if (ym < pagerStartMonth) {
                    pagerStartMonth = ym
                    pagerState.requestScrollToPage(0)
                } else {
                    scope.launch { pagerState.scrollToPage(pageForMonth(ym)) }
                }
            }
        )
    }
}
