package com.yue.health.feature.lock

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 应用锁根级控制器（1.9.0）：
 * - 冷启动若已开启则默认锁定；
 * - `MainActivity.onStop` 时若已开启则立刻上锁（离开即锁，回前台需重新解锁）；
 * - 锁定时不销毁下方导航栈（锁屏作为不透明覆层盖在上面），解锁后回到原页面。
 */
object AppLock {

    private var store: AppLockStore? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _ready = MutableStateFlow(false)
    private val _enabled = MutableStateFlow(false)
    private val _biometricEnabled = MutableStateFlow(false)
    private val _locked = MutableStateFlow(false)

    /** 首次读取设置完成前为 false（避免冷启动闪现内容）。 */
    val ready: StateFlow<Boolean> = _ready
    val enabled: StateFlow<Boolean> = _enabled
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled
    val locked: StateFlow<Boolean> = _locked

    fun init(context: Context) {
        if (store != null) return
        val s = AppLockStore(context)
        store = s
        scope.launch {
            val firstEnabled = s.enabled.first()
            _enabled.value = firstEnabled
            _locked.value = firstEnabled
            _ready.value = true
            s.enabled.collect { _enabled.value = it }
        }
        scope.launch {
            s.biometricEnabled.collect { _biometricEnabled.value = it }
        }
    }

    /** 应用退到后台（Activity onStop）：已开启则立即上锁。 */
    fun onBackgrounded() {
        if (_enabled.value) _locked.value = true
    }

    /** 冷启动 / 切回前台时外部也可主动要求上锁（当前仅在 onStop 处理）。 */
    fun lockNow() {
        if (_enabled.value) _locked.value = true
    }

    /** 锁屏页校验 PIN：成功即解锁。 */
    suspend fun verifyPin(pin: String): PinVerifyResult {
        val result = (store ?: return PinVerifyResult.Wrong(0, 0)).verifyPin(pin, System.currentTimeMillis())
        if (result is PinVerifyResult.Ok) _locked.value = false
        return result
    }

    /** 设置页内验证当前 PIN（修改 PIN / 关闭应用锁前），不改变锁定状态。 */
    suspend fun verifyPinOnly(pin: String): PinVerifyResult =
        (store ?: return PinVerifyResult.Wrong(0, 0)).verifyPin(pin, System.currentTimeMillis())

    suspend fun readAttempts(): PinAttemptState = store?.readAttempts() ?: PinAttemptState()

    /** 首次开启或修改 PIN：保存新 PIN（不改锁定状态）。 */
    suspend fun setPin(pin: String) {
        store?.savePin(pin)
    }

    /** 开启应用锁（需先 setPin）。 */
    suspend fun enable() {
        store?.setEnabled(true)
    }

    /** 关闭应用锁并清除 PIN 密文与生物识别开关。 */
    suspend fun disable() {
        store?.clearLock()
        _locked.value = false
    }

    suspend fun setBiometricEnabled(on: Boolean) {
        store?.setBiometricEnabled(on)
    }

    /** 生物识别解锁成功：仅当应用锁已开启时解除锁定。 */
    fun onBiometricUnlocked() {
        if (_enabled.value) _locked.value = false
    }
}
