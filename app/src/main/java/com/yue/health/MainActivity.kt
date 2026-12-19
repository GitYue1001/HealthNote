package com.yue.health

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.yue.health.core.design.HealthTheme
import com.yue.health.feature.lock.AppLock
import com.yue.health.feature.lock.LockScreen
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 单 Activity 承载全部 Compose 页面。
 * 应用锁（1.9.0）：继承 FragmentActivity 以使用 BiometricPrompt；onStop 时按设置上锁，
 * 锁屏作为不透明覆层盖在 AppRoot 之上（导航栈不销毁，解锁后回到原页面）。
 */
class MainActivity : FragmentActivity() {

    /** 递增即切到经期 Tab（点击经期提醒通知进入时）。 */
    private val openCycleTabSignal = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppLock.init(applicationContext)
        handleIntent(intent)
        setContent {
            HealthTheme {
                val signal by openCycleTabSignal.collectAsState()
                val ready by AppLock.ready.collectAsState()
                val locked by AppLock.locked.collectAsState()
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (ready) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AppRoot(openCycleTabSignal = signal)
                            if (locked) {
                                LockScreen()
                                // 锁定时屏蔽系统返回键，避免绕过锁屏返回设置等页面
                                BackHandler(enabled = true) { }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 离开前台即上锁（冷启动时 AppLock 默认也为锁定态）
        AppLock.onBackgrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_CYCLE_TAB, false) == true) {
            openCycleTabSignal.value += 1
            intent.removeExtra(EXTRA_OPEN_CYCLE_TAB)
        }
    }

    companion object {
        const val EXTRA_OPEN_CYCLE_TAB = "open_cycle_tab"
    }
}
