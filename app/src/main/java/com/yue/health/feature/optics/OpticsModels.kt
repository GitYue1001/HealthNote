package com.yue.health.feature.optics

import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 验光与眼镜模块的领域模型 + 纯函数校验 / 格式化（可 JVM 单测）。规则见方案 §4.1。 */

data class EyeRx(
    /** 球镜（D），−20.00 ~ +20.00，0.25 步进；负值为近视，正值为远视 */
    val sph: Double,
    /** 柱镜（D），负柱镜 −10.00 ~ 0.00，0.25 步进 */
    val cyl: Double,
    /** 轴位（°），1–180；柱镜为 0 时为 null */
    val axis: Int?
)

data class RefractionExam(
    val id: Long = 0,
    val examDate: LocalDate,
    val left: EyeRx,
    val right: EyeRx,
    val pd: Double,
    val leftPd: Double? = null,
    val rightPd: Double? = null,
    val optometrist: String? = null,
    val org: String? = null,
    val note: String? = null
)

data class Glasses(
    val id: Long = 0,
    val name: String? = null,
    val purchaseDate: LocalDate? = null,
    val isCurrent: Boolean = false,
    val left: EyeRx,
    val right: EyeRx,
    val pd: Double,
    val leftPd: Double? = null,
    val rightPd: Double? = null,
    val refractiveIndex: Double? = null,
    val weightG: Double,
    val frameMaterial: String? = null,
    val frameNote: String? = null,
    /** 镜框尺寸（镜框宽□鼻梁宽-镜腿长，如 52□18-145）。 */
    val frameParams: String? = null,
    val sourceExamId: Long? = null,
    val note: String? = null
) {
    /** 卡片标题：直接显示配镜日期（如「2026年12月18日配镜」），不可修改，忽略历史自定义名称。 */
    val displayName: String get() = defaultGlassesName(purchaseDate)
}

enum class OpticsField {
    DATE,
    LEFT_SPH, LEFT_CYL, LEFT_AXIS,
    RIGHT_SPH, RIGHT_CYL, RIGHT_AXIS,
    PD, LEFT_PD, RIGHT_PD,
    ORG, OPTOMETRIST, NOTE,
    NAME, REFRACTIVE_INDEX, WEIGHT, FRAME_MATERIAL, FRAME_NOTE, FRAME_PARAMS
}

/** 表单里一只眼的原始输入文本。sph、cyl 均为绝对值文本（不带正负号）；球镜正负由 hyperopia 决定，柱镜一律按负柱镜保存。 */
data class EyeInput(
    val sph: String = "",
    val cyl: String = "",
    val axis: String = "",
    /** 远视勾选：false（默认）按近视保存为负球镜，true 按远视保存为正球镜 */
    val hyperopia: Boolean = false
)

data class ExamFormInput(
    val examDate: LocalDate,
    val left: EyeInput,
    val right: EyeInput,
    val pd: String,
    val leftPd: String = "",
    val rightPd: String = "",
    val org: String = "",
    val optometrist: String = "",
    val note: String = ""
)

data class ExamDraft(
    val examDate: LocalDate,
    val left: EyeRx,
    val right: EyeRx,
    val pd: Double,
    val leftPd: Double?,
    val rightPd: Double?,
    val optometrist: String?,
    val org: String?,
    val note: String?
)

data class ExamValidation(val draft: ExamDraft?, val errors: Map<OpticsField, String>)

data class GlassesFormInput(
    val purchaseDate: LocalDate?,
    val name: String,
    val left: EyeInput,
    val right: EyeInput,
    val pd: String,
    val leftPd: String = "",
    val rightPd: String = "",
    val refractiveIndex: String = "",
    val weightG: String,
    val frameMaterial: String = "",
    val frameNote: String = "",
    /** 镜框尺寸三个输入框（镜框宽 / 鼻梁宽 / 镜腿长），选填。 */
    val frameWidth: String = "",
    val frameBridge: String = "",
    val frameTemple: String = "",
    val note: String = "",
    val isCurrent: Boolean = false,
    val sourceExamId: Long? = null
)

data class GlassesDraft(
    val name: String,
    val purchaseDate: LocalDate?,
    val isCurrent: Boolean,
    val left: EyeRx,
    val right: EyeRx,
    val pd: Double,
    val leftPd: Double?,
    val rightPd: Double?,
    val refractiveIndex: Double?,
    val weightG: Double,
    val frameMaterial: String?,
    val frameNote: String?,
    val frameParams: String? = null,
    val sourceExamId: Long?,
    val note: String?
)

data class GlassesValidation(val draft: GlassesDraft?, val errors: Map<OpticsField, String>)

// ---- 常量 ----

const val SPH_MIN = -20.0
const val SPH_MAX = 20.0
const val CYL_ABS_MAX = 10.0
const val PD_MIN = 40.0
const val PD_MAX = 80.0
const val SINGLE_PD_MIN = 20.0
const val SINGLE_PD_MAX = 45.0
const val WEIGHT_MIN = 0.0
const val WEIGHT_MAX = 100.0
const val INDEX_MIN = 1.40
const val INDEX_MAX = 1.90
val REFRACTIVE_INDEX_PRESETS = listOf(1.50, 1.56, 1.60, 1.67, 1.74)

/** 镜框尺寸单格：只收 1~999 的正整数或留空。 */
fun acceptFrameNumber(text: String): Boolean =
    text.isEmpty() || (text.length <= 3 && text.all { it.isDigit() } && text.toIntOrNull()?.let { it in 1..999 } == true)

/** 镜框尺寸单格校验：空合法，非空须为 1~999 正整数。 */
fun frameNumberError(text: String, label: String): String? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val n = t.toIntOrNull() ?: return "$label 请填正整数"
    if (n !in 1..999) return "$label 范围 1~999"
    return null
}

/** 拼接镜框尺寸：三格全空返回 null；否则拼成「宽□鼻梁宽-镜腿长」（留空位保留分隔符）。 */
fun formatFrameParams(width: String, bridge: String, temple: String): String? {
    val w = width.trim(); val b = bridge.trim(); val t = temple.trim()
    if (w.isEmpty() && b.isEmpty() && t.isEmpty()) return null
    return "$w□$b-$t"
}

/** 拆分镜框尺寸串回填三格；空 / 非法输入返回三个空串。 */
fun splitFrameParams(raw: String?): Triple<String, String, String> {
    if (raw.isNullOrBlank()) return Triple("", "", "")
    val width = raw.substringBefore('□', missingDelimiterValue = raw)
    if (!raw.contains('□')) return Triple(width, "", "")
    val afterSquare = raw.substringAfter('□')
    val bridge = afterSquare.substringBefore('-', missingDelimiterValue = afterSquare)
    val temple = if (afterSquare.contains('-')) afterSquare.substringAfter('-') else ""
    return Triple(width, bridge, temple)
}

private const val STEP_EPS = 1e-3

data class Parsed<T>(val value: T?, val error: String?)

private fun <T> ok(value: T): Parsed<T> = Parsed(value, null)
private fun <T> fail(error: String): Parsed<T> = Parsed(null, error)

private data class EyeFields(val sph: OpticsField, val cyl: OpticsField, val axis: OpticsField)

private val LEFT_FIELDS = EyeFields(OpticsField.LEFT_SPH, OpticsField.LEFT_CYL, OpticsField.LEFT_AXIS)
private val RIGHT_FIELDS = EyeFields(OpticsField.RIGHT_SPH, OpticsField.RIGHT_CYL, OpticsField.RIGHT_AXIS)

// ---- 基础解析 ----

private fun normalizeText(text: String): String = text.trim()
    .replace('−', '-')
    .replace('－', '-')
    .replace('＋', '+')
    .replace('，', '.')
    .replace(',', '.')

private fun isStep(value: Double, step: Double): Boolean {
    val q = value / step
    return abs(q - q.roundToInt()) < STEP_EPS
}

fun round2(v: Double): Double = (v * 100).roundToInt() / 100.0
private fun round1(v: Double): Double = (v * 10).roundToInt() / 10.0

/** 球镜输入：不分正负统一按绝对值解析（0 ~ 20.00，0.25 步进），符号由「远视」勾选决定。 */
fun parseSph(text: String): Parsed<Double> {
    val t = normalizeText(text)
    if (t.isEmpty()) return fail("请填写球镜度数")
    val raw = t.toDoubleOrNull() ?: return fail("请输入数字，如 1.25")
    val v = abs(raw)
    if (!isStep(v, 0.25)) return fail("步进为 0.25")
    if (v > SPH_MAX) return fail("范围 0 ~ 20.00")
    return ok(round2(v))
}

/** 球镜带符号值：勾选远视取正，默认按近视取负；0 不区分正负。 */
fun signedSph(absValue: Double, hyperopia: Boolean): Double {
    val v = round2(abs(absValue))
    return when {
        v == 0.0 -> 0.0
        hyperopia -> v
        else -> -v
    }
}

/** 柱镜输入：不分正负统一按绝对值解析（0 ~ 10.00，0.25 步进），保存时一律取负（负柱镜）。 */
fun parseCyl(text: String): Parsed<Double> {
    val t = normalizeText(text)
    if (t.isEmpty()) return fail("请填写柱镜度数，无散光填 0")
    val raw = t.toDoubleOrNull() ?: return fail("请输入数字，如 0.50")
    val v = abs(raw)
    if (!isStep(v, 0.25)) return fail("步进为 0.25")
    if (v > CYL_ABS_MAX) return fail("范围 0 ~ 10.00")
    return ok(round2(v))
}

/** 柱镜带符号值：一律为负柱镜（0 仍为 0）。 */
fun negativeCyl(absValue: Double): Double {
    val v = round2(abs(absValue))
    return if (v == 0.0) 0.0 else -v
}

/** 轴位：柱镜为 0 时忽略输入并返回 null；否则必填 1–180 整数，0 按 180 处理。 */
fun parseAxis(text: String, cylNonZero: Boolean): Parsed<Int?> {
    if (!cylNonZero) return ok(null)
    val t = normalizeText(text)
    if (t.isEmpty()) return fail("有散光时请填写轴位")
    val i = t.toIntOrNull() ?: return fail("轴位为 1–180 的整数")
    if (i < 0 || i > 180) return fail("轴位范围 1–180")
    return ok(if (i == 0) 180 else i)
}

fun parsePd(text: String): Parsed<Double> {
    val t = normalizeText(text)
    if (t.isEmpty()) return fail("请填写双眼瞳距")
    val v = t.toDoubleOrNull() ?: return fail("请输入数字，如 62 或 62.5")
    if (!isStep(v, 0.5)) return fail("步进为 0.5")
    if (v < PD_MIN || v > PD_MAX) return fail("范围 40 ~ 80 mm")
    return ok(round1(v))
}

fun parseSinglePd(text: String, label: String): Parsed<Double?> {
    val t = normalizeText(text)
    if (t.isEmpty()) return ok(null)
    val v = t.toDoubleOrNull() ?: return fail("$label 请输入数字")
    if (v < SINGLE_PD_MIN || v > SINGLE_PD_MAX) return fail("$label 范围 20 ~ 45 mm")
    return ok(round1(v))
}

fun parseWeightG(text: String): Parsed<Double> {
    val t = normalizeText(text)
    if (t.isEmpty()) return fail("请填写整副重量")
    val v = t.toDoubleOrNull() ?: return fail("请输入数字，如 18.50")
    if (v < WEIGHT_MIN || v > WEIGHT_MAX) return fail("范围 0 ~ 100 g")
    if (!isStep(v, 0.01)) return fail("最多保留 2 位小数")
    return ok(round2(v))
}

/** 折射率可选；填了就必须在 1.40–1.90 且步进 0.01。 */
fun parseRefractiveIndex(text: String): Parsed<Double?> {
    val t = normalizeText(text)
    if (t.isEmpty()) return ok(null)
    val v = t.toDoubleOrNull() ?: return fail("请输入数字，如 1.60")
    if (v < INDEX_MIN || v > INDEX_MAX) return fail("范围 1.40 ~ 1.90")
    if (!isStep(v, 0.01)) return fail("步进为 0.01")
    return ok(round2(v))
}

// ---- 逐眼校验 ----

private data class EyeOutcome(val eye: EyeRx?, val errors: Map<OpticsField, String>)

private fun validateEye(input: EyeInput, fields: EyeFields): EyeOutcome {
    val errors = mutableMapOf<OpticsField, String>()
    val sph = parseSph(input.sph)
    if (sph.error != null) errors[fields.sph] = sph.error
    val cyl = parseCyl(input.cyl)
    if (cyl.error != null) errors[fields.cyl] = cyl.error

    val cylVal = cyl.value
    val axisNeeded = cylVal != null && cylVal != 0.0
    var axis: Parsed<Int?> = Parsed(null, null)
    if (sph.error == null && cyl.error == null) {
        axis = parseAxis(input.axis, axisNeeded)
        if (axis.error != null) errors[fields.axis] = axis.error
    }
    if (errors.isNotEmpty() || sph.value == null || cylVal == null) {
        return EyeOutcome(null, errors)
    }
    val rawAxis = if (axisNeeded) axis.value else null
    // 柱镜一律按负柱镜保存，轴位原样保留，不做正柱镜转置。
    val eye = EyeRx(
        sph = signedSph(sph.value, input.hyperopia),
        cyl = negativeCyl(cylVal),
        axis = rawAxis
    )
    return EyeOutcome(eye, emptyMap())
}

private fun cleanText(text: String, maxLength: Int): Pair<String?, String?> {
    val t = text.trim()
    return if (t.isEmpty()) null to null
    else if (t.length > maxLength) null to "最多 $maxLength 字"
    else t to null
}

// ---- 验光记录校验 ----

fun validateExamInput(input: ExamFormInput, today: LocalDate): ExamValidation {
    val errors = mutableMapOf<OpticsField, String>()

    if (input.examDate > today) errors[OpticsField.DATE] = "验光日期不能晚于今天"

    val left = validateEye(input.left, LEFT_FIELDS)
    val right = validateEye(input.right, RIGHT_FIELDS)
    errors.putAll(left.errors)
    errors.putAll(right.errors)

    val pd = parsePd(input.pd)
    if (pd.error != null) errors[OpticsField.PD] = pd.error

    val leftPd = parseSinglePd(input.leftPd, "左眼单眼瞳距")
    if (leftPd.error != null) errors[OpticsField.LEFT_PD] = leftPd.error
    val rightPd = parseSinglePd(input.rightPd, "右眼单眼瞳距")
    if (rightPd.error != null) errors[OpticsField.RIGHT_PD] = rightPd.error

    val org = cleanText(input.org, 60)
    if (org.second != null) errors[OpticsField.ORG] = "验光机构最多 60 字"
    val optometrist = cleanText(input.optometrist, 30)
    if (optometrist.second != null) errors[OpticsField.OPTOMETRIST] = "验光师最多 30 字"
    val note = cleanText(input.note, 200)
    if (note.second != null) errors[OpticsField.NOTE] = "备注最多 200 字"

    if (errors.isNotEmpty()) return ExamValidation(null, errors)

    val draft = ExamDraft(
        examDate = input.examDate,
        left = left.eye!!,
        right = right.eye!!,
        pd = pd.value!!,
        leftPd = leftPd.value,
        rightPd = rightPd.value,
        optometrist = optometrist.first,
        org = org.first,
        note = note.first
    )
    return ExamValidation(draft, emptyMap())
}

// ---- 眼镜校验 ----

fun defaultGlassesName(date: LocalDate?): String =
    date?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日配镜" } ?: "未命名眼镜"

fun glassesDisplayName(name: String?, date: LocalDate?): String =
    name?.trim()?.takeIf { it.isNotEmpty() } ?: defaultGlassesName(date)

fun validateGlassesInput(input: GlassesFormInput): GlassesValidation {
    val errors = mutableMapOf<OpticsField, String>()

    val trimmedName = input.name.trim()
    if (trimmedName.length > 40) errors[OpticsField.NAME] = "名称最多 40 字"

    val left = validateEye(input.left, LEFT_FIELDS)
    val right = validateEye(input.right, RIGHT_FIELDS)
    errors.putAll(left.errors)
    errors.putAll(right.errors)

    val pd = parsePd(input.pd)
    if (pd.error != null) errors[OpticsField.PD] = pd.error

    val leftPd = parseSinglePd(input.leftPd, "左眼单眼瞳距")
    if (leftPd.error != null) errors[OpticsField.LEFT_PD] = leftPd.error
    val rightPd = parseSinglePd(input.rightPd, "右眼单眼瞳距")
    if (rightPd.error != null) errors[OpticsField.RIGHT_PD] = rightPd.error

    val index = parseRefractiveIndex(input.refractiveIndex)
    if (index.error != null) errors[OpticsField.REFRACTIVE_INDEX] = index.error

    val weight = parseWeightG(input.weightG)
    if (weight.error != null) errors[OpticsField.WEIGHT] = weight.error

    val frameMaterial = cleanText(input.frameMaterial, 40)
    if (frameMaterial.second != null) errors[OpticsField.FRAME_MATERIAL] = "镜架材质最多 40 字"
    val frameNote = cleanText(input.frameNote, 60)
    if (frameNote.second != null) errors[OpticsField.FRAME_NOTE] = "品牌 / 型号最多 60 字"

    val frameWidthError = frameNumberError(input.frameWidth, "镜框宽")
    val frameBridgeError = frameNumberError(input.frameBridge, "鼻梁宽")
    val frameTempleError = frameNumberError(input.frameTemple, "镜腿长")
    val frameParamsError = frameWidthError ?: frameBridgeError ?: frameTempleError
    if (frameParamsError != null) errors[OpticsField.FRAME_PARAMS] = frameParamsError
    val frameParams = formatFrameParams(input.frameWidth, input.frameBridge, input.frameTemple)

    val note = cleanText(input.note, 200)
    if (note.second != null) errors[OpticsField.NOTE] = "备注最多 200 字"

    if (errors.isNotEmpty()) return GlassesValidation(null, errors)

    val draft = GlassesDraft(
        name = trimmedName.ifEmpty { defaultGlassesName(input.purchaseDate) },
        purchaseDate = input.purchaseDate,
        isCurrent = input.isCurrent,
        left = left.eye!!,
        right = right.eye!!,
        pd = pd.value!!,
        leftPd = leftPd.value,
        rightPd = rightPd.value,
        refractiveIndex = index.value,
        weightG = weight.value!!,
        frameMaterial = frameMaterial.first,
        frameNote = frameNote.first,
        frameParams = frameParams,
        sourceExamId = input.sourceExamId,
        note = note.first
    )
    return GlassesValidation(draft, emptyMap())
}

// ---- 格式化 ----

fun formatSigned(v: Double): String {
    val r = round2(v)
    return when {
        r > 0 -> "+%.2f".format(Locale.US, r)
        r < 0 -> "%.2f".format(Locale.US, r)
        else -> "0.00"
    }
}

/** 球镜输入框回填：只显示绝对值，不带正负号。 */
fun formatSphAbs(v: Double): String = "%.2f".format(Locale.US, abs(round2(v)))

/** 已有记录回填到表单输入框：球镜、柱镜都取绝对值，球镜为正时自动勾选远视。 */
fun EyeRx.toInput(): EyeInput = EyeInput(
    sph = formatSphAbs(sph),
    cyl = formatSphAbs(cyl),
    axis = axis?.toString().orEmpty(),
    hyperopia = sph > 0.0
)

fun formatIndex(v: Double): String = "%.2f".format(Locale.US, round2(v))

fun formatWeight(v: Double): String = "%.2f".format(Locale.US, round2(v))

fun formatPd(v: Double): String {
    val r = round1(v)
    return if (abs(r - r.roundToInt()) < 1e-6) r.roundToInt().toString()
    else "%.1f".format(Locale.US, r)
}

/** 列表用紧凑度数：L 端如 "-1.25 / -0.50 × 180°"；无散光时只显示球镜。 */
fun rxCompact(eye: EyeRx): String {
    val sph = formatSigned(eye.sph)
    return if (eye.cyl == 0.0 || eye.axis == null) sph
    else "$sph / ${formatSigned(eye.cyl)} × ${eye.axis}°"
}

/** 明细文案：如 "球镜 -1.25D · 柱镜 -0.50D · 轴位 180°"；无散光为 "球镜 -1.25D · 无散光"。 */
fun rxDetail(eye: EyeRx): String {
    val sph = formatSigned(eye.sph)
    return if (eye.cyl == 0.0 || eye.axis == null) "球镜 ${sph}D · 无散光"
    else "球镜 ${sph}D · 柱镜 ${formatSigned(eye.cyl)}D · 轴位 ${eye.axis}°"
}

fun examSummary(exam: RefractionExam): String =
    "瞳距 ${formatPd(exam.pd)} mm · 左 ${rxCompact(exam.left)} · 右 ${rxCompact(exam.right)}"

// ---- 步进（UI ± 按钮用，纯函数） ----

/** 球镜步进：对绝对值做 0.25 步进，返回不带符号的两位小数。 */
fun stepSph(text: String, delta: Int): String {
    val cur = abs(normalizeText(text).toDoubleOrNull() ?: 0.0)
    val quarters = (cur * 4).roundToInt() + delta
    val v = (quarters / 4.0).coerceIn(0.0, SPH_MAX)
    return "%.2f".format(Locale.US, v)
}

/** 柱镜步进：对绝对值做 0.25 步进，返回不带符号的两位小数（保存时按负柱镜处理）。 */
fun stepCyl(text: String, delta: Int): String {
    val cur = abs(normalizeText(text).toDoubleOrNull() ?: 0.0)
    val quarters = (cur * 4).roundToInt() + delta
    val v = (quarters / 4.0).coerceIn(0.0, CYL_ABS_MAX)
    return "%.2f".format(Locale.US, v)
}

fun stepAxis(text: String, delta: Int): String {
    val cur = text.trim().toIntOrNull()?.coerceIn(1, 180) ?: 90
    val next = (cur + delta * 5).coerceIn(1, 180)
    return next.toString()
}

fun stepPd(text: String, delta: Int): String {
    val cur = normalizeText(text).toDoubleOrNull() ?: 62.0
    val halves = (cur * 2).roundToInt() + delta
    val v = (halves / 2.0).coerceIn(PD_MIN, PD_MAX)
    return formatPd(v)
}

// ---- 输入过滤（输入法逐字输入时限制字符） ----

private val SPH_ABS_TEXT = Regex("^\\d{0,2}(\\.\\d{0,2})?$")
private val DIGITS_3 = Regex("^\\d{0,3}$")
private val DECIMAL_1_INT2 = Regex("^\\d{0,2}(\\.\\d{0,1})?$")
private val WEIGHT_TEXT = Regex("^\\d{0,3}(\\.\\d{0,2})?$")
private val INDEX_TEXT = Regex("^\\d{0,1}(\\.\\d{0,2})?$")

/** 球镜绝对值输入过滤：只允许数字和小数点，不接受正负号。 */
fun acceptSphText(text: String): Boolean = text.length <= 5 && SPH_ABS_TEXT.matches(text)
/** 柱镜绝对值输入过滤：只允许数字和小数点，不接受正负号。 */
fun acceptCylText(text: String): Boolean = text.length <= 5 && SPH_ABS_TEXT.matches(text)
fun acceptAxisText(text: String): Boolean = text.length <= 3 && DIGITS_3.matches(text)
fun acceptPdText(text: String): Boolean = text.length <= 4 && DECIMAL_1_INT2.matches(text)
fun acceptWeightText(text: String): Boolean = text.length <= 6 && WEIGHT_TEXT.matches(text)
fun acceptIndexText(text: String): Boolean = text.length <= 4 && INDEX_TEXT.matches(text)
