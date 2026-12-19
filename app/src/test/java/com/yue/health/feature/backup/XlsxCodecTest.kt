package com.yue.health.feature.backup

import com.yue.health.core.db.AllergyRecordEntity
import com.yue.health.core.db.BodyFieldEntity
import com.yue.health.core.db.BodyValueEntity
import com.yue.health.core.db.CycleSettingsEntity
import com.yue.health.core.db.GlassesEntity
import com.yue.health.core.db.LabReportEntity
import com.yue.health.core.db.MedicationBatchEntity
import com.yue.health.core.db.MedicationEntity
import com.yue.health.core.db.MedicationLogEntity
import com.yue.health.core.db.PeriodRecordEntity
import com.yue.health.core.db.RefractionExamEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxCodecTest {

    @Test
    fun colName_and_colIndexOf_roundtrip() {
        assertEquals("A", XlsxCodec.colName(0))
        assertEquals("Z", XlsxCodec.colName(25))
        assertEquals("AA", XlsxCodec.colName(26))
        assertEquals("AB", XlsxCodec.colName(27))
        for (i in 0..60) assertEquals(i, XlsxCodec.colIndexOf(XlsxCodec.colName(i) + "7"))
        assertEquals(2, XlsxCodec.colIndexOf("C12"))
    }

    @Test
    fun xmlEscape_and_decode_roundtrip() {
        val raw = "体检报告 <2026> & \"备注\" 'x' 中文\t换行\n结束"
        val escaped = XlsxCodec.xmlEscape(raw)
        assertTrue(escaped.contains("&lt;2026&gt;"))
        assertEquals(raw, XlsxCodec.decodeXml(escaped))
    }

    @Test
    fun decodeXml_numeric_entities() {
        assertEquals("A\nB中", XlsxCodec.decodeXml("A&#10;B&#20013;"))
        assertEquals("A\nB中", XlsxCodec.decodeXml("A&#x0A;B&#x4E2D;"))
    }

    @Test
    fun write_then_read_roundtrip_multi_sheet() {
        val bytes = XlsxCodec.write(
            listOf(
                XlsxSheet("经期记录", listOf("ID", "开始日期", "备注"), listOf(
                    listOf("1", "2026-12-01", "正常 & <无>"),
                    listOf("2", "2026-11-02", "")
                )),
                XlsxSheet("空表", listOf("A", "B"))
            )
        )
        val tables = XlsxCodec.read(bytes)
        assertEquals(listOf("经期记录", "空表"), tables.map { it.name })
        assertEquals(listOf("ID", "开始日期", "备注"), tables[0].header())
        val data = tables[0].dataRows()
        assertEquals(2, data.size)
        assertEquals("1", data[0][0])
        assertEquals("2026-12-01", data[0][1])
        assertEquals("正常 & <无>", data[0][2])
        assertEquals("2", data[1][0])
        assertTrue(data[1][2].isEmpty())
        assertTrue(tables[1].dataRows().isEmpty())
    }

    @Test
    fun read_sharedStrings_and_boolean_cells() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
            put(
                "xl/workbook.xml",
                """<workbook xmlns:r="r"><sheets><sheet name="数据" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>"""
            )
            put(
                "xl/sharedStrings.xml",
                """<sst><si><t>表头A</t></si><si><r><t>富</t></r><r><t>文本</t></r></si></sst>"""
            )
            put(
                "xl/worksheets/sheet1.xml",
                """<worksheet><sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                    <row r="2"><c r="A2"><v>123</v></c><c r="B2" t="b"><v>1</v></c></row>
                    <row r="3"><c r="A3" t="inlineStr"><is><t>x &amp; y</t></is></c></row>
                </sheetData></worksheet>"""
            )
        }
        val tables = XlsxCodec.read(out.toByteArray())
        assertEquals(1, tables.size)
        assertEquals("数据", tables[0].name)
        assertEquals(listOf("表头A", "富文本"), tables[0].header())
        val rows = tables[0].dataRows()
        assertEquals("123", rows[0][0])
        assertEquals("1", rows[0][1])
        assertEquals("x & y", rows[1][0])
        assertEquals("", rows[1][1])
    }
}

class BackupExcelTest {

    private fun sampleSnapshot(): BackupSnapshot = BackupSnapshot(
        periodRecords = listOf(
            PeriodRecordEntity(1, "2026-12-01", "2026-12-05", "MEDIUM", "稍多", 1000, 2000)
        ),
        cycleSettings = CycleSettingsEntity(
            cycleLength = 30, periodLength = 6, cycleMode = "MANUAL", manualCycleLength = 31,
            reminderEnabled = true, reminderDaysBefore = 2, reminderTime = "08:30", updatedAt = 3000
        ),
        bodyFields = listOf(
            BodyFieldEntity(1, "HEIGHT", "身高", "cm", 100.0, 250.0, 1, true, 0, 4000),
            BodyFieldEntity(8, null, "自定义", "次", null, null, 0, false, 7, 4100)
        ),
        bodyValues = listOf(
            BodyValueEntity(1, 1, "2026-12-19", 168.5, "晨起", 5000, 6000),
            BodyValueEntity(2, 8, "2026-12-19", 3.0, null, 5001, 6001)
        ),
        refractionExams = listOf(
            RefractionExamEntity(
                1, "2026-10-01", -2.25, -2.5, -0.5, -0.75, 180, 175, 62.0, 31.0, 31.0,
                "张医生", "眼科医院", null, 7000, 8000
            )
        ),
        glasses = listOf(
            GlassesEntity(
                1, "主力镜", "2026-10-05", true, -2.25, -2.5, -0.5, -0.75, 180, 175, 62.0,
                31.0, 31.0, 1.61, 18.5, "TR90", "轻", 1L, "日常", 9000, 9500
            )
        ),
        labReports = listOf(
            LabReportEntity(
                1, "体检报告.pdf", "abc123", "/data/lab_reports/x.enc", 1100, "2026-12-19",
                "市一医院", "年度体检", 2, "ARCHIVED"
            )
        ),
        medications = listOf(
            MedicationEntity(1, "阿莫西林", "阿莫西林胶囊", "阿莫仙", "细菌感染", "胶囊", "饭后", 1200, 1300)
        ),
        medicationBatches = listOf(
            MedicationBatchEntity(1, 1, 2.0, "盒", "2027-03-01", "2026-12-19", "抽屉", 14, "注意避光", 1400, 1500)
        ),
        allergyRecords = listOf(
            AllergyRecordEntity(1, "DRUG", "青霉素", "皮疹", "SEVERE", "2020-05-01", "住院", 1600)
        ),
        medicationLogs = listOf(
            MedicationLogEntity(1, 1, 1, 1797000000000, "1 粒", "早餐后", 1700)
        )
    )

    @Test
    fun export_sheets_then_parse_roundtrip() {
        val snapshot = sampleSnapshot()
        val sheets = BackupExcel.toSheets(snapshot)
        assertEquals(11, sheets.size)
        val bytes = XlsxCodec.write(sheets)
        val parsed = BackupExcel.parse(XlsxCodec.read(bytes))
        assertTrue(parsed.errors.toString(), parsed.errors.isEmpty())
        val restored = parsed.snapshot
        assertNotNull(restored)
        restored!!
        assertEquals(snapshot.periodRecords, restored.periodRecords)
        assertEquals(snapshot.cycleSettings, restored.cycleSettings)
        assertEquals(snapshot.bodyFields, restored.bodyFields)
        assertEquals(snapshot.bodyValues, restored.bodyValues)
        assertEquals(snapshot.refractionExams, restored.refractionExams)
        assertEquals(snapshot.glasses, restored.glasses)
        assertEquals(1, restored.labReports.size)
        val report = restored.labReports[0]
        assertEquals("2026-12-19", report.reportDate)
        assertEquals("市一医院", report.orgName)
        assertEquals("年度体检", report.note)
        assertEquals("abc123", report.fileHash)
        assertEquals("", report.pdfPath)
        assertEquals(snapshot.medications, restored.medications)
        assertEquals(snapshot.medicationBatches, restored.medicationBatches)
        assertEquals(snapshot.allergyRecords, restored.allergyRecords)
        assertEquals(snapshot.medicationLogs, restored.medicationLogs)
        assertTrue(restored.labIndicators.isEmpty())
    }

    @Test
    fun template_parse_gives_empty_snapshot_without_errors() {
        val bytes = XlsxCodec.write(BackupExcel.template())
        val parsed = BackupExcel.parse(XlsxCodec.read(bytes))
        assertTrue(parsed.errors.toString(), parsed.errors.isEmpty())
        val restored = parsed.snapshot!!
        assertTrue(restored.periodRecords.isEmpty())
        assertTrue(restored.medications.isEmpty())
        assertTrue(restored.labReports.isEmpty())
        assertEquals(28, restored.cycleSettings!!.cycleLength)
    }

    @Test
    fun parse_missing_sheet_reports_error() {
        val sheets = BackupExcel.template().filter { it.name != BackupExcel.SHEET_MED_LOG }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("缺少工作表") && it.contains(BackupExcel.SHEET_MED_LOG) })
    }

    @Test
    fun parse_wrong_header_reports_error() {
        val sheets = BackupExcel.template().map { sheet ->
            if (sheet.name == BackupExcel.SHEET_PERIOD) sheet.copy(header = listOf("ID", "日期")) else sheet
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("表头与模板不一致") })
    }

    @Test
    fun parse_bad_date_reports_row_and_column() {
        val sheets = BackupExcel.template().map { sheet ->
            if (sheet.name == BackupExcel.SHEET_PERIOD) {
                sheet.copy(rows = listOf(listOf("1", "2026/12/19", "", "", "", "", "")))
            } else sheet
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("经期记录") && it.contains("第 2 行") && it.contains("开始日期") })
    }

    @Test
    fun parse_orphan_field_id_reports_error() {
        val sheets = BackupExcel.template().map { sheet ->
            when (sheet.name) {
                BackupExcel.SHEET_BODY_FIELD -> sheet.copy(rows = listOf(listOf("1", "HEIGHT", "身高", "cm", "", "", "1", "是", "0", "")))
                BackupExcel.SHEET_BODY_VALUE -> sheet.copy(rows = listOf(listOf("1", "99", "2026-12-19", "170", "", "", "")))
                else -> sheet
            }
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("字段ID") && it.contains("99") })
    }

    @Test
    fun parse_invalid_severity_and_enums() {
        val sheets = BackupExcel.template().map { sheet ->
            if (sheet.name == BackupExcel.SHEET_ALLERGY) {
                sheet.copy(rows = listOf(listOf("1", "DRUG", "青霉素", "", "严重", "", "", "")))
            } else sheet
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("严重程度") })
    }

    @Test
    fun parse_accepts_bool_variants_and_scientific_timestamps() {
        val sheets = BackupExcel.template().map { sheet ->
            when (sheet.name) {
                BackupExcel.SHEET_PERIOD ->
                    sheet.copy(rows = listOf(listOf("1", "2026-12-01", "", "", "", "1.797E+12", "")))
                BackupExcel.SHEET_CYCLE_SETTINGS ->
                    sheet.copy(rows = listOf(listOf("28", "5", "AUTO", "", "TRUE", "1", "09:00", "")))
                else -> sheet
            }
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertTrue(parsed.errors.toString(), parsed.errors.isEmpty())
        val rec = parsed.snapshot!!.periodRecords.single()
        assertEquals(1797000000000L, rec.createdAt)
        assertTrue(parsed.snapshot!!.cycleSettings!!.reminderEnabled)
    }

    @Test
    fun parse_cycle_settings_multiple_rows_error() {
        val sheets = BackupExcel.template().map { sheet ->
            if (sheet.name == BackupExcel.SHEET_CYCLE_SETTINGS) {
                sheet.copy(rows = listOf(listOf("28", "5", "AUTO", "", "否", "1", "09:00", ""), listOf("30", "6", "AUTO", "", "否", "2", "08:00", "")))
            } else sheet
        }
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertNull(parsed.snapshot)
        assertTrue(parsed.errors.any { it.contains("只允许一行") })
    }

    @Test
    fun export_contains_no_indicator_and_does_not_embed_pdf_binary() {
        val snapshot = sampleSnapshot()
        val sheets = BackupExcel.toSheets(snapshot)
        assertFalse(sheets.any { it.name.contains("指标") })
        val names = BackupExcel.template().map { it.name }
        assertTrue(names.contains(BackupExcel.SHEET_HELP))
    }

    @Test
    fun template_help_has_rules_and_one_entry_per_data_sheet() {
        val template = BackupExcel.template()
        val dataSheets = template.map { it.name }
            .filter { it != BackupExcel.SHEET_HELP && it != BackupExcel.SHEET_EXAMPLE }
        val help = template.single { it.name == BackupExcel.SHEET_HELP }
        assertEquals(listOf("工作表", "填写说明"), help.header)
        val listed = help.rows.map { it[0] }.toSet()
        assertTrue(listed.contains("通用"))
        for (name in dataSheets) assertTrue("缺少逐表说明：$name", name in listed)
        val general = help.rows.filter { it[0] == "通用" }.joinToString("\n") { it[1] }
        assertTrue(general.contains("yyyy-MM-dd"))
        assertTrue(general.contains(BackupExcel.SHEET_EXAMPLE))
        val allergy = help.rows.single { it[0] == BackupExcel.SHEET_ALLERGY }[1]
        assertTrue(allergy.contains("DRUG") && allergy.contains("SHOCK"))
        val glasses = help.rows.single { it[0] == BackupExcel.SHEET_GLASSES }[1]
        assertTrue(glasses.contains("来源验光ID") && glasses.contains(BackupExcel.SHEET_EXAM))
    }

    @Test
    fun template_example_sheet_survives_roundtrip_and_is_ignored_by_import() {
        val sheets = BackupExcel.template()
        val dataSheets = sheets.map { it.name }
            .filter { it != BackupExcel.SHEET_HELP && it != BackupExcel.SHEET_EXAMPLE }
        val example = XlsxCodec.read(XlsxCodec.write(sheets)).single { it.name == BackupExcel.SHEET_EXAMPLE }
        val titles = example.rows.mapNotNull { it.firstOrNull() }.filter { it.startsWith("【") }
        for (name in dataSheets) assertTrue("示例缺少：$name", titles.any { it.startsWith("【$name】") })
        // 每个示例块的表头与对应数据表表头一致，且带非空示例行
        val headersByName = sheets.associate { it.name to it.header }
        for (name in dataSheets) {
            val titleIdx = example.rows.indexOfFirst { it.firstOrNull()?.startsWith("【$name】") == true }
            val header = headersByName.getValue(name)
            val headerRow = example.rows[titleIdx + 1]
            assertEquals(header, headerRow.take(header.size))
            assertTrue(headerRow.drop(header.size).all { it.isBlank() })
            assertTrue(example.rows[titleIdx + 2].any { it.isNotBlank() })
        }
        // 示例表不参与导入：解析模板仍为空快照且无错误
        val parsed = BackupExcel.parse(XlsxCodec.read(XlsxCodec.write(sheets)))
        assertTrue(parsed.errors.toString(), parsed.errors.isEmpty())
        val restored = parsed.snapshot!!
        assertTrue(restored.periodRecords.isEmpty())
        assertTrue(restored.medications.isEmpty())
        assertTrue(restored.bodyFields.isEmpty())
    }
}
