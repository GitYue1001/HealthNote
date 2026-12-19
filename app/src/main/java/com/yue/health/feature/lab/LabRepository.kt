package com.yue.health.feature.lab

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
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
 * 体检报告仓库：归档模式（1.7.0）——导入只做 SAF → 加密存储 → 报告记录落库，
 * 不再提取文本 / 解析指标；保留指标编辑、词典 seed 与比较矩阵的存量代码供存量数据使用，
 * 但这些入口已从界面移除。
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

    /** 归档列表：体检日期由早到晚（同日按导入 id）。 */
    fun observeReports(): Flow<List<LabReport>> =
        dao.observeReports().map { list -> sortReportsForArchive(list.map { it.toDomain() }) }

    fun observeIndicators(reportId: Long): Flow<List<LabIndicator>> =
        dao.observeIndicators(reportId).map { list -> list.map { it.toDomain() } }

    sealed class ImportResult {
        data class Success(val reportId: Long) : ImportResult()
        data object Duplicate : ImportResult()
        data class Error(val message: String) : ImportResult()
    }

    /** 用系统 PdfRenderer 读页数；只读元数据，不做文本提取。读不到记 0，不阻塞归档。 */
    private fun readPageCount(plain: File): Int {
        var fd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            fd = ParcelFileDescriptor.open(plain, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(fd)
            return renderer.pageCount
        } catch (e: Exception) {
            android.util.Log.e("LabImport", "读取 PDF 页数失败", e)
            return 0
        } finally {
            renderer?.close()
            fd?.close()
        }
    }

    /**
     * 导入（归档模式 1.7.0）：读取 → 查重 → 加密落盘 → 报告记录落库。
     * 不再做文本提取 / 指标解析；页数由系统 PdfRenderer 读取。
     */
    suspend fun importReport(
        uri: Uri,
        fileName: String,
        reportDate: LocalDate,
        orgName: String,
        note: String
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext ImportResult.Error("无法读取所选文件")
            if (bytes.size < 5 || bytes.decodeToString(0, 4) != "%PDF") {
                return@withContext ImportResult.Error("所选文件不是 PDF")
            }
            val hash = PdfVault.sha256Hex(bytes)
            if (dao.getReportByHash(hash) != null) return@withContext ImportResult.Duplicate

            val baseName = "lab_${System.currentTimeMillis()}_${hash.take(8)}"
            val enc = PdfVault.encryptToDir(app, bytes, baseName)
            val plain = File(app.cacheDir, baseName)
            try {
                plain.writeBytes(bytes)
                val reportId = dao.insertReport(
                    LabReportEntity(
                        fileName = fileName.ifBlank { "体检报告.pdf" },
                        fileHash = hash,
                        pdfPath = enc.absolutePath,
                        reportDate = reportDate.toString(),
                        orgName = orgName.trim(),
                        note = note.trim(),
                        pageCount = readPageCount(plain),
                        parseStatus = "ARCHIVED"
                    )
                )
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

    /** 更新报告元信息（体检日期 / 机构 / 备注），不动 PDF 文件；报告不存在返回 false。 */
    suspend fun updateReportMeta(id: Long, reportDate: LocalDate, orgName: String, note: String): Boolean =
        withContext(Dispatchers.IO) {
            val entity = dao.getReportById(id) ?: return@withContext false
            dao.updateReport(
                entity.copy(
                    reportDate = reportDate.toString(),
                    orgName = orgName.trim(),
                    note = note.trim()
                )
            )
            true
        }

    /** 解密 PDF 到缓存临时文件供查看；用完调用 [releasePlainPdf] 删除。tag 区分同时打开的多栏。 */
    suspend fun openPlainPdf(reportId: Long, tag: String = ""): File? = withContext(Dispatchers.IO) {
        val report = dao.getReportById(reportId) ?: return@withContext null
        try {
            PdfVault.decryptToCache(app, File(report.pdfPath), reportId, tag)
        } catch (e: Exception) {
            null
        }
    }

    fun releasePlainPdf(reportId: Long, tag: String = "") = PdfVault.deleteCachedPlain(app, reportId, tag)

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
