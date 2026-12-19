package com.yue.health.feature.lab

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.yue.health.HealthApp
import com.yue.health.core.db.IndicatorDictEntity
import com.yue.health.core.db.LabIndicatorEntity
import com.yue.health.core.db.LabReportEntity
import com.yue.health.core.db.UnitConvEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * 体检报告仓库：导入（SAF → 加密存储 → PDFBox 提取 → 规则解析 → 待确认落库）、
 * 指标编辑确认、删除、词典 seed 与比较矩阵。
 */
class LabRepository(context: Context) {
    private val app = context.applicationContext as HealthApp
    private val db = app.database
    private val dao = db.labDao()

    // ---------------- 词典 seed ----------------

    /**
     * 词典/换算 seed：每次启动执行。
     * - 词典：资产内 code 整行 REPLACE（别名/默认单位随版本更新），用户自增 code 保留；
     * - 换算表：清空重建（v1.6.0 无换算编辑入口，资产即唯一真相源）。
     */
    suspend fun ensureDictSeeded() = withContext(Dispatchers.IO) {
        val root = JSONObject(
            app.assets.open("indicator_dict.json").bufferedReader().use { it.readText() }
        )
        val dict = root.getJSONArray("dict").let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                IndicatorDictEntity(
                    code = o.getString("code"),
                    standardName = o.getString("standardName"),
                    aliases = o.getJSONArray("aliases").let { a ->
                        (0 until a.length()).joinToString(",") { a.getString(it) }
                    },
                    defaultUnit = o.optString("defaultUnit", ""),
                    category = o.optString("category", "")
                )
            }
        }
        dao.upsertDictAll(dict)
        val conv = root.getJSONArray("conversions").let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                UnitConvEntity(
                    fromUnit = o.getString("from"),
                    toUnit = o.getString("to"),
                    factor = o.getDouble("factor"),
                    scopeCode = o.optString("scope", "")
                )
            }
        }
        dao.deleteAllConv()
        dao.insertConvAll(conv)

        // 词典更新后回填：所有「待确认」指标按新词典重新归一（已确认行=用户已认可，不动）。
        // 顺带纠正旧版本词典缺词条时的误归一（如「糖类抗原19-9」曾被 2 字符别名「Ca」误命中为钙）。
        val entries = dict.map { LabDictEntry(it.code, it.standardName, it.aliases.split(",").filter { a -> a.isNotBlank() }, it.defaultUnit, it.category) }
        dao.getPendingIndicators().forEach { ind ->
            val hit = normalizeIndicator(ind.rawName, entries) ?: return@forEach
            val newUnit = canonicalUnit(ind.unit)
            if (hit.code == ind.standardKey && ind.category.isNotBlank() && newUnit == ind.unit) return@forEach
            // key 变化（纠正误归一）时分类一并刷新；key 不变只补空分类；单位统一重规范化
            val newCategory = if (hit.code != ind.standardKey || ind.category.isBlank()) hit.category else ind.category
            dao.updateIndicator(
                ind.copy(
                    standardKey = hit.code,
                    category = newCategory,
                    unit = newUnit,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun loadDict(): List<LabDictEntry> {
        ensureDictSeeded()
        return dao.getAllDict().map {
            LabDictEntry(it.code, it.standardName, it.aliases.split(",").filter { a -> a.isNotBlank() }, it.defaultUnit, it.category)
        }
    }

    private suspend fun loadRules(): List<UnitRule> =
        dao.getAllConv().map { UnitRule(it.fromUnit, it.toUnit, it.factor, it.scopeCode) }

    // ---------------- 报告 ----------------

    fun observeReports(): Flow<List<LabReport>> =
        dao.observeReports().map { list -> list.map { it.toDomain() } }

    fun observeIndicators(reportId: Long): Flow<List<LabIndicator>> =
        dao.observeIndicators(reportId).map { list -> list.map { it.toDomain() } }

    sealed class ImportResult {
        data class Success(val reportId: Long) : ImportResult()
        data object Duplicate : ImportResult()
        data class Error(val message: String) : ImportResult()
    }

    /**
     * 选择 PDF 后、填信息前预读报告日期（只读临时明文、不落库不加密）；
     * 识别不到返回 null，由用户手动填写。
     */
    suspend fun peekReportDate(uri: Uri): LocalDate? = withContext(Dispatchers.IO) {
        try {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            if (bytes.size < 5 || bytes.decodeToString(0, 4) != "%PDF") return@withContext null
            val tmp = File(app.cacheDir, "peek_${System.currentTimeMillis()}")
            try {
                tmp.writeBytes(bytes)
                val pages = PdfTextExtractor.extract(tmp)
                extractReportDate(pages.map { it.text })
            } finally {
                tmp.delete()
            }
        } catch (e: Exception) {
            android.util.Log.e("LabImport", "预读报告日期失败", e)
            null
        }
    }

    /** 导入：读取 → 查重 → 加密落盘 → 提取解析 → 待确认落库。 */
    suspend fun importReport(        uri: Uri,
        fileName: String,
        reportDate: LocalDate,
        orgName: String,
        note: String
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            ensureDictSeeded()
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext ImportResult.Error("无法读取所选文件")
            if (bytes.size < 5 || bytes.decodeToString(0, 4) != "%PDF") {
                return@withContext ImportResult.Error("所选文件不是 PDF")
            }
            val hash = PdfVault.sha256Hex(bytes)
            if (dao.getReportByHash(hash) != null) return@withContext ImportResult.Duplicate

            val baseName = "lab_${System.currentTimeMillis()}_${hash.take(8)}"
            val enc = PdfVault.encryptToDir(app, bytes, baseName)
            // 解析用的明文临时文件（cacheDir，用完即删）
            val plain = File(app.cacheDir, baseName)
            try {
            plain.writeBytes(bytes)
            // 解析阶段任何异常都不应让整个导入失败：报告照常入库，标记 PARSE_FAILED 走手动录入。
            val parsed = runCatching {
                val extracted = PdfTextExtractor.extract(plain)
                val texts = extracted.map { it.text }
                if (looksTextual(texts)) extracted to parseLabPages(extracted) else extracted to emptyList()
            }
            parsed.exceptionOrNull()?.let {
                android.util.Log.e("LabImport", "PDF 提取/规则解析异常，降级为手动录入", it)
            }
            val pages = parsed.getOrNull()?.first
            val candidates = parsed.getOrNull()?.second ?: emptyList()
            val status = when {
                parsed.isFailure || pages == null -> "PARSE_FAILED"
                !looksTextual(pages.map { it.text }) -> "SCANNED"
                candidates.isEmpty() -> "PARSE_FAILED"
                else -> "TEXT_OK"
            }

                val dict = loadDict()
                val reportId = dao.insertReport(
                    LabReportEntity(
                        fileName = fileName.ifBlank { "体检报告.pdf" },
                        fileHash = hash,
                        pdfPath = enc.absolutePath,
                        reportDate = reportDate.toString(),
                        orgName = orgName.trim(),
                        note = note.trim(),
                        pageCount = pages?.size ?: 0,
                        parseStatus = status
                    )
                )
                candidates.forEach { c ->
                    val matched = normalizeIndicator(c.rawName, dict)
                    dao.insertIndicator(
                        LabIndicatorEntity(
                            reportId = reportId,
                            standardKey = matched?.code,
                            rawName = c.rawName,
                            value = c.value,
                            unit = canonicalUnit(c.unit),
                            refLow = c.refLow,
                            refHigh = c.refHigh,
                            refText = c.refText,
                            abnormalFlag = c.abnormalFlag,
                            abnormalInferred = c.abnormalFlag == null &&
                                inferAbnormal(c.value, c.refLow, c.refHigh) == true,
                            category = matched?.category ?: "",
                            status = "PENDING",
                            sourcePage = c.sourcePage,
                            rawSnippet = c.rawSnippet,
                            textValue = c.textValue
                        )
                    )
                }
                ImportResult.Success(reportId)
            } finally {
                plain.delete()
            }
        } catch (e: Exception) {
            // 兜底错误必须带异常类型，否则 message 为空的异常（如 NPE/KeyStore 异常）真机上无从排查。
            android.util.Log.e("LabImport", "导入失败", e)
            val msg = e.message?.takeIf { it.isNotBlank() }
            val detail = if (msg != null) "${e.javaClass.simpleName}：$msg"
            else "${e.javaClass.simpleName}（无错误详情）"
            ImportResult.Error("导入失败：$detail")
        }
    }

    suspend fun deleteReport(id: Long) = withContext(Dispatchers.IO) {
        val report = dao.getReportById(id)
        if (report != null) {
            File(report.pdfPath).delete()
            dao.deleteReportById(id) // 指标经外键级联删除
        }
    }

    /** 解密 PDF 到缓存临时文件供查看；用完调用 [releasePlainPdf] 删除。 */
    suspend fun openPlainPdf(reportId: Long): File? = withContext(Dispatchers.IO) {
        val report = dao.getReportById(reportId) ?: return@withContext null
        try {
            PdfVault.decryptToCache(app, File(report.pdfPath), reportId)
        } catch (e: Exception) {
            null
        }
    }

    fun releasePlainPdf(reportId: Long) = PdfVault.deleteCachedPlain(app, reportId)

    suspend fun confirmAll(reportId: Long) {
        dao.confirmAllOfReport(reportId, System.currentTimeMillis())
    }

    // ---------------- 指标 ----------------

    /** 手动添加指标（用户输入，直接 CONFIRMED）。 */
    suspend fun addManual(
        reportId: Long,
        rawName: String,
        value: Double,
        unit: String,
        refLow: Double?,
        refHigh: Double?,
        refText: String?,
        category: String
    ) {
        ensureDictSeeded()
        val matched = normalizeIndicator(rawName, loadDict())
        dao.insertIndicator(
            LabIndicatorEntity(
                reportId = reportId,
                standardKey = matched?.code,
                rawName = rawName.trim(),
                value = value,
                unit = canonicalUnit(unit),
                refLow = refLow,
                refHigh = refHigh,
                refText = refText,
                abnormalFlag = null,
                abnormalInferred = inferAbnormal(value, refLow, refHigh) == true,
                category = category.ifBlank { matched?.category ?: "" },
                status = "CONFIRMED"
            )
        )
    }

    /** 更新指标（用户编辑后保存；名称变更时重试词典归一）。 */
    suspend fun updateIndicator(id: Long, draft: IndicatorDraft): Boolean {
        val old = dao.getIndicatorById(id) ?: return false
        val matched = normalizeIndicator(draft.rawName, loadDict())
        dao.updateIndicator(
            old.copy(
                standardKey = matched?.code,
                rawName = draft.rawName.trim(),
                value = draft.value,
                unit = canonicalUnit(draft.unit),
                refLow = draft.refLow,
                refHigh = draft.refHigh,
                refText = draft.refText?.trim()?.takeIf { it.isNotBlank() },
                abnormalFlag = draft.abnormalFlag,
                abnormalInferred = draft.abnormalFlag == null &&
                    inferAbnormal(draft.value, draft.refLow, draft.refHigh) == true,
                category = draft.category.ifBlank { matched?.category ?: "" },
                status = "CONFIRMED",
                updatedAt = System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun deleteIndicator(indicator: LabIndicator) {
        dao.getIndicatorById(indicator.id)?.let { dao.deleteIndicator(it) }
    }

    // ---------------- 比较 ----------------

    /** 选取 2~3 份报告构建比较矩阵；在 IO 线程调用。 */
    suspend fun buildCompare(reportIds: List<Long>): CompareMatrix {
        ensureDictSeeded()
        val reports = reportIds.mapNotNull { dao.getReportById(it) }.map { it.toDomain() }
        val indicators = dao.getIndicatorsOfReports(reportIds).map { it.toDomain() }
        return buildCompareMatrix(reports, indicators, loadDict(), loadRules())
    }
}

/** 指标编辑草稿。 */
data class IndicatorDraft(
    val rawName: String,
    val value: Double,
    val unit: String,
    val refLow: Double?,
    val refHigh: Double?,
    val refText: String?,
    /** true=偏高，false=偏低，null=按参考范围推断。 */
    val abnormalFlag: Boolean?,
    val category: String
)

private fun LabReportEntity.toDomain() = LabReport(
    id = id,
    fileName = fileName,
    fileHash = fileHash,
    importAt = importAt,
    reportDate = LocalDate.parse(reportDate),
    orgName = orgName,
    note = note,
    pageCount = pageCount,
    parseStatus = parseStatus
)

private fun LabIndicatorEntity.toDomain() = LabIndicator(
    id = id,
    reportId = reportId,
    standardKey = standardKey,
    rawName = rawName,
    value = value,
    unit = unit,
    refLow = refLow,
    refHigh = refHigh,
    refText = refText,
    abnormalFlag = abnormalFlag,
    abnormalInferred = abnormalInferred,
    category = category,
    status = status,
    sourcePage = sourcePage,
    rawSnippet = rawSnippet,
    confidence = confidence,
    textValue = textValue
)
