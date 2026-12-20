package com.yue.health.feature.body

import com.yue.health.core.db.BodyPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BodyModelsTest {
    private fun presetFields(): List<BodyField> = BodyPreset.entries.mapIndexed { i, p ->
        BodyField(
            id = (i + 1).toLong(),
            preset = p,
            name = p.label,
            unit = p.unit,
            min = p.min,
            max = p.max,
            decimals = p.decimals,
            isPreset = true,
            sortOrder = p.sortOrder
        )
    }

    private fun customField(
        id: Long = 8,
        name: String = "臂围",
        unit: String = "cm",
        decimals: Int = 1
    ) = BodyField(id, null, name, unit, min = null, max = null, decimals = decimals, isPreset = false, sortOrder = 7)

    private fun val1(id: Long, fieldId: Long, date: String, value: Double, note: String? = null) =
        BodyValue(id, fieldId, LocalDate.parse(date), value, note)

    private val fields = presetFields()
    private val height = fields[0]   // id 1
    private val weight = fields[1]   // id 2
    private val waist = fields[3]    // id 4
    private val hip = fields[4]      // id 5
    private val calf = fields[6]     // id 7

    // ---- 输入校验 ----

    @Test
    fun parse_empty_isNullWithoutError() {
        assertEquals(null to null, parseFieldInput(weight, ""))
        assertEquals(null to null, parseFieldInput(weight, "   "))
    }

    @Test
    fun parse_valid_boundsInclusiveAndRounds() {
        assertEquals(20.0 to null, parseFieldInput(weight, "20"))
        assertEquals(300.0 to null, parseFieldInput(weight, "300"))
        assertEquals(80.0 to null, parseFieldInput(height, "80"))
        // 171.56 四舍五入到 1 位 → 171.6
        assertEquals(171.6 to null, parseFieldInput(height, "171.56"))
    }

    @Test
    fun parse_outOfRange_returnsError() {
        assertTrue(parseFieldInput(weight, "19.9").second!!.contains("20–300"))
        assertTrue(parseFieldInput(weight, "300.1").second!!.contains("范围"))
        assertTrue(parseFieldInput(height, "79").second != null)
        assertTrue(parseFieldInput(height, "251").second != null)
        assertTrue(parseFieldInput(calf, "9.9").second!!.contains("10–100"))
        assertTrue(parseFieldInput(calf, "100.1").second != null)
    }

    @Test
    fun parse_nonNumber_returnsError() {
        assertEquals("请输入数字", parseFieldInput(weight, "abc").second)
        assertEquals("请输入数字", parseFieldInput(weight, "1.2.3").second)
    }

    @Test
    fun parse_customField_withoutRange_validatesBasicBounds() {
        val arm = customField(decimals = 2)
        assertEquals(30.56 to null, parseFieldInput(arm, "30.556")) // 四舍五入保留 2 位
        assertEquals(0.0 to null, parseFieldInput(arm, "0"))
        assertTrue(parseFieldInput(arm, "-1").second != null)
        assertEquals("请输入数字", parseFieldInput(arm, "x").second)
        assertTrue(parseFieldInput(arm, "200000").second != null)
    }

    // ---- 自定义字段校验 ----

    @Test
    fun validateNewField_rules() {
        assertEquals("请输入字段名称", validateNewField("  ", "cm", 1, fields))
        assertEquals("请输入单位", validateNewField("臂围", " ", 1, fields))
        assertTrue(validateNewField("这是一个超过十个字的字段名", "cm", 1, fields)!!.contains("10"))
        assertTrue(validateNewField("臂围", "很长很长的单位", 1, fields)!!.contains("6"))
        assertTrue(validateNewField("臂围", "cm", 3, fields)!!.contains("小数位"))
        assertTrue(validateNewField(" 体重 ", "kg", 1, fields)!!.contains("同名"))
        assertNull(validateNewField("臂围", "cm", 1, fields))
    }

    // ---- 最新值 / 变化 ----

    @Test
    fun lastTwoFieldValues_isolatesFieldsAndSortsDesc() {
        val values = listOf(
            val1(3, weight.id, "2026-12-10", 60.0),
            val1(2, height.id, "2026-12-08", 160.0),
            val1(1, weight.id, "2026-12-01", 61.2)
        )
        assertEquals(60.0 to 61.2, lastTwoFieldValues(values, weight.id))
        assertEquals(160.0 to null, lastTwoFieldValues(values, height.id))
        assertEquals(null to null, lastTwoFieldValues(values, calf.id))
    }

    @Test
    fun latestValuesByField_onlyOwnFieldValues() {
        val values = listOf(
            val1(1, weight.id, "2026-12-01", 61.0),
            val1(2, weight.id, "2026-12-10", 60.0),
            val1(3, height.id, "2026-12-05", 160.0),
            val1(4, customField().id, "2026-12-11", 28.0)
        )
        val map = latestValuesByField(fields + customField(), values)
        assertEquals(60.0, map[weight.id])
        assertEquals(160.0, map[height.id])
        assertEquals(null, map[waist.id])
        assertEquals(28.0, map[8L])
    }

    @Test
    fun formatDelta_states() {
        assertEquals("持平", formatDelta(weight, 60.0, 60.0))
        assertEquals("持平", formatDelta(weight, 60.02, 59.98)) // 差值 < 0.05
        assertEquals("▲ 0.5", formatDelta(weight, 60.5, 60.0))
        assertEquals("▼ 1.2", formatDelta(weight, 58.8, 60.0))
        assertNull(formatDelta(weight, 60.0, null))
        // 自定义字段 2 位小数
        assertEquals("▲ 0.25", formatDelta(customField(decimals = 2), 30.25, 30.0))
    }

    // ---- 派生指标 ----

    @Test
    fun bmi_usesLatestHeightAndWeightFromIndependentValues() {
        val values = listOf(
            val1(4, weight.id, "2026-12-10", 55.0),
            val1(3, height.id, "2026-12-05", 160.0),
            val1(1, weight.id, "2026-12-01", 70.0),
            val1(2, height.id, "2026-11-01", 170.0)
        )
        // 最新身高 160、最新体重 55 → 55 / 1.6² = 21.484
        val bmi = bodyBmi(fields, values)!!
        assertEquals(21.48, bmi, 0.01)
        assertEquals("21.5", formatBmi(bmi))
        assertNull(bodyBmi(fields, values.filter { it.fieldId == weight.id }))
        assertNull(bodyBmi(fields, emptyList()))
    }

    @Test
    fun whr_usesLatestWaistAndHipFromIndependentValues() {
        val values = listOf(
            val1(3, waist.id, "2026-12-10", 68.0),
            val1(2, hip.id, "2026-12-08", 90.0),
            val1(1, waist.id, "2026-12-01", 70.0)
        )
        val whr = bodyWhr(fields, values)!!
        assertEquals(68.0 / 90.0, whr, 1e-9)
        assertEquals("0.76", formatWhr(whr))
        assertNull(bodyWhr(fields, values.filter { it.fieldId == waist.id }))
    }

    // ---- 趋势 ----

    @Test
    fun trendPoints_filtersByFieldRangeAndSortsAsc() {
        val today = LocalDate.parse("2026-12-17")
        val values = listOf(
            val1(5, weight.id, "2026-12-10", 60.0),
            val1(4, weight.id, "2026-12-10", 59.5),
            val1(3, weight.id, "2026-11-01", 61.0), // 30 天窗口外（11-18 起）
            val1(2, height.id, "2026-12-01", 170.0),
            val1(1, weight.id, "2026-09-01", 62.0)  // 90 天窗口外（09-19 起）
        )
        val d30 = trendPoints(values, weight.id, today, TrendRange.D30)
        assertEquals(listOf(LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-10")), d30.map { it.date })
        assertEquals(listOf(59.5, 60.0), d30.map { it.value })

        val d90 = trendPoints(values, weight.id, today, TrendRange.D90)
        assertEquals(listOf(61.0, 59.5, 60.0), d90.map { it.value })

        val all = trendPoints(values, weight.id, today, TrendRange.ALL)
        assertEquals(4, all.size)
        assertEquals(62.0, all.first().value, 1e-9)

        assertTrue(trendPoints(values, calf.id, today, TrendRange.ALL).isEmpty())
    }

    @Test
    fun trendValues_onlyOwnField_desc() {
        val today = LocalDate.parse("2026-12-17")
        val values = listOf(
            val1(3, weight.id, "2026-12-10", 60.0),
            val1(2, height.id, "2026-12-05", 170.0),
            val1(1, weight.id, "2026-11-01", 61.0)
        )
        val list = trendValues(values, weight.id, today, TrendRange.D30)
        assertEquals(listOf(3L), list.map { it.id })
        val all = trendValues(values, weight.id, today, TrendRange.ALL)
        assertEquals(listOf(3L, 1L), all.map { it.id })
        // 身高记录不会出现在体重历史里
        assertEquals(listOf(2L), trendValues(values, height.id, today, TrendRange.ALL).map { it.id })
    }

    @Test
    fun rangeBoundary_inclusive() {
        val today = LocalDate.parse("2026-12-17")
        val edge = today.minusDays(29) // 11-18
        val values = listOf(val1(1, weight.id, edge.toString(), 60.0))
        assertEquals(1, trendPoints(values, weight.id, today, TrendRange.D30).size)
        val before = listOf(val1(1, weight.id, today.minusDays(30).toString(), 60.0))
        assertFalse(trendPoints(before, weight.id, today, TrendRange.D30).isNotEmpty())
    }

    @Test
    fun sheet_single_field_only_lists_and_prefills_that_metric() {
        val date = LocalDate.parse("2026-12-19")
        val values = listOf(
            val1(1, weight.id, "2026-12-19", 68.2, "体重新备注"),
            val1(2, height.id, "2026-12-19", 165.0, "身高备注")
        )
        // 单项模式：只展示体重，不带出身高
        assertEquals(listOf(weight.id), bodySheetFields(fields, weight.id).map { it.id })
        assertEquals(mapOf(weight.id to "68.2"), bodySheetPrefill(fields, values, date, weight.id))
        assertEquals("体重新备注", bodySheetNote(fields, values, date, weight.id))
        assertTrue(bodySheetHasExisting(fields, values, date, weight.id))
        // 全部模式：全部字段 + 当天任一备注
        assertEquals(fields.size, bodySheetFields(fields, null).size)
        assertEquals("68.2", bodySheetPrefill(fields, values, date, null)[weight.id])
        assertEquals(height.format(165.0), bodySheetPrefill(fields, values, date, null)[height.id])
    }

    @Test
    fun sheet_single_field_without_record_is_blank_and_not_existing() {
        val date = LocalDate.parse("2026-12-19")
        val values = listOf(val1(1, height.id, "2026-12-19", 165.0))
        assertEquals(mapOf(weight.id to ""), bodySheetPrefill(fields, values, date, weight.id))
        assertEquals("", bodySheetNote(fields, values, date, weight.id))
        assertFalse(bodySheetHasExisting(fields, values, date, weight.id))
    }

    @Test
    fun sheet_blank_error_names_single_metric_and_keeps_generic_for_all() {
        assertEquals("请填写体重；如需删除请到趋势页删除", bodySheetBlankError(fields, weight.id))
        assertEquals("至少填写一项数值；如需删除请到趋势页删除对应字段", bodySheetBlankError(fields, null))
    }

    @Test
    fun bmi_level_follows_china_adult_standard_on_displayed_value() {
        // 边界：18.4 偏低、18.5 正常、23.9 正常、24.0 偏高
        assertEquals(BmiLevel.LOW, bmiLevel(18.4))
        assertEquals(BmiLevel.NORMAL, bmiLevel(18.5))
        assertEquals(BmiLevel.NORMAL, bmiLevel(23.9))
        assertEquals(BmiLevel.HIGH, bmiLevel(24.0))
        // 与界面一致，按显示到 1 位小数后的值判定
        assertEquals("18.5", formatBmi(18.46))
        assertEquals(BmiLevel.NORMAL, bmiLevel(18.46))
        assertEquals("23.9", formatBmi(23.94))
        assertEquals(BmiLevel.NORMAL, bmiLevel(23.94))
        assertEquals("24.0", formatBmi(23.96))
        assertEquals(BmiLevel.HIGH, bmiLevel(23.96))
        // 正常范围文案
        assertEquals("18.5–23.9", BMI_NORMAL_RANGE)
        assertEquals("偏低", BmiLevel.LOW.label)
        assertEquals("正常", BmiLevel.NORMAL.label)
        assertEquals("偏高", BmiLevel.HIGH.label)
    }
}
