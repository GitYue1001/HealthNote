package com.yue.health.feature.cycle

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 一次待预约的经期提醒（方案 §2.4）。 */
data class ReminderPlan(
    /** 预测的下次经期首日 N₁ */
    val nextPeriodStart: LocalDate,
    /** 提醒日 = N₁ − reminderDaysBefore */
    val remindDate: LocalDate,
    /** 触发时刻（epoch millis） */
    val triggerAtMillis: Long,
    val daysBefore: Int
)

/** 纯函数：给定记录、设置、当前时刻与已提醒过的 N₁，返回应预约的提醒；无需提醒返回 null。 */
object ReminderTimeResolver {

    fun resolve(
        records: List<PeriodRecord>,
        settings: CycleSettings,
        now: LocalDateTime,
        zone: ZoneId,
        firedFor: String?
    ): ReminderPlan? {
        if (!settings.reminderEnabled) return null
        if (records.isEmpty()) return null
        val next = CyclePredictor.nextPeriodStart(records, settings) ?: return null
        // 同一个 N₁ 只提醒一次
        if (firedFor == next.toString()) return null
        val daysBefore = settings.reminderDaysBefore.coerceIn(0, 3)
        val remindDate = next.minusDays(daysBefore.toLong())
        val triggerAt = remindDate.atTime(settings.reminderLocalTime())
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        val nowMillis = now.atZone(zone).toInstant().toEpochMilli()
        // 提醒时间已过不补发（含推迟期间 N₁ 已过、或提醒日当天时刻已过）
        if (triggerAt <= nowMillis) return null
        return ReminderPlan(
            nextPeriodStart = next,
            remindDate = remindDate,
            triggerAtMillis = triggerAt,
            daysBefore = daysBefore
        )
    }

    /** 通知文案（方案 §2.4）。 */
    fun notificationText(nextPeriodStart: LocalDate, daysBefore: Int): String =
        if (daysBefore > 0) {
            val md = "%02d月%02d日".format(nextPeriodStart.monthValue, nextPeriodStart.dayOfMonth)
            "预计 $md 来经期（还有 $daysBefore 天）"
        } else {
            "预计今天来经期"
        }
}
