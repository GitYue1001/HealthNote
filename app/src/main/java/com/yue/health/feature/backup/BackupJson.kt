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
import org.json.JSONArray
import org.json.JSONObject

data class BackupJsonData(
    val snapshot: BackupSnapshot,
    /** 报告 id → 压缩包内 PDF 条目路径（无 PDF 时缺省）。 */
    val pdfEntries: Map<Long, String>
)

/**
 * 备份 JSON 编解码（v1.10.0）。备份压缩包内的 `backup.json` 即本格式：
 * 全部结构化数据 + 体检报告元数据（报告日期 / 机构 / 备注等，PDF 作为同包独立条目存放）。
 * 明文，不加密。
 */
object BackupJson {
    const val FORMAT = "healthnote-backup"
    const val FORMAT_VERSION = 1
    const val ZIP_JSON_ENTRY = "backup.json"
    const val PDF_DIR = "pdfs/"

    fun encode(
        snapshot: BackupSnapshot,
        appVersion: String,
        exportedAt: Long,
        pdfEntries: Map<Long, String>
    ): String {
        val data = JSONObject()
        data.put("periodRecords", JSONArray(snapshot.periodRecords.map { r ->
            JSONObject().apply {
                put("id", r.id)
                put("startDate", r.startDate)
                putNullable("endDate", r.endDate)
                putNullable("flow", r.flow)
                putNullable("note", r.note)
                put("createdAt", r.createdAt)
                put("updatedAt", r.updatedAt)
            }
        }))
        data.put("cycleSettings", snapshot.cycleSettings?.let { c ->
            JSONObject().apply {
                put("cycleLength", c.cycleLength)
                put("periodLength", c.periodLength)
                put("cycleMode", c.cycleMode)
                putNullable("manualCycleLength", c.manualCycleLength)
                put("reminderEnabled", c.reminderEnabled)
                put("reminderDaysBefore", c.reminderDaysBefore)
                put("reminderTime", c.reminderTime)
                put("updatedAt", c.updatedAt)
            }
        })
        data.put("bodyFields", JSONArray(snapshot.bodyFields.map { f ->
            JSONObject().apply {
                put("id", f.id)
                putNullable("presetKey", f.presetKey)
                put("name", f.name)
                put("unit", f.unit)
                putNullable("minValue", f.minValue)
                putNullable("maxValue", f.maxValue)
                put("decimals", f.decimals)
                put("isPreset", f.isPreset)
                put("sortOrder", f.sortOrder)
                put("createdAt", f.createdAt)
            }
        }))
        data.put("bodyValues", JSONArray(snapshot.bodyValues.map { v ->
            JSONObject().apply {
                put("id", v.id)
                put("fieldId", v.fieldId)
                put("date", v.date)
                put("value", v.value)
                putNullable("note", v.note)
                put("createdAt", v.createdAt)
                put("updatedAt", v.updatedAt)
            }
        }))
        data.put("refractionExams", JSONArray(snapshot.refractionExams.map { e ->
            JSONObject().apply {
                put("id", e.id)
                put("examDate", e.examDate)
                put("leftSph", e.leftSph)
                put("rightSph", e.rightSph)
                put("leftCyl", e.leftCyl)
                put("rightCyl", e.rightCyl)
                putNullable("leftAxis", e.leftAxis)
                putNullable("rightAxis", e.rightAxis)
                put("pd", e.pd)
                putNullable("leftPd", e.leftPd)
                putNullable("rightPd", e.rightPd)
                putNullable("optometrist", e.optometrist)
                putNullable("org", e.org)
                putNullable("note", e.note)
                put("createdAt", e.createdAt)
                put("updatedAt", e.updatedAt)
            }
        }))
        data.put("glasses", JSONArray(snapshot.glasses.map { g ->
            JSONObject().apply {
                put("id", g.id)
                putNullable("name", g.name)
                putNullable("purchaseDate", g.purchaseDate)
                put("isCurrent", g.isCurrent)
                put("leftSph", g.leftSph)
                put("rightSph", g.rightSph)
                put("leftCyl", g.leftCyl)
                put("rightCyl", g.rightCyl)
                putNullable("leftAxis", g.leftAxis)
                putNullable("rightAxis", g.rightAxis)
                put("pd", g.pd)
                putNullable("leftPd", g.leftPd)
                putNullable("rightPd", g.rightPd)
                putNullable("refractiveIndex", g.refractiveIndex)
                put("weightG", g.weightG)
                putNullable("frameMaterial", g.frameMaterial)
                putNullable("frameNote", g.frameNote)
                putNullable("frameParams", g.frameParams)
                putNullable("sourceExamId", g.sourceExamId)
                putNullable("note", g.note)
                put("createdAt", g.createdAt)
                put("updatedAt", g.updatedAt)
            }
        }))
        data.put("labReports", JSONArray(snapshot.labReports.map { r ->
            JSONObject().apply {
                put("id", r.id)
                put("fileName", r.fileName)
                put("fileHash", r.fileHash)
                put("pdfEntry", pdfEntries[r.id].orEmpty())
                put("importAt", r.importAt)
                put("reportDate", r.reportDate)
                put("orgName", r.orgName)
                put("note", r.note)
                put("pageCount", r.pageCount)
                put("parseStatus", r.parseStatus)
            }
        }))
        data.put("labIndicators", JSONArray(snapshot.labIndicators.map { i ->
            JSONObject().apply {
                put("id", i.id)
                put("reportId", i.reportId)
                putNullable("standardKey", i.standardKey)
                put("rawName", i.rawName)
                put("value", i.value)
                put("unit", i.unit)
                putNullable("refLow", i.refLow)
                putNullable("refHigh", i.refHigh)
                putNullable("refText", i.refText)
                putNullable("abnormalFlag", i.abnormalFlag)
                put("abnormalInferred", i.abnormalInferred)
                put("category", i.category)
                put("status", i.status)
                putNullable("sourcePage", i.sourcePage)
                putNullable("rawSnippet", i.rawSnippet)
                putNullable("confidence", i.confidence)
                putNullable("textValue", i.textValue)
                put("updatedAt", i.updatedAt)
            }
        }))
        data.put("medications", JSONArray(snapshot.medications.map { m ->
            JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("genericName", m.genericName)
                put("usageDesc", m.usageDesc)
                put("dosage", m.dosage)
                put("dosageForm", m.dosageForm)
                put("note", m.note)
                put("createdAt", m.createdAt)
                put("updatedAt", m.updatedAt)
            }
        }))
        data.put("medicationBatches", JSONArray(snapshot.medicationBatches.map { b ->
            JSONObject().apply {
                put("id", b.id)
                put("medicationId", b.medicationId)
                put("quantity", b.quantity)
                put("unit", b.unit)
                put("expiryDate", b.expiryDate)
                put("purchaseDate", b.purchaseDate)
                put("storageLocation", b.storageLocation)
                put("remindDaysBefore", b.remindDaysBefore)
                put("note", b.note)
                put("createdAt", b.createdAt)
                put("updatedAt", b.updatedAt)
            }
        }))
        data.put("allergyRecords", JSONArray(snapshot.allergyRecords.map { a ->
            JSONObject().apply {
                put("id", a.id)
                put("type", a.type)
                put("allergen", a.allergen)
                put("reaction", a.reaction)
                put("severity", a.severity)
                put("confirmedDate", a.confirmedDate)
                put("note", a.note)
                put("createdAt", a.createdAt)
            }
        }))
        data.put("medicationLogs", JSONArray(snapshot.medicationLogs.map { l ->
            JSONObject().apply {
                put("id", l.id)
                put("medicationId", l.medicationId)
                put("batchId", l.batchId)
                put("takenAt", l.takenAt)
                put("dose", l.dose)
                put("note", l.note)
                put("createdAt", l.createdAt)
            }
        }))

        return JSONObject().apply {
            put("format", FORMAT)
            put("formatVersion", FORMAT_VERSION)
            put("appVersion", appVersion)
            put("exportedAt", exportedAt)
            put("data", data)
        }.toString(2)
    }

    /** 解析备份 JSON；格式错误抛 IllegalArgumentException（带中文提示）。 */
    fun decode(json: String): BackupJsonData {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("备份文件不是有效的 JSON")
        }
        val format = root.optString("format", "")
        if (format != FORMAT) throw IllegalArgumentException("不是健康手记的备份文件")
        val version = root.optInt("formatVersion", 0)
        if (version <= 0 || version > FORMAT_VERSION) {
            throw IllegalArgumentException("备份文件版本不受支持（$version）")
        }
        val data = root.optJSONObject("data") ?: throw IllegalArgumentException("备份文件缺少数据段")

        val pdfEntries = HashMap<Long, String>()
        val reports = data.arr("labReports").mapObj { o ->
            val id = o.l("id")
            val entry = o.s("pdfEntry")
            if (entry.isNotBlank()) pdfEntries[id] = entry
            LabReportEntity(
                id = id,
                fileName = o.s("fileName"),
                fileHash = o.s("fileHash"),
                pdfPath = "",
                importAt = o.l("importAt"),
                reportDate = o.s("reportDate"),
                orgName = o.s("orgName"),
                note = o.s("note"),
                pageCount = o.i("pageCount") ?: 0,
                parseStatus = o.s("parseStatus").ifBlank { "ARCHIVED" }
            )
        }

        val snapshot = BackupSnapshot(
            periodRecords = data.arr("periodRecords").mapObj { o ->
                PeriodRecordEntity(
                    id = o.l("id"),
                    startDate = o.s("startDate"),
                    endDate = o.sn("endDate"),
                    flow = o.sn("flow"),
                    note = o.sn("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            cycleSettings = data.optJSONObject("cycleSettings")?.let { o ->
                CycleSettingsEntity(
                    id = 1,
                    cycleLength = o.i("cycleLength") ?: 28,
                    periodLength = o.i("periodLength") ?: 5,
                    cycleMode = o.s("cycleMode").ifBlank { "AUTO" },
                    manualCycleLength = o.inull("manualCycleLength"),
                    reminderEnabled = o.b("reminderEnabled"),
                    reminderDaysBefore = o.i("reminderDaysBefore") ?: 1,
                    reminderTime = o.s("reminderTime").ifBlank { "09:00" },
                    updatedAt = o.l("updatedAt")
                )
            },
            bodyFields = data.arr("bodyFields").mapObj { o ->
                BodyFieldEntity(
                    id = o.l("id"),
                    presetKey = o.sn("presetKey"),
                    name = o.s("name"),
                    unit = o.s("unit"),
                    minValue = o.dn("minValue"),
                    maxValue = o.dn("maxValue"),
                    decimals = o.i("decimals") ?: 1,
                    isPreset = o.b("isPreset"),
                    sortOrder = o.i("sortOrder") ?: 0,
                    createdAt = o.l("createdAt")
                )
            },
            bodyValues = data.arr("bodyValues").mapObj { o ->
                BodyValueEntity(
                    id = o.l("id"),
                    fieldId = o.l("fieldId"),
                    date = o.s("date"),
                    value = o.d("value"),
                    note = o.sn("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            refractionExams = data.arr("refractionExams").mapObj { o ->
                RefractionExamEntity(
                    id = o.l("id"),
                    examDate = o.s("examDate"),
                    leftSph = o.d("leftSph"),
                    rightSph = o.d("rightSph"),
                    leftCyl = o.d("leftCyl"),
                    rightCyl = o.d("rightCyl"),
                    leftAxis = o.inull("leftAxis"),
                    rightAxis = o.inull("rightAxis"),
                    pd = o.d("pd"),
                    leftPd = o.dn("leftPd"),
                    rightPd = o.dn("rightPd"),
                    optometrist = o.sn("optometrist"),
                    org = o.sn("org"),
                    note = o.sn("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            glasses = data.arr("glasses").mapObj { o ->
                GlassesEntity(
                    id = o.l("id"),
                    name = o.sn("name"),
                    purchaseDate = o.sn("purchaseDate"),
                    isCurrent = o.b("isCurrent"),
                    leftSph = o.d("leftSph"),
                    rightSph = o.d("rightSph"),
                    leftCyl = o.d("leftCyl"),
                    rightCyl = o.d("rightCyl"),
                    leftAxis = o.inull("leftAxis"),
                    rightAxis = o.inull("rightAxis"),
                    pd = o.d("pd"),
                    leftPd = o.dn("leftPd"),
                    rightPd = o.dn("rightPd"),
                    refractiveIndex = o.dn("refractiveIndex"),
                    weightG = o.d("weightG"),
                    frameMaterial = o.sn("frameMaterial"),
                    frameNote = o.sn("frameNote"),
                    frameParams = o.sn("frameParams"),
                    sourceExamId = o.ln("sourceExamId"),
                    note = o.sn("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            labReports = reports,
            labIndicators = data.arr("labIndicators").mapObj { o ->
                LabIndicatorEntity(
                    id = o.l("id"),
                    reportId = o.l("reportId"),
                    standardKey = o.sn("standardKey"),
                    rawName = o.s("rawName"),
                    value = o.d("value"),
                    unit = o.s("unit"),
                    refLow = o.dn("refLow"),
                    refHigh = o.dn("refHigh"),
                    refText = o.sn("refText"),
                    abnormalFlag = o.bn("abnormalFlag"),
                    abnormalInferred = o.b("abnormalInferred"),
                    category = o.s("category"),
                    status = o.s("status").ifBlank { "PENDING" },
                    sourcePage = o.inull("sourcePage"),
                    rawSnippet = o.sn("rawSnippet"),
                    confidence = o.dn("confidence")?.toFloat(),
                    textValue = o.sn("textValue"),
                    updatedAt = o.l("updatedAt")
                )
            },
            medications = data.arr("medications").mapObj { o ->
                MedicationEntity(
                    id = o.l("id"),
                    name = o.s("name"),
                    genericName = o.s("genericName"),
                    usageDesc = o.s("usageDesc"),
                    // 1.18.0 起用 dosage；旧备份没有该字段时按空处理，旧备份里的 brandName（已删除）自动忽略
                    dosage = o.s("dosage"),
                    dosageForm = o.s("dosageForm"),
                    note = o.s("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            medicationBatches = data.arr("medicationBatches").mapObj { o ->
                MedicationBatchEntity(
                    id = o.l("id"),
                    medicationId = o.l("medicationId"),
                    quantity = o.d("quantity"),
                    unit = o.s("unit"),
                    expiryDate = o.s("expiryDate"),
                    purchaseDate = o.s("purchaseDate"),
                    storageLocation = o.s("storageLocation"),
                    remindDaysBefore = o.i("remindDaysBefore") ?: 0,
                    note = o.s("note"),
                    createdAt = o.l("createdAt"),
                    updatedAt = o.l("updatedAt")
                )
            },
            allergyRecords = data.arr("allergyRecords").mapObj { o ->
                AllergyRecordEntity(
                    id = o.l("id"),
                    type = o.s("type"),
                    allergen = o.s("allergen"),
                    reaction = o.s("reaction"),
                    severity = o.s("severity"),
                    confirmedDate = o.s("confirmedDate"),
                    note = o.s("note"),
                    createdAt = o.l("createdAt")
                )
            },
            medicationLogs = data.arr("medicationLogs").mapObj { o ->
                MedicationLogEntity(
                    id = o.l("id"),
                    medicationId = o.l("medicationId"),
                    batchId = o.l("batchId"),
                    takenAt = o.l("takenAt"),
                    dose = o.s("dose"),
                    note = o.s("note"),
                    createdAt = o.l("createdAt")
                )
            }
        )
        return BackupJsonData(snapshot, pdfEntries)
    }

    // ---------------- 小工具 ----------------

    private fun JSONObject.putNullable(key: String, value: Any?) {
        if (value == null) put(key, JSONObject.NULL) else put(key, value)
    }

    private fun JSONObject.arr(key: String): List<JSONObject> {
        val a: JSONArray = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private inline fun <T> List<JSONObject>.mapObj(block: (JSONObject) -> T): List<T> = map(block)

    private fun JSONObject.s(key: String): String = if (isNull(key)) "" else optString(key, "")
    private fun JSONObject.sn(key: String): String? = if (!has(key) || isNull(key)) null else optString(key, "")
    private fun JSONObject.b(key: String): Boolean = !isNull(key) && optBoolean(key, false)
    private fun JSONObject.bn(key: String): Boolean? = if (!has(key) || isNull(key)) null else optBoolean(key, false)
    private fun JSONObject.l(key: String): Long = if (isNull(key)) 0L else optLong(key, 0L)
    private fun JSONObject.ln(key: String): Long? = if (!has(key) || isNull(key)) null else optLong(key, 0L)
    private fun JSONObject.i(key: String): Int? = if (!has(key) || isNull(key)) null else optInt(key, 0)
    private fun JSONObject.inull(key: String): Int? = i(key)
    private fun JSONObject.d(key: String): Double = if (isNull(key)) 0.0 else optDouble(key, 0.0)
    private fun JSONObject.dn(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }
}
