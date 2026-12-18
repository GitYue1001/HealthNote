package com.yue.health.feature.cycle

import com.yue.health.core.db.CycleSettingsEntity
import com.yue.health.core.db.PeriodRecordEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 日历上的日期类型，优先级：实际经期 > 预测经期 > 排卵日 > 排卵期 > 安全期（CAL-1 R6）。 */
enum class DayType { ACTUAL_PERIOD, PREDICTED_PERIOD, OVULATION, FERTILE, SAFE }

enum class CycleMode { AUTO, MANUAL }

data class PeriodRecord(
    val id: Long,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val flow: String? = null,
    val note: String? = null
) {
    /** 展示用结束日：未结束时按「开始日 + 经期天数 − 1」（CAL-1 R8）。 */
    fun displayEnd(periodLength: Int): LocalDate =
        endDate ?: startDate.plusDays((periodLength - 1).toLong())

    fun durationDays(periodLength: Int): Int =
        (displayEnd(periodLength).toEpochDay() - startDate.toEpochDay()).toInt() + 1
}

data class CycleSettings(
    val cycleLength: Int = 28,
    val periodLength: Int = 5,
    val cycleMode: CycleMode = CycleMode.AUTO,
    val manualCycleLength: Int? = null,
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 1,
    val reminderTime: String = "09:00"
) {
    fun reminderLocalTime(): LocalTime =
        runCatching { LocalTime.parse(reminderTime) }.getOrDefault(LocalTime.of(9, 0))
}

data class DayMark(
    val date: LocalDate,
    val type: DayType,
    /** 所在预测周期内的第几天（1 起）；早于最近一次经期开始日时为 0。 */
    val cycleDay: Int,
    /** 经期第几天（仅实际 / 预测经期有值，1 起）。 */
    val periodDay: Int? = null,
    /** 排卵期第几天（仅排卵期 / 排卵日有值，1–10）。 */
    val fertileDay: Int? = null,
    val note: String? = null
)

data class CycleSummary(
    val days: List<DayMark>,
    val nextPeriodStart: LocalDate?,
    /** 预测周期长度 C */
    val avgCycle: Int,
    val avgPeriod: Int,
    val irregular: Boolean,
    /** > 0 表示已推迟的天数（CAL-1 R7） */
    val overdueDays: Int,
    val todayMark: DayMark? = null
)

private val MD_FORMATTER = DateTimeFormatter.ofPattern("MM-dd")

fun LocalDate.fmtMd(): String = format(MD_FORMATTER)

fun flowLabel(flow: String?): String? = when (flow) {
    "LIGHT" -> "少"
    "MEDIUM" -> "中"
    "HEAVY" -> "多"
    else -> null
}

fun PeriodRecordEntity.toDomain(): PeriodRecord = PeriodRecord(
    id = id,
    startDate = LocalDate.parse(startDate),
    endDate = endDate?.let(LocalDate::parse),
    flow = flow,
    note = note
)

fun CycleSettingsEntity.toDomain(): CycleSettings = CycleSettings(
    cycleLength = cycleLength,
    periodLength = periodLength,
    cycleMode = if (cycleMode == "MANUAL") CycleMode.MANUAL else CycleMode.AUTO,
    manualCycleLength = manualCycleLength,
    reminderEnabled = reminderEnabled,
    reminderDaysBefore = reminderDaysBefore,
    reminderTime = reminderTime
)

fun CycleSettings.toEntity(updatedAt: Long = System.currentTimeMillis()): CycleSettingsEntity = CycleSettingsEntity(
    id = 1,
    cycleLength = cycleLength,
    periodLength = periodLength,
    cycleMode = cycleMode.name,
    manualCycleLength = manualCycleLength,
    reminderEnabled = reminderEnabled,
    reminderDaysBefore = reminderDaysBefore,
    reminderTime = reminderTime,
    updatedAt = updatedAt
)

/** 主卡片「今日」下方的一行状态文案（方案 §2.3）。 */
fun todayStatusText(summary: CycleSummary, hasRecords: Boolean): String {
    if (!hasRecords) return "还没有经期记录"
    if (summary.overdueDays > 0) return "预计经期已推迟 ${summary.overdueDays} 天，请补录"
    val mark = summary.todayMark ?: return "处于安全期"
    return when (mark.type) {
        DayType.ACTUAL_PERIOD -> "处于经期第 ${mark.periodDay ?: 1} 天"
        DayType.PREDICTED_PERIOD -> "预计处于经期第 ${mark.periodDay ?: 1} 天"
        DayType.OVULATION -> "预计今天是排卵日"
        DayType.FERTILE -> "预计处于排卵期第 ${mark.fertileDay ?: 1} 天"
        DayType.SAFE -> "处于安全期"
    }
}
