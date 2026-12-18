package com.yue.health.feature.cycle

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * CAL-1 周期预测（方案 §2.2）。纯 JVM、无 Android 依赖，可直接单测。
 *
 * 记号：L = 最近一条经期记录的开始日；P = 经期天数；C = 预测周期长度。
 * 所有常量可调，改动需同步方案 §2.2 与单测。
 */
object CyclePredictor {
    const val LUTEAL_DAYS = 14
    const val FERTILE_BEFORE = 5
    const val FERTILE_AFTER = 4
    const val RECENT_CYCLES = 6
    const val IRREGULAR_SPREAD = 7

    const val MIN_VALID_CYCLE = 21
    const val MAX_VALID_CYCLE = 35
    /** 相邻两次开始日间隔小于 15 天视为误录，保存 / 标记时拦截（R2）。 */
    const val MIN_RECORD_GAP = 15
    /** 向后预测的周期数（R5：覆盖约半年）。 */
    const val FORECAST_CYCLES = 6

    /** R1：相邻两次经期开始日之差（按开始日升序）。 */
    fun cycleLengths(records: List<PeriodRecord>): List<Int> {
        val starts = records.map { it.startDate }.sorted()
        return starts.zipWithNext { a, b -> (b.toEpochDay() - a.toEpochDay()).toInt() }
    }

    /** R2：仅 21–35 天参与均值。 */
    fun validCycleLengths(records: List<PeriodRecord>): List<Int> =
        cycleLengths(records).filter { it in MIN_VALID_CYCLE..MAX_VALID_CYCLE }

    /**
     * R3：AUTO 取最近 6 个有效周期的算术平均（四舍五入），有效周期不足 2 个时用设置里的 cycleLength；
     * MANUAL 固定用 manualCycleLength。
     */
    fun predictedCycleLength(records: List<PeriodRecord>, settings: CycleSettings): Int {
        if (settings.cycleMode == CycleMode.MANUAL) {
            return (settings.manualCycleLength ?: settings.cycleLength).coerceIn(21, 45)
        }
        val valid = validCycleLengths(records)
        if (valid.size < 2) return settings.cycleLength
        val recent = valid.takeLast(RECENT_CYCLES)
        return Math.round(recent.average()).toInt()
    }

    /**
     * R4：最近 3 个有效周期的极差 > 7 天，或存在 15–20 天的周期（不参与均值但提示不规律）。
     * 超过 60 天的历史周期仅保留、不参与判定。
     */
    fun isIrregular(records: List<PeriodRecord>): Boolean {
        val cycles = cycleLengths(records)
        if (cycles.any { it in 15..20 }) return true
        val valid = cycles.filter { it in MIN_VALID_CYCLE..MAX_VALID_CYCLE }
        if (valid.size < 3) return false
        val last3 = valid.takeLast(3)
        return (last3.max() - last3.min()) > IRREGULAR_SPREAD
    }

    /** 平均经期：取最近 6 条有结束日的记录时长均值（四舍五入），没有时用设置值。 */
    fun averagePeriodLength(records: List<PeriodRecord>, settings: CycleSettings): Int {
        val durations = records.mapNotNull { r ->
            r.endDate?.let { end ->
                if (end < r.startDate) null else (ChronoUnit.DAYS.between(r.startDate, end).toInt() + 1)
            }
        }
        if (durations.isEmpty()) return settings.periodLength
        return Math.round(durations.takeLast(RECENT_CYCLES).average()).toInt().coerceAtLeast(1)
    }

    /** 下次预测经期首日 N₁ = L + C；无记录时为 null。 */
    fun nextPeriodStart(records: List<PeriodRecord>, settings: CycleSettings): LocalDate? {
        if (records.isEmpty()) return null
        val sorted = records.sortedBy { it.startDate }
        val l = sorted.last().startDate
        return l.plusDays(predictedCycleLength(sorted, settings).toLong())
    }

    /**
     * 逐日判定 [range] 内每一天的日期类型，并给出周期统计。
     * 状态优先级：实际经期 > 预测经期 > 排卵日 > 排卵期 > 安全期（R5–R8）。
     */
    fun predict(
        records: List<PeriodRecord>,
        settings: CycleSettings,
        today: LocalDate,
        range: ClosedRange<LocalDate>
    ): CycleSummary {
        val sorted = records.sortedBy { it.startDate }
        val c = predictedCycleLength(sorted, settings)
        val irregular = isIrregular(sorted)
        val avgPeriod = averagePeriodLength(sorted, settings)

        if (sorted.isEmpty()) {
            return CycleSummary(
                days = datesIn(range).map { DayMark(it, DayType.SAFE, 0) },
                nextPeriodStart = null,
                avgCycle = c,
                avgPeriod = avgPeriod,
                irregular = false,
                overdueDays = 0,
                todayMark = null
            )
        }

        val p = settings.periodLength
        val l = sorted.last().startDate
        val n1 = l.plusDays(c.toLong())
        val predictedLastDay = n1.plusDays((p - 1).toLong())
        val overdueDays = if (today > predictedLastDay) {
            (today.toEpochDay() - predictedLastDay.toEpochDay()).toInt()
        } else 0

        // 实际经期日 → 经期第几天（有 endDate 用实际，否则按 P 天，R8）
        val actual = HashMap<LocalDate, Int>()
        for (r in sorted) {
            val end = r.endDate ?: r.startDate.plusDays((p - 1).toLong())
            if (end < r.startDate) continue
            var d = r.startDate
            while (!d.isAfter(end)) {
                actual.putIfAbsent(d, (d.toEpochDay() - r.startDate.toEpochDay()).toInt() + 1)
                d = d.plusDays(1)
            }
        }

        // 未来 6 个周期：预测经期、排卵日、排卵期
        val predictedPeriod = HashMap<LocalDate, Int>()
        val ovulation = HashSet<LocalDate>()
        val fertile = HashMap<LocalDate, Int>()
        val fertileSpan = FERTILE_BEFORE + FERTILE_AFTER + 1
        for (k in 1..FORECAST_CYCLES) {
            val nk = l.plusDays(k.toLong() * c)
            for (i in 0 until p) {
                predictedPeriod.putIfAbsent(nk.plusDays(i.toLong()), i + 1)
            }
            val o = nk.minusDays(LUTEAL_DAYS.toLong())
            ovulation.add(o)
            val fStart = o.minusDays(FERTILE_BEFORE.toLong())
            for (i in 0 until fertileSpan) {
                fertile.putIfAbsent(fStart.plusDays(i.toLong()), i + 1)
            }
        }

        fun classify(d: LocalDate): DayMark {
            val cycleDay = cycleDayOf(d, l, c)
            val actualDay = actual[d]
            return when {
                actualDay != null -> DayMark(d, DayType.ACTUAL_PERIOD, cycleDay, periodDay = actualDay)
                predictedPeriod.containsKey(d) -> DayMark(
                    d, DayType.PREDICTED_PERIOD, cycleDay,
                    periodDay = predictedPeriod.getValue(d)
                )
                ovulation.contains(d) -> DayMark(
                    d, DayType.OVULATION, cycleDay,
                    fertileDay = FERTILE_BEFORE + 1
                )
                fertile.containsKey(d) -> DayMark(
                    d, DayType.FERTILE, cycleDay,
                    fertileDay = fertile.getValue(d)
                )
                else -> DayMark(d, DayType.SAFE, cycleDay)
            }
        }

        return CycleSummary(
            days = datesIn(range).map(::classify),
            nextPeriodStart = n1,
            avgCycle = c,
            avgPeriod = avgPeriod,
            irregular = irregular,
            overdueDays = overdueDays,
            todayMark = classify(today)
        )
    }

    /** 把日期闭区间展开为逐日列表（LocalDate 的 ClosedRange 本身不可迭代）。 */
    private fun datesIn(range: ClosedRange<LocalDate>): List<LocalDate> {
        val result = ArrayList<LocalDate>()
        var d = range.start
        while (!d.isAfter(range.endInclusive)) {
            result.add(d)
            d = d.plusDays(1)
        }
        return result
    }

    /** 日期 d 在预测周期窗口中的第几天（从 L 起每 C 天为 1 个周期）；早于 L 返回 0。 */
    private fun cycleDayOf(d: LocalDate, l: LocalDate, c: Int): Int {
        if (d.isBefore(l)) return 0
        val diff = (d.toEpochDay() - l.toEpochDay()).toInt()
        val k = diff / c // 0 起的窗口序号
        return diff - k * c + 1
    }
}
