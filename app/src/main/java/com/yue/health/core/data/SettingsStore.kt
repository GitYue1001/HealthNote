package com.yue.health.core.data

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

    /** 药品有效期提醒总开关（默认开）。 */
    val medReminderEnabled: Flow<Boolean> = appContext.prefsDataStore.data.map { it[MED_REMINDER_ENABLED] ?: true }

    suspend fun setMedReminderEnabled(enabled: Boolean) {
        appContext.prefsDataStore.edit { it[MED_REMINDER_ENABLED] = enabled }
    }

    /** 药品临期提醒全局默认提前天数（批次可用 remindDaysBefore 覆盖）。 */
    val medDefaultRemindDays: Flow<Int> = appContext.prefsDataStore.data.map { it[MED_DEFAULT_REMIND_DAYS] ?: DEFAULT_MED_REMIND_DAYS }

    suspend fun setMedDefaultRemindDays(days: Int) {
        appContext.prefsDataStore.edit { it[MED_DEFAULT_REMIND_DAYS] = days.coerceIn(1, 365) }
    }

    // ---------------- WebDAV 同步（v1.10.0） ----------------

    /** WebDAV 密码密文（Android Keystore AES-GCM 加密后存本机，不存明文）。 */
    val webDavPasswordCipher: Flow<String> = appContext.prefsDataStore.data.map { it[WEBDAV_PASSWORD_CIPHER] ?: "" }

    /** 修改后自动上传（默认开启）。 */
    val webDavAutoUpload: Flow<Boolean> = appContext.prefsDataStore.data.map { it[WEBDAV_AUTO_UPLOAD] ?: true }

    val webDavLastSyncAt: Flow<Long> = appContext.prefsDataStore.data.map { it[WEBDAV_LAST_SYNC_AT] ?: 0L }

    val webDavLastError: Flow<String> = appContext.prefsDataStore.data.map { it[WEBDAV_LAST_ERROR] ?: "" }

    suspend fun getWebDavUrl(): String = appContext.prefsDataStore.data.first()[WEBDAV_URL] ?: ""
    suspend fun getWebDavUser(): String = appContext.prefsDataStore.data.first()[WEBDAV_USER] ?: ""
    suspend fun getWebDavPasswordCipherOnce(): String = appContext.prefsDataStore.data.first()[WEBDAV_PASSWORD_CIPHER] ?: ""
    suspend fun getWebDavDir(): String = appContext.prefsDataStore.data.first()[WEBDAV_DIR] ?: DEFAULT_WEBDAV_DIR
    suspend fun getWebDavUa(): String = appContext.prefsDataStore.data.first()[WEBDAV_UA] ?: ""
    suspend fun isWebDavAutoUpload(): Boolean = appContext.prefsDataStore.data.first()[WEBDAV_AUTO_UPLOAD] ?: true
    suspend fun getWebDavRemoteSig(): String = appContext.prefsDataStore.data.first()[WEBDAV_REMOTE_SIG] ?: ""
    suspend fun getWebDavLastSyncAtOnce(): Long = appContext.prefsDataStore.data.first()[WEBDAV_LAST_SYNC_AT] ?: 0L
    suspend fun getLastLocalChangeAt(): Long = appContext.prefsDataStore.data.first()[LAST_LOCAL_CHANGE_AT] ?: 0L

    suspend fun setWebDavConfig(url: String, user: String, passwordCipher: String?, dir: String, autoUpload: Boolean, ua: String = "") {
        appContext.prefsDataStore.edit { prefs ->
            prefs[WEBDAV_URL] = url
            prefs[WEBDAV_USER] = user
            if (passwordCipher != null) prefs[WEBDAV_PASSWORD_CIPHER] = passwordCipher
            prefs[WEBDAV_DIR] = dir
            prefs[WEBDAV_AUTO_UPLOAD] = autoUpload
            prefs[WEBDAV_UA] = ua
        }
    }

    suspend fun setWebDavAutoUpload(enabled: Boolean) {
        appContext.prefsDataStore.edit { it[WEBDAV_AUTO_UPLOAD] = enabled }
    }

    suspend fun setWebDavLastSync(at: Long, remoteSig: String) {
        appContext.prefsDataStore.edit {
            it[WEBDAV_LAST_SYNC_AT] = at
            it[WEBDAV_REMOTE_SIG] = remoteSig
            it[WEBDAV_LAST_ERROR] = ""
        }
    }

    suspend fun setWebDavLastError(message: String) {
        appContext.prefsDataStore.edit { it[WEBDAV_LAST_ERROR] = message }
    }

    suspend fun setLastLocalChangeAt(at: Long) {
        appContext.prefsDataStore.edit { it[LAST_LOCAL_CHANGE_AT] = at }
    }

    // ---------------- 底栏标签自定义（v1.17.0） ----------------

    /** 底栏标签顺序与隐藏配置（缺省 / 损坏时自动回退为默认全显示）。 */
    val navBarConfig: Flow<NavBarConfig> = appContext.prefsDataStore.data.map { prefs ->
        NavBarConfig.parse(prefs[NAV_BAR_ORDER], prefs[NAV_BAR_HIDDEN])
    }

    suspend fun saveNavBarConfig(config: NavBarConfig) {
        appContext.prefsDataStore.edit { prefs ->
            prefs[NAV_BAR_ORDER] = config.order.joinToString(",")
            prefs[NAV_BAR_HIDDEN] = config.hidden.joinToString(",")
        }
    }

    companion object {
        const val DEFAULT_STEP_GOAL = 8000
        const val DEFAULT_MED_REMIND_DAYS = 30
        const val DEFAULT_WEBDAV_DIR = "HealthNote"
        private val STEP_GOAL = intPreferencesKey("step_goal")
        private val REMINDER_FIRED_FOR = stringPreferencesKey("reminder_fired_for")
        private val MED_REMINDER_ENABLED = androidx.datastore.preferences.core.booleanPreferencesKey("med_reminder_enabled")
        private val MED_DEFAULT_REMIND_DAYS = intPreferencesKey("med_default_remind_days")
        private val WEBDAV_URL = stringPreferencesKey("webdav_url")
        private val WEBDAV_USER = stringPreferencesKey("webdav_user")
        private val WEBDAV_PASSWORD_CIPHER = stringPreferencesKey("webdav_password_cipher")
        private val WEBDAV_DIR = stringPreferencesKey("webdav_dir")
        private val WEBDAV_UA = stringPreferencesKey("webdav_ua")
        private val WEBDAV_AUTO_UPLOAD = booleanPreferencesKey("webdav_auto_upload")
        private val WEBDAV_LAST_SYNC_AT = longPreferencesKey("webdav_last_sync_at")
        private val WEBDAV_REMOTE_SIG = stringPreferencesKey("webdav_remote_sig")
        private val WEBDAV_LAST_ERROR = stringPreferencesKey("webdav_last_error")
        private val LAST_LOCAL_CHANGE_AT = longPreferencesKey("last_local_change_at")
        private val NAV_BAR_ORDER = stringPreferencesKey("nav_bar_order")
        private val NAV_BAR_HIDDEN = stringPreferencesKey("nav_bar_hidden")
    }
}
