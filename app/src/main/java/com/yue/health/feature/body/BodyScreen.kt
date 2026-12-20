package com.yue.health.feature.body

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.db.BodyPreset
import com.yue.health.core.design.BodyTeal
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.HealthTopBar
import com.yue.health.core.design.MedAmber
import com.yue.health.core.design.OpticsBlue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val MD = DateTimeFormatter.ofPattern("MM-dd")
private val FULL = DateTimeFormatter.ofPattern("yyyy-MM-dd")

private const val METRIC_CARD_MIN_HEIGHT = 112

/** 长按拖动时，悬浮卡片四周的少量留白（供缩放 / 阴影）。 */
private val DRAG_CARD_PADDING = 4.dp

/** 字段卡片网格间距。 */
private val GRID_GAP = 12.dp

/** 其他卡片让位 / 落位的动画时长。 */
private const val REORDER_ANIM_MS = 240

/** 松手后悬浮卡片落回格子的动画时长。 */
private const val SETTLE_ANIM_MS = 180

/**
 * 身体主页（方案 §3.2 / §7）：
 * 顶栏标题 + 右上「＋ 记录」与设置；概览卡（BMI / 腰臀比）；近 30 天迷你折线；
 * 字段卡片 2 列（7 项预设 + 用户自定义字段；最新值 + 较上次变化 + 日期；未录入为虚线卡）。
 * 字段卡片支持长按后拖动排序：拖动时卡片浮起跟手，其他卡片按落点实时平滑让位，
 * 松手后按新顺序写入数据库并落回格子；拖动靠近列表上下边缘时自动滚动。
 */
@Composable
fun BodyScreen(
    onOpenSettings: () -> Unit,
    onOpenTrend: (Long) -> Unit,
    onOpenFields: () -> Unit,
    vm: BodyViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val today = state.today
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val latestFields by rememberUpdatedState(state.fields)
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetDate by remember { mutableStateOf(today) }
    // null = 右上角「＋ 记录」弹全部指标；非空 = 点某个指标卡只弹这一项
    var sheetFieldId by remember { mutableStateOf<Long?>(null) }

    // ---- 拖动排序状态 ----
    val cardBounds = remember { mutableStateMapOf<Long, Rect>() }
    var containerOrigin by remember { mutableStateOf(Offset.Zero) }
    var gridOriginRoot by remember { mutableStateOf(Offset.Zero) }
    var viewportBounds by remember { mutableStateOf(Rect.Zero) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragStartRect by remember { mutableStateOf(Rect.Zero) }
    // 悬浮卡片左上角（根坐标）
    var dragTopLeft by remember { mutableStateOf(Offset.Zero) }
    // 拖动过程中的实时顺序（提交前先改这里，让卡片实时让位）
    var orderOverride by remember { mutableStateOf<List<Long>?>(null) }
    var dragOriginalOrder by remember { mutableStateOf<List<Long>?>(null) }
    // 松手落位动画
    var settling by remember { mutableStateOf(false) }
    var settleFrom by remember { mutableStateOf(Offset.Zero) }
    var settleTo by remember { mutableStateOf(Offset.Zero) }
    val settleProgress = remember { Animatable(0f) }
    // 拖动期间及松手后一小段时间内屏蔽卡片点击，避免长按拖动被当成点击进趋势页
    var suppressClickUntil by remember { mutableStateOf(0L) }

    val gapPx = with(density) { GRID_GAP.toPx() }
    var cellHeightPx by remember { mutableIntStateOf(with(density) { METRIC_CARD_MIN_HEIGHT.dp.roundToPx() }) }

    LaunchedEffect(state.fields) {
        val ids = state.fields.map { it.id }.toSet()
        cardBounds.keys.retainAll(ids)
    }

    // 数据库顺序追上本地顺序后，撤掉临时顺序
    LaunchedEffect(state.fields, draggingId, settling) {
        val ov = orderOverride
        if (ov != null && draggingId == null && !settling && state.fields.map { it.id } == ov) {
            orderOverride = null
        }
    }

    // 松手落位动画
    LaunchedEffect(settling) {
        if (settling) {
            settleProgress.snapTo(0f)
            settleProgress.animateTo(1f, tween(SETTLE_ANIM_MS, easing = FastOutSlowInEasing))
            draggingId = null
            settling = false
            dragOriginalOrder = null
        }
    }

    fun canClick(): Boolean = SystemClock.uptimeMillis() > suppressClickUntil

    fun finishDrag(commit: Boolean) {
        val id = draggingId
        if (id != null) {
            val original = dragOriginalOrder ?: latestFields.map { it.id }
            val current = orderOverride ?: latestFields.map { it.id }
            val finalOrder = if (commit) current else original
            if (commit && finalOrder != original) vm.reorderFields(finalOrder)
            orderOverride = finalOrder
            val idx = finalOrder.indexOf(id).coerceAtLeast(0)
            val cardW = dragStartRect.width
            val cardH = dragStartRect.height
            val origin = gridOriginRoot
            settleFrom = dragTopLeft
            settleTo = origin + Offset(
                (idx % 2) * (cardW + gapPx),
                (idx / 2) * (cardH + gapPx)
            )
            settling = true
        }
        suppressClickUntil = SystemClock.uptimeMillis() + 400
    }

    val bmi = remember(state.fields, state.values) { bodyBmi(state.fields, state.values) }
    val bmiLvl = remember(bmi) { bmi?.let(::bmiLevel) }
    val whr = remember(state.fields, state.values) { bodyWhr(state.fields, state.values) }
    val latest = remember(state.fields, state.values) { latestValuesByField(state.fields, state.values) }
    val miniField = remember(state.fields, state.values) {
        fieldByPreset(state.fields, BodyPreset.WEIGHT)?.takeIf { latest[it.id] != null }
            ?: state.fields.firstOrNull { latest[it.id] != null }
    }
    val displayFields = remember(state.fields, orderOverride) {
        val ov = orderOverride
        if (ov == null) {
            state.fields
        } else {
            val map = state.fields.associateBy { it.id }
            val ordered = ov.mapNotNull { map[it] }
            if (ordered.size == state.fields.size) ordered
            else ordered + state.fields.filter { it.id !in ov }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { containerOrigin = it.positionInRoot() }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---- 顶栏 ----
            HealthTopBar(
                title = "身体",
                onOpenSettings = onOpenSettings,
                actions = {
                    TextButton(onClick = { sheetFieldId = null; sheetDate = today; sheetOpen = true }) {
                        Text("＋ 记录", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { viewportBounds = it.boundsInRoot() }
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
            ) {
                // ---- 概览卡：BMI / 腰臀比 ----
                HealthCard {
                    Text(
                        text = "指标概览",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        OverviewBlock(
                            label = "BMI",
                            value = bmi?.let(::formatBmi) ?: "--",
                            hint = if (bmi != null) "正常范围 $BMI_NORMAL_RANGE" else "需记录身高和体重",
                            modifier = Modifier.weight(1f),
                            badge = bmiLvl?.let { lvl ->
                                lvl.label to when (lvl) {
                                    BmiLevel.LOW -> OpticsBlue
                                    BmiLevel.NORMAL -> BodyTeal
                                    BmiLevel.HIGH -> MedAmber
                                }
                            }
                        )
                        Spacer(Modifier.size(12.dp))
                        OverviewBlock(
                            label = "腰臀比",
                            value = whr?.let(::formatWhr) ?: "--",
                            hint = if (whr != null) "腰围 ÷ 臀围" else "需记录腰围和臀围",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ---- 近 30 天迷你折线 ----
                if (miniField != null) {
                    Spacer(Modifier.height(12.dp))
                    val points = remember(state.values, miniField, today) {
                        trendPoints(state.values, miniField.id, today, TrendRange.D30)
                    }
                    val latestValue = latest[miniField.id]
                    HealthCard(onClick = { onOpenTrend(miniField.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "近 30 天 · ${miniField.name}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (latestValue != null) {
                                Text(
                                    text = "${miniField.format(latestValue)} ${miniField.unit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BodyTeal
                                )
                                Spacer(Modifier.size(2.dp))
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (points.isEmpty()) {
                            Text(
                                text = "近 30 天还没有${miniField.name}记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        } else {
                            BodyLineChart(
                                points = points,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp),
                                showDots = points.size <= 12
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "全部指标",
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurfaceVariant
                        )
                        Text(
                            text = "长按卡片拖动可调整顺序",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    TextButton(
                        onClick = onOpenFields,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("管理字段", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(4.dp))

                // ---- 字段卡片（2 列，绝对定位 + 位移动画，长按拖动实时换位）----
                val rows = (displayFields.size + 1) / 2
                val gridHeight = with(density) {
                    (rows * cellHeightPx + maxOf(0, rows - 1) * gapPx.toInt()).toDp()
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (rows == 0) 0.dp else gridHeight)
                        .onGloballyPositioned {
                            gridOriginRoot = it.positionInRoot()
                        }
                ) {
                    val cellW = ((constraints.maxWidth - gapPx) / 2f).coerceAtLeast(1f)
                    val cellWDp = with(density) { cellW.toDp() }
                    val cellHDp = with(density) { cellHeightPx.toDp() }
                    val pitchX = cellW + gapPx
                    val pitchY = cellHeightPx + gapPx

                    displayFields.forEachIndexed { index, field ->
                        key(field.id) {
                            val isDragged = field.id == draggingId
                            val target = IntOffset(
                                ((index % 2) * pitchX).roundToInt(),
                                ((index / 2) * pitchY).roundToInt()
                            )
                            val animatedOffset by animateIntOffsetAsState(
                                targetValue = target,
                                animationSpec = tween(REORDER_ANIM_MS, easing = FastOutSlowInEasing),
                                label = "fieldCardSlot"
                            )
                            val fieldValues = remember(state.values, field.id) {
                                valuesOfField(state.values, field.id)
                            }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        val o = if (isDragged) target else animatedOffset
                                        IntOffset(o.x, o.y)
                                    }
                                    .width(cellWDp)
                                    .onSizeChanged { size ->
                                        if (size.height > cellHeightPx) cellHeightPx = size.height
                                    }
                                    .onGloballyPositioned { cardBounds[field.id] = it.boundsInRoot() }
                                    .pointerInput(field.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                val bounds = cardBounds[field.id] ?: return@detectDragGesturesAfterLongPress
                                                suppressClickUntil = SystemClock.uptimeMillis() + 60_000
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val ids = latestFields.map { it.id }
                                                dragStartRect = bounds
                                                dragTopLeft = bounds.topLeft
                                                dragOriginalOrder = ids
                                                orderOverride = ids
                                                draggingId = field.id
                                                settling = false
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragTopLeft += dragAmount
                                                val cardW = dragStartRect.width
                                                val cardH = dragStartRect.height
                                                if (cardW <= 0f || cardH <= 0f) return@detectDragGesturesAfterLongPress
                                                val center = dragTopLeft + Offset(cardW / 2f, cardH / 2f)
                                                // 按卡片中心所在格子实时换位
                                                val order = orderOverride ?: latestFields.map { it.id }
                                                if (order.isNotEmpty()) {
                                                    val relX = center.x - gridOriginRoot.x
                                                    val relY = center.y - gridOriginRoot.y
                                                    val col = if (relX < cardW + gapPx / 2f) 0 else 1
                                                    val maxRow = (order.size - 1) / 2
                                                    val row = ((relY - cardH / 2f) / (cardH + gapPx))
                                                        .roundToInt()
                                                        .coerceIn(0, maxRow)
                                                    val targetIdx = (row * 2 + col).coerceIn(0, order.size - 1)
                                                    val from = order.indexOf(field.id)
                                                    if (from >= 0 && from != targetIdx) {
                                                        val moved = order.toMutableList()
                                                        moved.removeAt(from)
                                                        moved.add(targetIdx.coerceIn(0, moved.size), field.id)
                                                        orderOverride = moved
                                                    }
                                                }
                                                // 靠近列表上下边缘时自动滚动
                                                val vp = viewportBounds
                                                if (vp.height > 0f) {
                                                    val edge = with(density) { 72.dp.toPx() }
                                                    val step = with(density) { 18.dp.toPx() }
                                                    when {
                                                        center.y < vp.top + edge -> scrollState.dispatchRawDelta(-step)
                                                        center.y > vp.bottom - edge -> scrollState.dispatchRawDelta(step)
                                                    }
                                                }
                                            },
                                            onDragEnd = { finishDrag(commit = true) },
                                            onDragCancel = { finishDrag(commit = false) }
                                        )
                                    }
                                    .then(
                                        if (isDragged) Modifier.graphicsLayer { alpha = 0f } else Modifier
                                    )
                            ) {
                                val cardModifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = cellHDp)
                                if (fieldValues.isEmpty()) {
                                    UnrecordedFieldCard(
                                        field = field,
                                        onClick = {
                                            if (canClick()) {
                                                sheetFieldId = field.id
                                                sheetDate = today
                                                sheetOpen = true
                                            }
                                        },
                                        modifier = cardModifier
                                    )
                                } else {
                                    RecordedFieldCard(
                                        field = field,
                                        fieldValues = fieldValues,
                                        today = today,
                                        onClick = { if (canClick()) onOpenTrend(field.id) },
                                        modifier = cardModifier
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = "数据仅保存在本机，可用于日常趋势参考，不作为医疗诊断依据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
            }
        }

        // ---- 拖动中的悬浮卡片（跟手浮起，松手后落回格子）----
        val draggedField = draggingId?.let { id -> displayFields.firstOrNull { it.id == id } }
        if (draggedField != null && dragStartRect.width > 0f) {
            val draggedValues = valuesOfField(state.values, draggedField.id)
            val cardWidth = with(density) { dragStartRect.width.toDp() }
            val cardHeight = with(density) { dragStartRect.height.toDp() }
            val p = if (settling) settleProgress.value else 0f
            val lift = 1f - p
            val topLeftRoot = if (settling) {
                settleFrom + (settleTo - settleFrom) * p
            } else {
                dragTopLeft
            }
            Box(
                modifier = Modifier
                    .offset {
                        val topLeft = topLeftRoot - containerOrigin
                        IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
                    }
                    .size(cardWidth + DRAG_CARD_PADDING * 2, cardHeight + DRAG_CARD_PADDING * 2)
                    .graphicsLayer {
                        scaleX = 1f + 0.05f * lift
                        scaleY = 1f + 0.05f * lift
                        alpha = 1f - 0.06f * lift
                        shadowElevation = with(density) { 16.dp.toPx() } * lift
                        shape = RoundedCornerShape(20.dp)
                        clip = false
                    }
                    .padding(DRAG_CARD_PADDING)
            ) {
                if (draggedValues.isEmpty()) {
                    UnrecordedFieldCard(
                        field = draggedField,
                        onClick = {},
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    RecordedFieldCard(
                        field = draggedField,
                        fieldValues = draggedValues,
                        today = today,
                        onClick = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        BodyRecordEditSheet(
            fields = state.fields,
            values = state.values,
            initialDate = sheetDate,
            onlyFieldId = sheetFieldId,
            onDismiss = { sheetOpen = false; sheetFieldId = null },
            onSave = { date, inputs, note, onResult ->
                vm.saveDay(date, inputs, note, onResult)
            }
        )
    }
}

@Composable
private fun OverviewBlock(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier,
    badge: Pair<String, Color>? = null
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            if (badge != null) {
                Spacer(Modifier.size(6.dp))
                Surface(
                    shape = CircleShape,
                    color = badge.second.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = badge.second,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(2.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RecordedFieldCard(
    field: BodyField,
    fieldValues: List<BodyValue>,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val latest = fieldValues.getOrNull(0)
    val previous = fieldValues.getOrNull(1)?.value
    val delta = latest?.let { formatDelta(field, it.value, previous) }
    val date = latest?.date
    val dateText = when {
        date == null -> ""
        date.year == today.year -> date.format(MD)
        else -> date.format(FULL)
    }
    HealthCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = METRIC_CARD_MIN_HEIGHT.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        Text(
            text = field.name,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = latest?.let { field.format(it.value) } ?: "--",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1
            )
            Spacer(Modifier.size(3.dp))
            Text(
                text = field.unit,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        val sub = if (delta != null) "$delta · $dateText" else "首次记录 · $dateText"
        Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UnrecordedFieldCard(
    field: BodyField,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = METRIC_CARD_MIN_HEIGHT.dp)
            .clip(RoundedCornerShape(20.dp))
            .dashedRoundedBorder(scheme.outline, radius = 20.dp)
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Column {
            Text(
                text = field.name,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "＋ 记录一项",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}
