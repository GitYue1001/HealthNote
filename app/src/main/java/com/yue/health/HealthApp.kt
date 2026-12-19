package com.yue.health

import android.app.Application
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.db.HealthDatabase
import com.yue.health.feature.lab.PdfTextExtractor

class HealthApp : Application() {
    val database: HealthDatabase by lazy { HealthDatabase.get(this) }
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        // PDFBox-Android 资源加载器（体检报告文本提取），只需初始化一次
        PdfTextExtractor.init(this)
    }
}
