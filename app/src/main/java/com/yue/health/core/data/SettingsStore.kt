package com.yue.health.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.prefsDataStore by preferencesDataStore(name = "health_prefs")

/**
 * 轻量偏好（DataStore）：不随业务表变化的小状态。
 * 周期与提醒设置存在 Room 的 cycle_settings 单行表里，不在这里。
 */
class SettingsStore(context: Context) {
    private val appContext = context.applicationContext

    val stepGoal: Flow<Int> = appContext.prefsDataStore.data.map { it[STEP_GOAL] ?: DEFAULT_STEP_GOAL }

    suspend fun setStepGoal(goal: Int) {
        appContext.prefsDataStore.edit { it[STEP_GOAL] = goal }
    }

    /** 已发过经期提醒的预测经期首日（ISO 日期），同一日期只提醒一次。 */
    val reminderFiredFor: Flow<String?> = appContext.prefsDataStore.data.map { it[REMINDER_FIRED_FOR] }

    suspend fun setReminderFiredFor(date: String?) {
        appContext.prefsDataStore.edit { prefs ->
            if (date == null) prefs.remove(REMINDER_FIRED_FOR) else prefs[REMINDER_FIRED_FOR] = date
        }
    }

    companion object {
        const val DEFAULT_STEP_GOAL = 8000
        private val STEP_GOAL = intPreferencesKey("step_goal")
        private val REMINDER_FIRED_FOR = stringPreferencesKey("reminder_fired_for")
    }
}
