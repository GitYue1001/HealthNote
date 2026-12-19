package com.yue.health.feature.lab

import java.time.LocalDate

/**
 * 体检模块领域模型与纯函数（解析 / 归一 / 换算 / 比较）。
 * 全部为 JVM 纯函数，单测覆盖见 LabModelsTest。
 *
 * 明确不支持所有医院的报告格式：解析失败不阻塞，降级为「手动添加指标」；
 * 所有提取结果进入 PENDING 待确认状态。
 */

// ---------------- 领域模型 ----------------

data class LabReport(
    val id: Long,
    val fileName: String,
    val fileHash: String,
    val importAt: Long,
    val reportDate: LocalDate,
    val orgName: String,
    val note: String,
    val pageCount: Int,
    /** PENDING / TEXT_OK / SCANNED / PARSE_FAILED */
    val parseStatus: String
)

/**
 * 体检报告归档排序：按体检日期由早到晚；同日按 id（导入顺序），结果稳定。
 */
fun sortReportsForArchive(reports: List<LabReport>): List<LabReport> =
    reports.sortedWith(compareBy<LabReport> { it.reportDate }.thenBy { it.id })

data class LabIndicator(
    val id: Long,
    val reportId: Long,
    val standardKey: String?,
    val rawName: String,
    val value: Double,
    val unit: String,
    val refLow: Double?,
    val refHigh: Double?,
    val refText: String?,
    /** 报告自带异常标记（↑/↓/H/L）：true=异常，false=正常，null=未标。 */
    val abnormalFlag: Boolean?,
    val abnormalInferred: Boolean,
    val category: String,
    /** PENDING / CONFIRMED */
    val status: String,
    val sourcePage: Int?,
    val rawSnippet: String?,
    val confidence: Float?,
    /** 定性结果（阴性/阳性等）；非空时展示此文本而非数值。 */
    val textValue: String? = null
)

/** 指标词典条目。 */
data class LabDictEntry(
    val code: String,
    val standardName: String,
    val aliases: List<String>,
    val defaultUnit: String,
    val category: String
)

/** 单位换算规则：to = from × factor；[scope] 非空时仅对该标准指标 code 生效。 */
data class UnitRule(
    val fromUnit: String,
    val toUnit: String,
    val factor: Double,
    val scope: String = ""
)

/** 行级解析候选（尚未归一）。 */
data class LabCandidate(
    val rawName: String,
    val value: Double,
    val unit: String,
    val refLow: Double?,
    val refHigh: Double?,
    val refText: String?,
    val abnormalFlag: Boolean?,
    val sourcePage: Int,
    val rawSnippet: String,
    val textValue: String? = null
)

/** 比较矩阵单元格。 */
data class CompareCell(
    val indicatorId: Long,
    val reportId: Long,
    /** 已换算到行标准单位（无法换算时保留原值并在 note 说明）。 */
    val value: Double,
    val unit: String,
    /** 是否发生了单位换算（展示换算说明用）。 */
    val converted: Boolean,
    /** 定性结果（阴性/阳性等）；非空时矩阵展示此文本而非数值。 */
    val textValue: String? = null,
    val abnormal: Boolean?,
    val abnormalInferred: Boolean,
    val refText: String?
)

data class CompareRow(
    /** standardKey；未归一时为 null。 */
    val key: String?,
    val label: String,
    val category: String,
    val canonicalUnit: String?,
    /** reportId → cell；缺失即「未检测」。 */
    val cells: Map<Long, CompareCell>
)

data class CompareMatrix(
    val columns: List<LabReport>,
    val rows: List<CompareRow>
)

// ---------------- 文本型 / 扫描型判定 ----------------

/** 判定为文本型 PDF 的最少字符数（有意义字符 = CJK + 字母 + 数字）。 */
const val TEXT_MIN_TOTAL_CHARS = 100
/** 每页平均最少有意义字符数。 */
const val TEXT_MIN_AVG_PER_PAGE = 20

fun meaningfulCharCount(text: String): Int = text.count {
    it.code in 0x4E00..0x9FFF || it.code in 0x3400..0x4DBF || it.isLetterOrDigit()
}

/** 页文本列表是否足够判定为「文本型 PDF」（字符过少的扫描件走手动录入）。 */
fun looksTextual(pageTexts: List<String>): Boolean {
    if (pageTexts.isEmpty()) return false
    val counts = pageTexts.map { meaningfulCharCount(it) }
    val total = counts.sum()
    return total >= TEXT_MIN_TOTAL_CHARS && total / pageTexts.size >= TEXT_MIN_AVG_PER_PAGE
}

// ---------------- 参考范围解析 ----------------

/**
 * 从参考范围片段解析上下限，如「3.9-6.1」「3.9~6.1」「≤6.1」「＞1.8」。
 * 返回 (low, high)，解析不出为 null。
 */
fun parseRefText(text: String): Pair<Double?, Double?> {
    val t = text.trim().replace("～", "~").replace("—", "-").replace("－", "-")
        .replace("＜", "<").replace("＞", ">").replace("≤", "<").replace("≥", ">")
        // 体检报告常见双横线「0--10」「0.92--29.16」（参考范围无负数，归一安全）
        .replace(Regex("""-{2,}"""), "-")
    val rangeRe = Regex("""(\d+(?:\.\d+)?)\s*[-~]\s*(\d+(?:\.\d+)?)""")
    rangeRe.find(t)?.let { m ->
        val low = m.groupValues[1].toDouble()
        val high = m.groupValues[2].toDouble()
        return if (low <= high) low to high else high to low
    }
    val highOnlyRe = Regex("""<\s*(\d+(?:\.\d+)?)""")
    highOnlyRe.find(t)?.let { return null to it.groupValues[1].toDouble() }
    val lowOnlyRe = Regex(""">\s*(\d+(?:\.\d+)?)""")
    lowOnlyRe.find(t)?.let { return it.groupValues[1].toDouble() to null }
    return null to null
}

// ---------------- 行级解析 ----------------

private val LEADING_INDEX_RE = Regex("""^\s*(?:\d{1,3}\s*[.、．)]\s*|[①②③④⑤⑥⑦⑧⑨⑩]\s*|[|｜│]\s*)""")
/** 结果值：后面必须是空白 / 行尾 / 中文标点——名称内嵌数字（CA19-9、G-17）后跟的「-」「）」不算。 */
private val NUMBER_TOKEN_RE = Regex("""(?<![0-9a-zA-Z.])(\d{1,4}(?:\.\d{1,3})?)(?=$|\s|[，。；、])""")

/** 从报告全文提取报告日期（检查日期/报告日期/体检日期/检验日期 + yyyy-MM-dd 等）。 */
private val REPORT_DATE_RE =
    Regex("""(?:检查日期|报告日期|体检日期|检验日期)[:：\s]*(\d{4})[-./年]\s*(\d{1,2})[-./月]\s*(\d{1,2})""")

/** 识别不到时返回 null，由用户手动填写。 */
fun extractReportDate(pageTexts: List<String>): LocalDate? {
    for (t in pageTexts) {
        val m = REPORT_DATE_RE.find(t) ?: continue
        val d = runCatching {
            LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }.getOrNull()
        if (d != null) return d
    }
    return null
}

// ---------------- 区段过滤 ----------------

/**
 * 体格检查 / 影像 / 结论类区段：其下的「项目名称 检查结果」两列表不是化验指标
 * （身高体重血压、内科定性描述、心电图参数、彩超文字、终检结论长文本等），
 * 全部不解析。skip 状态跨页持续，直到遇到「检验项目：」开头的化验区段。
 */
private val SECTION_SKIP_RE = Regex(
    """^\s*(?:一般检查|内科|外科|眼科|耳鼻喉(?:科)?|口腔(?:科)?|皮肤科|妇科|产科|儿科|呼气试验|彩超室|超声室|放射科|CT室|磁共振(?:室)?|MRI室|心电图(?:室)?|影像报告|终检结论|终检医生|报告解读|常规检查|总检结论)\s*[:：]?\s*(?:历史检查结果)?\s*$"""
)
/** 化验区段开始行（同时也是区段边界），本身不做解析。 */
private val LAB_SECTION_RE = Regex("""^\s*检验项目[:：]""")

/** 页眉页脚与基本信息行（不是指标行）。 */
private val PAGE_FOOTER_RE = Regex(
    """第\s*\d+\s*页|共\s*\d+\s*页|报告单|样本号|条\s*码|科室[:：]|检\s*验\s*者|审核\s*者|检查者|检验项目[:：]|检验时间|检查日期|报告日期|打印日期|体检编号|姓\s*名[:：]|性\s*别[:：]|年\s*龄[:：]|身\s*份\s*证|工作单位|部\s*门[:：]|工\s*号[:：]|职\s*业[:：]|影像附件|诊断医师|检查医师|审核医师|终检医师|初审医师|电话[:：]"""
)
private val UNIT_TOKEN_RE = Regex(
    """^(?:[a-zA-Zμµ%][a-zA-Zμµ%^*/·×]{0,15}|10\^?[0-9]{0,2}[a-zA-Zμµ%^*/]{0,6})(?:/[a-zA-Z0-9μµ%^*]{1,10})?$"""
)
private val CJK_FLAG_UP = Regex("""偏高|升高""")
private val CJK_FLAG_DOWN = Regex("""偏低|降低""")

/**
 * 定性结果 token：尿常规等项目结果列为「阴性/阳性/±」而非数字。
 * 结果格形如「阴性」「阳性（+）」「+-」「-」「±」，后面是参考值/历史结果列，
 * 必须在数值匹配前识别，否则会误取历史列的数字（如「维生素C 阴性 阴性 0 mmol/L」）。
 */
private val QUALITATIVE_VALUE_RE = Regex(
    """^(阴性|阳性|未检出|检出|正常|异常|未见异常|neg(ative)?|pos(itive)?|[-+±]{1,3}|(?:阴性|阳性)(?:[-+]|[（(][-+]?[）)]))$""",
    RegexOption.IGNORE_CASE
)

/**
 * 异常标记检测：只看「非参考范围、非单位」的剩余 token（单位 KU/L 里的 L 不是降低）；
 * 符号 token 精确匹配 H/L/↑/↓ 等；中文关键词（偏高/升高）查剩余 token 与名称。
 */
private fun flagOf(restTokens: List<String>, skipIdxList: Set<Int>, name: String): Boolean? {
    val rest = restTokens.filterIndexed { i, _ -> i !in skipIdxList }
    for (t in rest) {
        val core = t.trim('*', '↑', '↓', '▲', '▼', '(', ')', '（', '）')
        when {
            t.contains('↑') || t.contains('▲') || core == "H" || core == "HH" -> return true
            t.contains('↓') || t.contains('▼') || core == "L" || core == "LL" -> return false
        }
    }
    val text = rest.joinToString(" ")
    return when {
        CJK_FLAG_UP.containsMatchIn(text) || CJK_FLAG_UP.containsMatchIn(name) -> true
        CJK_FLAG_DOWN.containsMatchIn(text) || CJK_FLAG_DOWN.containsMatchIn(name) -> false
        else -> null
    }
}

/**
 * 解析一行形如「谷丙转氨酶 ALT 45 U/L 9-50 ↑」的文本。
 * 解析失败（无数值 / 名称为空 / 页眉页脚）返回 null，不阻塞导入。
 */
fun parseLabLine(rawLine: String, page: Int): LabCandidate? {
    var line = rawLine.replace("\t", " ").trim()
    if (line.length < 4) return null
    if (PAGE_FOOTER_RE.containsMatchIn(line)) return null
    line = line.replace(LEADING_INDEX_RE, "")
    if (line.isEmpty()) return null

    // 定性结果行：结果列是「阴性/阳性/±」等文本，取第一个定性 token 作 textValue，
    // 其余列（参考值/历史结果）不参与数值解析，避免把历史列的 0 当成结果。
    val firstTokenEnd = line.indexOf(' ').let { if (it < 0) line.length else it }
    if (firstTokenEnd < line.length) {
        val resultToken = line.substring(firstTokenEnd).trim().split(Regex("""\s+""")).firstOrNull()
        if (resultToken != null && QUALITATIVE_VALUE_RE.matches(resultToken)) {
            val name = line.substring(0, firstTokenEnd)
                .replace(Regex("""^[\s:：,，。;；|｜]+|[\s:：,，。;；|｜]+$"""), "")
            // 名称与结果被 PDF 拆成两行时，结果行的首 token 就是定性词，跳过（无指标名可用）
            if (name.length >= 2 && !QUALITATIVE_VALUE_RE.matches(name)) {
                val rest = line.substring(firstTokenEnd + 1 + resultToken.length).trim()
                val refText = rest.split(Regex("""\s+""")).firstOrNull()?.takeIf { it.isNotBlank() }
                return LabCandidate(
                    rawName = name, value = 0.0, unit = "",
                    refLow = null, refHigh = null,
                    refText = refText,
                    abnormalFlag = if (resultToken in listOf("阳性", "阳性（+）", "阳性(+)", "检出", "+", "+-")) true else null,
                    sourcePage = page, rawSnippet = line.take(120),
                    textValue = resultToken
                )
            }
        }
    }

    val valueMatch = NUMBER_TOKEN_RE.find(line) ?: return null
    // 「<6.1」「≥3.9」这类只有阈值没有结果值的行，跳过（穿透空格回看范围符号）
    var j = valueMatch.range.first - 1
    while (j >= 0 && line[j] == ' ') j--
    if (j >= 0 && line[j] in "<>＜＞≤≥") return null
    // 结果列为「-」（阴性/未检出）而行内先出现参考值数字：跳过整行
    // （如「镜检白细胞 - 0-5 Cell/HP」）；名称内的「-」（G-17、宽度-SD）两侧无空白不受影响
    if (line.substring(0, valueMatch.range.first).contains(Regex("""(^|\s)-(\s|$)"""))) return null
    val value = valueMatch.groupValues[1].toDoubleOrNull() ?: return null

    val name = line.substring(0, valueMatch.range.first)
        .replace(Regex("""[\s:：,，。;；|｜｜-]+$"""), "")
        .replace(Regex("""^[\s:：,，。;；|｜]+"""), "")
    if (name.length < 2 || !name.any { it.isLetterOrDigit() || it.code in 0x4E00..0x9FFF }) return null

    val rest = line.substring(valueMatch.range.last + 1)
    val restTokens = rest.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    // token 内把连续横线归一（「0.92--29.16」→「0.92-29.16」），便于范围与单位识别
    val tokens = restTokens.map { it.replace(Regex("""-{2,}"""), "-") }

    // 参考范围：第一个含范围/阈值标记的 token（本报告这类格式单位常在范围之后）
    val rangeHintRe = Regex("""\d+(\.\d+)?\s*[-~]\s*\d|[<>＜＞≤≥]""")
    val refIdx = tokens.indexOfFirst { rangeHintRe.containsMatchIn(it) }
    val refText = if (refIdx >= 0) restTokens[refIdx] else null
    val (low, high) = refText?.let { parseRefText(it) } ?: (null to null)

    // 单位：除参考范围 token 外第一个类单位 token（剥前导 *，如「*10^9/L」）
    var unit = ""
    var unitIdx = -1
    for ((i, tok) in tokens.withIndex()) {
        if (i == refIdx) continue
        val t = tok.trimStart('*').trimEnd(',', '.', '，', '。', ';', '；', '，')
        if (UNIT_TOKEN_RE.matches(t) && !t.contains(Regex("""\d[~-]\d"""))) {
            unit = t
            unitIdx = i
            break
        }
    }

    val abnormalFlag = flagOf(
        restTokens,
        skipIdxList = buildSet {
            if (refIdx >= 0) add(refIdx)
            if (unitIdx >= 0) add(unitIdx)
        },
        name = name
    )

    return LabCandidate(
        rawName = name,
        value = value,
        unit = unit,
        refLow = low,
        refHigh = high,
        refText = refText,
        abnormalFlag = abnormalFlag,
        sourcePage = page,
        rawSnippet = line.take(120)
    )
}

/** 解析整页文本（按行拆分，无跨页区段状态；单页自测用）。 */
fun parseLabPage(pageText: String, page: Int): List<LabCandidate> =
    parseLabPages(listOf(PdfTextExtractor.PageText(page, pageText)))

/**
 * 解析多页文本：体格检查/影像/结论类区段（[SECTION_SKIP_RE]）整段跳过，
 * skip 状态跨页持续，直到「检验项目：」化验区段恢复。
 */
fun parseLabPages(pages: List<PdfTextExtractor.PageText>): List<LabCandidate> {
    val out = mutableListOf<LabCandidate>()
    var skipping = false
    for (pt in pages) {
        for (line in pt.text.lines()) {
            val t = line.trim()
            when {
                LAB_SECTION_RE.containsMatchIn(t) -> { skipping = false; continue }
                SECTION_SKIP_RE.containsMatchIn(t) -> { skipping = true; continue }
            }
            if (skipping) continue
            parseLabLine(t, pt.page)?.let { out.add(it) }
        }
    }
    return out
}

// ---------------- 指标归一 ----------------

/** 归一化键：去空白与全半角标点差异（含连字符，CA19-9→CA199）、罗马数字转 ASCII（胃蛋白酶原Ⅰ→I、Ⅱ→II）、转小写。 */
fun indicatorNameKey(name: String): String = name
    .replace(Regex("""[\s（）()\[\]【】：:、,，.。;；|｜/\\\-]+"""), "")
    .replace("Ⅰ", "I").replace("Ⅱ", "II").replace("Ⅲ", "III")
    .replace("Ⅳ", "IV").replace("Ⅴ", "V")
    .replace('ｉ', 'i')
    .lowercase()

/**
 * 词典归一：先精确匹配（标准名 / 别名），再包含匹配（取最长键，如
 * 「谷丙转氨酶(ALT)」命中「谷丙转氨酶」；短于 3 个字符的键不参与包含匹配，
 * 避免「AI」「T3」等短别名在长名称里误命中——T3 靠其标准名「三碘甲状腺原氨酸」命中）。
 */
fun normalizeIndicator(rawName: String, dict: List<LabDictEntry>): LabDictEntry? {
    val key = indicatorNameKey(rawName)
    if (key.isEmpty()) return null
    dict.forEach { entry ->
        val names = listOf(entry.standardName) + entry.aliases
        if (names.any { indicatorNameKey(it) == key }) return entry
    }
    var best: LabDictEntry? = null
    var bestLen = 0
    dict.forEach { entry ->
        val names = listOf(entry.standardName) + entry.aliases
        names.forEach { n ->
            val nk = indicatorNameKey(n)
            if (nk.length >= 3 && nk.length > bestLen &&
                (key.contains(nk) || nk.contains(key))
            ) {
                best = entry
                bestLen = nk.length
            }
        }
    }
    return best
}

/** 单位规范化：小写比较用；展示统一常见写法（mmol/l → mmol/L）。 */
fun canonicalUnit(unit: String): String = when (unit.trim().lowercase()) {
    "" -> ""
    "mmol/l" -> "mmol/L"
    "mol/l" -> "mmol/L"
    "umol/l", "μmol/l", "μmol/l" -> "μmol/L"
    "mg/dl" -> "mg/dL"
    "g/l" -> "g/L"
    "g/dl" -> "g/dL"
    "u/l" -> "U/L"
    "u/ml" -> "U/mL"
    "ku/l" -> "KU/L"
    "iu/l" -> "IU/L"
    "iu/ml" -> "IU/mL"
    "miu/l" -> "mIU/L"
    "uiu/ml" -> "mIU/L"
    "μiu/ml" -> "mIU/L"
    "µiu/ml" -> "mIU/L"
    "ng/ml" -> "ng/mL"
    "pg/ml" -> "pg/mL"
    "fl" -> "fL"
    "10^9/l", "10*9/l", "10e9/l" -> "10^9/L"
    "10^12/l", "10*12/l" -> "10^12/L"
    else -> unit.trim()
}

/**
 * 参考范围展示格式：结构化值优先（单边范围显示 ≤ / ≥），无结构化值才退回原文片段。
 * 返回 null 表示完全无参考范围信息。
 */
fun formatRefRange(low: Double?, high: Double?, refText: String?): String? = when {
    low != null && high != null -> "${formatLabValue(low)} – ${formatLabValue(high)}"
    high != null -> "≤ ${formatLabValue(high)}"
    low != null -> "≥ ${formatLabValue(low)}"
    !refText.isNullOrBlank() -> refText
    else -> null
}

// ---------------- 单位换算 ----------------

/** 把 [value] 从 [from] 换算到 [to]；优先取 [code] 专属规则，再取通用规则。返回 null 表示无规则。 */
fun convertUnit(
    value: Double,
    from: String,
    to: String,
    rules: List<UnitRule>,
    code: String? = null
): Double? {
    val f = canonicalUnit(from).lowercase()
    val t = canonicalUnit(to).lowercase()
    if (f.isEmpty() || t.isEmpty() || f == t) return if (f == t) value else null

    fun matches(rule: UnitRule, a: String, b: String) =
        canonicalUnit(rule.fromUnit).lowercase() == a && canonicalUnit(rule.toUnit).lowercase() == b

    val scoped = rules.firstOrNull {
        it.scope.isNotEmpty() && code != null && it.scope == code &&
            (matches(it, f, t) || matches(it, t, f))
    }
    val generic = rules.firstOrNull { it.scope.isEmpty() && (matches(it, f, t) || matches(it, t, f)) }
    val rule = scoped ?: generic ?: return null
    if (rule.factor == 0.0) return null
    return if (matches(rule, f, t)) value * rule.factor else value / rule.factor
}

// ---------------- 异常推断 ----------------

/** 无参考范围返回 null；报告自带标记优先于本函数，推断结果须标注「按参考范围推断」。 */
fun inferAbnormal(value: Double, refLow: Double?, refHigh: Double?): Boolean? = when {
    refLow == null && refHigh == null -> null
    refLow != null && value < refLow -> true
    refHigh != null && value > refHigh -> true
    else -> false
}

// ---------------- 数值格式化 ----------------

/** 指标值展示：最多 3 位小数，去掉多余的 0。 */
fun formatLabValue(v: Double): String {
    var s = if (v == v.toLong().toDouble()) v.toLong().toString() else {
        var t = "%.3f".format(v)
        t = t.trimEnd('0').trimEnd('.')
        t
    }
    if (s == "-0") s = "0"
    return s
}

// ---------------- 比较矩阵 ----------------

/**
 * 按标准指标（未归一按原始名）对齐多份报告；单位统一到行的标准单位
 * （词典默认单位，无词典时取第一个单元格的单位），显示「未检测」而不是 0。
 */
fun buildCompareMatrix(
    reports: List<LabReport>,
    indicators: List<LabIndicator>,
    dict: List<LabDictEntry>,
    rules: List<UnitRule>
): CompareMatrix {
    val columns = reports.sortedBy { it.reportDate }
    val byKey = indicators.groupBy { it.standardKey ?: "raw:${indicatorNameKey(it.rawName)}" }

    val rows = byKey.map { (key, items) ->
        val dictEntry = items.firstNotNullOfOrNull { it.standardKey?.let { k -> dict.firstOrNull { d -> d.code == k } } }
        val label = dictEntry?.standardName ?: items.first().rawName
        val category = dictEntry?.category ?: items.first().category
        val canonical = dictEntry?.defaultUnit?.takeIf { it.isNotBlank() }
            ?: items.firstOrNull { it.unit.isNotBlank() }?.unit
        val cells = items.associate { ind ->
            val convertedValue: Double?
            var converted = false
            convertedValue = if (canonical == null || canonical == ind.unit || ind.unit.isBlank()) {
                ind.value
            } else {
                val cv = convertUnit(ind.value, ind.unit, canonical, rules, ind.standardKey)
                if (cv != null) {
                    converted = true
                    cv
                } else {
                    ind.value
                }
            }
            val abnormal = ind.abnormalFlag ?: inferAbnormal(ind.value, ind.refLow, ind.refHigh)
            // 矩阵按报告 id 做列对齐
            ind.reportId to CompareCell(
                indicatorId = ind.id,
                reportId = ind.reportId,
                value = convertedValue,
                unit = if (converted) canonical ?: ind.unit else ind.unit,
                converted = converted,
                textValue = ind.textValue,
                abnormal = abnormal,
                abnormalInferred = ind.abnormalInferred || (ind.abnormalFlag == null && abnormal == true),
                refText = ind.refText
            )
        }
        CompareRow(
            key = key.takeIf { !it.startsWith("raw:") },
            label = label,
            category = category,
            canonicalUnit = canonical,
            cells = cells
        )
    }.sortedWith(compareBy({ it.category.isBlank() }, { it.category }, { it.label }))

    return CompareMatrix(columns = columns, rows = rows)
}