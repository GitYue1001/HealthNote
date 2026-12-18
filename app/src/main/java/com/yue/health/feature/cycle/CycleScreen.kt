package com.yue.health.feature.cycle

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton
import com.yue.health.core.design.MonthPickerScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 月历初始可左右滑动的页码范围（含两端）；在月份选择页选了更早的月份时会自动向前扩展。 */
private val PAGER_START_MONTH = YearMonth.of(2015, 1)
private val PAGER_END_MONTH = YearMonth.of(2035, 12)

/**
 * 经期主页（方案 §2.3，参考小米运动健康「女性健康」页）：
 * 顶栏居中标题 + 月份下拉 + 右上角菜单；白底主卡（今日状态 / 图例 / 月历 / 标记操作）；
 * 主卡下方统计小字、历史记录卡与固定免责声明。
 */
@Composable
fun CycleScreen(
    onOpenSettings: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenCycleSettings: () -> Unit,
    vm: CycleViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = state.today
    val scheme = MaterialTheme.colorScheme

    var yearMonthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val yearMonth = remember(yearMonthText) { YearMonth.parse(yearMonthText) }
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = remember(selectedText) { LocalDate.parse(selectedText) }

    // 月历可左右滑动切月：一页 = 一个月，初始页为当前显示月份
    // 起始月随月份选择页向前扩展（选到比当前起始更早的月份时），页码整体后移后跳到新起始页
    var pagerStartMonth by remember { mutableStateOf(PAGER_START_MONTH) }
    fun monthForPage(page: Int): YearMonth = pagerStartMonth.plusMonths(page.toLong())
    fun pageForMonth(month: YearMonth): Int =
        ChronoUnit.MONTHS.between(pagerStartMonth, month).toInt()
            .coerceIn(0, ChronoUnit.MONTHS.between(pagerStartMonth, PAGER_END_MONTH).toInt().coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = remember { pageForMonth(YearMonth.parse(yearMonthText)) },
        pageCount = {
            (ChronoUnit.MONTHS.between(pagerStartMonth, PAGER_END_MONTH).toInt() + 1).coerceAtLeast(1)
        }
    )
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page -> yearMonthText = monthForPage(page).toString() }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showFirstRun by remember { mutableStateOf(false) }
    var showReminderPrompt by remember { mutableStateOf(false) }

    val summary = remember(state.records, state.settings, today) {
        val todayMonth = YearMonth.from(today)
        CyclePredictor.predict(state.records, state.settings, today, todayMonth.atDay(1)..todayMonth.atEndOfMonth())
    }
    val decision = remember(state.records, selectedDate, today, state.settings.periodLength) {
        CycleMarkPlanner.decide(state.records, selectedDate, today, state.settings.periodLength)
    }
    val hasRecords = state.records.isNotEmpty()
    val reminderPlan = remember(state.records, state.settings, state.firedFor) {
        ReminderTimeResolver.resolve(
            records = state.records,
            settings = state.settings,
            now = LocalDateTime.now(),
            zone = ZoneId.systemDefault(),
            firedFor = state.firedFor
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.updateSettings { it.copy(reminderEnabled = true) }
        } else {
            Toast.makeText(context, "未授予通知权限，可稍后在「周期与提醒」中开启", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestEnableReminder() {
        if (ReminderScheduler.needsRuntimePermission(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (!ReminderScheduler.hasNotificationPermission(context)) {
                Toast.makeText(context, "系统通知未开启，请到系统设置中开启通知", Toast.LENGTH_SHORT).show()
            }
            vm.updateSettings { it.copy(reminderEnabled = true) }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // ---- 顶栏：居中标题 + 月份下拉，右上角 ⋮ ----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "经期", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMonthPicker = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${yearMonth.year} 年 ${yearMonth.monthValue} 月",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "选择月份",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("经期记录") },
                        onClick = { menuExpanded = false; onOpenRecords() }
                    )
                    DropdownMenuItem(
                        text = { Text("周期与提醒设置") },
                        onClick = { menuExpanded = false; onOpenCycleSettings() }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // ---- 主卡片 ----
            HealthCard(contentPadding = PaddingValues(16.dp)) {
                // 点「今日」+ 状态文案：选中今天并滑回今天所在月
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            selectedText = today.toString()
                            val targetPage = pageForMonth(YearMonth.from(today))
                            if (targetPage != pagerState.currentPage) {
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            }
                        }
                        .padding(vertical = 2.dp)
                ) {
                    Text(text = "今日", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = todayStatusText(summary, hasRecords),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
                if (!hasRecords) {
                    Spacer(Modifier.height(12.dp))
                    InkPillButton(
                        text = "填写首次记录",
                        onClick = { showFirstRun = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                // 图例
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CycleLegendItem(DayType.ACTUAL_PERIOD, "经期")
                    CycleLegendItem(DayType.PREDICTED_PERIOD, "预测经期")
                    CycleLegendItem(DayType.OVULATION, "排卵日")
                    CycleLegendItem(DayType.FERTILE, "排卵期")
                }

                Spacer(Modifier.height(14.dp))

                // 月历
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                // 左右滑动切月；行数按当月实际周数（4–6 行），首尾空位由上月 / 下月日期补满
                val calendarHeight by animateDpAsState(
                    targetValue = CALENDAR_ROW_HEIGHT * rowsOf(monthForPage(pagerState.currentPage)),
                    label = "calendarHeight"
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(calendarHeight),
                    beyondViewportPageCount = 1
                ) { page ->
                    val pageMonth = monthForPage(page)
                    val pageMarks = remember(state.records, state.settings, today, pageMonth) {
                        val gridStart = gridStartOf(pageMonth)
                        CyclePredictor.predict(
                            records = state.records,
                            settings = state.settings,
                            today = today,
                            range = gridStart..gridStart.plusDays((cellsOf(pageMonth) - 1).toLong())
                        ).days.associateBy { it.date }
                    }
                    MonthGrid(
                        month = pageMonth,
                        marks = pageMarks,
                        selectedDate = selectedDate,
                        today = today,
                        onSelectDate = { date ->
                            selectedText = date.toString()
                            val targetPage = pageForMonth(YearMonth.from(date))
                            if (targetPage != pagerState.currentPage) {
                                scope.launch { pagerState.animateScrollToPage(targetPage) }
                            }
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                Spacer(Modifier.height(10.dp))

                // 提示 / 置灰原因
                val hintText: String? = when (decision) {
                    is MarkDecision.Start -> decision.hint
                    is MarkDecision.End -> decision.hint
                    is MarkDecision.Blocked -> decision.reason
                }
                if (hintText != null) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (decision is MarkDecision.Blocked) scheme.error else scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenRecords() }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(text = "记录经期", style = MaterialTheme.typography.titleMedium)
                        if (selectedDate != today) {
                            Text(
                                text = "已选 ${selectedDate.fmtMd()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                    InkPillButton(
                        text = decision.actionLabel,
                        enabled = decision !is MarkDecision.Blocked,
                        onClick = {
                            when (val d = decision) {
                                is MarkDecision.Start -> vm.markStart(selectedDate, d.endDate)
                                is MarkDecision.End -> vm.markEnd(d.recordId, selectedDate)
                                is MarkDecision.Blocked -> Unit
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ---- 统计小字 ----
            val reminderPart = when {
                !state.settings.reminderEnabled -> "经期提醒未开启"
                reminderPlan != null -> "下次提醒 ${reminderPlan.remindDate.fmtMd()} ${state.settings.reminderTime}"
                else -> "经期提醒已开启"
            }
            Text(
                text = "平均周期 ${summary.avgCycle} 天 · 平均经期 ${summary.avgPeriod} 天 · $reminderPart",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )

            if (summary.irregular) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "周期不规律：预测仅供参考，请留意实际记录。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            // ---- 历史记录 ----
            if (hasRecords) {
                Spacer(Modifier.height(12.dp))
                HealthCard(contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "历史记录",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "全部",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenRecords() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    val recent = state.records.sortedByDescending { it.startDate }.take(3)
                    recent.forEachIndexed { index, record ->
                        CycleHistoryRow(
                            record = record,
                            periodLength = state.settings.periodLength,
                            onClick = onOpenRecords
                        )
                        if (index != recent.lastIndex) {
                            HorizontalDivider(color = scheme.outlineVariant)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "预测基于历史记录，仅供参考，不能作为避孕或医疗依据。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showMonthPicker) {
        val todayMonth = remember(today) { YearMonth.from(today) }
        MonthPickerScreen(
            current = yearMonth,
            todayMonth = todayMonth,
            onBack = { showMonthPicker = false },
            onSelect = { ym ->
                showMonthPicker = false
                yearMonthText = ym.toString()
                if (ym < pagerStartMonth) {
                    pagerStartMonth = ym
                    pagerState.requestScrollToPage(0)
                } else {
                    scope.launch { pagerState.scrollToPage(pageForMonth(ym)) }
                }
            }
        )
    }
    if (showFirstRun) {
        FirstRunSheet(
            onDismiss = { showFirstRun = false },
            onSave = { start, periodLength, cycleLength ->
                showFirstRun = false
                vm.completeOnboarding(start, periodLength, cycleLength)
                if (!state.settings.reminderEnabled) showReminderPrompt = true
            }
        )
    }
    if (showReminderPrompt) {
        AlertDialog(
            onDismissRequest = { showReminderPrompt = false },
            title = { Text("开启经期提醒？") },
            text = { Text("将在预计经期开始前 1 天 09:00 提醒一次；可随时在「周期与提醒设置」中调整或关闭。") },
            confirmButton = {
                TextButton(onClick = {
                    showReminderPrompt = false
                    requestEnableReminder()
                }) { Text("开启提醒") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderPrompt = false }) { Text("暂不开启") }
            }
        )
    }
}

@Composable
private fun CycleHistoryRow(
    record: PeriodRecord,
    periodLength: Int,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val ongoing = record.endDate == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (ongoing) "${record.startDate.fmtMd()} 起" else "${record.startDate.fmtMd()} ~ ${record.endDate!!.fmtMd()}",
                style = MaterialTheme.typography.bodyLarge
            )
            val sub = buildList {
                add(if (ongoing) "进行中" else "持续 ${record.durationDays(periodLength)} 天")
                flowLabel(record.flow)?.let { add("流量 $it") }
                record.note?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Text(
            text = if (ongoing) "进行中" else "${record.durationDays(periodLength)} 天",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
    }
}
