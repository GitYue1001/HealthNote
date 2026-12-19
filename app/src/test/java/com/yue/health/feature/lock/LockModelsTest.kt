package com.yue.health.feature.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用锁纯逻辑单测（1.9.0）：PIN 格式、失败计数 / 冷却、常量时间比较。
 */
class LockModelsTest {

    private val now = 1_000_000L

    // ---- PIN 格式 ----

    @Test
    fun isValidPin_fourDigits_ok() {
        assertTrue(isValidPin("1234"))
        assertTrue(isValidPin("0000"))
    }

    @Test
    fun isValidPin_wrongLength_rejected() {
        assertFalse(isValidPin(""))
        assertFalse(isValidPin("123"))
        assertFalse(isValidPin("12345"))
    }

    @Test
    fun isValidPin_nonDigits_rejected() {
        assertFalse(isValidPin("12a4"))
        assertFalse(isValidPin("12 4"))
        assertFalse(isValidPin("１２３４"))
    }

    @Test
    fun isPinComplete_trueOnlyAtFullLength() {
        assertFalse(isPinComplete("123"))
        assertTrue(isPinComplete("1234"))
    }

    // ---- 失败计数与冷却 ----

    @Test
    fun registerFailure_incrementsUntilLimit() {
        var state = PinAttemptState()
        state = registerFailure(state, now)
        assertEquals(1, state.failedCount)
        assertEquals(0L, state.lockedUntilMillis)
        state = registerFailure(state, now)
        state = registerFailure(state, now)
        state = registerFailure(state, now)
        assertEquals(4, state.failedCount)
        assertFalse(isLockedOut(state, now))
        assertEquals(1, attemptsLeft(state, now))
    }

    @Test
    fun registerFailure_fifthFailure_LocksOutFor30s() {
        val state = registerFailure(PinAttemptState(failedCount = 4), now)
        assertEquals(MAX_PIN_ATTEMPTS, state.failedCount)
        assertEquals(now + PIN_LOCKOUT_MS, state.lockedUntilMillis)
        assertTrue(isLockedOut(state, now))
        assertEquals(0, attemptsLeft(state, now))
    }

    @Test
    fun isLockedOut_boundaryTimes() {
        val state = PinAttemptState(failedCount = 5, lockedUntilMillis = now + 30_000L)
        assertFalse(isLockedOut(state, now + 30_000L)) // 到点即解禁
        assertTrue(isLockedOut(state, now + 29_999L))
        assertTrue(isLockedOut(state, now))
    }

    @Test
    fun registerFailure_duringLockout_ignored() {
        val locked = PinAttemptState(failedCount = 5, lockedUntilMillis = now + 30_000L)
        val next = registerFailure(locked, now + 1000L)
        assertEquals(locked, next)
    }

    @Test
    fun registerFailure_afterLockoutExpired_startsFromOne() {
        val expired = PinAttemptState(failedCount = 5, lockedUntilMillis = now + 30_000L)
        val next = registerFailure(expired, now + 31_000L)
        assertEquals(1, next.failedCount)
        assertEquals(0L, next.lockedUntilMillis)
        assertFalse(isLockedOut(next, now + 31_000L))
    }

    @Test
    fun remainingLockoutSeconds_roundsUp() {
        val state = PinAttemptState(failedCount = 5, lockedUntilMillis = now + 30_000L)
        assertEquals(30, remainingLockoutSeconds(state, now))
        assertEquals(30, remainingLockoutSeconds(state, now + 500L)) // 剩 29.5 秒向上取整
        assertEquals(1, remainingLockoutSeconds(state, now + 29_001L))
        assertEquals(0, remainingLockoutSeconds(state, now + 30_000L))
        assertEquals(0, remainingLockoutSeconds(PinAttemptState(), now))
    }

    @Test
    fun attemptsLeft_decreasesWithFailuresAndZeroWhenLocked() {
        assertEquals(5, attemptsLeft(PinAttemptState(), now))
        assertEquals(3, attemptsLeft(PinAttemptState(failedCount = 2), now))
        assertEquals(0, attemptsLeft(PinAttemptState(failedCount = 5, lockedUntilMillis = now + 1000L), now))
    }

    // ---- 常量时间比较 ----

    @Test
    fun constantTimeEquals_matchesAndMismatches() {
        assertTrue(constantTimeEquals("1234", "1234"))
        assertFalse(constantTimeEquals("1234", "1235"))
        assertFalse(constantTimeEquals("1234", "123"))
        assertFalse(constantTimeEquals("", "1234"))
        assertTrue(constantTimeEquals("", ""))
    }
}
