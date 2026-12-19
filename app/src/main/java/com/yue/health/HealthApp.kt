package com.yue.health

import android.app.Application
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.db.HealthDatabase

class HealthApp : Application() {
    val database: HealthDatabase by lazy { HealthDatabase.get(this) }
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }

}
