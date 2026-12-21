package com.yue.health.feature.optics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OpticsModelsTest {

    private val today = LocalDate.of(2026, 12, 17)

    private fun validExamInput() = ExamFormInput(
        examDate = LocalDate.of(2026, 12, 1),
        left = EyeInput("1.25", "0.50", "180"),
        right = EyeInput("1.00", "0", ""),
        pd = "62.5",
        leftPd = "31",
        rightPd = "31.5",
        org = "市立医院眼科",
        optometrist = "王医生",
        note = "散瞳后验光"
    )

    private fun validGlassesInput() = GlassesFormInput(
        purchaseDate = LocalDate.of(2026, 12, 17),
        name = "",
        left = EyeInput("1.25", "0.50", "180"),
        right = EyeInput("1.00", "0", ""),
        pd = "62.5",
        weightG = "18.5",
        isCurrent = true
    )

    // ---- 球镜 / 柱镜 / 轴位 ----

    @Test
    fun sphParsesAbsoluteValueRangeAndStep() {
        assertEquals(1.25, parseSph("1.25").value!!, 0.0)
        assertEquals(1.25, parseSph("-1.25").value!!, 0.0) // 输入的正负一律忽略，按绝对值
        assertEquals(0.5, parseSph("+0.50").value!!, 0.0)
        assertEquals(20.0, parseSph("20").value!!, 0.0)
        assertEquals(20.0, parseSph("20.00").value!!, 0.0)
        assertNull(parseSph("").value)
        assertNotNull(parseSph("").error)
        assertNotNull(parseSph("1.20").error)    // 非 0.25 步进
        assertNotNull(parseSph("20.25").error)   // 超范围
        assertNotNull(parseSph("-20.25").error)
        assertNotNull(parseSph("abc").error)
    }

    @Test
    fun sphSignFollowsHyperopiaCheckbox() {
        val myopia = validateExamInput(
            validExamInput().copy(left = EyeInput("1.25", "0", "")),
            today
        )
        assertEquals(-1.25, myopia.draft!!.left.sph, 0.0)

        val hyperopia = validateExamInput(
            validExamInput().copy(left = EyeInput("1.25", "0", "", hyperopia = true)),
            today
        )
        assertEquals(1.25, hyperopia.draft!!.left.sph, 0.0)

        // 即使输入带正负号，也按绝对值 + 勾选状态保存
        val signedInput = validateExamInput(
            validExamInput().copy(
                left = EyeInput("-1.25", "0", "", hyperopia = true),
                right = EyeInput("+1.00", "0", "")
            ),
            today
        )
        assertEquals(1.25, signedInput.draft!!.left.sph, 0.0)
        assertEquals(-1.0, signedInput.draft!!.right.sph, 0.0)

        // 0 不区分正负；眼镜模块走同一套规则
        val glassesZero = validateGlassesInput(
            validGlassesInput().copy(
                left = EyeInput("0", "0", "", hyperopia = true),
                right = EyeInput("2.00", "0", "", hyperopia = true)
            )
        )
        assertEquals(0.0, glassesZero.draft!!.left.sph, 0.0)
        assertEquals(2.0, glassesZero.draft!!.right.sph, 0.0)
        assertEquals(-1.25, validateGlassesInput(validGlassesInput()).draft!!.left.sph, 0.0)

        assertEquals(0.0, signedSph(0.0, true), 0.0)
        assertEquals(-2.5, signedSph(2.5, false), 0.0)
        assertEquals(2.5, signedSph(2.5, true), 0.0)
    }

    @Test
    fun cylParsesAbsoluteValueRangeAndStep() {
        assertEquals(0.5, parseCyl("0.50").value!!, 0.0)
        assertEquals(0.5, parseCyl("-0.50").value!!, 0.0) // 输入的正负一律忽略，按绝对值
        assertEquals(0.75, parseCyl("+0.75").value!!, 0.0)
        assertEquals(0.0, parseCyl("0").value!!, 0.0)
        assertEquals(10.0, parseCyl("10.00").value!!, 0.0)
        assertEquals(10.0, parseCyl("-10.00").value!!, 0.0)
        assertNotNull(parseCyl("").error)
        assertNotNull(parseCyl("10.25").error)
        assertNotNull(parseCyl("-10.25").error)
        assertNotNull(parseCyl("0.30").error) // 非 0.25 步进
        assertNotNull(parseCyl("abc").error)
        assertEquals(0.0, negativeCyl(0.0), 0.0)
        assertEquals(-0.5, negativeCyl(0.5), 0.0)
        assertEquals(-1.0, negativeCyl(-1.0), 0.0)
    }

    @Test
    fun glassesAndExamShareNegativeCylinderRule() {
        val exam = validateExamInput(
            validExamInput().copy(left = EyeInput("2.00", "0.75", "95", hyperopia = true)),
            today
        ).draft!!
        val glasses = validateGlassesInput(
            validGlassesInput().copy(left = EyeInput("2.00", "0.75", "95", hyperopia = true))
        ).draft!!
        assertEquals(-0.75, exam.left.cyl, 0.0)
        assertEquals(95, exam.left.axis)
        assertEquals(2.0, exam.left.sph, 0.0)
        assertEquals(exam.left, glasses.left)
    }

    @Test
    fun cylInputRoundTripKeepsAbsTextAndAxis() {
        val eye = EyeRx(-1.25, -0.5, 5)
        val input = eye.toInput()
        assertEquals("0.50", input.cyl)
        assertEquals("5", input.axis)
        val back = validateExamInput(validExamInput().copy(left = input), today).draft!!.left
        assertEquals(eye, back)
    }

    @Test
    fun axisRequiredOnlyWhenCylNonZeroAndZeroMeans180() {
        assertNull(parseAxis("", false).error)
        assertNull(parseAxis("90", false).value)
        assertNull(parseAxis("90", false).error)

        assertNotNull(parseAxis("", true).error)
        assertEquals(180, parseAxis("0", true).value)
        assertEquals(180, parseAxis("180", true).value)
        assertEquals(1, parseAxis("1", true).value)
        assertNotNull(parseAxis("181", true).error)
        assertNotNull(parseAxis("-1", true).error)
        assertNotNull(parseAxis("90.5", true).error)
    }

    @Test
    fun cylInputAlwaysNegativeAndAxisNeverTransposed() {
        // 轴位 5 填柱镜 0.50（不填负号）→ 负柱镜 -0.50，轴位仍是 5（回归：曾错误变成 95）
        val a = validateExamInput(
            validExamInput().copy(left = EyeInput("1.25", "0.50", "5")),
            today
        )
        assertTrue(a.errors.isEmpty())
        assertEquals(-1.25, a.draft!!.left.sph, 0.0)
        assertEquals(-0.5, a.draft!!.left.cyl, 0.0)
        assertEquals(5, a.draft!!.left.axis)

        // 即使输入带正负号柱镜，也按绝对值取负，轴位原样保留
        val b = validateGlassesInput(
            validGlassesInput().copy(
                left = EyeInput("1.00", "-1.00", "90"),
                right = EyeInput("1.50", "+0.75", "100")
            )
        )
        assertTrue(b.errors.isEmpty())
        val d = b.draft!!
        assertEquals(-1.0, d.left.sph, 0.0)
        assertEquals(-1.0, d.left.cyl, 0.0)
        assertEquals(90, d.left.axis)
        assertEquals(-1.5, d.right.sph, 0.0)
        assertEquals(-0.75, d.right.cyl, 0.0)
        assertEquals(100, d.right.axis)

        // 远视 + 负柱镜：球镜只由勾选决定，不因柱镜变化
        val far = validateExamInput(
            validExamInput().copy(left = EyeInput("20.00", "1.00", "90", hyperopia = true)),
            today
        )
        assertTrue(far.errors.isEmpty())
        assertEquals(20.0, far.draft!!.left.sph, 0.0)
        assertEquals(-1.0, far.draft!!.left.cyl, 0.0)
        assertEquals(90, far.draft!!.left.axis)

        // 轴位 0 按 180；柱镜 0 清空轴位
        val edge = validateExamInput(
            validExamInput().copy(
                left = EyeInput("1.00", "0.50", "0"),
                right = EyeInput("1.00", "0", "120")
            ),
            today
        )
        assertTrue(edge.errors.isEmpty())
        assertEquals(180, edge.draft!!.left.axis)
        assertEquals(0.0, edge.draft!!.right.cyl, 0.0)
        assertNull(edge.draft!!.right.axis)
    }

    // ---- 瞳距 / 重量 / 折射率 ----

    @Test
    fun pdParsesRangeAndHalfStep() {
        assertEquals(62.0, parsePd("62").value!!, 0.0)
        assertEquals(62.5, parsePd("62.5").value!!, 0.0)
        assertEquals(40.0, parsePd("40").value!!, 0.0)
        assertEquals(80.0, parsePd("80").value!!, 0.0)
        assertNotNull(parsePd("").error)
        assertNotNull(parsePd("62.3").error) // 非 0.5 步进
        assertNotNull(parsePd("39.5").error)
        assertNotNull(parsePd("80.5").error)
    }

    @Test
    fun singlePdOptionalButRangeChecked() {
        assertNull(parseSinglePd("", "左眼单眼瞳距").error)
        assertNull(parseSinglePd("", "左眼单眼瞳距").value)
        assertEquals(31.5, parseSinglePd("31.5", "左眼单眼瞳距").value!!, 0.0)
        assertNotNull(parseSinglePd("19.5", "左眼单眼瞳距").error)
        assertNotNull(parseSinglePd("46", "左眼单眼瞳距").error)
        assertNotNull(parseSinglePd("abc", "左眼单眼瞳距").error)
    }

    @Test
    fun weightRequiredRangeTwoDecimals() {
        assertEquals(18.5, parseWeightG("18.5").value!!, 0.0)
        assertEquals(18.55, parseWeightG("18.55").value!!, 0.0)
        assertEquals(0.01, parseWeightG("0.01").value!!, 0.0)
        assertEquals(0.0, parseWeightG("0").value!!, 0.0)
        assertEquals(100.0, parseWeightG("100").value!!, 0.0)
        assertNotNull(parseWeightG("").error)
        assertNotNull(parseWeightG("100.01").error)
        assertNotNull(parseWeightG("-1").error)
        assertNotNull(parseWeightG("18.555").error)
        assertNotNull(parseWeightG("abc").error)
    }

    @Test
    fun refractiveIndexOptionalPresetsAndCustom() {
        assertNull(parseRefractiveIndex("").error)
        assertNull(parseRefractiveIndex("").value)
        assertEquals(1.60, parseRefractiveIndex("1.60").value!!, 0.0)
        assertEquals(1.55, parseRefractiveIndex("1.55").value!!, 0.0)
        assertNotNull(parseRefractiveIndex("1.39").error)
        assertNotNull(parseRefractiveIndex("1.91").error)
        assertNotNull(parseRefractiveIndex("1.605").error)
        assertNotNull(parseRefractiveIndex("abc").error)
        assertTrue(REFRACTIVE_INDEX_PRESETS.containsAll(listOf(1.50, 1.56, 1.60, 1.67, 1.74)))
    }

    // ---- 表单校验 ----

    @Test
    fun validExamInputPasses() {
        val r = validateExamInput(validExamInput(), today)
        assertTrue(r.errors.isEmpty())
        val d = r.draft!!
        assertEquals(LocalDate.of(2026, 12, 1), d.examDate)
        assertEquals(-1.25, d.left.sph, 0.0)
        assertEquals(-0.5, d.left.cyl, 0.0)
        assertEquals(180, d.left.axis)
        assertEquals(0.0, d.right.cyl, 0.0)
        assertNull(d.right.axis)
        assertEquals(62.5, d.pd, 0.0)
        assertEquals(31.0, d.leftPd!!, 0.0)
        assertEquals(31.5, d.rightPd!!, 0.0)
        assertEquals("市立医院眼科", d.org)
        assertEquals("王医生", d.optometrist)
        assertEquals("散瞳后验光", d.note)
    }

    @Test
    fun examDateCannotBeFuture() {
        val r = validateExamInput(validExamInput().copy(examDate = today.plusDays(1)), today)
        assertNotNull(r.errors[OpticsField.DATE])
        val ok = validateExamInput(validExamInput().copy(examDate = today), today)
        assertTrue(ok.errors.isEmpty())
    }

    @Test
    fun emptyExamReportsRequiredFields() {
        val blank = ExamFormInput(
            examDate = today,
            left = EyeInput(),
            right = EyeInput(),
            pd = ""
        )
        val r = validateExamInput(blank, today)
        assertNull(r.draft)
        assertNotNull(r.errors[OpticsField.LEFT_SPH])
        assertNotNull(r.errors[OpticsField.LEFT_CYL])
        assertNotNull(r.errors[OpticsField.RIGHT_SPH])
        assertNotNull(r.errors[OpticsField.RIGHT_CYL])
        assertNotNull(r.errors[OpticsField.PD])
        // 柱镜没填时轴位不额外报错
        assertNull(r.errors[OpticsField.LEFT_AXIS])
        assertNull(r.errors[OpticsField.RIGHT_AXIS])
    }

    @Test
    fun cylZeroIgnoresAxisAndCylNonZeroRequiresAxis() {
        val zeroAxis = validateExamInput(
            validExamInput().copy(right = EyeInput("1.00", "0", "90")),
            today
        )
        assertTrue(zeroAxis.errors.isEmpty())
        assertNull(zeroAxis.draft!!.right.axis)

        val missingAxis = validateExamInput(
            validExamInput().copy(left = EyeInput("1.25", "0.50", "")),
            today
        )
        assertNotNull(missingAxis.errors[OpticsField.LEFT_AXIS])
        assertNull(missingAxis.draft)
    }

    @Test
    fun examSinglePdRangeErrors() {
        val r = validateExamInput(validExamInput().copy(leftPd = "19", rightPd = "50"), today)
        assertNotNull(r.errors[OpticsField.LEFT_PD])
        assertNotNull(r.errors[OpticsField.RIGHT_PD])
        assertNull(r.draft)
    }

    @Test
    fun validGlassesUsesDefaultNameAndCarriesFlags() {
        val r = validateGlassesInput(validGlassesInput().copy(sourceExamId = 7L))
        assertTrue(r.errors.isEmpty())
        val d = r.draft!!
        assertEquals("2026年12月17日配镜", d.name)
        assertEquals(LocalDate.of(2026, 12, 17), d.purchaseDate)
        assertTrue(d.isCurrent)
        assertEquals(7L, d.sourceExamId)
        assertEquals(18.5, d.weightG, 0.0)
        assertNull(d.refractiveIndex)

        val custom = validateGlassesInput(
            validGlassesInput().copy(name = "  通勤黑框  ", refractiveIndex = "1.60", purchaseDate = null)
        ).draft!!
        assertEquals("通勤黑框", custom.name)
        assertEquals(1.60, custom.refractiveIndex!!, 0.0)
        assertNull(custom.purchaseDate)
    }

    @Test
    fun glassesBlankDateDefaultName() {
        assertEquals("未命名眼镜", defaultGlassesName(null))
        assertEquals("2026年1月5日配镜", defaultGlassesName(LocalDate.of(2026, 1, 5)))
        assertEquals("2026年1月5日配镜", glassesDisplayName("   ", LocalDate.of(2026, 1, 5)))
        assertEquals("备用", glassesDisplayName("备用", LocalDate.of(2026, 1, 5)))
    }

    @Test
    fun glassesCardTitleAlwaysShowsPurchaseDate() {
        val custom = Glasses(
            name = "通勤黑框",
            purchaseDate = LocalDate.of(2026, 12, 18),
            left = EyeRx(-1.0, 0.0, null),
            right = EyeRx(-1.0, 0.0, null),
            pd = 62.0,
            weightG = 18.5
        )
        assertEquals("2026年12月18日配镜", custom.displayName)
        assertEquals("未命名眼镜", custom.copy(purchaseDate = null).displayName)
    }

    @Test
    fun glassesRequiredAndInvalidFields() {
        val empty = GlassesFormInput(
            purchaseDate = null,
            name = "",
            left = EyeInput(),
            right = EyeInput(),
            pd = "",
            weightG = ""
        )
        val r = validateGlassesInput(empty)
        assertNull(r.draft)
        assertNotNull(r.errors[OpticsField.LEFT_SPH])
        assertNotNull(r.errors[OpticsField.RIGHT_CYL])
        assertNotNull(r.errors[OpticsField.PD])
        assertNotNull(r.errors[OpticsField.WEIGHT])

        val bad = validateGlassesInput(
            validGlassesInput().copy(refractiveIndex = "1.605", weightG = "18.555", name = "x".repeat(41))
        )
        assertNotNull(bad.errors[OpticsField.REFRACTIVE_INDEX])
        assertNotNull(bad.errors[OpticsField.WEIGHT])
        assertNotNull(bad.errors[OpticsField.NAME])
    }

    // ---- 格式化 ----

    @Test
    fun formatsSignedValuesAndSummaries() {
        assertEquals("+0.50", formatSigned(0.5))
        assertEquals("-1.25", formatSigned(-1.25))
        assertEquals("0.00", formatSigned(0.0))
        assertEquals("0.00", formatSigned(-0.0))

        val withCyl = EyeRx(-1.25, -0.50, 180)
        assertEquals("-1.25 / -0.50 × 180°", rxCompact(withCyl))
        assertEquals("球镜 -1.25D · 柱镜 -0.50D · 轴位 180°", rxDetail(withCyl))
        val noCyl = EyeRx(-1.00, 0.0, null)
        assertEquals("-1.00", rxCompact(noCyl))
        assertEquals("球镜 -1.00D · 无散光", rxDetail(noCyl))
        assertEquals("+2.00 / -0.75 × 90°", rxCompact(EyeRx(2.0, -0.75, 90)))

        assertEquals("62", formatPd(62.0))
        assertEquals("62.5", formatPd(62.5))
        assertEquals("18.50", formatWeight(18.5))
        assertEquals("18.55", formatWeight(18.55))
        assertEquals("1.60", formatIndex(1.6))
        assertEquals("1.25", formatSphAbs(-1.25))
        assertEquals("0.00", formatSphAbs(-0.0))
        assertEquals("2.00", formatSphAbs(2.0))
    }

    @Test
    fun rxToInputRoundTrip() {
        val myopia = EyeRx(-1.25, -0.5, 180).toInput()
        assertEquals("1.25", myopia.sph)
        assertEquals("0.50", myopia.cyl)
        assertEquals("180", myopia.axis)
        assertFalse(myopia.hyperopia)

        val plain = EyeRx(0.5, 0.0, null).toInput()
        assertEquals("0.50", plain.sph)
        assertEquals("0.00", plain.cyl)
        assertEquals("", plain.axis)
        assertTrue(plain.hyperopia)
    }

    @Test
    fun hyperopiaRoundTripThroughToInput() {
        val far = EyeRx(2.0, -0.75, 90).toInput()
        val near = EyeRx(-1.25, -0.5, 180).toInput()
        val r = validateExamInput(validExamInput().copy(left = far, right = near), today)
        assertTrue(r.errors.isEmpty())
        assertEquals(2.0, r.draft!!.left.sph, 0.0)
        assertEquals(-0.75, r.draft!!.left.cyl, 0.0)
        assertEquals(90, r.draft!!.left.axis)
        assertEquals(-1.25, r.draft!!.right.sph, 0.0)
    }

    // ---- 步进 ----

    @Test
    fun steppersRespectStepAndRange() {
        assertEquals("0.25", stepSph("", 1))
        assertEquals("0.00", stepSph("", -1))          // 绝对值下限为 0
        assertEquals("1.00", stepSph("1.25", -1))
        assertEquals("1.50", stepSph("-1.25", 1))      // 带符号输入按绝对值步进
        assertEquals("20.00", stepSph("19.75", 1))
        assertEquals("20.00", stepSph("20.00", 1))     // 上限不越界

        assertEquals("0.00", stepCyl("", -1))          // 绝对值下限为 0
        assertEquals("0.25", stepCyl("", 1))
        assertEquals("9.75", stepCyl("10.00", -1))
        assertEquals("10.00", stepCyl("9.75", 1))
        assertEquals("10.00", stepCyl("10.00", 1))     // 上限不越界
        assertEquals("1.50", stepCyl("-1.25", 1))      // 带符号输入按绝对值步进

        assertEquals("95", stepAxis("", 1))   // 空值默认 90
        assertEquals("85", stepAxis("", -1))
        assertEquals("180", stepAxis("180", 1))
        assertEquals("1", stepAxis("1", -1))

        assertEquals("62.5", stepPd("", 1))
        assertEquals("61.5", stepPd("62", -1))
        assertEquals("80", stepPd("80", 1))
        assertEquals("40", stepPd("40", -1))
    }

    // ---- 输入过滤 ----

    @Test
    fun inputFiltersAcceptValidPartialText() {
        assertTrue(acceptSphText("1.25"))
        assertTrue(acceptSphText("20"))
        assertTrue(acceptSphText("20.00"))
        assertTrue(acceptSphText("10."))
        assertTrue(acceptSphText(""))
        assertFalse(acceptSphText("-1.25"))
        assertFalse(acceptSphText("+1.25"))
        assertFalse(acceptSphText("1.255"))
        assertFalse(acceptSphText("100"))
        assertFalse(acceptSphText("abc"))

        assertTrue(acceptCylText("0.50"))
        assertTrue(acceptCylText("10.00"))
        assertTrue(acceptCylText("10."))
        assertTrue(acceptCylText(""))
        assertFalse(acceptCylText("-0.50"))
        assertFalse(acceptCylText("+0.50"))
        assertFalse(acceptCylText("0.255"))
        assertFalse(acceptCylText("100"))
        assertFalse(acceptCylText("abc"))

        assertTrue(acceptAxisText("180"))
        assertTrue(acceptAxisText(""))
        assertFalse(acceptAxisText("abc"))
        assertFalse(acceptAxisText("1800"))

        assertTrue(acceptPdText("62.5"))
        assertTrue(acceptPdText(""))
        assertFalse(acceptPdText("62.55"))
        assertFalse(acceptPdText("ab"))

        assertTrue(acceptWeightText("18.5"))
        assertTrue(acceptWeightText("18.55"))
        assertTrue(acceptWeightText("100.00"))
        assertFalse(acceptWeightText("18.555"))
        assertFalse(acceptWeightText("abc"))

        assertTrue(acceptIndexText(""))
        assertTrue(acceptIndexText("1."))
        assertTrue(acceptIndexText("1.60"))
        assertFalse(acceptIndexText("1.605"))
        assertTrue(acceptIndexText("6"))
        assertFalse(acceptIndexText("16"))
    }

    // ---- 镜框尺寸（1.13.0）----

    @Test
    fun frameParams_formatAndSplit() {
        assertEquals("52□18-145", formatFrameParams("52", "18", "145"))
        assertEquals("52□-145", formatFrameParams("52", "", "145"))
        assertEquals("□18-", formatFrameParams("", "18", ""))
        assertNull(formatFrameParams("", "", ""))
        assertNull(formatFrameParams("  ", "", " "))

        val full = splitFrameParams("52□18-145")
        assertEquals("52", full.first)
        assertEquals("18", full.second)
        assertEquals("145", full.third)
        val partial = splitFrameParams("52□-145")
        assertEquals("52", partial.first)
        assertEquals("", partial.second)
        assertEquals("145", partial.third)
        val empty = splitFrameParams(null)
        assertEquals("", empty.first)
        assertEquals("", empty.second)
        assertEquals("", empty.third)
    }

    @Test
    fun frameParams_acceptAndValidate() {
        assertTrue(acceptFrameNumber(""))
        assertTrue(acceptFrameNumber("52"))
        assertTrue(acceptFrameNumber("1"))
        assertFalse(acceptFrameNumber("0"))
        assertFalse(acceptFrameNumber("1000"))
        assertFalse(acceptFrameNumber("5a"))
        assertFalse(acceptFrameNumber("-5"))

        assertNull(frameNumberError("", "镜框宽"))
        assertNull(frameNumberError("52", "镜框宽"))
        assertTrue(frameNumberError("abc", "镜框宽")!!.contains("正整数"))
        assertTrue(frameNumberError("0", "镜框宽")!!.contains("范围"))
        assertTrue(frameNumberError("1000", "镜腿长")!!.contains("范围"))
    }

    @Test
    fun validateGlasses_frameParamsRoundTripAndRejectInvalid() {
        val input = validGlassesInput().copy(frameWidth = "52", frameBridge = "18", frameTemple = "145")
        val result = validateGlassesInput(input)
        assertNotNull(result.draft)
        assertEquals("52□18-145", result.draft!!.frameParams)

        val empty = validateGlassesInput(validGlassesInput())
        assertNull(empty.draft!!.frameParams)

        val invalid = validateGlassesInput(validGlassesInput().copy(frameWidth = "abc"))
        assertNotNull(invalid.errors[OpticsField.FRAME_PARAMS])
        assertNull(invalid.draft)
    }
}
