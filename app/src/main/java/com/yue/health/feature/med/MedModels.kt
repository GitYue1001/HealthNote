package com.yue.health.feature.med

import com.yue.health.core.db.AllergyRecordEntity
import com.yue.health.core.db.MedicationBatchEntity
import com.yue.health.core.db.MedicationEntity
import com.yue.health.core.db.MedicationLogEntity
import java.time.LocalDate

// ---------------- 领域模型 ----------------

data class Medication(
    val id: Long,
    val name: String,
    val genericName: String,
    /** 用途（如「细菌感染」）。 */
    val usageDesc: String,
    /** 用量（如「每次 1 粒，每日 3 次」）。 */
    val dosage: String,
    val dosageForm: String,
    val note: String
)

data class MedicationBatch(
    val id: Long,
    val medicationId: Long,
    val quantity: Double,
    val unit: String,
    val expiryDate: LocalDate,
    val purchaseDate: LocalDate?,
    val storageLocation: String,
    /** 0 = 沿用全局默认提前天数。 */
    val remindDaysBefore: Int,
    val note: String
)

data class AllergyRecord(
    val id: Long,
    val type: AllergyType,
    val allergen: String,
    val reaction: String,
    val severity: AllergySeverity,
    val confirmedDate: LocalDate?,
    val note: String
)

data class MedicationLog(
    val id: Long,
    val medicationId: Long,
    val batchId: Long,
    val takenAtMillis: Long,
    val dose: String,
    val note: String
)

enum class AllergyType(val label: String) {
    DRUG("药物"), FOOD("食物"), ENVIRONMENT("环境"), OTHER("其他");

    companion object {
        fun from(raw: String): AllergyType = entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class AllergySeverity(val label: String, val rank: Int) {
    MILD("轻度", 0), MODERATE("中度", 1), SEVERE("重度", 2), SHOCK("过敏性休克史", 3);

    companion object {
        fun from(raw: String): AllergySeverity = entries.firstOrNull { it.name == raw } ?: MILD
    }
}

/** 批次 / 药物的有效期状态。 */
enum class ExpiryStatus { EXPIRED, SOON, VALID }

// ---------------- 纯函数（单测覆盖） ----------------

/** 有效期状态：过期（早于今天）→ 临期（今天起 N 天内含到期日当天）→ 有效。 */
fun expiryStatus(expiry: LocalDate, today: LocalDate, remindDaysBefore: Int): ExpiryStatus = when {
    expiry.isBefore(today) -> ExpiryStatus.EXPIRED
    remindDaysBefore <= 0 -> ExpiryStatus.VALID
    else -> {
        val daysLeft = expiry.toEpochDay() - today.toEpochDay()
        if (daysLeft <= remindDaysBefore) ExpiryStatus.SOON else ExpiryStatus.VALID
    }
}

/** 距到期还有几天（今天到期为 0，已过期返回负数）。 */
fun daysUntilExpiry(expiry: LocalDate, today: LocalDate): Long =
    expiry.toEpochDay() - today.toEpochDay()

/** 年月 → 该月最后一天（药盒「有效期至 2026年03月」习惯）；月份非法返回 null。 */
private fun monthEndOfYearMonth(year: Int, month: Int): LocalDate? {
    if (month !in 1..12) return null
    return runCatching { java.time.YearMonth.of(year, month).atEndOfMonth() }.getOrNull()
}

/**
 * 柔性日期解析（1.8.1）：兼容药盒常见写法，解析失败返回 null。
 * 支持：
 * - 完整日期：yyyy-MM-dd / yyyy/M/d / yyyy.M.d（- / . 分隔，月日可不补零，如 2026-3-1）
 * - 8 位纯数字：20260301
 * - 只到月（取该月最后一天）：2026-03 / 2026.3 / 202603 / 2026年3月
 */
fun parseFlexibleDate(raw: String): LocalDate? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    // 中文年月：2026年3月
    Regex("^(\\d{4})年(\\d{1,2})月$").find(text)?.let {
        val (y, m) = it.destructured
        return monthEndOfYearMonth(y.toInt(), m.toInt())
    }
    // 8 位纯数字完整日期
    if (Regex("^\\d{8}$").matches(text)) {
        return runCatching {
            LocalDate.of(
                text.substring(0, 4).toInt(),
                text.substring(4, 6).toInt(),
                text.substring(6, 8).toInt()
            )
        }.getOrNull()
    }
    // 6 位纯数字年月
    if (Regex("^\\d{6}$").matches(text)) {
        return monthEndOfYearMonth(text.substring(0, 4).toInt(), text.substring(4, 6).toInt())
    }
    // 分隔符形式（允许 - / . 任意混用）：带日 或 只到月
    Regex("^(\\d{4})[-/.](\\d{1,2})(?:[-/.](\\d{1,2}))?$").find(text)?.let {
        val (y, m, d) = it.destructured
        if (d.isEmpty()) return monthEndOfYearMonth(y.toInt(), m.toInt())
        return runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()
    }
    return null
}

/** 一个批次的提醒提前天数（批次未配置时用全局默认）。 */
fun effectiveRemindDays(batch: MedicationBatch, defaultDays: Int): Int =
    if (batch.remindDaysBefore > 0) batch.remindDaysBefore else defaultDays

/** 一个药物的整体状态取「最严重」的批次状态：EXPIRED > SOON > VALID。 */
fun medicationStatus(batches: List<MedicationBatch>, today: LocalDate, defaultRemindDays: Int): ExpiryStatus {
    if (batches.isEmpty()) return ExpiryStatus.VALID
    return batches.maxOfOrNull { statusRank(expiryStatus(it.expiryDate, today, effectiveRemindDays(it, defaultRemindDays))) }
        ?.let { fromRank(it) } ?: ExpiryStatus.VALID
}

private fun statusRank(s: ExpiryStatus): Int = when (s) {
    ExpiryStatus.EXPIRED -> 2
    ExpiryStatus.SOON -> 1
    ExpiryStatus.VALID -> 0
}

private fun fromRank(rank: Int): ExpiryStatus = when (rank) {
    2 -> ExpiryStatus.EXPIRED
    1 -> ExpiryStatus.SOON
    else -> ExpiryStatus.VALID
}

/** 药物组内排序：先按状态最严重的排前（已过期→临期→有效），再按最早到期日期升序。 */
fun sortMedicationsForBox(
    meds: List<Pair<Medication, ExpiryStatus>>,
    earliestExpiryOf: (Medication) -> LocalDate?
): List<Pair<Medication, ExpiryStatus>> =
    meds.sortedWith(
        compareByDescending<Pair<Medication, ExpiryStatus>> { statusRank(it.second) }
            .thenBy { earliestExpiryOf(it.first)?.toEpochDay() ?: Long.MAX_VALUE }
            .thenBy { it.first.id }
    )

/** 过敏提示：按「提醒文案」模板生成临期/过期描述（不做用药建议）。 */
fun expiryNoticeText(name: String, expiry: LocalDate, today: LocalDate): String {
    val days = daysUntilExpiry(expiry, today)
    return when {
        days < 0 -> "$name 已过期 ${-days} 天（$expiry）"
        days == 0L -> "$name 今天到期（$expiry）"
        else -> "$name 还有 $days 天到期（$expiry）"
    }
}

/**
 * 列表 / 详情顶栏副标题：用途 · 用量（不显示剂型）；两者都空返回空串。
 */
fun medicationSummary(med: Medication): String = medicationSummary(med.usageDesc, med.dosage)

/** 用途 · 用量 拼接（1.18.0）：任一为空只显示另一个，都空返回空串。 */
fun medicationSummary(usageDesc: String, dosage: String): String =
    listOf(usageDesc.trim(), dosage.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

/**
 * 过敏原与药物信息的简单字符串匹配：过敏原文本与「药名 + 通用名 + 用途」
 * 做双向包含（两边各取小写、去空白），任一命中即返回该过敏原；不做医学判断。
 */
fun matchAllergens(nameParts: List<String>, allergens: List<String>): List<String> {
    val haystack = nameParts.joinToString(" ") { it.trim().lowercase() }.replace(" ", "")
    if (haystack.isEmpty()) return emptyList()
    return allergens.filter { raw ->
        val token = raw.trim().lowercase()
        token.length >= 2 && (haystack.contains(token) || token.contains(haystack))
    }.map { it.trim() }
}

// ---------------- 实体映射 ----------------

internal fun MedicationEntity.toDomain() = Medication(
    id = id, name = name, genericName = genericName,
    usageDesc = usageDesc, dosage = dosage, dosageForm = dosageForm, note = note
)

internal fun MedicationBatchEntity.toDomain() = MedicationBatch(
    id = id, medicationId = medicationId, quantity = quantity, unit = unit,
    expiryDate = LocalDate.parse(expiryDate),
    purchaseDate = purchaseDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    storageLocation = storageLocation, remindDaysBefore = remindDaysBefore, note = note
)

internal fun MedicationBatch.toEntity() = MedicationBatchEntity(
    id = id, medicationId = medicationId, quantity = quantity, unit = unit,
    expiryDate = expiryDate.toString(),
    purchaseDate = purchaseDate?.toString() ?: "",
    storageLocation = storageLocation, remindDaysBefore = remindDaysBefore, note = note
)

internal fun AllergyRecordEntity.toDomain() = AllergyRecord(
    id = id, type = AllergyType.from(type), allergen = allergen, reaction = reaction,
    severity = AllergySeverity.from(severity),
    confirmedDate = confirmedDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    note = note
)

internal fun MedicationLogEntity.toDomain() = MedicationLog(
    id = id, medicationId = medicationId, batchId = batchId,
    takenAtMillis = takenAt, dose = dose, note = note
)
