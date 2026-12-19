package com.yue.health.feature.cycle

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yue.health.HealthApp
import com.yue.health.MainActivity
import com.yue.health.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 经期提醒：AlarmManager 非精确闹钟（setAndAllowWhileIdle，不申请精确闹钟权限）+ 本地通知。
 * 任何记录 / 设置变更后调用 [reschedule] 重排；PendingIntent 固定 requestCode，重排即覆盖。
 */
object ReminderScheduler {
    const val CHANNEL_ID = "period_reminder"
    const val NOTIFICATION_ID = 2001

    const val EXTRA_TARGET_START = "target_start"
    const val EXTRA_REMIND_DATE = "remind_date"

    private const val REQUEST_CODE_REMINDER = 1001
    private const val REQUEST_CODE_OPEN_APP = 1002

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Android 13+ 尚未授予运行时通知权限（需要弹系统授权框）。 */
    fun needsRuntimePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    }

    suspend fun reschedule(context: Context) {
        val app = context.applicationContext as? HealthApp ?: return
        val dao = app.database.periodDao()
        val records = dao.getAll().map { it.toDomain() }
        val settings = dao.getSettings()?.toDomain() ?: CycleSettings()
        val firedFor = app.settingsStore.reminderFiredFor.first()
        val plan = ReminderTimeResolver.resolve(
            records = records,
            settings = settings,
            now = LocalDateTime.now(),
            zone = ZoneId.systemDefault(),
            firedFor = firedFor
        )
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = reminderPendingIntent(app, plan)
        if (plan == null || !hasNotificationPermission(app)) {
            alarmManager.cancel(pendingIntent)
            return
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.triggerAtMillis, pendingIntent)
    }

    private fun reminderPendingIntent(context: Context, plan: ReminderPlan?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            if (plan != null) {
                putExtra(EXTRA_TARGET_START, plan.nextPeriodStart.toString())
                putExtra(EXTRA_REMIND_DATE, plan.remindDate.toString())
            }
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ensureChannel(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("经期提醒")
                    .setDescription("预计经期开始前的本地提醒")
                    .build()
            )
        }
    }

    fun showNotification(context: Context, text: String) {
        ensureChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_CYCLE_TAB, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("经期提醒")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // 权限在最后一刻被撤销，忽略
        }
    }
}

/** 闹钟触发：校验预测未变、今日就是提醒日、同一 N₁ 未提醒过 → 发通知 → 预约下一次。 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(appContext, intent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val app = context as? HealthApp ?: return
        val dao = app.database.periodDao()
        val records = dao.getAll().map { it.toDomain() }
        val settings = dao.getSettings()?.toDomain() ?: CycleSettings()
        val firedFor = app.settingsStore.reminderFiredFor.first()

        val target = intent.getStringExtra(ReminderScheduler.EXTRA_TARGET_START)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val remindDate = intent.getStringExtra(ReminderScheduler.EXTRA_REMIND_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        if (target != null && remindDate != null && settings.reminderEnabled && records.isNotEmpty()) {
            val today = LocalDate.now()
            val daysBefore = settings.reminderDaysBefore.coerceIn(0, 3)
            val next = CyclePredictor.nextPeriodStart(records, settings)
            val expectedRemindDate = next?.minusDays(daysBefore.toLong())
            val valid = next == target &&
                expectedRemindDate == remindDate &&
                today == remindDate &&
                firedFor != target.toString() &&
                ReminderScheduler.hasNotificationPermission(context)
            if (valid) {
                ReminderScheduler.showNotification(
                    context,
                    ReminderTimeResolver.notificationText(target, daysBefore)
                )
                app.settingsStore.setReminderFiredFor(target.toString())
            }
        }
        // 无论是否发出，都按当前数据重排下一次（或取消）
        ReminderScheduler.reschedule(context)
    }
}

/** 开机 / 应用更新后重排提醒（旧闹钟会随进程消失）。 */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.reschedule(appContext)
                // 药品有效期提醒（WorkManager）同样随开机 / 更新重排
                com.yue.health.feature.med.MedReminderScheduler.schedule(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
