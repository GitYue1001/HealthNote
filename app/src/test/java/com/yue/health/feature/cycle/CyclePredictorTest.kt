package com.yue.health.feature.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CyclePredictorTest {

    private fun rec(id: Long, start: String, end: String? = null): PeriodRecord =
        PeriodRecord(id = id, startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse))

    private fun d(text: String): LocalDate = LocalDate.parse(text)

    private fun CycleSummary.mark(date: String): DayMark = days.first { it.date == d(date) }

    private val auto28x5 = CycleSettings(cycleLength = 28, periodLength = 5)

    @Test
    fun noRecords_noPredictionAndGuideText() {
        val summary = CyclePredictor.predict(
            records = emptyList(),
            settings = auto28x5,
            today = d("2027-01-15"),
            range = d("2027-01-01")..d("2027-01-31")
        )
        assertNull(summary.nextPeriodStart)
        assertTrue(summary.days.all { it.type == DayType.SAFE })
        assertEquals(28, summary.avgCycle)
        assertEquals(5, summary.avgPeriod)
        assertFalse(summary.irregular)
        assertEquals(0, summary.overdueDays)
        assertEquals("还没有经期记录", todayStatusText(summary, hasRecords = false))

        assertNull(CyclePredictor.nextPeriodStart(emptyList(), auto28x5))
        assertNull(CyclePredictor.predictedCycleLength(emptyList(), auto28x5).takeIf { it != 28 })
    }

    @Test
    fun standard28DayCycle_matchesWorkedExample() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2026-12-02"),
            range = d("2026-12-01")..d("2027-01-31")
        )

        // N1 = 12-29，排卵日 12-15，排卵期 12-10 ~ 12-19
        assertEquals(d("2026-12-29"), summary.nextPeriodStart)
        assertEquals(28, summary.avgCycle)
        assertEquals(5, summary.avgPeriod)
        assertEquals(0, summary.overdueDays)

        // 实际经期
        assertEquals(DayType.ACTUAL_PERIOD, summary.mark("2026-12-01").type)
        assertEquals(1, summary.mark("2026-12-01").periodDay)
        assertEquals(2, summary.mark("2026-12-02").periodDay)
        assertEquals(5, summary.mark("2026-12-05").periodDay)
        // 前安全期 12-06 ~ 12-09
        for (day in 6..9) {
            assertEquals("12-0$day", DayType.SAFE, summary.mark("2026-12-0$day").type)
        }
        // 排卵期 12-10 ~ 12-19（共 10 天）
        assertEquals(DayType.FERTILE, summary.mark("2026-12-10").type)
        assertEquals(1, summary.mark("2026-12-10").fertileDay)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-12").type)
        assertEquals(3, summary.mark("2026-12-12").fertileDay)
        assertEquals(DayType.OVULATION, summary.mark("2026-12-15").type)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-19").type)
        assertEquals(10, summary.mark("2026-12-19").fertileDay)
        // 后安全期 12-20 ~ 12-28
        assertEquals(DayType.SAFE, summary.mark("2026-12-20").type)
        assertEquals(DayType.SAFE, summary.mark("2026-12-28").type)
        // 预测经期 12-29 ~ 01-02
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2026-12-29").type)
        assertEquals(1, summary.mark("2026-12-29").periodDay)
        assertEquals(1, summary.mark("2026-12-29").cycleDay)
        assertEquals(3, summary.mark("2026-12-31").periodDay)
        assertEquals(5, summary.mark("2027-01-02").periodDay)
        assertEquals(DayType.SAFE, summary.mark("2027-01-03").type)
        // 第二个预测周期：N2 = 01-26，排卵日 01-12，排卵期 01-07 ~ 01-16
        assertEquals(DayType.FERTILE, summary.mark("2027-01-07").type)
        assertEquals(1, summary.mark("2027-01-07").fertileDay)
        assertEquals(DayType.OVULATION, summary.mark("2027-01-12").type)
        assertEquals(10, summary.mark("2027-01-16").fertileDay)
        assertEquals(DayType.SAFE, summary.mark("2027-01-17").type)
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2027-01-26").type)
        assertEquals(5, summary.mark("2027-01-30").periodDay)

        assertEquals("处于经期第 2 天", todayStatusText(summary, hasRecords = true))
    }

    @Test
    fun standard30DayCycle_usesAverageOfTwoValidCycles() {
        val records = listOf(
            rec(1, "2026-10-02", "2026-10-06"),
            rec(2, "2026-11-01", "2026-11-05"),
            rec(3, "2026-12-01", "2026-12-05")
        )
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2026-12-02"),
            range = d("2026-12-01")..d("2027-01-05")
        )
        // 周期 30、30 → C = 30，N1 = 12-31，排卵日 12-17，排卵期 12-12 ~ 12-21
        assertEquals(30, summary.avgCycle)
        assertEquals(d("2026-12-31"), summary.nextPeriodStart)
        assertEquals(DayType.SAFE, summary.mark("2026-12-06").type)
        assertEquals(DayType.SAFE, summary.mark("2026-12-11").type)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-12").type)
        assertEquals(DayType.OVULATION, summary.mark("2026-12-17").type)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-21").type)
        assertEquals(10, summary.mark("2026-12-21").fertileDay)
        assertEquals(DayType.SAFE, summary.mark("2026-12-22").type)
        assertEquals(DayType.SAFE, summary.mark("2026-12-30").type)
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2026-12-31").type)
        assertFalse(summary.irregular)
    }

    @Test
    fun short21DayCycle_hasEmptyFrontSafePeriod() {
        val records = listOf(
            rec(1, "2026-10-20", "2026-10-24"),
            rec(2, "2026-11-10", "2026-11-14"),
            rec(3, "2026-12-01", "2026-12-05")
        )
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2026-12-02"),
            range = d("2026-12-01")..d("2026-12-31")
        )
        // 周期 21、21 → C = 21，N1 = 12-22，排卵日 12-08，排卵期 12-03 ~ 12-12
        assertEquals(21, summary.avgCycle)
        assertEquals(d("2026-12-22"), summary.nextPeriodStart)
        // 12-03 ~ 12-05 既是实际经期又在排卵期范围内 → 实际经期优先
        assertEquals(DayType.ACTUAL_PERIOD, summary.mark("2026-12-03").type)
        // 12-06 ~ 12-07 直接是排卵期，没有前安全期
        assertEquals(DayType.FERTILE, summary.mark("2026-12-06").type)
        assertEquals(4, summary.mark("2026-12-06").fertileDay)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-07").type)
        assertEquals(DayType.OVULATION, summary.mark("2026-12-08").type)
        assertEquals(DayType.FERTILE, summary.mark("2026-12-12").type)
        assertEquals(10, summary.mark("2026-12-12").fertileDay)
        // 后安全期 12-13 ~ 12-21
        assertEquals(DayType.SAFE, summary.mark("2026-12-13").type)
        assertEquals(DayType.SAFE, summary.mark("2026-12-21").type)
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2026-12-22").type)
    }

    @Test
    fun cycleAverage_roundsHalfUp() {
        val records = listOf(
            rec(1, "2026-10-03", "2026-10-07"),
            rec(2, "2026-10-31", "2026-11-04"),
            rec(3, "2026-11-29", "2026-12-03")
        )
        // 周期 28、29 → 28.5 → 29
        assertEquals(29, CyclePredictor.predictedCycleLength(records, auto28x5))
        assertEquals(d("2026-12-28"), CyclePredictor.nextPeriodStart(records, auto28x5))
    }

    @Test
    fun singleValidCycle_fallsBackToSettingCycleLength() {
        val records = listOf(
            rec(1, "2026-11-01", "2026-11-05"),
            rec(2, "2026-11-29", "2026-12-03") // 周期 28，只有 1 个有效周期
        )
        val settings = auto28x5.copy(cycleLength = 30)
        assertEquals(30, CyclePredictor.predictedCycleLength(records, settings))
        assertEquals(d("2026-12-29"), CyclePredictor.nextPeriodStart(records, settings))
    }

    @Test
    fun autoMode_averagesOnlyRecentSixValidCycles() {
        // 起始日依次 +22、+40、+30×6；有效周期 [22, 30×6] → 取最近 6 个 → 全为 30
        val starts = listOf("2026-01-01", "2026-01-23", "2026-03-04", "2026-04-03",
            "2026-05-03", "2026-06-02", "2026-07-02", "2026-08-01", "2026-08-31")
        val records = starts.mapIndexed { i, s -> rec(i + 1L, s, LocalDate.parse(s).plusDays(4).toString()) }
        assertEquals(listOf(22, 40, 30, 30, 30, 30, 30, 30), CyclePredictor.cycleLengths(records))
        assertEquals(30, CyclePredictor.predictedCycleLength(records, auto28x5))
    }

    @Test
    fun longCycle36to60_notInAverageAndNotIrregular() {
        // 周期 40、28、28 → 40 不参与均值 → C = 28；且不属于 15–20，也不触发极差
        val records = listOf(
            rec(1, "2026-01-01", "2026-01-05"),
            rec(2, "2026-02-10", "2026-02-14"),
            rec(3, "2026-03-10", "2026-03-14"),
            rec(4, "2026-04-07", "2026-04-11")
        )
        assertEquals(listOf(40, 28, 28), CyclePredictor.cycleLengths(records))
        assertEquals(listOf(28, 28), CyclePredictor.validCycleLengths(records))
        assertEquals(28, CyclePredictor.predictedCycleLength(records, auto28x5))
        assertFalse(CyclePredictor.isIrregular(records))
    }

    @Test
    fun cycle15to20_excludedFromAverageAndFlaggedIrregular() {
        // 周期 18、28、28 → 18 不参与均值 → C = 28，但提示不规律
        val records = listOf(
            rec(1, "2026-01-01", "2026-01-05"),
            rec(2, "2026-01-19", "2026-01-23"),
            rec(3, "2026-02-16", "2026-02-20"),
            rec(4, "2026-03-16", "2026-03-20")
        )
        assertEquals(listOf(18, 28, 28), CyclePredictor.cycleLengths(records))
        assertEquals(28, CyclePredictor.predictedCycleLength(records, auto28x5))
        assertTrue(CyclePredictor.isIrregular(records))
    }

    @Test
    fun irregular_recentThreeValidCyclesSpreadOver7Days() {
        val spread8 = listOf(
            rec(1, "2026-01-01", "2026-01-05"),
            rec(2, "2026-01-25", "2026-01-29"), // +24
            rec(3, "2026-02-20", "2026-02-24"), // +26
            rec(4, "2026-03-24", "2026-03-28")  // +32 → 极差 8 > 7
        )
        assertTrue(CyclePredictor.isIrregular(spread8))
        assertEquals(27, CyclePredictor.predictedCycleLength(spread8, auto28x5)) // (24+26+32)/3 = 27.33 → 27

        val spread7 = listOf(
            rec(1, "2026-01-01", "2026-01-05"),
            rec(2, "2026-01-27", "2026-01-31"), // +26
            rec(3, "2026-02-24", "2026-02-28"), // +28
            rec(4, "2026-03-29", "2026-04-02")  // +33 → 极差 7，不超过 7
        )
        assertFalse(CyclePredictor.isIrregular(spread7))
    }

    @Test
    fun fewerThanThreeValidCycles_neverIrregularBySpread() {
        val records = listOf(
            rec(1, "2026-01-01", "2026-01-05"),
            rec(2, "2026-01-22", "2026-01-26"), // +21
            rec(3, "2026-02-26", "2026-03-02")  // +35 → 2 个有效周期，极差 14 但不足 3 个
        )
        assertFalse(CyclePredictor.isIrregular(records))
    }

    @Test
    fun overdue_whenTodayPastPredictedPeriodEnd() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        // N1 = 12-29，预测经期 12-29 ~ 01-02 → 01-05 已推迟 3 天
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2027-01-05"),
            range = d("2026-12-25")..d("2027-01-10")
        )
        assertEquals(3, summary.overdueDays)
        assertEquals("预计经期已推迟 3 天，请补录", todayStatusText(summary, hasRecords = true))
        // 预测不向后滚动
        assertEquals(d("2026-12-29"), summary.nextPeriodStart)
    }

    @Test
    fun notOverdue_duringPredictedPeriod() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2026-12-30"),
            range = d("2026-12-01")..d("2027-01-05")
        )
        assertEquals(0, summary.overdueDays)
        assertEquals("预计处于经期第 2 天", todayStatusText(summary, hasRecords = true))
    }

    @Test
    fun crossYear_predictionContinuesAcrossNewYear() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2027-01-01"),
            range = d("2026-12-25")..d("2027-01-31")
        )
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2026-12-29").type)
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2026-12-31").type)
        assertEquals(DayType.PREDICTED_PERIOD, summary.mark("2027-01-01").type)
        assertEquals(4, summary.mark("2027-01-01").periodDay)
        assertEquals(5, summary.mark("2027-01-02").periodDay)
        assertEquals(DayType.SAFE, summary.mark("2027-01-03").type)
        assertEquals(DayType.SAFE, summary.mark("2027-01-06").type)
        assertEquals(DayType.FERTILE, summary.mark("2027-01-07").type)
        assertEquals(DayType.OVULATION, summary.mark("2027-01-12").type)
        assertTrue(summary.days.all { it.date.monthValue == 12 || it.date.monthValue == 1 })
    }

    @Test
    fun multipleActualPeriods_allMarkedActual_historyGapNotPredicted() {
        val records = listOf(
            rec(1, "2026-10-02", "2026-10-06"),
            rec(2, "2026-11-01", "2026-11-05"),
            rec(3, "2026-12-01", "2026-12-05")
        )
        val summary = CyclePredictor.predict(
            records = records,
            settings = auto28x5,
            today = d("2026-12-02"),
            range = d("2026-10-01")..d("2027-01-05")
        )
        // 每条历史记录的实际经期日都标记为实际经期并覆盖排卵期底色（如短周期时）
        assertEquals(DayType.ACTUAL_PERIOD, summary.mark("2026-10-03").type)
        assertEquals(2, summary.mark("2026-10-03").periodDay)
        assertEquals(DayType.ACTUAL_PERIOD, summary.mark("2026-11-03").type)
        assertEquals(3, summary.mark("2026-11-03").periodDay)
        assertEquals(DayType.ACTUAL_PERIOD, summary.mark("2026-12-05").type)
        // 预测只从最近一条记录 L = 12-01 起生成，历史间隙里的日期不标预测
        assertEquals(DayType.SAFE, summary.mark("2026-10-20").type)
        assertEquals(DayType.SAFE, summary.mark("2026-11-16").type)
    }

    @Test
    fun manualMode_usesManualCycleLength() {
        val records = listOf(
            rec(1, "2026-10-02", "2026-10-06"),
            rec(2, "2026-11-01", "2026-11-05"),
            rec(3, "2026-12-01", "2026-12-05") // 周期 30、30 → 自动模式 C = 30
        )
        val manual = CycleSettings(cycleLength = 28, periodLength = 5, cycleMode = CycleMode.MANUAL, manualCycleLength = 35)
        assertEquals(35, CyclePredictor.predictedCycleLength(records, manual))
        assertEquals(d("2027-01-05"), CyclePredictor.nextPeriodStart(records, manual))
        // 自动模式按历史 30 天
        assertEquals(30, CyclePredictor.predictedCycleLength(records, auto28x5))
        // 手动周期长度未填时回退到兜底周期长度
        val manualNoValue = manual.copy(manualCycleLength = null)
        assertEquals(28, CyclePredictor.predictedCycleLength(records, manualNoValue))
    }

    @Test
    fun averagePeriod_usesEndedRecordsRounded() {
        val records = listOf(
            rec(1, "2026-10-02", "2026-10-06"), // 5 天
            rec(2, "2026-11-01", "2026-11-07"), // 7 天
            rec(3, "2026-12-01", "2026-12-05")  // 5 天
        )
        // (5 + 7 + 5) / 3 = 5.67 → 6
        assertEquals(6, CyclePredictor.averagePeriodLength(records, auto28x5))
    }

    @Test
    fun todayStatusText_allStates() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val range = d("2026-12-01")..d("2027-01-31")
        fun statusOn(date: String): String = todayStatusText(
            CyclePredictor.predict(records, auto28x5, d(date), range),
            hasRecords = true
        )
        assertEquals("处于经期第 2 天", statusOn("2026-12-02"))
        assertEquals("预计处于经期第 2 天", statusOn("2026-12-30"))
        assertEquals("预计今天是排卵日", statusOn("2026-12-15"))
        assertEquals("预计处于排卵期第 3 天", statusOn("2026-12-12"))
        assertEquals("处于安全期", statusOn("2026-12-22"))
    }
}
