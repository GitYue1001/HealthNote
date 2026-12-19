package com.yue.health.feature.lock

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appLockDataStore by preferencesDataStore(name = "app_lock")

/**
 * 应用锁持久化（1.9.0）：独立 DataStore 文件 `app_lock`，不动业务数据库。
 * - 默认关闭，由用户在 设置 → 安全 中自行开启；
 * - PIN 只存 Keystore 加密后的密文（见 [PinCrypto]）；
 * - 失败计数 / 冷却截止持久化，重启应用不会清零。
 */
class AppLockStore(context: Context) {

    private val appContext = context.applicationContext

    val enabled: Flow<Boolean> = appContext.appLockDataStore.data.map { it[ENABLED] ?: false }

    val biometricEnabled: Flow<Boolean> = appContext.appLockDataStore.data.map { it[BIOMETRIC] ?: false }

    val attempts: Flow<PinAttemptState> = appContext.appLockDataStore.data.map { prefs ->
        PinAttemptState(
            failedCount = prefs[FAILED_COUNT] ?: 0,
            lockedUntilMillis = prefs[LOCKED_UNTIL] ?: 0L
        )
    }

    suspend fun readAttempts(): PinAttemptState = attempts.first()

    suspend fun setEnabled(enabled: Boolean) {
        appContext.appLockDataStore.edit { it[ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        appContext.appLockDataStore.edit { it[BIOMETRIC] = enabled }
    }

    /** 保存（或修改）PIN 密文，并清空失败计数与冷却。 */
    suspend fun savePin(pin: String) {
        val cipher = PinCrypto.encrypt(pin)
        appContext.appLockDataStore.edit {
            it[PIN_CIPHER] = cipher
            it[FAILED_COUNT] = 0
            it[LOCKED_UNTIL] = 0L
        }
    }

    /** 彻底关闭应用锁：删除 PIN 密文与所有锁相关状态。 */
    suspend fun clearLock() {
        appContext.appLockDataStore.edit {
            it.remove(PIN_CIPHER)
            it[ENABLED] = false
            it[BIOMETRIC] = false
            it[FAILED_COUNT] = 0
            it[LOCKED_UNTIL] = 0L
        }
    }

    /** 校验 PIN：成功清零计数；失败累加并在达到上限时进入 30 秒冷却。 */
    suspend fun verifyPin(pin: String, nowMillis: Long): PinVerifyResult {
        var result: PinVerifyResult = PinVerifyResult.Wrong(0, MAX_PIN_ATTEMPTS)
        appContext.appLockDataStore.edit { prefs ->
            val state = PinAttemptState(
                failedCount = prefs[FAILED_COUNT] ?: 0,
                lockedUntilMillis = prefs[LOCKED_UNTIL] ?: 0L
            )
            if (isLockedOut(state, nowMillis)) {
                result = PinVerifyResult.LockedOut(state.lockedUntilMillis, remainingLockoutSeconds(state, nowMillis))
                return@edit
            }
            val stored = prefs[PIN_CIPHER]?.let { PinCrypto.decrypt(it) }
            if (stored != null && constantTimeEquals(pin, stored)) {
                prefs[FAILED_COUNT] = 0
                prefs[LOCKED_UNTIL] = 0L
                result = PinVerifyResult.Ok
            } else {
                val next = registerFailure(state, nowMillis)
                prefs[FAILED_COUNT] = next.failedCount
                prefs[LOCKED_UNTIL] = next.lockedUntilMillis
                result = if (isLockedOut(next, nowMillis)) {
                    PinVerifyResult.LockedOut(next.lockedUntilMillis, remainingLockoutSeconds(next, nowMillis))
                } else {
                    PinVerifyResult.Wrong(next.failedCount, attemptsLeft(next, nowMillis))
                }
            }
        }
        return result
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_CIPHER = stringPreferencesKey("pin_cipher")
        val FAILED_COUNT = intPreferencesKey("failed_count")
        val LOCKED_UNTIL = longPreferencesKey("locked_until")
    }
}
