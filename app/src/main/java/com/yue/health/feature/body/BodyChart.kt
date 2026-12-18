package com.yue.health.feature.body

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yue.health.core.design.BodyTeal
import kotlin.math.roundToInt

/** 虚线圆角描边（未录入指标的占位卡）。 */
fun Modifier.dashedRoundedBorder(
    color: Color,
    radius: Dp = 20.dp,
    strokeWidth: Dp = 1.dp
): Modifier = drawBehind {
    val stroke = strokeWidth.toPx()
    val inset = stroke / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
        )
    )
}

/**
 * 身体指标折线图（纯 Canvas）：青绿折线 + 数据点；[interactive] 时点按选最近的数据点并回调下标。
 * 只有一个点时画在正中；纵向留白后按最小 / 最大自动缩放。
 */
@Composable
fun BodyLineChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    interactive: Boolean = false,
    showDots: Boolean = true,
    onSelect: (Int) -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val lineColor = BodyTeal
    val gridColor = scheme.outlineVariant
    val dotFill = scheme.surface
    val pressModifier = remember(interactive, points) {
        if (interactive) {
            Modifier.pointerInput(points) {
                detectTapGestures { offset ->
                    if (points.isEmpty()) return@detectTapGestures
                    val pad = 12.dp.toPx()
                    val left = pad
                    val right = size.width - pad
                    val idx = if (points.size == 1) 0 else {
                        val step = (right - left) / (points.size - 1)
                        ((offset.x - left) / step).roundToInt().coerceIn(0, points.size - 1)
                    }
                    onSelect(idx)
                }
            }
        } else {
            Modifier
        }
    }
    Canvas(modifier = modifier.then(pressModifier)) {
        if (points.isEmpty()) return@Canvas
        val padX = 12.dp.toPx()
        val padY = 8.dp.toPx()
        val left = padX
        val right = size.width - padX
        val top = padY
        val bottom = size.height - padY
        val values = points.map { it.value }
        val rawMax = values.max()
        val rawMin = values.min()
        val span = rawMax - rawMin
        val lo: Double
        val hi: Double
        if (span < 1e-6) {
            lo = rawMin - 1.0
            hi = rawMax + 1.0
        } else {
            lo = rawMin - span * 0.12
            hi = rawMax + span * 0.12
        }
        val range = hi - lo

        fun yOf(v: Double): Float =
            (bottom - ((v - lo) / range * (bottom - top))).toFloat()

        fun xOf(i: Int): Float = when {
            points.size == 1 -> (left + right) / 2f
            else -> left + (right - left) * i / (points.size - 1)
        }

        // 三条水平参考线（上 / 中 / 下）
        val gridStroke = 1.dp.toPx()
        for (i in 0..2) {
            val y = top + (bottom - top) * i / 2f
            drawLine(color = gridColor, start = Offset(left, y), end = Offset(right, y), strokeWidth = gridStroke)
        }

        val offsets = points.indices.map { Offset(xOf(it), yOf(points[it].value)) }

        if (offsets.size >= 2) {
            val path = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                for (i in 1 until offsets.size) lineTo(offsets[i].x, offsets[i].y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        if (showDots) {
            offsets.forEachIndexed { i, o ->
                val isSelected = selectedIndex == i
                val outer = if (isSelected) 6.5.dp.toPx() else 4.5.dp.toPx()
                val inner = if (isSelected) 4.5.dp.toPx() else 3.dp.toPx()
                drawCircle(color = dotFill, radius = outer, center = o)
                drawCircle(color = lineColor, radius = inner, center = o)
            }
        } else if (selectedIndex != null && offsets.size > 1) {
            offsets.getOrNull(selectedIndex)?.let { o ->
                drawCircle(color = dotFill, radius = 4.dp.toPx(), center = o)
                drawCircle(color = lineColor, radius = 2.5.dp.toPx(), center = o)
            }
        }
    }
}
