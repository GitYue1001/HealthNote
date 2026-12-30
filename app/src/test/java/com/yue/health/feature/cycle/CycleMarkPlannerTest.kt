package com.yue.health.feature.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CycleMarkPlannerTest {

    private fun rec(id: Long, start: String, end: String? = null): PeriodRecord =
        PeriodRecord(id = id, startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse))

    private fun d(text: String): LocalDate = LocalDate.parse(text)

    private val today = d("2026-12-17")

    // ---------- 无记录 ----------

    @Test
    fun noRecords_selectedToday_startsOngoing() {
        val decision = CycleMarkPlanner.decide(emptyList(), today, today, 5)
        assertTrue(decision is MarkDecision.Start)
        decision as MarkDecision.Start
        assertNull(decision.endDate)
        assertEquals(false, decision.backfill)
        assertEquals("标记开始", decision.actionLabel)
    }

    @Test
    fun noRecords_futureDate_blocked() {
        val decision = CycleMarkPlanner.decide(emptyList(), d("2026-12-18"), today, 5)
        assertTrue(decision is MarkDecision.Blocked)
        decision as MarkDecision.Blocked
        assertEquals("标记开始", decision.actionLabel)
        assertTrue(decision.reason.contains("未来"))
    }

    // ---------- 有进行中记录 ----------

    @Test
    fun ongoing_selectedBeforeStart_blocked() {
        val records = listOf(rec(1, "2026-12-10", null))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-09"), today, 5)
        assertTrue(decision is MarkDecision.Blocked)
        decision as MarkDecision.Blocked
        assertEquals("标记结束", decision.actionLabel)
        assertTrue(decision.reason.contains("12-10"))
        assertTrue(decision.reason.contains("请选择之后的日期"))
    }

    @Test
    fun ongoing_selectedOnOrAfterStart_endsRecord() {
        val records = listOf(rec(1, "2026-12-10", null))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-15"), today, 5)
        assertTrue(decision is MarkDecision.End)
        decision as MarkDecision.End
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-10"), decision.startDate)
        assertEquals(d("2026-12-15"), decision.newEnd)
        assertEquals("标记结束", decision.actionLabel)
        assertTrue(decision.hint!!.contains("12-15"))
    }

    @Test
    fun ongoing_selectedOnStartDay_cancelsMark() {
        val records = listOf(rec(1, "2026-12-10", null))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-10"), today, 5)
        assertTrue(decision is MarkDecision.Cancel)
        decision as MarkDecision.Cancel
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-10"), decision.startDate)
        assertEquals("取消标记", decision.actionLabel)
        assertEquals("将取消 12-10 开始的经期标记", decision.hint)
    }

    @Test
    fun ongoing_futureDate_blocked() {
        val records = listOf(rec(1, "2026-12-10", null))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-20"), today, 5)
        assertTrue(decision is MarkDecision.Blocked)
        assertEquals("标记结束", decision.actionLabel)
    }

    // ---------- 无进行中记录：选中日落在已结束记录内 ----------

    @Test
    fun endedRecord_selectedInside_changesEndDate() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-03"), today, 5)
        assertTrue(decision is MarkDecision.End)
        decision as MarkDecision.End
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-03"), decision.newEnd)
        assertEquals("将把 12-01 的经期结束日改为 12-03", decision.hint)
    }

    @Test
    fun endedRecord_selectedAtCurrentEnd_blocked() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-05"), today, 5)
        assertTrue(decision is MarkDecision.Blocked)
        decision as MarkDecision.Blocked
        assertEquals("标记结束", decision.actionLabel)
        assertTrue(decision.reason.contains("已是"))
    }

    @Test
    fun endedRecord_selectedAtStartDay_stillMarksEndOneDay() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-01"), today, 5)
        assertTrue(decision is MarkDecision.End)
        decision as MarkDecision.End
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-01"), decision.newEnd)
    }

    @Test
    fun endedOneDayRecord_selectedAtStartDay_stillBlocked() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-01"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-01"), today, 5)
        assertTrue(decision is MarkDecision.Blocked)
        assertTrue((decision as MarkDecision.Blocked).reason.contains("已是"))
    }

    // ---------- 无进行中记录：新建 ----------

    @Test
    fun afterLatest_gapAtLeast15_startsNewOngoing() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val at15 = CycleMarkPlanner.decide(records, d("2026-12-16"), today, 5)
        assertTrue(at15 is MarkDecision.Start)
        at15 as MarkDecision.Start
        assertNull(at15.endDate)
        assertEquals(false, at15.backfill)

        val late = CycleMarkPlanner.decide(records, d("2026-12-17"), today, 5)
        assertTrue(late is MarkDecision.Start)
        assertNull((late as MarkDecision.Start).endDate)
    }

    @Test
    fun afterLatest_gapUnder15_extendsEndDate() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-15"), today, 5)
        assertTrue(decision is MarkDecision.End)
        decision as MarkDecision.End
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-15"), decision.newEnd)
        assertEquals("将把 12-01 的经期结束日改为 12-15", decision.hint)
    }

    @Test
    fun endedRecord_selectedAfterAutoEnd_extendsEndDate() {
        // 补录 12-01 起、自动结束日 12-05；实际更长，选 12-12 应延长结束日
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-12"), today, 5)
        assertTrue(decision is MarkDecision.End)
        decision as MarkDecision.End
        assertEquals(1L, decision.recordId)
        assertEquals(d("2026-12-12"), decision.newEnd)
        assertTrue(decision.hint!!.contains("12-12"))
    }

    @Test
    fun endedRecord_selectedAtStartPlus14_extendsEndDate() {
        // 距开始日恰好 14 天仍属同一条（不足 15 天不能另起），可延长
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-15"), today, 5)
        assertTrue(decision is MarkDecision.End)
        assertEquals(d("2026-12-15"), (decision as MarkDecision.End).newEnd)
    }

    @Test
    fun endedRecord_selectedAtStartPlus15_startsNew() {
        // 距开始日 15 天：可另起一次，恢复亮「标记开始」
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-16"), today, 5)
        assertTrue(decision is MarkDecision.Start)
        assertNull((decision as MarkDecision.Start).endDate)
    }

    @Test
    fun endedRecord_withNextRecord_clampsAdjustableEnd() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"), rec(2, "2026-12-20", "2026-12-24"))
        // 12-15：距上一条 14 天、距下一条 5 天 → 上限 min(12-15, 12-19)=12-15，仍可延长上一条
        val ok = CycleMarkPlanner.decide(records, d("2026-12-15"), today, 5)
        assertTrue(ok is MarkDecision.End)
        assertEquals(1L, (ok as MarkDecision.End).recordId)
        assertEquals(d("2026-12-15"), ok.newEnd)

        // 12-16：超出上一条的 14 天上限，且距下一条仅 4 天 → 走新建被拦
        val tooClose = CycleMarkPlanner.decide(records, d("2026-12-16"), today, 5)
        assertTrue(tooClose is MarkDecision.Blocked)
        assertTrue((tooClose as MarkDecision.Blocked).reason.contains("下一次"))
    }

    @Test
    fun backfill_beforeLatest_autoFillsEndDate() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-11-01"), today, 5)
        assertTrue(decision is MarkDecision.Start)
        decision as MarkDecision.Start
        assertEquals(d("2026-11-05"), decision.endDate)
        assertEquals(true, decision.backfill)
        assertEquals("将补录 11-01 ~ 11-05", decision.hint)
    }

    @Test
    fun backfill_endDateClampedByNextStart() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        // 11-16 + 4 = 11-20 < 12-01 → 正常按经期天数
        val normal = CycleMarkPlanner.decide(records, d("2026-11-16"), today, 5)
        assertTrue(normal is MarkDecision.Start)
        assertEquals(d("2026-11-20"), (normal as MarkDecision.Start).endDate)

        // 11-17 与 12-01 间隔 14 天 → 拦截
        val tooClose = CycleMarkPlanner.decide(records, d("2026-11-17"), today, 5)
        assertTrue(tooClose is MarkDecision.Blocked)
        assertTrue((tooClose as MarkDecision.Blocked).reason.contains("下一次"))
    }

    @Test
    fun betweenRecords_checksBothGapsAndClampsEnd() {
        val records = listOf(rec(1, "2026-10-01", "2026-10-05"), rec(2, "2026-11-01", "2026-11-05"))

        // 距上一条开始日 9 天 → 不足 15 天不能另起，改为延长 10-01 那条
        val closeToPrev = CycleMarkPlanner.decide(records, d("2026-10-10"), today, 5)
        assertTrue(closeToPrev is MarkDecision.End)
        assertEquals(1L, (closeToPrev as MarkDecision.End).recordId)
        assertEquals(d("2026-10-10"), closeToPrev.newEnd)

        // 10-16：距上一条 15 天、距下一条 16 天 → 合法补录，end = 10-20
        val ok = CycleMarkPlanner.decide(records, d("2026-10-16"), today, 5)
        assertTrue(ok is MarkDecision.Start)
        ok as MarkDecision.Start
        assertEquals(d("2026-10-20"), ok.endDate)
        assertEquals(true, ok.backfill)

        // 10-20：距下一条 12 天 → 拦截（下一条边界）
        val tooCloseToNext = CycleMarkPlanner.decide(records, d("2026-10-20"), today, 5)
        assertTrue(tooCloseToNext is MarkDecision.Blocked)
        assertTrue((tooCloseToNext as MarkDecision.Blocked).reason.contains("下一次"))
    }

    @Test
    fun endedRecord_futureSelectionDoesNotHappen_allEndedFutureBlocked() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        val decision = CycleMarkPlanner.decide(records, d("2026-12-18"), d("2026-12-17"), 5)
        assertTrue(decision is MarkDecision.Blocked)
    }
}

class CycleRulesTest {

    private fun rec(id: Long, start: String, end: String? = null): PeriodRecord =
        PeriodRecord(id = id, startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse))

    private fun d(text: String): LocalDate = LocalDate.parse(text)

    private val today = d("2026-12-17")

    @Test
    fun validNewRecord_returnsNull() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        // 开始日 12-16 与 12-01 间隔恰好 15 天，结束日不晚于今天
        assertNull(CycleRules.validateRecord(records, null, d("2026-12-16"), d("2026-12-17"), today))
    }

    @Test
    fun futureDates_blocked() {
        val records = emptyList<PeriodRecord>()
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-18"), null, today)!!.contains("开始日期不能晚于今天"))
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-10"), d("2026-12-18"), today)!!.contains("结束日期不能晚于今天"))
    }

    @Test
    fun endBeforeStart_blocked() {
        val error = CycleRules.validateRecord(emptyList(), null, d("2026-12-10"), d("2026-12-09"), today)
        assertEquals("结束日期不能早于开始日期", error)
    }

    @Test
    fun sameStartOrOverlap_blocked() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-01"), d("2026-12-03"), today)!!.contains("重复"))
        // 新记录开始于已结束记录内部 → 重叠
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-03"), d("2026-12-07"), today)!!.contains("重叠"))
        // 新记录在旧记录之前，但结束日跨过旧记录开始日 → 拦截
        assertTrue(CycleRules.validateRecord(records, null, d("2026-11-10"), d("2026-12-01"), today)!!.contains("不能晚于下一次"))
    }

    @Test
    fun gapUnder15Days_blockedOnBothSides() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-15"), d("2026-12-16"), today)!!.contains("上一次"))
        // 新记录在 12-01 前，距下一次开始日 12 天
        assertTrue(CycleRules.validateRecord(records, null, d("2026-11-19"), d("2026-11-23"), today)!!.contains("下一次"))
        // 恰好 15 天合法
        assertNull(CycleRules.validateRecord(records, null, d("2026-11-16"), d("2026-11-20"), today))
    }

    @Test
    fun endDateMustPrecedeNextStart() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        // 11-10 距 12-01 有 21 天（间隔合法），但结束日 12-01 压到下一次开始日 → 拦截
        assertTrue(CycleRules.validateRecord(records, null, d("2026-11-10"), d("2026-12-01"), today)!!.contains("不能晚于下一次"))
        assertNull(CycleRules.validateRecord(records, null, d("2026-11-10"), d("2026-11-30"), today))
    }

    @Test
    fun ongoingRecord_mustBeLatestAndUnique() {
        val records = listOf(
            rec(1, "2026-11-01", "2026-11-05"),
            rec(2, "2026-12-01", null)
        )
        // 新增一条较晚的记录：已存在进行中的 12-01 → 拦截
        assertTrue(CycleRules.validateRecord(records, null, d("2026-12-16"), null, today)!!.contains("进行中"))
        // 把较早的 11-01 改成进行中 → 拦截
        assertTrue(CycleRules.validateRecord(records, 1L, d("2026-11-01"), null, today)!!.contains("最新一条"))
        // 编辑进行中的 12-01 本身（收尾）→ 合法
        assertNull(CycleRules.validateRecord(records, 2L, d("2026-12-01"), d("2026-12-05"), today))
    }

    @Test
    fun editingSelf_ignoresOwnRecord() {
        val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
        assertNull(CycleRules.validateRecord(records, 1L, d("2026-12-01"), d("2026-12-06"), today))
        assertNull(CycleRules.validateRecord(records, 1L, d("2026-12-02"), d("2026-12-07"), today))
    }
}
