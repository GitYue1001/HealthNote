package com.yue.health.feature.lab

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 内置 PDF 查看器：系统 [PdfRenderer] 按需渲染当前页 ±1（单页同时只允许打开一个 Page，
 * 用 Mutex 串行化），单指拖动平移（边界钳制）、双指缩放 1~4 倍、双击复位、左右滑动翻页、页码跳转。
 *
 * [plainFile] 为解密后的临时文件；离开页面时经 [onRelease] 由上层删除。
 * [jumpSerial] + [jumpPage]：外部请求跳页（如「来源第 N 页」）时递增 [jumpSerial]。
 */
@Composable
fun PdfViewer(
    plainFile: File?,
    modifier: Modifier = Modifier,
    jumpSerial: Int = 0,
    jumpPage: Int = -1,
    onRelease: () -> Unit = {}
) {
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var openFailed by remember { mutableStateOf(false) }
    var containerWidthPx by remember { mutableStateOf(0) }
    var containerHeightPx by remember { mutableStateOf(0) }
    val bitmaps = remember { mutableStateMapOf<Int, Bitmap>() }
    val renderMutex = remember { Mutex() }
    var showJump by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    // 手势分流：
    // - 单指竖向拖动 → 上下滑动查看整页（页面按宽铺满渲染后通常高于容器，带边界钳制）；
    // - 单指横向拖动 → 内容横向可移（已缩放）时平移，否则不消费、交给 HorizontalPager 翻页；
    // - 双指捏合 → 缩放 1~4 倍并平移；双击 → 复位。
    fun clampedOffset(s: Float, off: Offset): Offset {
        if (containerWidthPx <= 0 || containerHeightPx <= 0) return Offset.Zero
        val contentH = bitmaps[pagerState.currentPage]?.height ?: 0
        val maxX = ((containerWidthPx * (s - 1f)) / 2f).coerceAtLeast(0f)
        val maxY = if (contentH > 0) ((contentH * s - containerHeightPx) / 2f).coerceAtLeast(0f) else 0f
        return Offset(off.x.coerceIn(-maxX, maxX), off.y.coerceIn(-maxY, maxY))
    }

    LaunchedEffect(plainFile) {
        if (plainFile == null) return@LaunchedEffect
        try {
            val fd = ParcelFileDescriptor.open(plainFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val r = PdfRenderer(fd)
            renderer = r
            pageCount = r.pageCount
            openFailed = false
        } catch (e: Exception) {
            openFailed = true
            pageCount = 0
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            renderer?.close()
            onRelease()
        }
    }

    // 渲染当前页 ±1，回收远处页面的位图
    LaunchedEffect(renderer, pageCount, pagerState.currentPage, containerWidthPx) {
        val r = renderer ?: return@LaunchedEffect
        val w = containerWidthPx
        if (w < 200 || pageCount == 0) return@LaunchedEffect
        val current = pagerState.currentPage
        val wanted = ((current - 1)..(current + 1)).filter { it in 0 until pageCount }
        wanted.forEach { idx ->
            if (!bitmaps.containsKey(idx)) {
                val bmp = withContext(Dispatchers.IO) {
                    renderMutex.withLock {
                        r.openPage(idx).use { page ->
                            val s = w.toFloat() / page.width
                            val h = (page.height * s).roundToInt().coerceAtLeast(1)
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                                bmp.eraseColor(Color.WHITE)
                                page.render(
                                    bmp,
                                    null,
                                    Matrix().apply { postScale(s, s) },
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                            }
                        }
                    }
                }
                bitmaps[idx] = bmp
            }
        }
        bitmaps.keys.filter { it < current - 2 || it > current + 2 }.forEach { bitmaps.remove(it) }
    }

    // 外部跳页请求（pageCount 就绪后再生效）
    LaunchedEffect(jumpSerial, pageCount) {
        if (jumpSerial > 0 && jumpPage in 0 until pageCount) {
            pagerState.scrollToPage(jumpPage)
        }
    }

    // 翻页后复位缩放与偏移（含外部跳页）
    LaunchedEffect(pagerState.currentPage) {
        scale = 1f
        offset = Offset.Zero
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outline)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .onGloballyPositioned {
                        containerWidthPx = it.size.width
                        containerHeightPx = it.size.height
                    }
            ) {
                when {
                    pageCount > 0 -> HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 8.dp,
                        key = { it }
                    ) { pageIndex ->
                        val bmp = bitmaps[pageIndex]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    // 单一手势循环同时处理：单指拖动平移 / 双指缩放 / 双击复位。
                                    // 注意不要叠加 detectTapGestures——它会消费 DOWN 事件，
                                    // 导致 HorizontalPager 的横向翻页手势失效。
                                    var lastTapAt = 0L
                                    var lastTapX = 0f
                                    var lastTapY = 0f
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val slop = viewConfiguration.touchSlop
                                        var totalDrag = 0f
                                        var decided = false
                                        var owned = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val pressed = event.changes.filter { it.pressed }
                                            if (pressed.isEmpty()) break
                                            if (pressed.size >= 2) {
                                                // 双指：缩放 + 平移，总是由查看器处理
                                                val newScale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                                                scale = newScale
                                                offset = clampedOffset(newScale, offset + event.calculatePan())
                                                event.changes.forEach { it.consume() }
                                                decided = true
                                                owned = true
                                                continue
                                            }
                                            val change = pressed[0]
                                            val delta = change.positionChange()
                                            totalDrag += delta.getDistance()
                                            if (!decided) {
                                                if (totalDrag < slop) continue
                                                decided = true
                                                // 只有内容确实可移动的方向才接管，否则让位给翻页手势
                                                val contentH = bitmaps[pagerState.currentPage]?.height ?: 0
                                                val canPanX = scale > 1f
                                                val canPanY = contentH * scale > containerHeightPx + 1f
                                                owned = if (kotlin.math.abs(delta.y) >= kotlin.math.abs(delta.x)) canPanY else canPanX
                                            }
                                            if (owned && delta != Offset.Zero) {
                                                offset = clampedOffset(scale, offset + delta)
                                                change.consume()
                                            }
                                        }
                                        // 双击检测：两次快速、无移动的轻点 → 缩放复位切换
                                        val tapX = down.position.x
                                        val tapY = down.position.y
                                        val isTap = !decided && totalDrag < slop
                                        if (isTap) {
                                            val now = System.currentTimeMillis()
                                            val nearLast = kotlin.math.hypot(
                                                (tapX - lastTapX).toDouble(), (tapY - lastTapY).toDouble()
                                            ) < viewConfiguration.touchSlop * 6
                                            if (lastTapAt > 0 && now - lastTapAt < viewConfiguration.doubleTapTimeoutMillis && nearLast) {
                                                scale = if (scale > 1f) 1f else 2f
                                                offset = Offset.Zero
                                                lastTapAt = 0L
                                            } else {
                                                lastTapAt = now
                                                lastTapX = tapX
                                                lastTapY = tapY
                                            }
                                        }
                                    }
                                }
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF 第 ${pageIndex + 1} 页",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmp.width.toFloat() / bmp.height),
                                    contentScale = ContentScale.FillWidth
                                )
                            } else {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    openFailed -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PDF 打开失败（文件可能损坏）",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }

                    else -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "正在打开 PDF…",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (pageCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                        enabled = pagerState.currentPage > 0
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一页")
                    }
                    TextButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            jumpText = (pagerState.currentPage + 1).toString()
                            showJump = true
                        }
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / $pageCount · 双指缩放 · 单指拖动 · 点击跳页",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pageCount - 1))
                            }
                        },
                        enabled = pagerState.currentPage < pageCount - 1
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下一页")
                    }
                }
            }
        }
    }

    if (showJump) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showJump = false },
            title = { Text("跳转到指定页") },
            text = {
                OutlinedTextField(
                    value = jumpText,
                    onValueChange = { jumpText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("页码（1-$pageCount）") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = jumpText.toIntOrNull()
                    if (p != null && p in 1..pageCount) {
                        scope.launch { pagerState.scrollToPage(p - 1) }
                        showJump = false
                    }
                }) { Text("跳转") }
            },
            dismissButton = {
                TextButton(onClick = { showJump = false }) { Text("取消") }
            }
        )
    }
}
