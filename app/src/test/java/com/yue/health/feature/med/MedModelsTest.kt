package com.yue.health.feature.med

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 药品与过敏模块纯函数单测（1.8.0）。
 */
class MedModelsTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 19)

    // ---- expiryStatus ----

    @Test
    fun expiryStatus_expired_whenBeforeToday() {
        assertEquals(
            ExpiryStatus.EXPIRED,
            expiryStatus(LocalDate.of(2026, 12, 18), today, 30)
        )
    }

    @Test
    fun expiryStatus_soon_whenWithinRemindDays() {
        assertEquals(
            ExpiryStatus.SOON,
            expiryStatus(LocalDate.of(2027, 1, 10), today, 30)
        )
    }

    @Test
    fun expiryStatus_valid_beyondRemindDays() {
        assertEquals(
            ExpiryStatus.VALID,
            expiryStatus(LocalDate.of(2027, 1, 19), today, 30)
        )
    }

    @Test
    fun expiryStatus_expiryDayItselfIsSoon() {
        // 到期日当天算临期，不算过期
        assertEquals(
            ExpiryStatus.SOON,
            expiryStatus(LocalDate.of(2026, 12, 19), today, 30)
        )
    }

    @Test
    fun expiryStatus_zeroRemindDays_neverSoon() {
        assertEquals(
            ExpiryStatus.VALID,
            expiryStatus(LocalDate.of(2026, 12, 19), today, 0)
        )
    }

    @Test
    fun expiryStatus_dayBeforeExpiry_isSoonWithSmallWindow() {
        assertEquals(
            ExpiryStatus.SOON,
            expiryStatus(LocalDate.of(2026, 12, 20), today, 1)
        )
    }

    // ---- daysUntilExpiry ----

    @Test
    fun daysUntilExpiry_negativeWhenExpired() {
        assertEquals(-12L, daysUntilExpiry(LocalDate.of(2026, 12, 7), today))
    }

    @Test
    fun daysUntilExpiry_zeroOnExpiryDay() {
        assertEquals(0L, daysUntilExpiry(today, today))
    }

    @Test
    fun daysUntilExpiry_positiveInFuture() {
        assertEquals(22L, daysUntilExpiry(LocalDate.of(2027, 1, 10), today))
    }

    // ---- effectiveRemindDays / medicationStatus ----

    private fun batch(expiry: String, remindDays: Int = 0) = MedicationBatch(
        id = 1, medicationId = 1, quantity = 1.0, unit = "盒",
        expiryDate = LocalDate.parse(expiry),
        purchaseDate = null, storageLocation = "", remindDaysBefore = remindDays, note = ""
    )

    @Test
    fun effectiveRemindDays_batchOverridesDefault() {
        val b = batch("2027-01-10", remindDays = 90)
        assertEquals(90, effectiveRemindDays(b, 30))
    }

    @Test
    fun effectiveRemindDays_zeroFallsBackToDefault() {
        val b = batch("2027-01-10", remindDays = 0)
        assertEquals(30, effectiveRemindDays(b, 30))
    }

    @Test
    fun medicationStatus_emptyBatches_isValid() {
        assertEquals(ExpiryStatus.VALID, medicationStatus(emptyList(), today, 30))
    }

    @Test
    fun medicationStatus_expiredBatchBeatsValid() {
        val status = medicationStatus(
            listOf(batch("2027-08-01"), batch("2026-11-01")), today, 30
        )
        assertEquals(ExpiryStatus.EXPIRED, status)
    }

    @Test
    fun medicationStatus_soonBeatsValid() {
        val status = medicationStatus(
            listOf(batch("2027-08-01"), batch("2027-01-10")), today, 30
        )
        assertEquals(ExpiryStatus.SOON, status)
    }

    @Test
    fun medicationStatus_allValid() {
        val status = medicationStatus(
            listOf(batch("2027-08-01"), batch("2028-01-01")), today, 30
        )
        assertEquals(ExpiryStatus.VALID, status)
    }

    @Test
    fun medicationStatus_batchSpecificWindowMakesSoon() {
        // 默认窗口内有效，但该批次配置 90 天 → 临期
        val status = medicationStatus(
            listOf(batch("2027-03-10", remindDays = 90)), today, 30
        )
        assertEquals(ExpiryStatus.SOON, status)
    }

    // ---- sortMedicationsForBox ----

    private fun med(id: Long) = Medication(id, "药$id", "", "", "", "", "")

    @Test
    fun sortBox_expiredFirst_thenSoon_thenValid() {
        val entries = listOf(
            med(1) to ExpiryStatus.VALID,
            med(2) to ExpiryStatus.EXPIRED,
            med(3) to ExpiryStatus.SOON,
            med(4) to ExpiryStatus.EXPIRED
        )
        val sorted = sortMedicationsForBox(entries) { null }
        assertEquals(
            listOf("药2", "药4", "药3", "药1"),
            sorted.map { it.first.name }
        )
    }

    @Test
    fun sortBox_withinSameStatus_earlierExpiryFirst() {
        val entries = listOf(
            med(1) to ExpiryStatus.SOON,
            med(2) to ExpiryStatus.SOON
        )
        val sorted = sortMedicationsForBox(entries) {
            if (it.id == 1L) LocalDate.of(2027, 1, 10) else LocalDate.of(2026, 12, 25)
        }
        assertEquals(listOf(2L, 1L), sorted.map { it.first.id })
    }

    @Test
    fun sortBox_sameStatusNoExpiry_stableById() {
        val entries = listOf(
            med(3) to ExpiryStatus.VALID,
            med(1) to ExpiryStatus.VALID
        )
        val sorted = sortMedicationsForBox(entries) { null }
        assertEquals(listOf(1L, 3L), sorted.map { it.first.id })
    }

    // ---- expiryNoticeText ----

    @Test
    fun noticeText_expired() {
        assertEquals(
            "布洛芬 已过期 12 天（2026-12-07）",
            expiryNoticeText("布洛芬", LocalDate.of(2026, 12, 7), today)
        )
    }

    @Test
    fun noticeText_expiringToday() {
        assertEquals(
            "布洛芬 今天到期（2026-12-19）",
            expiryNoticeText("布洛芬", today, today)
        )
    }

    @Test
    fun noticeText_soon() {
        assertEquals(
            "阿莫西林 还有 22 天到期（2027-01-10）",
            expiryNoticeText("阿莫西林", LocalDate.of(2027, 1, 10), today)
        )
    }

    // ---- matchAllergens ----

    @Test
    fun matchAllergens_nameContainsAllergen() {
        // 「阿莫西林胶囊」只命中同名过敏原；青霉素不包含于其中
        val hits = matchAllergens(listOf("阿莫西林胶囊", "", "", ""), listOf("青霉素", "阿莫西林"))
        assertEquals(listOf("阿莫西林"), hits)
    }

    @Test
    fun matchAllergens_usageContainsAllergen() {
        val hits = matchAllergens(listOf("复方制剂", "用于青霉素敏感人群"), listOf("青霉素"))
        assertEquals(listOf("青霉素"), hits)
    }

    @Test
    fun matchAllergens_caseInsensitive() {
        val hits = matchAllergens(listOf("Aspirin 100mg", "", "", ""), listOf("aspirin"))
        assertEquals(listOf("aspirin"), hits)
    }

    @Test
    fun matchAllergens_noHit() {
        assertTrue(
            matchAllergens(listOf("维生素 D3", "", "", ""), listOf("青霉素", "芒果")).isEmpty()
        )
    }

    @Test
    fun matchAllergens_ignoresShortTokens() {
        // 单字过敏原太短，避免误报
        assertTrue(matchAllergens(listOf("青霉素", "", "", ""), listOf("霉")).isEmpty())
    }

    @Test
    fun matchAllergens_emptyHaystack() {
        assertTrue(matchAllergens(listOf("", "", "", ""), listOf("青霉素")).isEmpty())
    }

    // ---- medicationSummary（1.18.0：列表 / 详情副标题显示 用途 · 用量，不显示剂型） ----

    @Test
    fun medicationSummary_bothBlank_returnsEmpty() {
        assertEquals("", medicationSummary("", ""))
        assertEquals("", medicationSummary("   ", "\t"))
    }

    @Test
    fun medicationSummary_onlyUsage_showsUsage() {
        assertEquals("细菌感染", medicationSummary("细菌感染", ""))
    }

    @Test
    fun medicationSummary_onlyDosage_showsDosage() {
        assertEquals("每次 1 粒，每日 3 次", medicationSummary("", "每次 1 粒，每日 3 次"))
    }

    @Test
    fun medicationSummary_both_joinedWithDot() {
        assertEquals("细菌感染 · 每次 1 粒，每日 3 次", medicationSummary("细菌感染", "每次 1 粒，每日 3 次"))
    }

    @Test
    fun medicationSummary_trimsAndIgnoresDosageForm() {
        val med = Medication(
            id = 1, name = "阿莫西林", genericName = "阿莫西林胶囊",
            usageDesc = " 细菌感染 ", dosage = " 每次 1 粒 ", dosageForm = "胶囊", note = "饭后"
        )
        assertEquals("细菌感染 · 每次 1 粒", medicationSummary(med))
    }

    // ---- parseFlexibleDate（1.8.1） ----

    @Test
    fun parseDate_isoWithDashes() {
        assertEquals(LocalDate.of(2026, 3, 1), parseFlexibleDate("2026-03-01"))
    }

    @Test
    fun parseDate_slashAndDotSeparators_noPadding() {
        assertEquals(LocalDate.of(2026, 3, 1), parseFlexibleDate("2026/3/1"))
        assertEquals(LocalDate.of(2026, 3, 1), parseFlexibleDate("2026.3.1"))
    }

    @Test
    fun parseDate_eightDigitCompact() {
        assertEquals(LocalDate.of(2026, 3, 1), parseFlexibleDate("20260301"))
    }

    @Test
    fun parseDate_chineseYearMonth_mapsToMonthEnd() {
        assertEquals(LocalDate.of(2026, 3, 31), parseFlexibleDate("2026年3月"))
    }

    @Test
    fun parseDate_yearMonthWithSeparator_mapsToMonthEnd() {
        assertEquals(LocalDate.of(2026, 3, 31), parseFlexibleDate("2026-03"))
        assertEquals(LocalDate.of(2026, 3, 31), parseFlexibleDate("2026.3"))
    }

    @Test
    fun parseDate_sixDigitCompact_mapsToMonthEnd() {
        assertEquals(LocalDate.of(2026, 3, 31), parseFlexibleDate("202603"))
    }

    @Test
    fun parseDate_febLeapYear_monthEndIs29() {
        assertEquals(LocalDate.of(2028, 2, 29), parseFlexibleDate("2028年2月"))
        assertEquals(LocalDate.of(2027, 2, 28), parseFlexibleDate("2027年2月"))
    }

    @Test
    fun parseDate_december_monthEndIs31() {
        assertEquals(LocalDate.of(2026, 12, 31), parseFlexibleDate("202612"))
    }

    @Test
    fun parseDate_whitespaceTolerated() {
        assertEquals(LocalDate.of(2026, 3, 1), parseFlexibleDate(" 2026-03-01 "))
    }

    @Test
    fun parseDate_invalid_returnsNull() {
        // 13 月、2 月 30 日、乱写文本、空串
        assertEquals(null, parseFlexibleDate("2026-13-01"))
        assertEquals(null, parseFlexibleDate("2026-02-30"))
        assertEquals(null, parseFlexibleDate("明年三月"))
        assertEquals(null, parseFlexibleDate(""))
    }

    @Test
    fun parseDate_monthOnlyInvalidMonth_returnsNull() {
        assertEquals(null, parseFlexibleDate("2026年13月"))
        assertEquals(null, parseFlexibleDate("202613"))
    }
}
