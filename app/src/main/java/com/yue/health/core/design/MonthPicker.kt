package com.yue.health.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.YearMonth

/** 年份列表向上延伸的锚点跨度（年）：起始索引对应这么多年前，实际可一直向上翻。 */
private const val YEAR_ANCHOR_SPAN = 1_000_000

/**
 * 全屏月份选择页（参考小米运动健康「历史数据」样式）：
 * 左上 ← 返回、标题「选择月份」+ 当前显示月份；按年分组纵向滚动，年份粉色大字，4 列排 1–12 月；
 * 当前显示月为粉底圆形；默认未来月份整组置灰不可选，[maxMonth] 晚于 [todayMonth] 时放开到该月
 * （有效期等允许选未来的日期弹窗传入其上界）；年份不设下限，可一直向上翻。
 * 经期主页选月、各日期选择弹窗里的月份入口共用本页面。
 */
@Composable
fun MonthPickerScreen(
    current: YearMonth,
    todayMonth: YearMonth,
    onBack: () -> Unit,
    onSelect: (YearMonth) -> Unit,
    maxMonth: YearMonth = todayMonth
) {
    val scheme = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(text = "选择月份", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${current.year}年${current.monthValue}月",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))

                // 年份列表向上不设下限：用一个足够大的锚点索引做起点，index 递减即年份递减，
                // 用户可以一直往上翻（锚点跨度约 100 万年，远在 YearMonth 支持范围内）。
                val maxYear = maxOf(maxMonth.year, current.year) + 1
                val anchorIndex = YEAR_ANCHOR_SPAN
                val totalYears = anchorIndex + (maxYear - current.year) + 1
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = anchorIndex)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)
                ) {
                    items(count = totalYears, key = { it }) { index ->
                        val year = current.year + (index - anchorIndex)
                        YearMonthBlock(
                            year = year,
                            current = current,
                            maxMonth = maxMonth,
                            onSelect = onSelect
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YearMonthBlock(
    year: Int,
    current: YearMonth,
    maxMonth: YearMonth,
    onSelect: (YearMonth) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val yearSelectable = year <= maxMonth.year
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        Text(
            text = year.toString(),
            fontSize = 32.sp,
            fontWeight = FontWeight.Normal,
            color = if (yearSelectable) PeriodPink else scheme.onSurfaceVariant.copy(alpha = 0.45f)
        )
        Spacer(Modifier.height(8.dp))
        for (row in 0 until 3) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 4) {
                    val month = row * 4 + col + 1
                    val ym = YearMonth.of(year, month)
                    val selectable = !ym.isAfter(maxMonth)
                    val isCurrent = ym == current
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .then(if (selectable) Modifier.clickable { onSelect(ym) } else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(
                                    if (isCurrent) PeriodPink else Color.Transparent,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${month}月",
                                style = MaterialTheme.typography.bodyMedium,
                                color = when {
                                    isCurrent -> OnPeriod
                                    !selectable -> scheme.onSurfaceVariant.copy(alpha = 0.38f)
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
