package com.yue.health.feature.med

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yue.health.R
import com.yue.health.core.data.SettingsStore
import com.yue.health.feature.cycle.ReminderScheduler
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 药品有效期提醒（1.8.0）：WorkManager 每日一次本地检查临期 / 过期批次，
 * 有则合并为一条通知；文案只描述有效期状态，不做任何用药建议。
 * 每天对齐 09:00 前后触发（WorkManager 本身非精确）。
 */
object MedReminderScheduler {
    private const val WORK_NAME = "med_expiry_check"
    private val CHECK_TIME: LocalTime = LocalTime.of(9, 0)

    /** 应用启动 / 开机 / 设置变更后调用；开关关闭时取消任务。 */
    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val manager = WorkManager.getInstance(appContext)
        val enabled = kotlinx.coroutines.runBlocking {
            SettingsStore(appContext).medReminderEnabled.first()
        }
        if (!enabled) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val initialDelay = Duration.between(
            LocalDateTime.now(),
            nextCheckAt(LocalDateTime.now())
        ).coerceAtLeast(Duration.ZERO)
        val request = PeriodicWorkRequestBuilder<MedReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelay)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun nextCheckAt(now: LocalDateTime): LocalDateTime {
        val todayCheck = now.toLocalDate().atTime(CHECK_TIME)
        return if (now.isBefore(todayCheck)) todayCheck else todayCheck.plusDays(1)
    }
}

/** 每日检查：临期 / 过期批次 → 合并通知（一条）。 */
class MedReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        val repo = MedRepository(appContext)
        val due = repo.loadDueBatches(LocalDate.now())
        if (due.isNotEmpty() && ReminderScheduler.hasNotificationPermission(appContext)) {
            showNotification(appContext, due)
        }
        return Result.success()
    }

    private fun showNotification(context: Context, due: List<DueBatch>) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("药品有效期提醒")
                    .setDescription("药品临期 / 过期的本地提醒")
                    .build()
            )
        }
        // 最多列 3 条，超出折叠为「等 N 条」
        val lines = due.take(3).map { expiryNoticeText(it.name, it.expiryDate, LocalDate.now()) } +
            if (due.size > 3) listOf("等共 ${due.size} 条") else emptyList()
        val text = lines.joinToString("\n")
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("药品有效期提醒")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // 权限在最后一刻被撤销，忽略
        }
    }

    companion object {
        const val CHANNEL_ID = MedRepository.CHANNEL_ID
        const val NOTIFICATION_ID = MedRepository.NOTIFICATION_ID
    }
}
