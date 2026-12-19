package com.yue.health

import android.app.Application
import androidx.room.InvalidationTracker
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.db.HealthDatabase
import com.yue.health.feature.backup.WebDavSync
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
        // WebDAV 自动上传（v1.10.0）：监听用户数据表写入，变化后防抖上传
        WebDavSync.init(this)
        val trackedTables = arrayOf(
            "period_record", "cycle_settings", "body_field", "body_value",
            "refraction_exam", "glasses", "t_lab_report", "t_lab_indicator",
            "t_medication", "t_medication_batch", "t_allergy_record", "t_medication_log"
        )
        database.invalidationTracker.addObserver(object : InvalidationTracker.Observer(trackedTables) {
            override fun onInvalidated(tables: Set<String>) {
                WebDavSync.onLocalDataChanged()
            }
        })
    }
}
