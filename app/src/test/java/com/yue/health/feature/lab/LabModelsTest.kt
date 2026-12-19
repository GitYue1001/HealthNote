package com.yue.health.feature.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 体检模块纯函数单测（1.6.0）：文本型判定、行级解析、参考范围、词典归一、
 * 单位换算、异常推断、数值格式化与比较矩阵。
 */
class LabModelsTest {

    private fun report(id: Long, date: String, org: String = "市一院") = LabReport(
        id = id, fileName = "r.pdf", fileHash = "h$id", importAt = 0,
        reportDate = LocalDate.parse(date), orgName = org, note = "",
        pageCount = 1, parseStatus = "TEXT_OK"
    )

    private fun indicator(
        id: Long, reportId: Long, name: String, value: Double, unit: String,
        key: String? = null, low: Double? = null, high: Double? = null,
        refText: String? = null, flag: Boolean? = null, inferred: Boolean = false,
        category: String = ""
    ) = LabIndicator(
        id = id, reportId = reportId, standardKey = key, rawName = name, value = value,
        unit = unit, refLow = low, refHigh = high, refText = refText,
        abnormalFlag = flag, abnormalInferred = inferred, category = category,
        status = "CONFIRMED", sourcePage = 1, rawSnippet = null, confidence = null
    )

    // ---------------- 文本型判定 ----------------

    @Test
    fun looksTextual_trueForNormalTextPages() {
        val line = "谷丙转氨酶 45 U/L 9-50 白细胞计数 6.2 血红蛋白 150 空腹血糖 5.4 mmol/L 3.9-6.1"
        val pages = List(3) { "$line $line" }
        assertTrue(looksTextual(pages))
    }

    @Test
    fun looksTextual_falseForBlankPages() {
        assertFalse(looksTextual(emptyList()))
        assertFalse(looksTextual(listOf("", "  ")))
    }

    @Test
    fun meaningfulCharCount_countsCjkLettersDigits() {
        assertTrue(meaningfulCharCount("ALT 谷丙转氨酶 45") >= 10)
        assertEquals(0, meaningfulCharCount(" …—   "))
    }

    // ---------------- 参考范围 ----------------

    @Test
    fun parseRefText_range() {
        assertEquals(3.9 to 6.1, parseRefText("3.9-6.1"))
        assertEquals(0.45 to 1.69, parseRefText("0.45~1.69"))
        assertEquals(9.0 to 50.0, parseRefText("9—50"))
    }

    @Test
    fun parseRefText_highOnly() {
        assertEquals(null to 6.1, parseRefText("≤6.1"))
        assertEquals(null to 6.1, parseRefText("< 6.1"))
        assertEquals(null to 6.1, parseRefText("＜6.1"))
    }

    @Test
    fun parseRefText_lowOnly() {
        assertEquals(1.8 to null, parseRefText(">1.8"))
        assertEquals(1.8 to null, parseRefText("≥ 1.8"))
    }

    @Test
    fun parseRefText_garbage() {
        assertNull(parseRefText("abc").first)
        assertNull(parseRefText("abc").second)
    }

    // ---------------- 行级解析 ----------------

    @Test
    fun parseLabLine_basicWithUnitAndRange() {
        val c = parseLabLine("空腹血糖 5.4 mmol/L 3.9-6.1", 2)!!
        assertEquals("空腹血糖", c.rawName)
        assertEquals(5.4, c.value, 1e-9)
        assertEquals("mmol/L", c.unit)
        assertEquals(3.9, c.refLow!!, 1e-9)
        assertEquals(6.1, c.refHigh!!, 1e-9)
        assertEquals(2, c.sourcePage)
    }

    @Test
    fun parseLab_lineWithEnglishAlias() {
        val c = parseLabLine("谷丙转氨酶 ALT 45 U/L 9-50 ↑", 3)!!
        assertTrue(c.rawName.contains("ALT"))
        assertEquals(true, c.abnormalFlag)
        assertEquals(45.0, c.value, 1e-9)
        assertEquals("U/L", c.unit)
    }

    @Test
    fun parseLab_lineWithEnumerationAndCellCountUnit() {
        val c = parseLabLine("1. 白细胞计数 6.2 10^9/L 4.0-10.0", 1)!!
        assertTrue(c.rawName.contains("白细胞计数"))
        assertFalse(c.rawName.startsWith("1"))
        assertEquals(6.2, c.value, 1e-9)
    }

    @Test
    fun parseLab_lineWithDownFlag() {
        val c = parseLabLine("血红蛋白 105 g/L 115-150 ↓", 1)!!
        assertEquals(false, c.abnormalFlag)
        assertEquals("g/L", c.unit)
    }

    @Test
    fun parseLab_pageFooterRejected() {
        assertNull(parseLabLine("检验报告单 第 3 页", 3))
    }

    @Test
    fun parseLab_thresholdOnlyLineRejected() {
        // 只有阈值没有结果值的行不应解析出候选
        assertNull(parseLabLine("尿糖 < 2.8", 1))
    }

    @Test
    fun parseLab_noNumberRejected() {
        assertNull(parseLabLine("标本已接收", 1))
    }

    @Test
    fun parseLabPage_multiLines() {
        val text = """
            检验报告单 第 1 页
            空腹血糖 5.4 mmol/L 3.9-6.1
            甘油三酯 2.3 mmol/L 0.45-1.69 H
            标本已接收
        """.trimIndent()
        val list = parseLabPage(text, 1)
        assertEquals(2, list.size)
        assertEquals("甘油三酯", list[1].rawName)
        assertEquals(true, list[1].abnormalFlag)
    }

    // ---------------- 真实体检报告格式（瑞慈 2026-12 校准） ----------------

    @Test
    fun parseRefText_doubleDash() {
        // 体检报告常见双横线范围
        assertEquals(0.92 to 29.16, parseRefText("0.92--29.16"))
        assertEquals(0.0 to 10.0, parseRefText("0--10"))
        assertEquals(5000.0 to 12000.0, parseRefText("5000--12000"))
    }

    @Test
    fun parseLab_unitAfterRange() {
        // 单位在参考范围之后（「结果 范围 单位」布局）
        val c = parseLabLine("类风湿因子 1.40 0.92--29.16 KU/L", 3)!!
        assertEquals("类风湿因子", c.rawName)
        assertEquals(1.40, c.value, 1e-9)
        assertEquals("KU/L", c.unit)
        assertEquals(0.92, c.refLow!!, 1e-9)
        assertEquals(29.16, c.refHigh!!, 1e-9)
        // 单位里的 L 不是「降低」标志
        assertNull(c.abnormalFlag)
    }

    @Test
    fun parseLab_unitAfterRangeWithUpFlag() {
        val c = parseLabLine("血清铁蛋白测定 434.34 15-350 ng/ml ↑", 3)!!
        assertEquals("血清铁蛋白测定", c.rawName)
        assertEquals("ng/ml", c.unit)
        assertEquals(15.0, c.refLow!!, 1e-9)
        assertEquals(350.0, c.refHigh!!, 1e-9)
        assertEquals(true, c.abnormalFlag)
    }

    @Test
    fun parseLab_nameWithEmbeddedNumber() {
        // 名称内嵌数字（CA19-9、G-17、CA242）不得被当成结果值
        val c1 = parseLabLine("糖类抗原19-9测定(CA19-9) 2.35 0--37 U/ml", 3)!!
        assertEquals("糖类抗原19-9测定(CA19-9)", c1.rawName)
        assertEquals(2.35, c1.value, 1e-9)
        assertEquals(0.0, c1.refLow!!, 1e-9)
        assertEquals(37.0, c1.refHigh!!, 1e-9)
        assertEquals("U/ml", c1.unit)

        val c2 = parseLabLine("胃泌素-17（G-17）检测 60.20 35.46--104.58 pg/ml", 5)!!
        assertEquals(60.20, c2.value, 1e-9)
        assertTrue(c2.rawName.contains("胃泌素"))

        val c3 = parseLabLine("糖类抗原242测定(CA242) 0.17 0--20 U/ml", 3)!!
        assertEquals(0.17, c3.value, 1e-9)
        assertEquals("糖类抗原242测定(CA242)", c3.rawName)
    }

    @Test
    fun parseLab_qualitativeDashRowRejected() {
        // 结果列为「-」（阴性/未检出）走定性分支，不能把参考值 0-5 当数值结果
        val a = parseLabLine("镜检白细胞 - 0-5 Cell/HP", 3)!!
        assertEquals("-", a.textValue)
        assertEquals(0.0, a.value, 1e-9)
        assertEquals("", a.unit)
        val b = parseLabLine("镜检红细胞 - 0-3 Cell/HP", 3)!!
        assertEquals("-", b.textValue)
    }

    @Test
    fun parseLab_starUnitStripped() {
        // 「*10^9/L」前导星号剥离
        val c = parseLabLine("白细胞 5.58 3.5-9.5 *10^9/L", 5)!!
        assertEquals("10^9/L", c.unit)
        assertEquals(3.5, c.refLow!!, 1e-9)
        assertEquals(9.5, c.refHigh!!, 1e-9)
    }

    @Test
    fun parseLab_thresholdRefValueOnly() {
        // 「≥50」「≤6.8」形式的单边参考范围（≥ 为下限、≤ 为上限）
        val c1 = parseLabLine("胃蛋白酶原Ⅰ 61.28 ≥50 ug/L", 4)!!
        assertEquals(50.0, c1.refLow!!, 1e-9)
        assertNull(c1.refHigh)
        assertNull(c1.abnormalFlag) // ug/L 里的 L 不是降低
        val c2 = parseLabLine("血清直接胆红素 5.41 ≤6.8 umol/L", 4)!!
        assertEquals(6.8, c2.refHigh!!, 1e-9)
        assertNull(c2.refLow)
    }

    @Test
    fun parseLab_metaLinesRejected() {
        // 基本信息 / 区段标题 / 影像附件 / 心电图参数：不是指标行
        assertNull(parseLabLine("年 龄： 26", 1))
        assertNull(parseLabLine("检查日期： 2021-12-18", 1))
        assertNull(parseLabLine("性 别： 男", 1))
        assertNull(parseLabLine("体检编号：472112183212", 1))
        assertNull(parseLabLine("检验项目：生化 检验时间：2021-12-19 15:42:05", 4))
        assertNull(parseLabLine("影像附件1", 7))
        assertNull(parseLabLine("影像附件2", 7))
    }

    @Test
    fun parseLabPages_skipsEcgSection() {
        // 心电图区段参数（心率/间期/电轴）不属于化验指标
        val pages = listOf(
            PdfTextExtractor.PageText(10, """
                心电图
                项目名称 检查结果
                心率: 67 bpm
                PR间期: 138 ms
                QRS电轴: 74 Angle
                影像附件1
            """.trimIndent())
        )
        assertTrue(parseLabPages(pages).isEmpty())
    }

    @Test
    fun parseLabPages_skipsPhysicalExamSections() {
        // 体格检查区段（一般检查/内科/心电图等）整段跳过，skip 跨页持续到「检验项目：」
        val pages = listOf(
            PdfTextExtractor.PageText(1, """
                体检编号：472112183212
                一般检查
                项目名称 检查结果
                身高 172.5 cm
                体重 72.0 kg
                收缩压 120 mmHg
                检查者：郑世萍
                内科
                项目名称 检查结果
                心率 74 次/分
                心律 齐
            """.trimIndent()),
            PdfTextExtractor.PageText(2, """
                影像报告
                综合报告单
                检验项目：尿常规 检验时间：2021-12-18 11:04:19
                项目名称 结果 参考值 单位 标志
                尿比重 1.010 1.003-1.030
                酸碱度 7.00 5.4-8.4
            """.trimIndent())
        )
        val list = parseLabPages(pages)
        // 只有尿常规两条化验指标；身高/体重/血压/心率全被区段过滤
        assertEquals(listOf("尿比重", "酸碱度"), list.map { it.rawName })
    }

    @Test
    fun parseLabPages_skipsConclusionPages() {
        // 终检结论 / 报告解读长文本全部跳过（含「BMI≥24」「血压：120/75mmHg」等数字行）
        val pages = listOf(
            PdfTextExtractor.PageText(9, """
                检验项目：血常规五分类 检验时间：2021-12-18 14:30:08
                项目名称 结果 参考值 单位 标志
                血红蛋白 142 130-175 g/L
            """.trimIndent()),
            PdfTextExtractor.PageText(10, """
                终检结论
                2.超重。体重指数BMI值偏高(24.2)。建议合理膳食。
                【血压正常高值】健康成人的理想血压应低于120/80mmHg。
                3.血压正常高值。血压：120/75mmHg。
            """.trimIndent()),
            PdfTextExtractor.PageText(11, """
                一种由多因素引起的慢性代谢性疾病。
                建议：采取综合措施预防和控制体重。
                电话:0592-5103953
            """.trimIndent())
        )
        val list = parseLabPages(pages)
        assertEquals(listOf("血红蛋白"), list.map { it.rawName })
    }

    @Test
    fun extractReportDate_findsCheckDate() {
        val pages = listOf(
            PdfTextExtractor.PageText(1, "体检编号：472112183212\n瑞慈健康体检 体检报告书\n姓 名： 某某\n检查日期： 2021-12-18")
        )
        assertEquals(LocalDate.of(2021, 12, 18), extractReportDate(pages.map { it.text }))
    }

    @Test
    fun extractReportDate_noneReturnsNull() {
        assertNull(extractReportDate(emptyList()))
        assertNull(extractReportDate(listOf("没有日期信息的页面", "另一些内容 12345")))
        // 无效日期（13 月）不抛异常，返回 null
        assertNull(extractReportDate(listOf("检查日期： 2021-13-45")))
    }

    @Test
    fun extractReportDate_slashFormat() {
        assertEquals(LocalDate.of(2026, 3, 5), extractReportDate(listOf("体检日期: 2026/3/5")))
        assertEquals(LocalDate.of(2026, 3, 5), extractReportDate(listOf("报告日期：2026年3月5日")))
    }

    // ---------------- 词典归一 ----------------

    private val dict = listOf(
        LabDictEntry("ALT", "谷丙转氨酶", listOf("ALT", "丙氨酸氨基转移酶", "SGPT"), "U/L", "肝功能"),
        LabDictEntry("GLU", "空腹血糖", listOf("血糖", "葡萄糖", "GLU"), "mmol/L", "血糖血脂"),
        LabDictEntry("TG", "甘油三酯", listOf("TG", "TRIG"), "mmol/L", "血糖血脂")
    )

    @Test
    fun normalize_exactStandardName() {
        assertEquals("ALT", normalizeIndicator("谷丙转氨酶", dict)?.code)
    }

    @Test
    fun normalize_alias() {
        assertEquals("ALT", normalizeIndicator("丙氨酸氨基转移酶", dict)?.code)
        assertEquals("ALT", normalizeIndicator("alt", dict)?.code)
    }

    @Test
    fun normalize_containedName() {
        assertEquals("ALT", normalizeIndicator("谷丙转氨酶(ALT)", dict)?.code)
        assertEquals("GLU", normalizeIndicator("空腹血糖测定", dict)?.code)
    }

    @Test
    fun normalize_unknownReturnsNull() {
        assertNull(normalizeIndicator("完全不在词典的指标", dict))
    }

    @Test
    fun normalize_romanNumeralAliases() {
        // 真实报告用罗马数字「Ⅰ/Ⅱ」，词典用 ASCII「I/II」——归一键统一后可命中
        val d = dict + LabDictEntry("PGI", "胃蛋白酶原I", listOf("PGI"), "ug/L", "胃功能")
        assertEquals("PGI", normalizeIndicator("胃蛋白酶原Ⅰ", d)?.code)
        val d2 = dict + LabDictEntry("PGII", "胃蛋白酶原II", listOf("PGII"), "ug/L", "胃功能")
        assertEquals("PGII", normalizeIndicator("胃蛋白酶原Ⅱ", d2)?.code)
        // 两者共存：精确匹配先行，Ⅰ→PGI、Ⅱ→PGII
        val both = dict + LabDictEntry("PGI", "胃蛋白酶原I", listOf("PGI"), "ug/L", "胃功能") +
            LabDictEntry("PGII", "胃蛋白酶原II", listOf("PGII"), "ug/L", "胃功能")
        assertEquals("PGII", normalizeIndicator("胃蛋白酶原Ⅱ", both)?.code)
        assertEquals("PGI", normalizeIndicator("胃蛋白酶原Ⅰ", both)?.code)
    }

    @Test
    fun normalize_hyphenStrippedInKey() {
        // 「血清γ谷氨酰基转移酶」去掉「血清」前缀靠包含匹配、连字符剥离后命中
        val d = dict + LabDictEntry("GGT", "γ谷氨酰基转移酶", listOf("GGT"), "U/L", "肝功能")
        assertEquals("GGT", normalizeIndicator("血清γ谷氨酰基转移酶", d)?.code)
        assertEquals("ALT", normalizeIndicator("血清谷丙转氨酶", dict)?.code)
    }

    @Test
    fun normalize_shortAliasNotContained() {
        // 短别名（<3 字符键）不参与包含匹配：T3 靠标准名「三碘甲状腺原氨酸」的包含匹配命中
        val d = dict + LabDictEntry("T3", "三碘甲状腺原氨酸", listOf("T3"), "ng/mL", "甲状腺")
        assertEquals("T3", normalizeIndicator("三碘甲状腺原氨酸（T3）", d)?.code)
        assertEquals("T3", normalizeIndicator("游离三碘甲状腺原氨酸测定", d)?.code)
        // 不应在无关名称里因恰好包含「t3」而误命中
        assertNull(normalizeIndicator("维生素bt3检测", d))
    }

    @Test
    fun indicatorNameKey_stripsPunctuation() {
        assertEquals("谷丙转氨酶alt", indicatorNameKey("谷丙转氨酶（ALT）"))
    }

    // ---------------- 单位换算 ----------------

    private val rules = listOf(
        UnitRule("mmol/L", "mg/dL", 18.018, "GLU"),
        UnitRule("mmol/L", "mg/dL", 38.67, "TC"),
        UnitRule("μmol/L", "mg/dL", 0.0113, "CREA"),
        UnitRule("mg/dL", "g/L", 0.01)
    )

    @Test
    fun convertUnit_scopedRulePreferred() {
        assertEquals(97.3, convertUnit(5.4, "mmol/L", "mg/dL", rules, "GLU")!!, 0.01)
        assertEquals(208.82, convertUnit(5.4, "mmol/L", "mg/dL", rules, "TC")!!, 0.01)
    }

    @Test
    fun convertUnit_reverseScoped() {
        assertEquals(5.4, convertUnit(97.3, "mg/dL", "mmol/L", rules, "GLU")!!, 0.01)
    }

    @Test
    fun convertUnit_genericRule() {
        assertEquals(3.5, convertUnit(350.0, "mg/dL", "g/L", rules)!!, 1e-9)
    }

    @Test
    fun convertUnit_noRuleReturnsNull() {
        assertNull(convertUnit(1.0, "mmol/L", "g/L", rules, "GLU"))
    }

    @Test
    fun convertUnit_sameUnitNoChange() {
        assertEquals(5.4, convertUnit(5.4, "mmol/L", "mmol/L", rules)!!, 1e-9)
    }

    // ---------------- 异常推断 ----------------

    @Test
    fun inferAbnormal_high() {
        assertEquals(true, inferAbnormal(2.3, 0.45, 1.69))
    }

    @Test
    fun inferAbnormal_low() {
        assertEquals(true, inferAbnormal(105.0, 115.0, 150.0))
    }

    @Test
    fun inferAbnormal_normal() {
        assertEquals(false, inferAbnormal(5.4, 3.9, 6.1))
    }

    @Test
    fun inferAbnormal_noRange() {
        assertNull(inferAbnormal(5.4, null, null))
    }

    // ---------------- 格式化 ----------------

    @Test
    fun formatLabValue_trimsZeros() {
        assertEquals("5.4", formatLabValue(5.40))
        assertEquals("45", formatLabValue(45.0))
        assertEquals("0.45", formatLabValue(0.4500))
        assertEquals("1.235", formatLabValue(1.2349))
    }

    // ---------------- 比较矩阵 ----------------

    @Test
    fun buildCompareMatrix_alignsByStandardKeyAndConvertsUnit() {
        val reports = listOf(report(1, "2026-08-15"), report(2, "2026-11-20"))
        val indicators = listOf(
            indicator(11, 1, "空腹血糖", 5.1, "mmol/L", key = "GLU", low = 3.9, high = 6.1, refText = "3.9-6.1"),
            indicator(12, 2, "空腹血糖", 97.2, "mg/dL", key = "GLU", refText = "70-110"),
            indicator(13, 1, "总胆固醇", 4.8, "mmol/L", key = "TC"),
            indicator(14, 2, "肌酐", 80.0, "μmol/L", key = "CREA")
        )
        val dict = listOf(
            LabDictEntry("GLU", "空腹血糖", listOf("血糖"), "mmol/L", "血糖血脂"),
            LabDictEntry("TC", "总胆固醇", listOf(), "mmol/L", "血糖血脂"),
            LabDictEntry("CREA", "肌酐", listOf(), "μmol/L", "肾功能")
        )
        val m = buildCompareMatrix(reports, indicators, dict, rules)
        // 列按报告日期排序
        assertEquals(listOf(1L, 2L), m.columns.map { it.id })
        // 血糖行：报告 1 原单位、报告 2 从 mg/dL 换算回 mmol/L
        val glu = m.rows.first { it.label == "空腹血糖" }
        assertEquals(5.1, glu.cells[1L]!!.value, 1e-9)
        assertFalse(glu.cells[1L]!!.converted)
        assertEquals(97.2 / 18.018, glu.cells[2L]!!.value, 0.01)
        assertTrue(glu.cells[2L]!!.converted)
        // 缺失指标 = 未检测（没有单元格）
        val crea = m.rows.first { it.label == "肌酐" }
        assertFalse(crea.cells.containsKey(1L))
        assertTrue(crea.cells.containsKey(2L))
    }

    @Test
    fun buildCompareMatrix_missingShowsNotDetected() {
        val reports = listOf(report(1, "2026-08-15"), report(2, "2026-11-20"))
        val indicators = listOf(
            indicator(11, 1, "总胆固醇", 4.8, "mmol/L", key = "TC")
        )
        val dict = listOf(LabDictEntry("TC", "总胆固醇", listOf(), "mmol/L", "血糖血脂"))
        val m = buildCompareMatrix(reports, indicators, dict, rules)
        val row = m.rows.first()
        assertTrue(row.cells.containsKey(1L))
        assertFalse(row.cells.containsKey(2L))
    }

    @Test
    fun buildCompareMatrix_abnormalHighlight() {
        val reports = listOf(report(1, "2026-11-20"))
        val indicators = listOf(
            indicator(11, 1, "甘油三酯", 2.3, "mmol/L", key = "TG",
                low = 0.45, high = 1.69, refText = "0.45-1.69", flag = true)
        )
        val dict = listOf(LabDictEntry("TG", "甘油三酯", listOf(), "mmol/L", "血糖血脂"))
        val m = buildCompareMatrix(reports, indicators, dict, rules)
        val cell = m.rows.first().cells[1L]!!
        assertTrue(cell.abnormal == true)
        assertFalse(cell.abnormalInferred) // 报告自带标记优先
    }

    @Test
    fun buildCompareMatrix_unmatchedIndicatorsGroupByRawName() {
        val reports = listOf(report(1, "2026-08-15"), report(2, "2026-11-20"))
        val indicators = listOf(
            indicator(11, 1, "血清特异性自身抗体", 1.0, ""),
            indicator(12, 2, "血清特异性自身抗体", 2.0, "")
        )
        val m = buildCompareMatrix(reports, indicators, emptyList(), rules)
        assertEquals(1, m.rows.size)
        assertNull(m.rows[0].key)
        assertEquals(2, m.rows[0].cells.size)
    }


    @Test
    fun normalize_twoCharAliasCannotStealContainment() {
        // 真机回归：词典里「钙」的 2 字符别名「Ca」不得把「糖类抗原19-9测定(CA19-9)」抢走
        val d = listOf(
            LabDictEntry("CA", "钙", listOf("血钙", "Ca"), "mmol/L", "电解质"),
            LabDictEntry("CA199", "糖类抗原19-9", listOf("CA19-9", "CA199", "糖类抗原199"), "U/mL", "肿瘤标志物")
        )
        assertEquals("CA199", normalizeIndicator("糖类抗原19-9测定(CA19-9)", d)?.code)
        // 但单字符/双字符名称的精确匹配不受影响
        assertEquals("CA", normalizeIndicator("钙", d)?.code)
        assertEquals("CA", normalizeIndicator("Ca", d)?.code)
    }

    // ---------------- 参考范围展示格式化（2026-12-18 真机反馈） ----------------

    @Test
    fun formatRefRange_bothSides() {
        assertEquals("3.9 – 6.1", formatRefRange(3.9, 6.1, "3.9-6.1"))
    }

    @Test
    fun formatRefRange_oneSidedShowsThreshold() {
        // 单边范围不再显示原文片段（截图里 ≤ 渲染难认），结构化为「≤ 值」
        assertEquals("≤ 6.8", formatRefRange(null, 6.8, "s6.8"))
        assertEquals("≥ 50", formatRefRange(50.0, null, "≥50"))
    }

    @Test
    fun formatRefRange_fallbackToRawText() {
        assertEquals("阴性", formatRefRange(null, null, "阴性"))
        assertNull(formatRefRange(null, null, null))
    }

    // ---------------- 单位规范化补充（2026-12-18 真机反馈） ----------------

    @Test
    fun canonicalUnit_caseNormalization() {
        // 报告原文「U/ml」，词典标准「U/mL」——存储前统一
        assertEquals("U/mL", canonicalUnit("U/ml"))
        assertEquals("U/mL", canonicalUnit("u/ml"))
        assertEquals("KU/L", canonicalUnit("KU/L"))
        assertEquals("mIU/L", canonicalUnit("mIU/l"))
        assertEquals("fL", canonicalUnit("fl"))
        assertEquals("mIU/L", canonicalUnit("μIU/ml"))
    }

    // ---------------- 定性结果与体格检查区段（2026-01-18 报告反馈） ----------------

    @Test
    fun parseLabLine_qualitativeResult() {
        val a = parseLabLine("尿胆原 阴性 -~± 阴性 阴性", 2)!!
        assertEquals("尿胆原", a.rawName)
        assertEquals("阴性", a.textValue)
        assertEquals("-~±", a.refText)
        val b = parseLabLine("尿酮体 阳性（+） +- 阴性", 2)!!
        assertEquals("阳性（+）", b.textValue!!)
        assertTrue(b.abnormalFlag == true)
        // 历史列数字不得被当成结果（旧规则把「维生素C 阴性 阴性 0 mmol/L」读成 0 mmol/L）
        val c = parseLabLine("维生素C 阴性 阴性 0 mmol/L 阴性", 2)!!
        assertEquals("阴性", c.textValue)
        assertEquals("", c.unit)
    }

    @Test
    fun parseLabLine_negativeInParens() {
        assertEquals("阴性(-)", parseLabLine("乙型肝炎表面抗原 阴性(-) 阴性 阴性", 3)!!.textValue)
    }

    @Test
    fun parseLabPages_skipPhysicalExamWithHistoryHeader() {
        val text = """
            内科 历史检查结果
            心率 71 次/分 64 79
            检验项目：尿常规 历史检查结果
            尿胆原 阴性 -~± 阴性 阴性
            尿比重 1.020 1.003-1.030 1.020 1.015
        """.trimIndent()
        val c = parseLabPage(text, 2)
        assertEquals(2, c.size)
        assertEquals(listOf("尿胆原", "尿比重"), c.map { it.rawName })
    }

    // ---------------- 归档排序（1.7.0） ----------------

    @Test
    fun sortReportsForArchive_oldToNew() {
        val list = listOf(
            report(3, "2026-12-10"), report(1, "2025-06-18"), report(2, "2026-01-09")
        )
        assertEquals(listOf(1L, 2L, 3L), sortReportsForArchive(list).map { it.id })
    }

    @Test
    fun sortReportsForArchive_sameDateById() {
        val list = listOf(report(9, "2026-01-09"), report(2, "2026-01-09"), report(5, "2026-01-09"))
        assertEquals(listOf(2L, 5L, 9L), sortReportsForArchive(list).map { it.id })
    }

    @Test
    fun sortReportsForArchive_emptyAndSingle() {
        assertTrue(sortReportsForArchive(emptyList()).isEmpty())
        val one = report(1, "2026-01-09")
        assertEquals(listOf(1L), sortReportsForArchive(listOf(one)).map { it.id })
    }
}
