package com.yue.health.feature.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/** 设备是否支持并已录入可用于解锁的生物识别（指纹 / 面容）。 */
fun canUseBiometric(context: android.content.Context): Boolean =
    BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

/** 生物识别连续失败达到该次数后收起系统弹窗，回退到 PIN 键盘。 */
private const val BIOMETRIC_MAX_FAILURES = 3

private fun launchBiometricPrompt(
    activity: FragmentActivity,
    onSuccess: () -> Unit,
    onFallbackToPin: () -> Unit
) {
    var failures = 0
    var settled = false
    var prompt: BiometricPrompt? = null
    fun fallbackToPin() {
        if (settled) return
        settled = true
        onFallbackToPin()
    }
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            if (settled) return
            settled = true
            onSuccess()
        }

        override fun onAuthenticationFailed() {
            if (settled) return
            failures++
            if (failures >= BIOMETRIC_MAX_FAILURES) {
                // 连续失败 3 次：主动取消系统生物识别弹窗，露出下方 PIN 键盘
                fallbackToPin()
                runCatching { prompt?.cancelAuthentication() }
            }
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            // 用户点「使用 PIN 码」/取消、或系统锁定等：一律回退 PIN 键盘
            fallbackToPin()
        }
    }
    prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("解锁健康手记")
        .setSubtitle("使用指纹或面容解锁")
        .setNegativeButtonText("使用 PIN 码")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        .setConfirmationRequired(false)
        .build()
    try {
        prompt.authenticate(info)
    } catch (_: Exception) {
        fallbackToPin()
    }
}

// ---------------- 锁屏页 ----------------

/**
 * 应用锁全屏锁屏（1.9.0）：暖米白底、锁图标、「健康手记」、4 个 PIN 圆点、自绘数字键盘（含生物识别入口）。
 * 输满 4 位自动校验；错误抖动并提示剩余次数；连续 5 次错误进入 30 秒冷却倒计时。
 */
@Composable
fun LockScreen() {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val biometricOn by AppLock.biometricEnabled.collectAsStateWithLifecycle()
    val biometricAvailable = remember { canUseBiometric(context) }
    val showBiometric = biometricOn && biometricAvailable

    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var shakeKey by remember { mutableIntStateOf(0) }
    var submitting by remember { mutableStateOf(false) }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            shake.snapTo(0f)
            repeat(2) {
                shake.animateTo(-16f, tween(45))
                shake.animateTo(16f, tween(45))
            }
            shake.animateTo(0f, tween(45))
        }
    }

    // 恢复上次遗留的冷却状态（重启不清零）
    LaunchedEffect(Unit) {
        val state = AppLock.readAttempts()
        val t = System.currentTimeMillis()
        if (isLockedOut(state, t)) lockedUntil = state.lockedUntilMillis
    }

    val lockoutSeconds = if (lockedUntil > now) ((lockedUntil - now + 999L) / 1000L).toInt() else 0
    LaunchedEffect(lockedUntil) {
        if (lockedUntil > System.currentTimeMillis()) {
            while (System.currentTimeMillis() < lockedUntil) {
                now = System.currentTimeMillis()
                delay(200)
            }
            now = System.currentTimeMillis()
            lockedUntil = 0L
            error = null
        }
    }

    fun submit(pin: String) {
        if (submitting) return
        submitting = true
        scope.launch {
            when (val result = AppLock.verifyPin(pin)) {
                is PinVerifyResult.Ok -> {
                    input = ""
                    error = null
                }
                is PinVerifyResult.Wrong -> {
                    input = ""
                    error = "PIN 码错误，还可尝试 ${result.left} 次"
                    shakeKey++
                }
                is PinVerifyResult.LockedOut -> {
                    input = ""
                    error = null
                    lockedUntil = result.lockedUntilMillis
                    now = System.currentTimeMillis()
                    shakeKey++
                }
            }
            submitting = false
        }
    }

    fun onDigit(digit: Char) {
        if (lockoutSeconds > 0) return
        if (input.length >= PIN_LENGTH) return
        val next = input + digit
        input = next
        if (isPinComplete(next)) submit(next)
    }

    fun onBiometric() {
        val act = activity ?: return
        launchBiometricPrompt(
            activity = act,
            onSuccess = { AppLock.onBiometricUnlocked() },
            onFallbackToPin = { /* 留在 PIN 键盘；左下角指纹键可手动再试 */ }
        )
    }

    // 每次上锁自动弹一次生物识别（失败 3 次或取消即回到 PIN 键盘）。
    // 用 repeatOnLifecycle(RESUMED)：若锁屏进入组合时 Activity 已在前台也会立即执行，
    // 避免快速切出返回时错过一次 Resume 事件而不弹生物识别。
    var autoTried by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(showBiometric, activity, lifecycleOwner) {
        if (!showBiometric || activity == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!autoTried) {
                autoTried = true
                // 短暂等待窗口焦点恢复，避免系统弹窗刚弹出就被取消而误回退 PIN
                delay(150)
                onBiometric()
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(72.dp))
            Surface(
                shape = CircleShape,
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outline),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = scheme.onSurface,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("健康手记", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (lockoutSeconds > 0) "尝试次数过多，请稍后再试" else "输入 4 位 PIN 码解锁",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(28.dp))

            PinDots(
                filled = input.length,
                offsetX = shake.value,
                dotSize = 14.dp,
                spacing = 22.dp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    lockoutSeconds > 0 -> "请在 ${lockoutSeconds} 秒后重试"
                    error != null -> error!!
                    else -> " "
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (lockoutSeconds > 0 || error != null) scheme.error else scheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))

            PinKeypad(
                enabled = lockoutSeconds == 0,
                showBiometric = showBiometric,
                onDigit = { onDigit(it) },
                onBackspace = { if (input.isNotEmpty() && lockoutSeconds == 0) input = input.dropLast(1) },
                onBiometric = { onBiometric() },
                keySize = 66.dp
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = "忘记 PIN 码？只能清除应用数据后重新开始，数据将无法恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ---------------- 设置页弹窗 ----------------

/**
 * 设置 PIN 弹窗：输入 4 位 → 再次输入确认；不一致则回到第一步重新输入。
 */
@Composable
fun SetPinDialog(
    title: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var confirming by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (confirming) "请再次输入确认" else "请输入 4 位数字 PIN 码",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                PinDots(filled = input.length, offsetX = 0f, dotSize = 12.dp, spacing = 18.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
                Spacer(Modifier.height(6.dp))
                PinKeypad(
                    enabled = true,
                    showBiometric = false,
                    onDigit = { d ->
                        if (input.length < PIN_LENGTH) {
                            input += d
                            if (input.length == PIN_LENGTH) {
                                val pin = input
                                input = ""
                                if (!confirming) {
                                    firstPin = pin
                                    confirming = true
                                    error = null
                                } else if (pin == firstPin) {
                                    onDone(pin)
                                } else {
                                    confirming = false
                                    firstPin = ""
                                    error = "两次输入不一致，请重新输入"
                                }
                            }
                        }
                    },
                    onBackspace = { input = input.dropLast(1) },
                    onBiometric = {},
                    keySize = 52.dp
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/**
 * 验证当前 PIN 弹窗（修改 PIN / 关闭应用锁前）：成功回调 [onVerified]，错误计入同一冷却计数。
 */
@Composable
fun VerifyPinDialog(
    title: String,
    subtitle: String = "请输入当前 4 位 PIN 码",
    onDismiss: () -> Unit,
    onVerified: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var submitting by remember { mutableStateOf(false) }

    val lockoutSeconds = if (lockedUntil > now) ((lockedUntil - now + 999L) / 1000L).toInt() else 0
    LaunchedEffect(lockedUntil) {
        if (lockedUntil > System.currentTimeMillis()) {
            while (System.currentTimeMillis() < lockedUntil) {
                now = System.currentTimeMillis()
                delay(200)
            }
            now = System.currentTimeMillis()
            lockedUntil = 0L
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                PinDots(filled = input.length, offsetX = 0f, dotSize = 12.dp, spacing = 18.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        lockoutSeconds > 0 -> "错误次数过多，请 ${lockoutSeconds} 秒后重试"
                        error != null -> error!!
                        else -> " "
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
                Spacer(Modifier.height(6.dp))
                PinKeypad(
                    enabled = lockoutSeconds == 0,
                    showBiometric = false,
                    onDigit = { d ->
                        if (lockoutSeconds == 0 && input.length < PIN_LENGTH && !submitting) {
                            input += d
                            if (input.length == PIN_LENGTH) {
                                val pin = input
                                input = ""
                                submitting = true
                                scope.launch {
                                    when (val result = AppLock.verifyPinOnly(pin)) {
                                        is PinVerifyResult.Ok -> onVerified()
                                        is PinVerifyResult.Wrong -> {
                                            error = "PIN 码错误，还可尝试 ${result.left} 次"
                                        }
                                        is PinVerifyResult.LockedOut -> {
                                            error = null
                                            lockedUntil = result.lockedUntilMillis
                                            now = System.currentTimeMillis()
                                        }
                                    }
                                    submitting = false
                                }
                            }
                        }
                    },
                    onBackspace = { input = input.dropLast(1) },
                    onBiometric = {},
                    keySize = 52.dp
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

// ---------------- 共用小组件 ----------------

@Composable
private fun PinDots(
    filled: Int,
    offsetX: Float,
    dotSize: Dp,
    spacing: Dp
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.offset { IntOffset(offsetX.roundToInt(), 0) },
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(PIN_LENGTH) { index ->
            val isFilled = index < filled
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .background(
                        color = if (isFilled) scheme.onSurface else scheme.outline,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinKeypad(
    enabled: Boolean,
    showBiometric: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit,
    keySize: Dp
) {
    val scheme = MaterialTheme.colorScheme
    val gap = if (keySize >= 60.dp) 14.dp else 10.dp

    @Composable
    fun DigitRow(digits: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            digits.forEach { d ->
                KeyButton(text = d.toString(), enabled = enabled, size = keySize) { onDigit(d) }
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        DigitRow("123")
        DigitRow("456")
        DigitRow("789")
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            if (showBiometric) {
                Surface(
                    onClick = onBiometric,
                    enabled = enabled,
                    shape = CircleShape,
                    color = scheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(keySize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = "生物识别解锁",
                            tint = scheme.onSurface,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(keySize))
            }
            KeyButton(text = "0", enabled = enabled, size = keySize) { onDigit('0') }
            Box(modifier = Modifier.size(keySize), contentAlignment = Alignment.Center) {
                IconButton(onClick = onBackspace, enabled = enabled) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "退格",
                        tint = scheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    text: String,
    enabled: Boolean,
    size: Dp,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = scheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    }
}
