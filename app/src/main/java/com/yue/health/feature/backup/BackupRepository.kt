package com.yue.health.feature.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.yue.health.HealthApp
import com.yue.health.feature.lab.PdfVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 一次导出 / 导入 / Excel 操作的结果；errors 对导入来说是警告或逐行错误明细。 */
data class BackupResult(
    val ok: Boolean,
    val message: String,
    val errors: List<String> = emptyList()
)

data class ZipExport(
    val bytes: ByteArray,
    val summary: String,
    val warnings: List<String> = emptyList()
)

/**
 * 备份与表格的读写（v1.10.0）：
 * - 备份压缩包（明文 zip）：`backup.json`（全部结构化数据 + 体检报告日期/机构/备注等元数据）+
 *   `pdfs/report_<id>.pdf`（明文 PDF，导出时从本机加密库解密取出；导入时用本机 Keystore 重新加密）。
 * - Excel：仅结构化数据 + 体检报告元数据（无 PDF 文件），覆盖导入 / 模板下载。
 */
class BackupRepository(context: Context) {
    private val app = context.applicationContext as HealthApp
    private val db get() = app.database
    private val backupDao get() = db.backupDao()

    // ---------------- 快照与整库替换 ----------------

    suspend fun loadSnapshot(): BackupSnapshot = withContext(Dispatchers.IO) {
        val dao = backupDao
        BackupSnapshot(
            periodRecords = dao.getPeriodRecords(),
            cycleSettings = dao.getCycleSettings().firstOrNull(),
            bodyFields = dao.getBodyFields(),
            bodyValues = dao.getBodyValues(),
            refractionExams = dao.getExams(),
            glasses = dao.getGlasses(),
            labReports = dao.getLabReports(),
            labIndicators = dao.getLabIndicators(),
            medications = dao.getMedications(),
            medicationBatches = dao.getMedicationBatches(),
            allergyRecords = dao.getAllergyRecords(),
            medicationLogs = dao.getMedicationLogs()
        )
    }

    private suspend fun replaceAll(s: BackupSnapshot) {
        val dao = backupDao
        db.withTransaction {
            dao.clearMedicationLogs()
            dao.clearAllergyRecords()
            dao.clearMedicationBatches()
            dao.clearMedications()
            dao.clearLabIndicators()
            dao.clearLabReports()
            dao.clearGlasses()
            dao.clearExams()
            dao.clearBodyValues()
            dao.clearBodyFields()
            dao.clearPeriodRecords()
            dao.clearCycleSettings()

            if (s.periodRecords.isNotEmpty()) dao.insertPeriodRecords(s.periodRecords)
            s.cycleSettings?.let { dao.insertCycleSettings(listOf(it)) }
            if (s.bodyFields.isNotEmpty()) dao.insertBodyFields(s.bodyFields)
            if (s.bodyValues.isNotEmpty()) dao.insertBodyValues(s.bodyValues)
            if (s.refractionExams.isNotEmpty()) dao.insertExams(s.refractionExams)
            if (s.glasses.isNotEmpty()) dao.insertGlasses(s.glasses)
            if (s.labReports.isNotEmpty()) dao.insertLabReports(s.labReports)
            if (s.labIndicators.isNotEmpty()) dao.insertLabIndicators(s.labIndicators)
            if (s.medications.isNotEmpty()) dao.insertMedications(s.medications)
            if (s.medicationBatches.isNotEmpty()) dao.insertMedicationBatches(s.medicationBatches)
            if (s.allergyRecords.isNotEmpty()) dao.insertAllergyRecords(s.allergyRecords)
            if (s.medicationLogs.isNotEmpty()) dao.insertMedicationLogs(s.medicationLogs)
        }
    }

    private fun versionName(): String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull() ?: "unknown"

    // ---------------- 备份压缩包（JSON + PDF） ----------------

    /** 构造备份 zip 字节（供 SAF 导出与 WebDAV 上传共用）。 */
    suspend fun buildZipBytes(): ZipExport = withContext(Dispatchers.IO) {
        val snapshot = loadSnapshot()
        val pdfEntries = HashMap<Long, String>()
        val pdfData = LinkedHashMap<String, ByteArray>()
        val warnings = mutableListOf<String>()
        for (r in snapshot.labReports) {
            if (r.pdfPath.isBlank()) continue
            try {
                val file = File(r.pdfPath)
                if (!file.exists()) throw IllegalStateException("加密 PDF 文件不存在")
                val plain = PdfVault.decryptBytes(file)
                if (plain.size < 4 || String(plain, 0, 4, Charsets.US_ASCII) != "%PDF") {
                    throw IllegalStateException("解密结果不是 PDF")
                }
                val entry = "${BackupJson.PDF_DIR}report_${r.id}.pdf"
                pdfEntries[r.id] = entry
                pdfData[entry] = plain
            } catch (e: Exception) {
                warnings += "「${r.fileName}」的 PDF 无法导出：${e.message ?: e.javaClass.simpleName}"
            }
        }
        val json = BackupJson.encode(snapshot, versionName(), System.currentTimeMillis(), pdfEntries)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupJson.ZIP_JSON_ENTRY))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for ((name, bytes) in pdfData) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        val summary = "共 ${snapshot.totalRows()} 条记录、${pdfData.size} 份 PDF" +
            if (warnings.isNotEmpty()) "（${warnings.size} 份 PDF 未包含）" else ""
        ZipExport(out.toByteArray(), summary, warnings)
    }

    suspend fun exportZipTo(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val export = buildZipBytes()
            app.contentResolver.openOutputStream(uri)?.use { it.write(export.bytes) }
                ?: return@withContext BackupResult(false, "无法写入所选位置")
            BackupResult(true, "已导出备份压缩包：${export.summary}", export.warnings)
        } catch (e: Exception) {
            BackupResult(false, "导出失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun importZipFrom(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext BackupResult(false, "无法读取所选文件")
            importZipBytes(bytes)
        } catch (e: Exception) {
            BackupResult(false, "导入失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** 从备份 zip 字节恢复（SAF 导入与 WebDAV 下载共用）。 */
    suspend fun importZipBytes(bytes: ByteArray): BackupResult = withContext(Dispatchers.IO) {
        try {
            val entries = readZip(bytes)
            val jsonBytes = entries[BackupJson.ZIP_JSON_ENTRY]
                ?: return@withContext BackupResult(false, "不是有效的备份压缩包（缺少 backup.json）")
            val data = try {
                BackupJson.decode(jsonBytes.toString(Charsets.UTF_8))
            } catch (e: Exception) {
                return@withContext BackupResult(false, "备份文件无法解析：${e.message ?: "格式错误"}")
            }
            val warnings = mutableListOf<String>()
            val now = System.currentTimeMillis()
            val restoredReports = data.snapshot.labReports.map { r ->
                val entry = data.pdfEntries[r.id]
                if (entry.isNullOrBlank()) {
                    return@map r.copy(pdfPath = "")
                }
                val pdf = entries[entry]
                if (pdf == null || pdf.size < 4 || String(pdf, 0, 4, Charsets.US_ASCII) != "%PDF") {
                    warnings += "「${r.fileName}」的 PDF 不在压缩包中或已损坏，仅恢复元数据"
                    return@map r.copy(pdfPath = "")
                }
                try {
                    val baseName = "restore_${now}_${r.fileHash.take(8).ifBlank { "r" }}"
                    val enc = PdfVault.encryptToDir(app, pdf, baseName)
                    r.copy(pdfPath = enc.absolutePath)
                } catch (e: Exception) {
                    warnings += "「${r.fileName}」PDF 写入失败：${e.message ?: e.javaClass.simpleName}"
                    r.copy(pdfPath = "")
                }
            }
            val newSnapshot = data.snapshot.copy(labReports = restoredReports)
            replaceAll(newSnapshot)
            cleanupOldPdfFiles(restoredReports.mapNotNull { it.pdfPath.takeIf(String::isNotBlank) }.toSet())
            val pdfCount = restoredReports.count { it.pdfPath.isNotBlank() }
            BackupResult(true, "已恢复 ${newSnapshot.totalRows()} 条记录、$pdfCount 份 PDF", warnings)
        } catch (e: Exception) {
            BackupResult(false, "恢复失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun cleanupOldPdfFiles(keep: Set<String>) {
        PdfVault.dir(app).listFiles()?.forEach { f ->
            if (f.isFile && f.absolutePath !in keep) f.delete()
        }
        app.cacheDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("lab_view_")) f.delete()
        }
    }

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) map[entry.name] = zin.readBytes()
                entry = zin.nextEntry
            }
        }
        return map
    }

    // ---------------- Excel ----------------

    suspend fun exportExcelTo(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val snapshot = loadSnapshot()
            val bytes = XlsxCodec.write(BackupExcel.toSheets(snapshot))
            app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return@withContext BackupResult(false, "无法写入所选位置")
            BackupResult(true, "已导出 Excel：${snapshot.totalRows()} 条记录（不含 PDF 文件）")
        } catch (e: Exception) {
            BackupResult(false, "导出 Excel 失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun exportTemplateTo(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val bytes = XlsxCodec.write(BackupExcel.template())
            app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return@withContext BackupResult(false, "无法写入所选位置")
            BackupResult(true, "已保存 Excel 空白模板（含填写说明）")
        } catch (e: Exception) {
            BackupResult(false, "模板保存失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun importExcelFrom(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext BackupResult(false, "无法读取所选文件")
            val tables = try {
                XlsxCodec.read(bytes)
            } catch (e: Exception) {
                return@withContext BackupResult(false, "无法读取 Excel 文件（请使用 .xlsx 模板）")
            }
            val parsed = BackupExcel.parse(tables)
            if (parsed.errors.isNotEmpty() || parsed.snapshot == null) {
                return@withContext BackupResult(
                    false,
                    "Excel 校验未通过（${parsed.errors.size} 处），未改动任何数据",
                    parsed.errors
                )
            }
            val snapshot = parsed.snapshot!!
            val existingByHash = backupDao.getLabReports().associateBy { it.fileHash }
            val reports = snapshot.labReports.map { r ->
                val oldPath = existingByHash[r.fileHash]?.pdfPath
                val validPath = oldPath?.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
                r.copy(pdfPath = validPath)
            }
            val finalSnapshot = snapshot.copy(labReports = reports)
            replaceAll(finalSnapshot)
            val metaOnly = reports.count { it.pdfPath.isBlank() }
            val msg = "已覆盖导入 ${finalSnapshot.totalRows()} 条记录" +
                if (metaOnly > 0) "；其中 $metaOnly 份体检报告仅有元数据（PDF 未随 Excel 导入）" else ""
            BackupResult(true, msg)
        } catch (e: Exception) {
            BackupResult(false, "Excel 导入失败：${e.message ?: e.javaClass.simpleName}")
        }
    }
}
