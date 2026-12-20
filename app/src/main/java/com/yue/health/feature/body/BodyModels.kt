package com.yue.health.feature.body

import com.yue.health.core.db.BodyFieldEntity
import com.yue.health.core.db.BodyPreset
import com.yue.health.core.db.BodyValueEntity
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/** 身体指标字段定义（7 项预设 + 用户自定义字段），对应 `body_field` 表。 */
data class BodyField(
    val id: Long,
    val preset: BodyPreset?,
    val name: String,
    val unit: String,
    val min: Double?,
    val max: Double?,
    val decimals: Int,
    val isPreset: Boolean,
    val sortOrder: Int
) {
    /** 输入框范围提示，如「80–250 cm」；自定义字段无范围时返回 null。 */
    fun rangeText(): String? {
        val lo = min ?: return null
        val hi = max ?: return null
        return "${formatBound(lo)}–${formatBound(hi)} $unit"
    }

    private fun formatBound(v: Double): String =
        if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

    fun format(value: Double): String = String.format(Locale.US, "%.${decimals}f", value)
}

/** 某字段某天的一条独立数值，对应 `body_value` 表。 */
data class BodyValue(
    val id: Long,
    val fieldId: Long,
    val date: LocalDate,
    val value: Double,
    val note: String? = null
)

fun BodyFieldEntity.toDomain(): BodyField = BodyField(
    id = id,
    preset = presetKey?.let { key -> BodyPreset.entries.firstOrNull { it.presetKey == key } },
    name = name,
    unit = unit,
    min = minValue,
    max = maxValue,
    decimals = decimals,
    isPreset = isPreset,
    sortOrder = sortOrder
)

fun BodyValueEntity.toDomain(): BodyValue = BodyValue(
    id = id,
    fieldId = fieldId,
    date = LocalDate.parse(date),
    value = value,
    note = note
)

// ---------------- 查询与统计 ----------------

fun fieldById(fields: List<BodyField>, id: Long): BodyField? = fields.firstOrNull { it.id == id }

fun fieldByPreset(fields: List<BodyField>, preset: BodyPreset): BodyField? =
    fields.firstOrNull { it.preset == preset }

/** 某字段的全部数值，按日期倒序（同日按 id 倒序）。 */
fun valuesOfField(values: List<BodyValue>, fieldId: Long): List<BodyValue> =
    values
        .filter { it.fieldId == fieldId }
        .sortedWith(compareByDescending<BodyValue> { it.date }.thenByDescending { it.id })

/** 最近两次数值：first = 最新，second = 上一次（用于「较上次变化」）；无记录为 null。 */
fun lastTwoFieldValues(values: List<BodyValue>, fieldId: Long): Pair<Double?, Double?> {
    val list = valuesOfField(values, fieldId)
    return (list.getOrNull(0)?.value) to (list.getOrNull(1)?.value)
}

fun latestFieldValue(values: List<BodyValue>, fieldId: Long): Double? =
    lastTwoFieldValues(values, fieldId).first

/** 各字段最新一次的值。 */
fun latestValuesByField(fields: List<BodyField>, values: List<BodyValue>): Map<Long, Double?> {
    val latestByField = mutableMapOf<Long, BodyValue>()
    for (v in values) {
        val cur = latestByField[v.fieldId]
        if (cur == null || v.date > cur.date || (v.date == cur.date && v.id > cur.id)) {
            latestByField[v.fieldId] = v
        }
    }
    return fields.associate { it.id to latestByField[it.id]?.value }
}

/** BMI = 体重(kg) ÷ (身高(m))²，取预设「身高」「体重」字段各自最新值；缺字段或数值返回 null。 */
fun bodyBmi(fields: List<BodyField>, values: List<BodyValue>): Double? {
    val heightField = fieldByPreset(fields, BodyPreset.HEIGHT) ?: return null
    val weightField = fieldByPreset(fields, BodyPreset.WEIGHT) ?: return null
    val height = latestFieldValue(values, heightField.id) ?: return null
    val weight = latestFieldValue(values, weightField.id) ?: return null
    val m = height / 100.0
    if (m <= 0.0) return null
    return weight / (m * m)
}

/** 腰臀比 = 腰围 ÷ 臀围，取预设「腰围」「臀围」字段各自最新值；缺字段或数值返回 null。 */
fun bodyWhr(fields: List<BodyField>, values: List<BodyValue>): Double? {
    val waistField = fieldByPreset(fields, BodyPreset.WAIST) ?: return null
    val hipField = fieldByPreset(fields, BodyPreset.HIP) ?: return null
    val waist = latestFieldValue(values, waistField.id) ?: return null
    val hip = latestFieldValue(values, hipField.id) ?: return null
    if (hip <= 0.0) return null
    return waist / hip
}

fun formatBmi(bmi: Double): String = String.format(Locale.US, "%.1f", bmi)

/** 中国成人 BMI 正常范围（WS/T 428-2013），界面显示用。 */
const val BMI_NORMAL_RANGE = "18.5–23.9"

/** BMI 状态（中国成人标准，按显示到 1 位小数后的值判定）。 */
enum class BmiLevel(val label: String) {
    LOW("偏低"),
    NORMAL("正常"),
    HIGH("偏高")
}

/**
 * 按中国成人标准判定 BMI 状态：与界面显示保持一致，先四舍五入到 1 位小数再比较——
 * < 18.5 偏低、18.5–23.9 正常、≥ 24.0 偏高。
 */
fun bmiLevel(bmi: Double): BmiLevel {
    val shown = roundTo(bmi, 1)
    return when {
        shown < 18.5 -> BmiLevel.LOW
        shown < 24.0 -> BmiLevel.NORMAL
        else -> BmiLevel.HIGH
    }
}

fun formatWhr(whr: Double): String = String.format(Locale.US, "%.2f", whr)

/** 较上次变化文案：持平 / ▲ 0.5 / ▼ 0.5（符号颜色用中性色，不区分红绿）。 */
fun formatDelta(field: BodyField, latest: Double, previous: Double?): String? {
    if (previous == null) return null
    val diff = latest - previous
    val threshold = 0.5 / 10.0.pow(field.decimals) // 半个最小显示单位以内视为持平
    if (abs(diff) < threshold) return "持平"
    val arrow = if (diff > 0) "▲" else "▼"
    return "$arrow ${String.format(Locale.US, "%.${field.decimals}f", abs(diff))}"
}

// ---------------- 趋势 ----------------

enum class TrendRange(val label: String, val days: Int?) {
    D30("30 天", 30),
    D90("90 天", 90),
    Y1("1 年", 365),
    ALL("全部", null)
}

data class TrendPoint(val date: LocalDate, val value: Double)

/** 某字段的趋势点：按日期升序（同日按 id 升序）。 */
fun trendPoints(
    values: List<BodyValue>,
    fieldId: Long,
    today: LocalDate,
    range: TrendRange
): List<TrendPoint> {
    val cutoff = range.days?.let { today.minusDays((it - 1).toLong()) }
    return values
        .filter { it.fieldId == fieldId && (cutoff == null || it.date >= cutoff) }
        .sortedWith(compareBy<BodyValue> { it.date }.thenBy { it.id })
        .map { TrendPoint(it.date, it.value) }
}

/** 该字段在范围内有值的数值行（日期倒序，用于历史列表）。 */
fun trendValues(
    values: List<BodyValue>,
    fieldId: Long,
    today: LocalDate,
    range: TrendRange
): List<BodyValue> {
    val cutoff = range.days?.let { today.minusDays((it - 1).toLong()) }
    return values
        .filter { it.fieldId == fieldId && (cutoff == null || it.date >= cutoff) }
        .sortedWith(compareByDescending<BodyValue> { it.date }.thenByDescending { it.id })
}

// ---------------- 输入校验 ----------------

/** 保留 [decimals] 位小数（四舍五入）。 */
fun roundTo(value: Double, decimals: Int): Double {
    val factor = 10.0.pow(decimals)
    return (value * factor).roundToLong() / factor
}

/**
 * 解析并校验单个字段输入框：空串表示未填写（null, null）；
 * 非法数字、超出字段范围返回对应错误文案（显示在该字段下方）。
 */
fun parseFieldInput(field: BodyField, raw: String): Pair<Double?, String?> {
    val text = raw.trim()
    if (text.isEmpty()) return null to null
    val v = text.toDoubleOrNull()
    if (v == null || v.isNaN() || v.isInfinite()) return null to "请输入数字"
    val lo = field.min
    val hi = field.max
    if ((lo != null && v < lo) || (hi != null && v > hi)) {
        return null to "范围 ${field.rangeText() ?: ""}".trim()
    }
    if (v < 0.0) return null to "请输入不小于 0 的数值"
    if (v > 100_000.0) return null to "数值过大"
    return roundTo(v, field.decimals) to null
}

// ---------------- 自定义字段 ----------------

const val CUSTOM_FIELD_MAX_NAME = 10
const val CUSTOM_FIELD_MAX_UNIT = 6

/** 新增自定义字段的校验；返回错误文案，null 表示通过。 */
fun validateNewField(
    name: String,
    unit: String,
    decimals: Int,
    existingFields: List<BodyField>
): String? {
    val n = name.trim()
    val u = unit.trim()
    if (n.isEmpty()) return "请输入字段名称"
    if (n.length > CUSTOM_FIELD_MAX_NAME) return "名称最多 $CUSTOM_FIELD_MAX_NAME 个字"
    if (u.isEmpty()) return "请输入单位"
    if (u.length > CUSTOM_FIELD_MAX_UNIT) return "单位最多 $CUSTOM_FIELD_MAX_UNIT 个字符"
    if (decimals !in 0..2) return "小数位只能是 0–2 位"
    if (existingFields.any { it.name.trim().equals(n, ignoreCase = true) }) return "已有同名字段「$n」"
    return null
}

// ---------------- 记录弹层（单指标 / 全部指标） ----------------

/** 记录弹层展示的字段：onlyFieldId 非空时只保留该指标（身体界面点指标卡进入），为空时展示全部（右上角「＋ 记录」）。 */
fun bodySheetFields(fields: List<BodyField>, onlyFieldId: Long?): List<BodyField> =
    if (onlyFieldId == null) fields else fields.filter { it.id == onlyFieldId }

/** 弹层某日期的预填文本（只包含当前可见字段；单项模式不带出其它指标）。 */
fun bodySheetPrefill(
    fields: List<BodyField>,
    values: List<BodyValue>,
    date: LocalDate,
    onlyFieldId: Long? = null
): Map<Long, String> {
    val active = bodySheetFields(fields, onlyFieldId)
    val byField = values.filter { it.date == date }.associateBy { it.fieldId }
    return active.associate { f -> f.id to (byField[f.id]?.let { f.format(it.value) } ?: "") }
}

/** 弹层某日期的备注：单项模式只取该指标当天的备注，全部模式取当天任一非空备注。 */
fun bodySheetNote(
    fields: List<BodyField>,
    values: List<BodyValue>,
    date: LocalDate,
    onlyFieldId: Long? = null
): String {
    val activeIds = bodySheetFields(fields, onlyFieldId).map { it.id }.toSet()
    return values.firstOrNull { it.date == date && it.fieldId in activeIds && !it.note.isNullOrBlank() }?.note.orEmpty()
}

/** 弹层该日期是否已有当前可见字段的记录。 */
fun bodySheetHasExisting(
    fields: List<BodyField>,
    values: List<BodyValue>,
    date: LocalDate,
    onlyFieldId: Long? = null
): Boolean {
    val activeIds = bodySheetFields(fields, onlyFieldId).map { it.id }.toSet()
    return values.any { it.date == date && it.fieldId in activeIds }
}

/** 保存时所有可见字段都未填写的提示。 */
fun bodySheetBlankError(fields: List<BodyField>, onlyFieldId: Long?): String {
    val active = bodySheetFields(fields, onlyFieldId)
    return if (onlyFieldId != null && active.size == 1) {
        "请填写${active.first().name}；如需删除请到趋势页删除"
    } else {
        "至少填写一项数值；如需删除请到趋势页删除对应字段"
    }
}
