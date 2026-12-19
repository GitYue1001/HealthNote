package com.yue.health.feature.lock

/** 应用锁 PIN 码长度（固定 4 位数字，输满自动校验）。 */
const val PIN_LENGTH = 4

/** 连续错误达到此数后进入冷却期。 */
const val MAX_PIN_ATTEMPTS = 5

/** 冷却期时长：30 秒。 */
const val PIN_LOCKOUT_MS = 30_000L

/** PIN 是否合法：恰好 4 位纯数字。 */
fun isValidPin(pin: String): Boolean =
    pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

/** 输入是否已满 4 位（可触发自动校验）。 */
fun isPinComplete(input: String): Boolean = input.length >= PIN_LENGTH

/** 失败计数与冷却截止时间（持久化在 DataStore，重启仍生效）。 */
data class PinAttemptState(
    val failedCount: Int = 0,
    val lockedUntilMillis: Long = 0L
)

/** 当前是否处于冷却期。 */
fun isLockedOut(state: PinAttemptState, nowMillis: Long): Boolean =
    state.lockedUntilMillis > nowMillis

/**
 * 记录一次 PIN 错误：
 * - 冷却期内不再累加（返回原状态）；
 * - 上一轮冷却期已结束则从 1 重新计数；
 * - 达到 [MAX_PIN_ATTEMPTS] 次时进入 30 秒冷却。
 */
fun registerFailure(state: PinAttemptState, nowMillis: Long): PinAttemptState {
    if (isLockedOut(state, nowMillis)) return state
    val base = if (state.lockedUntilMillis > 0L) 0 else state.failedCount
    val next = base + 1
    return if (next >= MAX_PIN_ATTEMPTS) {
        PinAttemptState(MAX_PIN_ATTEMPTS, nowMillis + PIN_LOCKOUT_MS)
    } else {
        PinAttemptState(next, 0L)
    }
}

/** 冷却期剩余整秒数（向上取整，未锁定返回 0）。 */
fun remainingLockoutSeconds(state: PinAttemptState, nowMillis: Long): Int {
    val remain = state.lockedUntilMillis - nowMillis
    if (remain <= 0L) return 0
    return ((remain + 999L) / 1000L).toInt()
}

/** 未冷却时还可尝试的次数。 */
fun attemptsLeft(state: PinAttemptState, nowMillis: Long): Int =
    if (isLockedOut(state, nowMillis)) 0 else (MAX_PIN_ATTEMPTS - state.failedCount).coerceAtLeast(0)

/** 常量时间字符串比较（避免逐位提前返回泄露 PIN 信息）。 */
fun constantTimeEquals(a: String, b: String): Boolean {
    val x = a.toByteArray(Charsets.UTF_8)
    val y = b.toByteArray(Charsets.UTF_8)
    var diff = x.size xor y.size
    val n = maxOf(x.size, y.size)
    for (i in 0 until n) {
        val xb = if (i < x.size) x[i].toInt() else 0
        val yb = if (i < y.size) y[i].toInt() else 0
        diff = diff or (xb xor yb)
    }
    return diff == 0
}

/** PIN 校验结果。 */
sealed interface PinVerifyResult {
    data object Ok : PinVerifyResult
    data class Wrong(val failedCount: Int, val left: Int) : PinVerifyResult
    data class LockedOut(val lockedUntilMillis: Long, val remainingSeconds: Int) : PinVerifyResult
}
