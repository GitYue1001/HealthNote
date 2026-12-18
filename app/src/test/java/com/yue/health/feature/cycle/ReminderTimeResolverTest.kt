package com.yue.health.feature.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderTimeResolverTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun rec(id: Long, start: String, end: String? = null): PeriodRecord =
        PeriodRecord(id = id, startDate = LocalDate.parse(start), endDate = end?.let(LocalDate::parse))

    private fun d(text: String): LocalDate = LocalDate.parse(text)

    private fun at(text: String): LocalDateTime = LocalDateTime.parse(text)

    private val records = listOf(rec(1, "2026-12-01", "2026-12-05"))
    // L = 12-01，C = 28 → N1 = 12-29
    private val enabled = CycleSettings(
        cycleLength = 28,
        periodLength = 5,
        reminderEnabled = true,
        reminderDaysBefore = 1,
        reminderTime = "09:00"
    )

    @Test
    fun disabled_returnsNull() {
        val plan = ReminderTimeResolver.resolve(records, enabled.copy(reminderEnabled = false), at("2026-12-27T10:00"), zone, null)
        assertNull(plan)
    }

    @Test
    fun noRecords_returnsNull() {
        val plan = ReminderTimeResolver.resolve(emptyList(), enabled, at("2026-12-27T10:00"), zone, null)
        assertNull(plan)
    }

    @Test
    fun normal_remindsOneDayBeforeAt0900() {
        val plan = ReminderTimeResolver.resolve(records, enabled, at("2026-12-27T10:00"), zone, null)
        assertNotNull(plan)
        plan!!
        assertEquals(d("2026-12-29"), plan.nextPeriodStart)
        assertEquals(d("2026-12-28"), plan.remindDate)
        assertEquals(1, plan.daysBefore)
        val expected = at("2026-12-28T09:00").atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected, plan.triggerAtMillis)
    }

    @Test
    fun remindTimeNotPassed_returnsNull() {
        // 提醒时间（12-28 09:00）已过 → 不补发
        assertNull(ReminderTimeResolver.resolve(records, enabled, at("2026-12-28T09:00"), zone, null))
        assertNull(ReminderTimeResolver.resolve(records, enabled, at("2026-12-28T09:01"), zone, null))
    }

    @Test
    fun remindTimeJustBefore_returnsPlan() {
        val plan = ReminderTimeResolver.resolve(records, enabled, at("2026-12-28T08:59"), zone, null)
        assertNotNull(plan)
        assertEquals(at("2026-12-28T09:00").atZone(zone).toInstant().toEpochMilli(), plan!!.triggerAtMillis)
    }

    @Test
    fun sameNextPeriodAlreadyFired_returnsNull() {
        assertNull(ReminderTimeResolver.resolve(records, enabled, at("2026-12-27T10:00"), zone, "2026-12-29"))
    }

    @Test
    fun differentFiredDate_doesNotBlock() {
        val plan = ReminderTimeResolver.resolve(records, enabled, at("2026-12-27T10:00"), zone, "2026-11-03")
        assertNotNull(plan)
    }

    @Test
    fun daysBeforeZero_remindsOnPeriodStartDay() {
        val plan = ReminderTimeResolver.resolve(records, enabled.copy(reminderDaysBefore = 0), at("2026-12-29T08:00"), zone, null)
        assertNotNull(plan)
        plan!!
        assertEquals(d("2026-12-29"), plan.remindDate)
        assertEquals(0, plan.daysBefore)
        assertEquals(at("2026-12-29T09:00").atZone(zone).toInstant().toEpochMilli(), plan.triggerAtMillis)
        assertEquals("预计今天来经期", ReminderTimeResolver.notificationText(plan.nextPeriodStart, plan.daysBefore))
    }

    @Test
    fun daysBeforeThree_remindsThreeDaysEarlier() {
        val plan = ReminderTimeResolver.resolve(records, enabled.copy(reminderDaysBefore = 3), at("2026-12-20T10:00"), zone, null)
        assertNotNull(plan)
        plan!!
        assertEquals(d("2026-12-26"), plan.remindDate)
        assertEquals(3, plan.daysBefore)
        assertEquals("预计 12月29日 来经期（还有 3 天）", ReminderTimeResolver.notificationText(plan.nextPeriodStart, 3))
    }

    @Test
    fun overduePeriod_returnsNull() {
        // 12-29 过了还未补录（推迟中）→ 不再提醒
        assertNull(ReminderTimeResolver.resolve(records, enabled, at("2026-12-30T08:00"), zone, null))
        assertNull(ReminderTimeResolver.resolve(records, enabled.copy(reminderDaysBefore = 0), at("2026-12-29T10:00"), zone, null))
    }

    @Test
    fun manualCycleLength_changesNextPeriod() {
        // MANUAL 35 天 → N1 = 2027-01-05，提前 1 天即 01-04 09:00
        val manual = enabled.copy(cycleMode = CycleMode.MANUAL, manualCycleLength = 35)
        val plan = ReminderTimeResolver.resolve(records, manual, at("2026-12-30T10:00"), zone, null)
        assertNotNull(plan)
        plan!!
        assertEquals(d("2027-01-05"), plan.nextPeriodStart)
        assertEquals(d("2027-01-04"), plan.remindDate)
        assertEquals(at("2027-01-04T09:00").atZone(zone).toInstant().toEpochMilli(), plan.triggerAtMillis)
    }

    @Test
    fun notificationText_formats() {
        assertEquals("预计 12月29日 来经期（还有 1 天）", ReminderTimeResolver.notificationText(d("2026-12-29"), 1))
        assertEquals("预计 01月05日 来经期（还有 2 天）", ReminderTimeResolver.notificationText(d("2027-01-05"), 2))
        assertEquals("预计今天来经期", ReminderTimeResolver.notificationText(d("2026-12-29"), 0))
    }
}
