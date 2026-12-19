package com.yue.health.feature.backup

import com.yue.health.core.db.AllergyRecordEntity
import com.yue.health.core.db.BodyFieldEntity
import com.yue.health.core.db.BodyValueEntity
import com.yue.health.core.db.CycleSettingsEntity
import com.yue.health.core.db.GlassesEntity
import com.yue.health.core.db.LabIndicatorEntity
import com.yue.health.core.db.LabReportEntity
import com.yue.health.core.db.MedicationBatchEntity
import com.yue.health.core.db.MedicationEntity
import com.yue.health.core.db.MedicationLogEntity
import com.yue.health.core.db.PeriodRecordEntity
import com.yue.health.core.db.RefractionExamEntity
import java.time.LocalDate
import java.util.Locale

/** 全部结构化数据的快照（备份 JSON / Excel / WebDAV 共用；不含词典与单位换算这类资产 seed）。 */
data class BackupSnapshot(
    val periodRecords: List<PeriodRecordEntity> = emptyList(),
    val cycleSettings: CycleSettingsEntity? = null,
    val bodyFields: List<BodyFieldEntity> = emptyList(),
    val bodyValues: List<BodyValueEntity> = emptyList(),
    val refractionExams: List<RefractionExamEntity> = emptyList(),
    val glasses: List<GlassesEntity> = emptyList(),
    val labReports: List<LabReportEntity> = emptyList(),
    val labIndicators: List<LabIndicatorEntity> = emptyList(),
    val medications: List<MedicationEntity> = emptyList(),
    val medicationBatches: List<MedicationBatchEntity> = emptyList(),
    val allergyRecords: List<AllergyRecordEntity> = emptyList(),
    val medicationLogs: List<MedicationLogEntity> = emptyList()
) {
    fun totalRows(): Int = periodRecords.size + (if (cycleSettings != null) 1 else 0) +
        bodyFields.size + bodyValues.size + refractionExams.size + glasses.size +
        labReports.size + labIndicators.size + medications.size + medicationBatches.size +
        allergyRecords.size + medicationLogs.size

    fun isEmpty(): Boolean = totalRows() == 0
}

/** Excel 覆盖导入结果：任一校验错误时 snapshot 为 null，且不改动数据库。 */
data class ExcelParseResult(
    val snapshot: BackupSnapshot?,
    val errors: List<String>
)

/**
 * Excel 表格模板与数据映射（v1.10.0）：
 * - 一个模块一个工作表；
 * - **不包含 PDF 文件**，体检报告仅导出元数据（体检日期 / 机构 / 备注 / 页数 / 文件名 / 哈希等）；
 * - 导入仅支持本模板的覆盖导入（表名与表头必须一致）。
 */
object BackupExcel {

    const val SHEET_PERIOD = "经期记录"
    const val SHEET_CYCLE_SETTINGS = "周期设置"
    const val SHEET_BODY_FIELD = "身体字段"
    const val SHEET_BODY_VALUE = "身体记录"
    const val SHEET_EXAM = "验光记录"
    const val SHEET_GLASSES = "眼镜"
    const val SHEET_LAB_REPORT = "体检报告"
    const val SHEET_MEDICATION = "药品"
    const val SHEET_MED_BATCH = "药品批次"
    const val SHEET_ALLERGY = "过敏记录"
    const val SHEET_MED_LOG = "用药日志"
    const val SHEET_HELP = "填写说明"
    const val SHEET_EXAMPLE = "填写示例"

    val H_PERIOD = listOf("ID", "开始日期", "结束日期", "经量", "备注", "创建时间", "更新时间")
    val H_CYCLE_SETTINGS = listOf(
        "周期长度", "经期长度", "周期模式", "手动周期长度", "提醒开启", "提前天数", "提醒时间", "更新时间"
    )
    val H_BODY_FIELD = listOf("ID", "预设键", "名称", "单位", "最小值", "最大值", "小数位", "是否预设", "排序", "创建时间")
    val H_BODY_VALUE = listOf("ID", "字段ID", "日期", "数值", "备注", "创建时间", "更新时间")
    val H_EXAM = listOf(
        "ID", "检查日期", "左球镜", "右球镜", "左柱镜", "右柱镜", "左轴位", "右轴位",
        "瞳距", "左瞳距", "右瞳距", "验光师", "机构", "备注", "创建时间", "更新时间"
    )
    val H_GLASSES = listOf(
        "ID", "名称", "购买日期", "是否当前", "左球镜", "右球镜", "左柱镜", "右柱镜", "左轴位", "右轴位",
        "瞳距", "左瞳距", "右瞳距", "折射率", "重量g", "镜架材质", "镜架备注", "来源验光ID", "备注",
        "创建时间", "更新时间"
    )
    val H_LAB_REPORT = listOf(
        "ID", "体检日期", "体检机构", "备注", "页数", "文件名", "文件SHA256", "导入时间", "解析状态"
    )
    val H_MEDICATION = listOf("ID", "名称", "通用名", "商品名", "用途", "剂型", "备注", "创建时间", "更新时间")
    val H_MED_BATCH = listOf(
        "ID", "药物ID", "数量", "单位", "有效期", "购买日期", "存放位置", "提醒提前天数", "备注", "创建时间", "更新时间"
    )
    val H_ALLERGY = listOf("ID", "类型", "过敏原", "反应", "严重程度", "确认日期", "备注", "创建时间")
    val H_MED_LOG = listOf("ID", "药物ID", "批次ID", "服药时间", "剂量", "备注", "创建时间")

    private val REQUIRED_SHEETS: List<Pair<String, List<String>>> = listOf(
        SHEET_PERIOD to H_PERIOD,
        SHEET_CYCLE_SETTINGS to H_CYCLE_SETTINGS,
        SHEET_BODY_FIELD to H_BODY_FIELD,
        SHEET_BODY_VALUE to H_BODY_VALUE,
        SHEET_EXAM to H_EXAM,
        SHEET_GLASSES to H_GLASSES,
        SHEET_LAB_REPORT to H_LAB_REPORT,
        SHEET_MEDICATION to H_MEDICATION,
        SHEET_MED_BATCH to H_MED_BATCH,
        SHEET_ALLERGY to H_ALLERGY,
        SHEET_MED_LOG to H_MED_LOG
    )

    // ---------------- 导出 ----------------

    fun toSheets(snapshot: BackupSnapshot): List<XlsxSheet> = listOf(
        XlsxSheet(SHEET_PERIOD, H_PERIOD, snapshot.periodRecords.map {
            listOf(
                it.id.toString(), it.startDate, it.endDate.orEmpty(), it.flow.orEmpty(), it.note.orEmpty(),
                it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(
            SHEET_CYCLE_SETTINGS, H_CYCLE_SETTINGS,
            listOfNotNull(snapshot.cycleSettings).map {
                listOf(
                    it.cycleLength.toString(), it.periodLength.toString(), it.cycleMode,
                    it.manualCycleLength?.toString().orEmpty(), boolText(it.reminderEnabled),
                    it.reminderDaysBefore.toString(), it.reminderTime, it.updatedAt.toString()
                )
            }
        ),
        XlsxSheet(SHEET_BODY_FIELD, H_BODY_FIELD, snapshot.bodyFields.map {
            listOf(
                it.id.toString(), it.presetKey.orEmpty(), it.name, it.unit,
                fmtDouble(it.minValue), fmtDouble(it.maxValue), it.decimals.toString(),
                boolText(it.isPreset), it.sortOrder.toString(), it.createdAt.toString()
            )
        }),
        XlsxSheet(SHEET_BODY_VALUE, H_BODY_VALUE, snapshot.bodyValues.map {
            listOf(
                it.id.toString(), it.fieldId.toString(), it.date, fmtDouble(it.value),
                it.note.orEmpty(), it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(SHEET_EXAM, H_EXAM, snapshot.refractionExams.map {
            listOf(
                it.id.toString(), it.examDate, fmtDouble(it.leftSph), fmtDouble(it.rightSph),
                fmtDouble(it.leftCyl), fmtDouble(it.rightCyl), it.leftAxis?.toString().orEmpty(),
                it.rightAxis?.toString().orEmpty(), fmtDouble(it.pd), fmtDouble(it.leftPd),
                fmtDouble(it.rightPd), it.optometrist.orEmpty(), it.org.orEmpty(), it.note.orEmpty(),
                it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(SHEET_GLASSES, H_GLASSES, snapshot.glasses.map {
            listOf(
                it.id.toString(), it.name.orEmpty(), it.purchaseDate.orEmpty(), boolText(it.isCurrent),
                fmtDouble(it.leftSph), fmtDouble(it.rightSph), fmtDouble(it.leftCyl), fmtDouble(it.rightCyl),
                it.leftAxis?.toString().orEmpty(), it.rightAxis?.toString().orEmpty(), fmtDouble(it.pd),
                fmtDouble(it.leftPd), fmtDouble(it.rightPd), fmtDouble(it.refractiveIndex),
                fmtDouble(it.weightG), it.frameMaterial.orEmpty(), it.frameNote.orEmpty(),
                it.sourceExamId?.toString().orEmpty(), it.note.orEmpty(),
                it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(SHEET_LAB_REPORT, H_LAB_REPORT, snapshot.labReports.map {
            listOf(
                it.id.toString(), it.reportDate, it.orgName, it.note, it.pageCount.toString(),
                it.fileName, it.fileHash, it.importAt.toString(), it.parseStatus
            )
        }),
        XlsxSheet(SHEET_MEDICATION, H_MEDICATION, snapshot.medications.map {
            listOf(
                it.id.toString(), it.name, it.genericName, it.brandName, it.usageDesc, it.dosageForm,
                it.note, it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(SHEET_MED_BATCH, H_MED_BATCH, snapshot.medicationBatches.map {
            listOf(
                it.id.toString(), it.medicationId.toString(), fmtDouble(it.quantity), it.unit,
                it.expiryDate, it.purchaseDate, it.storageLocation, it.remindDaysBefore.toString(),
                it.note, it.createdAt.toString(), it.updatedAt.toString()
            )
        }),
        XlsxSheet(SHEET_ALLERGY, H_ALLERGY, snapshot.allergyRecords.map {
            listOf(
                it.id.toString(), it.type, it.allergen, it.reaction, it.severity,
                it.confirmedDate, it.note, it.createdAt.toString()
            )
        }),
        XlsxSheet(SHEET_MED_LOG, H_MED_LOG, snapshot.medicationLogs.map {
            listOf(
                it.id.toString(), it.medicationId.toString(), it.batchId.toString(),
                it.takenAt.toString(), it.dose, it.note, it.createdAt.toString()
            )
        })
    )

    /** 模板「填写说明」逐表说明：第一列是工作表名（通用规则统一用「通用」），第二列是填写要点。 */
    private val HELP_ROWS: List<List<String>> = listOf(
        listOf("通用", "1. 请勿修改 11 张数据表的工作表名、表头文字与列顺序，也不要插入多余列；「$SHEET_HELP」和「$SHEET_EXAMPLE」两张辅助表不参与导入。"),
        listOf("通用", "2. 日期一律填文本 yyyy-MM-dd（如 2026-12-19）；若被 Excel/WPS 自动转成 2026/12/19，请在日期前加英文单引号（如 '2026-12-19）强制为文本。"),
        listOf("通用", "3. 时间戳列（创建时间、更新时间、服药时间）填 13 位毫秒数（如 1767225600000），留空自动填当前时间。"),
        listOf("通用", "4. 是否类列填 是 / 否（也接受 TRUE、FALSE、1、0）。"),
        listOf("通用", "5. 可选列留空按默认值处理；某张表只保留表头 = 该模块数据被清空。"),
        listOf("通用", "6. 跨表引用（字段ID、药物ID、批次ID、来源验光ID）必须指向本文件对应表中已写明的正整数 ID，父表的 ID 请显式填写（不要留空靠自动编号）。"),
        listOf("通用", "7. 这是覆盖导入：先清空各模块现有数据再按表格恢复。推荐先在 App 里「导出 Excel」得到带现有数据的文件再修改，或先「导出备份压缩包」留底；Excel 不含 PDF，PDF 请用备份压缩包迁移。"),
        listOf("通用", "8. 每张表的示例行见「$SHEET_EXAMPLE」工作表，可直接复制。"),
        listOf(SHEET_PERIOD, "必填：开始日期。可选：ID（留空自动编号）、结束日期、经量（文本，如 轻/中/重）、备注、创建时间、更新时间。"),
        listOf(SHEET_CYCLE_SETTINGS, "整表最多 1 行，可整表留空使用默认值。可选：周期长度（默认 28）、经期长度（默认 5）、周期模式（AUTO / MANUAL，默认 AUTO）、手动周期长度、提醒开启（是/否，默认否）、提前天数（默认 1）、提醒时间（如 09:00，默认 09:00）、更新时间。"),
        listOf(SHEET_BODY_FIELD, "必填：名称。可选：ID（被身体记录引用时必须写）、预设键（HEIGHT / WEIGHT 等，自定义字段留空）、单位、最小值、最大值、小数位（默认 1）、是否预设、排序、创建时间。身体记录通过「字段ID」引用本表，从零手填时请保留 App 预设字段的 ID 与预设键（建议先导出 Excel 再改）。"),
        listOf(SHEET_BODY_VALUE, "必填：字段ID（必须是「$SHEET_BODY_FIELD」表中已写明的 ID）、日期、数值（数字）。可选：ID、备注、创建时间、更新时间。同一字段同一天只能有一条。"),
        listOf(SHEET_EXAM, "必填：检查日期、左球镜、右球镜、左柱镜、右柱镜、瞳距。球镜/柱镜填带符号数值（近视、柱镜为负数，如 -3.25 / -0.50）。可选：ID（被眼镜表「来源验光ID」引用时必须写）、左轴位、右轴位（整数）、左瞳距、右瞳距、验光师、机构、备注、创建时间、更新时间。"),
        listOf(SHEET_GLASSES, "必填：左球镜、右球镜、左柱镜、右柱镜、瞳距、重量g。可选：ID、名称、购买日期、是否当前（是/否，默认否）、左轴位、右轴位、左瞳距、右瞳距、折射率、镜架材质、镜架备注、来源验光ID（须为「$SHEET_EXAM」表中已写明的 ID）、备注、创建时间、更新时间。"),
        listOf(SHEET_LAB_REPORT, "必填：体检日期、文件名、文件SHA256。可选：ID、体检机构、备注、页数（整数）、导入时间、解析状态（留空即可，默认 ARCHIVED）。Excel 不含 PDF 文件：导入时按 文件SHA256 匹配本机已有的 PDF，匹配不到时仍会建档但没有 PDF。"),
        listOf(SHEET_MEDICATION, "必填：名称。可选：ID（被药品批次 / 用药日志引用时必须写）、通用名、商品名、用途、剂型、备注、创建时间、更新时间。"),
        listOf(SHEET_MED_BATCH, "必填：药物ID（必须是「$SHEET_MEDICATION」表中已写明的 ID）、有效期。可选：ID（被用药日志「批次ID」引用时必须写）、数量（默认 0）、单位、购买日期、存放位置、提醒提前天数、备注、创建时间、更新时间。"),
        listOf(SHEET_ALLERGY, "必填：类型、过敏原、严重程度。类型只能填 DRUG（药物）/ FOOD（食物）/ ENVIRONMENT（环境）/ OTHER（其他）；严重程度只能填 MILD（轻）/ MODERATE（中）/ SEVERE（重）/ SHOCK（过敏性休克）。可选：反应、确认日期、备注、创建时间。"),
        listOf(SHEET_MED_LOG, "必填：药物ID（必须是「$SHEET_MEDICATION」表中已写明的 ID）。可选：ID、批次ID（留空或 0 表示不关联；否则须为「$SHEET_MED_BATCH」表中已写明的 ID）、服药时间（毫秒时间戳，留空为当前时间）、剂量（文本，如 1 粒）、备注、创建时间。")
    )

    private fun exampleBlock(name: String, header: List<String>, vararg rows: List<String>): List<List<String>> =
        listOf(listOf("【$name】示例（数据行可直接复制到同名工作表，表头不要改）"), header) + rows.toList() + listOf(emptyList())

    /** 模板「填写示例」：每个数据表给一段示例（表头 + 示例行），纯参照，不参与导入。 */
    private val EXAMPLE_ROWS: List<List<String>> = buildList {
        addAll(exampleBlock(SHEET_PERIOD, H_PERIOD, listOf("1", "2026-12-01", "2026-12-05", "中", "", "", "")))
        addAll(exampleBlock(SHEET_CYCLE_SETTINGS, H_CYCLE_SETTINGS, listOf("28", "5", "AUTO", "", "是", "1", "09:00", "")))
        addAll(exampleBlock(SHEET_BODY_FIELD, H_BODY_FIELD, listOf("1", "WEIGHT", "体重", "kg", "20", "300", "2", "是", "1", "")))
        addAll(exampleBlock(SHEET_BODY_VALUE, H_BODY_VALUE, listOf("1", "1", "2026-12-19", "68.2", "", "", "")))
        addAll(exampleBlock(SHEET_EXAM, H_EXAM, listOf("1", "2026-11-20", "-3.25", "-3.00", "-0.50", "-0.75", "180", "175", "62", "31", "31", "", "示例眼科", "", "", "")))
        addAll(exampleBlock(SHEET_GLASSES, H_GLASSES, listOf("1", "日常眼镜", "2026-11-25", "是", "-3.25", "-3.00", "-0.50", "-0.75", "180", "175", "62", "31", "31", "1.60", "24.5", "TR90", "", "1", "", "", "")))
        addAll(exampleBlock(SHEET_LAB_REPORT, H_LAB_REPORT, listOf("1", "2026-11-18", "示例体检中心", "年度体检", "3", "report.pdf", "替换为真实SHA256", "", "")))
        addAll(exampleBlock(SHEET_MEDICATION, H_MEDICATION, listOf("1", "布洛芬缓释胶囊", "布洛芬", "芬必得", "退烧止痛", "胶囊", "", "", "")))
        addAll(exampleBlock(SHEET_MED_BATCH, H_MED_BATCH, listOf("1", "1", "24", "粒", "2027-06-30", "2026-12-01", "客厅药箱", "14", "", "", "")))
        addAll(exampleBlock(SHEET_ALLERGY, H_ALLERGY, listOf("1", "FOOD", "花生", "皮疹", "MODERATE", "2026-10-01", "", "")))
        addAll(exampleBlock(SHEET_MED_LOG, H_MED_LOG, listOf("1", "1", "1", "", "1 粒", "", "")))
    }

    /** 空白模板（表头 + 填写说明 + 填写示例），供用户填写后覆盖导入。 */
    fun template(): List<XlsxSheet> =
        REQUIRED_SHEETS.map { (name, header) -> XlsxSheet(name, header) } +
            XlsxSheet(SHEET_HELP, listOf("工作表", "填写说明"), HELP_ROWS) +
            XlsxSheet(SHEET_EXAMPLE, listOf("填写示例（本表不参与导入，仅供参照格式）"), EXAMPLE_ROWS)

    // ---------------- 导入解析（纯函数，可单测） ----------------

    private class RowError(message: String) : Exception(message)

    fun parse(tables: List<XlsxTable>): ExcelParseResult {
        val byName = tables.associateBy { it.name.trim() }
        val structural = mutableListOf<String>()
        for ((name, header) in REQUIRED_SHEETS) {
            val table = byName[name]
            if (table == null) {
                structural += "缺少工作表「$name」"
                continue
            }
            val actual = table.header().map { it.trim() }
            if (actual != header) {
                structural += "工作表「$name」的表头与模板不一致，请点击「下载 Excel 模板」使用最新模板"
            }
        }
        if (structural.isNotEmpty()) return ExcelParseResult(null, structural)

        val errors = mutableListOf<String>()
        val now = System.currentTimeMillis()
        val periodRecords = mutableListOf<PeriodRecordEntity>()
        var cycleSettings: CycleSettingsEntity? = null
        val bodyFields = mutableListOf<BodyFieldEntity>()
        val bodyValues = mutableListOf<BodyValueEntity>()
        val exams = mutableListOf<RefractionExamEntity>()
        val glasses = mutableListOf<GlassesEntity>()
        val labReports = mutableListOf<LabReportEntity>()
        val medications = mutableListOf<MedicationEntity>()
        val batches = mutableListOf<MedicationBatchEntity>()
        val allergies = mutableListOf<AllergyRecordEntity>()
        val logs = mutableListOf<MedicationLogEntity>()

        fun rowsOf(name: String): List<Pair<Int, Map<String, String>>> {
            val table = byName.getValue(name)
            val header = table.header().map { it.trim() }
            return table.dataRows().mapIndexed { idx, row ->
                // dataRows 会跳过全空行，这里按原表行号估算：直接顺序 +2 已足够定位（全空行无内容）
                val map = header.indices.associate { header[it] to row.getOrElse(it) { "" }.trim() }
                // 通过第 0 列的 ID 反推原行号不可靠；保留顺序号作为“第 N 条数据”
                (idx + 2) to map
            }
        }

        fun <T> eachRow(sheet: String, block: (rowNum: Int, cells: Map<String, String>) -> T?) {
            for ((rowNum, cells) in rowsOf(sheet)) {
                try {
                    val item = block(rowNum, cells)
                    @Suppress("UNCHECKED_CAST")
                    when (sheet) {
                        SHEET_PERIOD -> periodRecords.add(item as PeriodRecordEntity)
                        SHEET_CYCLE_SETTINGS -> cycleSettings = item as CycleSettingsEntity
                        SHEET_BODY_FIELD -> bodyFields.add(item as BodyFieldEntity)
                        SHEET_BODY_VALUE -> bodyValues.add(item as BodyValueEntity)
                        SHEET_EXAM -> exams.add(item as RefractionExamEntity)
                        SHEET_GLASSES -> glasses.add(item as GlassesEntity)
                        SHEET_LAB_REPORT -> labReports.add(item as LabReportEntity)
                        SHEET_MEDICATION -> medications.add(item as MedicationEntity)
                        SHEET_MED_BATCH -> batches.add(item as MedicationBatchEntity)
                        SHEET_ALLERGY -> allergies.add(item as AllergyRecordEntity)
                        SHEET_MED_LOG -> logs.add(item as MedicationLogEntity)
                    }
                } catch (e: RowError) {
                    errors += "「$sheet」第 $rowNum 行：${e.message}"
                } catch (e: Exception) {
                    errors += "「$sheet」第 $rowNum 行：${e.message ?: "数据无法解析"}"
                }
            }
        }

        fun err(msg: String): Nothing = throw RowError(msg)
        fun reqLong(cells: Map<String, String>, col: String): Long {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) err("「$col」不能为空")
            return raw.toLongOrNull() ?: err("「$col」应为整数：$raw")
        }
        fun optLong(cells: Map<String, String>, col: String, default: Long, allowZero: Boolean = true): Long {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) return default
            val v = parseNumberLike(raw)?.let { n ->
                if (n == n.toLong().toDouble()) n.toLong() else null
            } ?: err("「$col」应为整数：$raw")
            if (!allowZero && v == 0L) err("「$col」不能为 0")
            return v
        }
        fun reqDouble(cells: Map<String, String>, col: String): Double {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) err("「$col」不能为空")
            return raw.toDoubleOrNull() ?: err("「$col」应为数字：$raw")
        }
        fun optDouble(cells: Map<String, String>, col: String, default: Double?): Double? {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) return default
            return raw.toDoubleOrNull() ?: err("「$col」应为数字：$raw")
        }
        fun optInt(cells: Map<String, String>, col: String, default: Int?): Int? {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) return default
            val n = parseNumberLike(raw) ?: err("「$col」应为整数：$raw")
            if (n != n.toInt().toDouble()) err("「$col」应为整数：$raw")
            return n.toInt()
        }
        fun validDate(raw: String, col: String): String =
            try {
                LocalDate.parse(raw).toString()
            } catch (_: Exception) {
                err("「$col」日期格式应为 yyyy-MM-dd：$raw")
            }
        fun reqDate(cells: Map<String, String>, col: String): String {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) err("「$col」不能为空")
            return validDate(raw, col)
        }
        fun optDate(cells: Map<String, String>, col: String): String {
            val raw = cells[col].orEmpty()
            return if (raw.isEmpty()) "" else validDate(raw, col)
        }
        fun optText(cells: Map<String, String>, col: String): String? =
            cells[col].orEmpty().takeIf { it.isNotEmpty() }
        fun bool(cells: Map<String, String>, col: String, default: Boolean): Boolean {
            val raw = cells[col].orEmpty()
            if (raw.isEmpty()) return default
            return when (raw.lowercase(Locale.ROOT)) {
                "是", "true", "1", "y", "yes" -> true
                "否", "false", "0", "n", "no" -> false
                else -> err("「$col」请填「是」或「否」：$raw")
            }
        }

        // ---- 经期记录 ----
        eachRow(SHEET_PERIOD) { _, c ->
            PeriodRecordEntity(
                id = optLong(c, "ID", 0L),
                startDate = reqDate(c, "开始日期"),
                endDate = optText(c, "结束日期")?.let { validDate(it, "结束日期") },
                flow = optText(c, "经量"),
                note = optText(c, "备注"),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 周期设置（单行） ----
        val settingsRows = rowsOf(SHEET_CYCLE_SETTINGS)
        if (settingsRows.size > 1) {
            errors += "「$SHEET_CYCLE_SETTINGS」只允许一行数据，当前有 ${settingsRows.size} 行"
        } else if (settingsRows.isNotEmpty()) {
            val (_, c) = settingsRows.first()
            try {
                cycleSettings = CycleSettingsEntity(
                    id = 1,
                    cycleLength = optInt(c, "周期长度", 28)!!,
                    periodLength = optInt(c, "经期长度", 5)!!,
                    cycleMode = optText(c, "周期模式") ?: "AUTO",
                    manualCycleLength = optInt(c, "手动周期长度", null),
                    reminderEnabled = bool(c, "提醒开启", false),
                    reminderDaysBefore = optInt(c, "提前天数", 1)!!,
                    reminderTime = optText(c, "提醒时间") ?: "09:00",
                    updatedAt = optLong(c, "更新时间", now)
                )
            } catch (e: RowError) {
                errors += "「$SHEET_CYCLE_SETTINGS」第 2 行：${e.message}"
            }
        } else {
            cycleSettings = CycleSettingsEntity()
        }

        // ---- 身体字段 ----
        eachRow(SHEET_BODY_FIELD) { _, c ->
            val name = reqText(c, "名称")
            BodyFieldEntity(
                id = optLong(c, "ID", 0L),
                presetKey = optText(c, "预设键"),
                name = name,
                unit = c["单位"].orEmpty(),
                minValue = optDouble(c, "最小值", null),
                maxValue = optDouble(c, "最大值", null),
                decimals = optInt(c, "小数位", 1)!!,
                isPreset = bool(c, "是否预设", false),
                sortOrder = optInt(c, "排序", 0)!!,
                createdAt = optLong(c, "创建时间", now)
            )
        }

        // ---- 身体记录 ----
        val fieldIds = bodyFields.map { it.id }.filter { it > 0 }.toSet()
        eachRow(SHEET_BODY_VALUE) { _, c ->
            val fieldId = reqLong(c, "字段ID")
            if (fieldId !in fieldIds) err("「字段ID」$fieldId 在身体字段表中不存在")
            BodyValueEntity(
                id = optLong(c, "ID", 0L),
                fieldId = fieldId,
                date = reqDate(c, "日期"),
                value = reqDouble(c, "数值"),
                note = optText(c, "备注"),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 验光记录 ----
        eachRow(SHEET_EXAM) { _, c ->
            RefractionExamEntity(
                id = optLong(c, "ID", 0L),
                examDate = reqDate(c, "检查日期"),
                leftSph = reqDouble(c, "左球镜"),
                rightSph = reqDouble(c, "右球镜"),
                leftCyl = reqDouble(c, "左柱镜"),
                rightCyl = reqDouble(c, "右柱镜"),
                leftAxis = optInt(c, "左轴位", null),
                rightAxis = optInt(c, "右轴位", null),
                pd = reqDouble(c, "瞳距"),
                leftPd = optDouble(c, "左瞳距", null),
                rightPd = optDouble(c, "右瞳距", null),
                optometrist = optText(c, "验光师"),
                org = optText(c, "机构"),
                note = optText(c, "备注"),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 眼镜 ----
        val examIds = exams.map { it.id }.filter { it > 0 }.toSet()
        eachRow(SHEET_GLASSES) { _, c ->
            val sourceExamId = optLong(c, "来源验光ID", 0L).takeIf { it > 0 }
            if (sourceExamId != null && sourceExamId !in examIds) err("「来源验光ID」$sourceExamId 在验光记录表中不存在")
            GlassesEntity(
                id = optLong(c, "ID", 0L),
                name = optText(c, "名称"),
                purchaseDate = optText(c, "购买日期")?.let { validDate(it, "购买日期") },
                isCurrent = bool(c, "是否当前", false),
                leftSph = reqDouble(c, "左球镜"),
                rightSph = reqDouble(c, "右球镜"),
                leftCyl = reqDouble(c, "左柱镜"),
                rightCyl = reqDouble(c, "右柱镜"),
                leftAxis = optInt(c, "左轴位", null),
                rightAxis = optInt(c, "右轴位", null),
                pd = reqDouble(c, "瞳距"),
                leftPd = optDouble(c, "左瞳距", null),
                rightPd = optDouble(c, "右瞳距", null),
                refractiveIndex = optDouble(c, "折射率", null),
                weightG = reqDouble(c, "重量g"),
                frameMaterial = optText(c, "镜架材质"),
                frameNote = optText(c, "镜架备注"),
                sourceExamId = sourceExamId,
                note = optText(c, "备注"),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 体检报告（元数据，不含 PDF） ----
        eachRow(SHEET_LAB_REPORT) { _, c ->
            LabReportEntity(
                id = optLong(c, "ID", 0L),
                fileName = reqText(c, "文件名"),
                fileHash = reqText(c, "文件SHA256"),
                pdfPath = "",
                importAt = optLong(c, "导入时间", now),
                reportDate = reqDate(c, "体检日期"),
                orgName = c["体检机构"].orEmpty(),
                note = c["备注"].orEmpty(),
                pageCount = optInt(c, "页数", 0)!!,
                parseStatus = optText(c, "解析状态") ?: "ARCHIVED"
            )
        }

        // ---- 药品 ----
        eachRow(SHEET_MEDICATION) { _, c ->
            MedicationEntity(
                id = optLong(c, "ID", 0L),
                name = reqText(c, "名称"),
                genericName = c["通用名"].orEmpty(),
                brandName = c["商品名"].orEmpty(),
                usageDesc = c["用途"].orEmpty(),
                dosageForm = c["剂型"].orEmpty(),
                note = c["备注"].orEmpty(),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 药品批次 ----
        val medIds = medications.map { it.id }.filter { it > 0 }.toSet()
        eachRow(SHEET_MED_BATCH) { _, c ->
            val medId = reqLong(c, "药物ID")
            if (medId !in medIds) err("「药物ID」$medId 在药品表中不存在")
            MedicationBatchEntity(
                id = optLong(c, "ID", 0L),
                medicationId = medId,
                quantity = optDouble(c, "数量", 0.0)!!,
                unit = c["单位"].orEmpty(),
                expiryDate = reqDate(c, "有效期"),
                purchaseDate = optDate(c, "购买日期"),
                storageLocation = c["存放位置"].orEmpty(),
                remindDaysBefore = optInt(c, "提醒提前天数", 0)!!,
                note = c["备注"].orEmpty(),
                createdAt = optLong(c, "创建时间", now),
                updatedAt = optLong(c, "更新时间", now)
            )
        }

        // ---- 过敏记录 ----
        eachRow(SHEET_ALLERGY) { _, c ->
            AllergyRecordEntity(
                id = optLong(c, "ID", 0L),
                type = reqEnum(c, "类型", setOf("DRUG", "FOOD", "ENVIRONMENT", "OTHER")),
                allergen = reqText(c, "过敏原"),
                reaction = c["反应"].orEmpty(),
                severity = reqEnum(c, "严重程度", setOf("MILD", "MODERATE", "SEVERE", "SHOCK")),
                confirmedDate = optDate(c, "确认日期"),
                note = c["备注"].orEmpty(),
                createdAt = optLong(c, "创建时间", now)
            )
        }

        // ---- 用药日志 ----
        val batchIds = batches.map { it.id }.filter { it > 0 }.toSet()
        eachRow(SHEET_MED_LOG) { _, c ->
            val medId = reqLong(c, "药物ID")
            if (medId !in medIds) err("「药物ID」$medId 在药品表中不存在")
            val batchId = optLong(c, "批次ID", 0L)
            if (batchId > 0 && batchId !in batchIds) err("「批次ID」$batchId 在药品批次表中不存在")
            MedicationLogEntity(
                id = optLong(c, "ID", 0L),
                medicationId = medId,
                batchId = batchId,
                takenAt = optLong(c, "服药时间", now),
                dose = c["剂量"].orEmpty(),
                note = c["备注"].orEmpty(),
                createdAt = optLong(c, "创建时间", now)
            )
        }

        if (errors.isNotEmpty()) return ExcelParseResult(null, errors)

        return ExcelParseResult(
            BackupSnapshot(
                periodRecords = periodRecords,
                cycleSettings = cycleSettings,
                bodyFields = bodyFields,
                bodyValues = bodyValues,
                refractionExams = exams,
                glasses = glasses,
                labReports = labReports,
                labIndicators = emptyList(),
                medications = medications,
                medicationBatches = batches,
                allergyRecords = allergies,
                medicationLogs = logs
            ),
            emptyList()
        )
    }

    private fun reqText(cells: Map<String, String>, col: String): String =
        cells[col].orEmpty().ifEmpty { throw RowError("「$col」不能为空") }

    private fun reqEnum(cells: Map<String, String>, col: String, allowed: Set<String>): String {
        val raw = cells[col].orEmpty()
        if (raw.isEmpty()) throw RowError("「$col」不能为空")
        val upper = raw.uppercase(Locale.ROOT)
        if (upper !in allowed) throw RowError("「$col」取值须为 ${allowed.joinToString(" / ")}：$raw")
        return upper
    }

    private fun parseNumberLike(raw: String): Double? {
        raw.toLongOrNull()?.let { return it.toDouble() }
        val d = raw.toDoubleOrNull() ?: return null
        return if (d.isFinite()) d else null
    }

    private fun boolText(value: Boolean): String = if (value) "是" else "否"

    private fun fmtDouble(value: Double?): String {
        if (value == null) return ""
        val v = if (value == 0.0) 0.0 else value
        return if (v == v.toLong().toDouble()) v.toLong().toString()
        else v.toString().trimEnd('0').trimEnd('.')
    }
}
