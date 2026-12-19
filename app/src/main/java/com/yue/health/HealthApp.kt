package com.yue.health

import android.app.Application
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.db.HealthDatabase
import com.yue.health.feature.med.MedReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class HealthApp : Application() {
    val database: HealthDatabase by lazy { HealthDatabase.get(this) }
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        // 药品有效期提醒：启动时对齐每日检查任务（开关关闭会在 schedule 内取消）
        CoroutineScope(Dispatchers.IO).launch {
            MedReminderScheduler.schedule(this@HealthApp)
        }
    }
}
