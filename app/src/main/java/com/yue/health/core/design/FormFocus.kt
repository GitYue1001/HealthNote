package com.yue.health.core.design

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.delay

/**
 * 表单里多个输入框的「回车 = 下一项」支持：
 * 每个输入框按视觉顺序注册一个 order，回车时焦点跳到下一个已注册（可见且可用）的输入框，
 * 最后一个输入框回车后收起键盘并取消焦点。只有一个输入框的表单不接入，保持原样。
 *
 * 焦点落到某个输入框后（回车跳转或手指点击），若该输入框被键盘遮挡或不在可视区，
 * 会在窗口 / 键盘尺寸稳定后通过 [BringIntoViewRequester] 自动滚动，让它显示在键盘上方。
 *
 * 关键：滚动容器必须把 imePadding() 放在 verticalScroll() 之前，让滚动容器本身排除键盘区域；
 * 否则容器 bounds 仍是全屏，bringIntoView 会误判被键盘盖住的输入框「已可见」而不滚动。
 */

/** 挂在输入框上的回车跳转数据：焦点请求器、滚动请求器 + IME 动作。 */
@Immutable
data class FormFieldSpec(
    val focusRequester: FocusRequester,
    val bringIntoViewRequester: BringIntoViewRequester,
    val imeAction: ImeAction = ImeAction.Next,
    val onImeAction: () -> Unit,
    val onFocusChanged: (Boolean) -> Unit = {}
)

/** 顺序列表里 [from] 的下一个顺序号；已是最后一个或不在列表里返回 null。 */
fun nextFormOrder(orders: List<Int>, from: Int): Int? {
    val idx = orders.indexOf(from)
    if (idx < 0 || idx == orders.lastIndex) return null
    return orders[idx + 1]
}

/**
 * 表单回车跳转控制器。
 * 需要在表单所在窗口的 composition 内用 [rememberFormFocus] 创建：
 * 全屏页面在页面顶层；AlertDialog / ModalBottomSheet 在窗口内容 lambda 内创建。
 */
@Stable
class FormFocusController internal constructor() {
    private data class Slot(val order: Int, val requester: FocusRequester, val bring: BringIntoViewRequester)

    private val slots = ArrayList<Slot>()
    private var focusManager: FocusManager? = null
    private var keyboard: SoftwareKeyboardController? = null

    /** 当前获得焦点的输入框顺序号；用于窗口 / 键盘尺寸变化时重新滚动到可见区。 */
    var focusedOrder by mutableStateOf<Int?>(null)
        private set

    internal fun attach(fm: FocusManager, kb: SoftwareKeyboardController?) {
        focusManager = fm
        keyboard = kb
    }

    internal fun register(order: Int, requester: FocusRequester, bring: BringIntoViewRequester) {
        slots.removeAll { it.order == order }
        slots.add(Slot(order, requester, bring))
        slots.sortBy { it.order }
    }

    internal fun unregister(order: Int) {
        slots.removeAll { it.order == order }
    }

    /** 输入框获得 / 失去焦点时由 modifier 回调。 */
    internal fun onFocus(order: Int, focused: Boolean) {
        if (focused) {
            focusedOrder = order
        } else if (focusedOrder == order) {
            focusedOrder = null
        }
    }

    /** 回车：跳到顺序中的下一项并弹出键盘；已是最后一项时收起键盘。 */
    fun next(fromOrder: Int) {
        val orders = slots.map { it.order }
        val target = nextFormOrder(orders, fromOrder)?.let { o -> slots.firstOrNull { it.order == o } }
        if (target != null) {
            target.requester.requestFocus()
            keyboard?.show()
        } else {
            dismiss()
        }
    }

    /** 收起键盘并取消焦点。 */
    fun dismiss() {
        focusManager?.clearFocus()
        keyboard?.hide()
    }

    /**
     * 焦点项滚动到可见区。前提是滚动容器已把 imePadding() 放在 verticalScroll() 之前，
     * 使容器 bounds 排除键盘区域；bringIntoView 按这个缩小后的 bounds 计算即可滚到位。
     */
    internal suspend fun scrollFocusedIntoView() {
        val order = focusedOrder ?: return
        val slot = slots.firstOrNull { it.order == order } ?: return
        slot.bring.bringIntoView()
    }
}

@Composable
fun rememberFormFocus(): FormFocusController {
    val controller = remember { FormFocusController() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    // 窗口实际高度也作为信号：adjustResize 下键盘弹起会缩小窗口。
    val windowHeight = LocalWindowInfo.current.containerSize.height
    controller.attach(focusManager, keyboard)
    // 焦点切换 / 尺寸变化时重新滚动；LaunchedEffect 的 key 变化会取消旧协程，
    // 末尾 delay 让键盘动画期间的连续变化只在稳定后滚一次。
    LaunchedEffect(windowHeight, imeBottom, controller.focusedOrder) {
        delay(160)
        controller.scrollFocusedIntoView()
    }
    return controller
}

/**
 * 把一个输入框接入表单顺序。
 * [order] 是该输入框在表单中的视觉顺序号（同一控制器内唯一，可留空号）；
 * [enabled] 为 false 时不参与跳转（如散光为 0 时禁用的轴位框）。
 */
@Composable
fun FormFocusController.bindField(order: Int, enabled: Boolean = true): FormFieldSpec {
    val requester = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    val controller = this
    DisposableEffect(controller, order, enabled) {
        if (enabled) controller.register(order, requester, bring)
        onDispose { controller.unregister(order) }
    }
    return FormFieldSpec(
        focusRequester = requester,
        bringIntoViewRequester = bring,
        imeAction = ImeAction.Next,
        onImeAction = remember(controller, order) { { controller.next(order) } },
        onFocusChanged = remember(controller, order) { { focused -> controller.onFocus(order, focused) } }
    )
}

/** 把输入框挂到焦点请求器与滚动请求器上（spec 为 null 时原样返回）。 */
fun Modifier.formField(spec: FormFieldSpec?): Modifier =
    if (spec == null) {
        this
    } else {
        this.focusRequester(spec.focusRequester)
            .bringIntoViewRequester(spec.bringIntoViewRequester)
            .onFocusChanged { spec.onFocusChanged(it.isFocused) }
    }

/**
 * 多行输入框专用：拦截回车键（物理键盘或输入法发来的 KeyEvent），
 * 按表单动作跳到下一项 / 收起键盘，不再插入换行。
 */
fun Modifier.enterKeyAsFormAction(spec: FormFieldSpec?): Modifier =
    if (spec == null) {
        this
    } else {
        this.onPreviewKeyEvent { event ->
            if (event.key == Key.Enter && (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp)) {
                if (event.type == KeyEventType.KeyDown) spec.onImeAction()
                true
            } else {
                false
            }
        }
    }

/** 原生输入框的键盘选项：回车键显示「下一项」。 */
fun formImeOptions(spec: FormFieldSpec): KeyboardOptions =
    KeyboardOptions(imeAction = spec.imeAction)

/** 原生输入框的键盘动作：回车触发跳转或收起键盘。 */
fun formImeActions(spec: FormFieldSpec): KeyboardActions =
    KeyboardActions(onNext = { spec.onImeAction() })
