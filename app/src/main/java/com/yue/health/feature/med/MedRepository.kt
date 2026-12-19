package com.yue.health.feature.med

import android.content.Context
import androidx.room.withTransaction
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.db.AllergyRecordEntity
import com.yue.health.core.db.HealthDatabase
import com.yue.health.core.db.MedicationBatchEntity
import com.yue.health.core.db.MedicationEntity
import com.yue.health.core.db.MedicationLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 药品与过敏仓库（1.8.0）：药箱（药物 × 批次）、过敏记录、用药日志的本地 CRUD。
 * 所有数据只落本地 Room，无网络。
 */
class MedRepository(context: Context) {
    private val app = context.applicationContext
    private val db = HealthDatabase.get(app)
    private val dao = db.medDao()
    private val settings = SettingsStore(app)

    /** 提醒总开关（全局，设置页）。 */
    val reminderEnabled: Flow<Boolean> = settings.medReminderEnabled
    val defaultRemindDays: Flow<Int> = settings.medDefaultRemindDays

    /** 药箱：药物 + 全部批次合并流，附带每个药物的整体状态。 */
    fun observeBox(defaultRemindDays: Int, today: LocalDate): Flow<List<MedBoxEntry>> =
        combine(dao.observeMedications(), dao.observeAllBatches()) { meds, batches ->
            val byMed = batches.map { it.toDomain() }.groupBy { it.medicationId }
            meds.map { it.toDomain() }.map { med ->
                val medBatches = byMed[med.id] ?: emptyList()
                MedBoxEntry(
                    medication = med,
                    batches = medBatches,
                    status = medicationStatus(medBatches, today, defaultRemindDays)
                )
            }
        }

    fun observeAllergies(): Flow<List<AllergyRecord>> =
        dao.observeAllergies().map { list -> list.map { it.toDomain() } }

    /** 某药物的批次列表（药物详情页）。 */
    fun observeBatchesOf(medicationId: Long): Flow<List<MedicationBatch>> =
        dao.observeBatchesOf(medicationId).map { list -> list.map { it.toDomain() } }

    fun observeLogs(medicationId: Long): Flow<List<MedicationLog>> =
        dao.observeLogsOf(medicationId).map { list -> list.map { it.toDomain() } }

    /** 搜索过滤（纯内存，数据量小）：命中名称 / 通用名 / 商品名 / 病症用途任一。 */
    fun filterBox(entries: List<MedBoxEntry>, query: String): List<MedBoxEntry> {
        val q = query.trim()
        if (q.isEmpty()) return entries
        return entries.filter { e ->
            listOf(e.medication.name, e.medication.genericName, e.medication.brandName, e.medication.usageDesc)
                .any { it.contains(q, ignoreCase = true) }
        }
    }

    // ---- 药物与批次 ----

    suspend fun saveMedication(id: Long, name: String, genericName: String, brandName: String, usageDesc: String, dosageForm: String, note: String): Long =
        withContext(Dispatchers.IO) {
            if (id > 0) {
                val old = dao.getMedicationById(id) ?: return@withContext id
                dao.updateMedication(old.copy(name = name.trim(), genericName = genericName.trim(), brandName = brandName.trim(), usageDesc = usageDesc.trim(), dosageForm = dosageForm, note = note.trim(), updatedAt = System.currentTimeMillis()))
                id
            } else {
                dao.insertMedication(MedicationEntity(name = name.trim(), genericName = genericName.trim(), brandName = brandName.trim(), usageDesc = usageDesc.trim(), dosageForm = dosageForm, note = note.trim()))
            }
        }

    suspend fun deleteMedication(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteMedicationById(id) // 批次与日志经外键级联删除
    }

    suspend fun saveBatch(batch: MedicationBatch): Long = withContext(Dispatchers.IO) {
        if (batch.id > 0) {
            dao.updateBatch(batch.toEntity())
            batch.id
        } else {
            dao.insertBatch(batch.copy(id = 0).toEntity())
        }
    }

    suspend fun deleteBatch(batchId: Long) = withContext(Dispatchers.IO) {
        dao.deleteBatchById(batchId)
    }

    /** 提醒 Worker 用：临期 / 过期批次列表（含药名）。 */
    suspend fun loadDueBatches(today: LocalDate): List<DueBatch> = withContext(Dispatchers.IO) {
        val defaultDays = settings.medDefaultRemindDays.first()
        if (!settings.medReminderEnabled.first()) return@withContext emptyList()
        val meds = dao.getAllMedications().associate { it.id to it.name }
        dao.getAllBatches().map { it.toDomain() }
            .filter { b ->
                val st = expiryStatus(b.expiryDate, today, effectiveRemindDays(b, defaultDays))
                st != ExpiryStatus.VALID
            }
            .sortedBy { it.expiryDate.toEpochDay() }
            .map { b ->
                DueBatch(
                    name = meds[b.medicationId] ?: "",
                    expiryDate = b.expiryDate,
                    status = expiryStatus(b.expiryDate, today, effectiveRemindDays(b, defaultDays))
                )
            }
    }

    // ---- 过敏 ----

    suspend fun saveAllergy(id: Long, type: AllergyType, allergen: String, reaction: String, severity: AllergySeverity, confirmedDate: LocalDate?, note: String): Long =
        withContext(Dispatchers.IO) {
            if (id > 0) {
                val entity = getAllergyEntity(id) ?: return@withContext id
                dao.updateAllergy(entity.copy(type = type.name, allergen = allergen.trim(), reaction = reaction.trim(), severity = severity.name, confirmedDate = confirmedDate?.toString() ?: "", note = note.trim()))
                id
            } else {
                dao.insertAllergy(
                    AllergyRecordEntity(type = type.name, allergen = allergen.trim(), reaction = reaction.trim(), severity = severity.name, confirmedDate = confirmedDate?.toString() ?: "", note = note.trim())
                )
            }
        }

    private suspend fun getAllergyEntity(id: Long): AllergyRecordEntity? = withContext(Dispatchers.IO) {
        dao.getAllAllergies().firstOrNull { it.id == id }
    }

    suspend fun deleteAllergy(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteAllergyById(id)
    }

    // ---- 用药日志 ----

    suspend fun addLog(medicationId: Long, batchId: Long, takenAtMillis: Long, dose: String, note: String) =
        withContext(Dispatchers.IO) {
            dao.insertLog(MedicationLogEntity(medicationId = medicationId, batchId = batchId, takenAt = takenAtMillis, dose = dose.trim(), note = note.trim()))
        }

    suspend fun deleteLog(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteLogById(id)
    }

    companion object {
        /** 药品过期 / 临期提醒通知 id。 */
        const val NOTIFICATION_ID = 2101
        const val CHANNEL_ID = "med_expiry_reminder"
    }
}

/** 药箱卡片聚合：药物 + 其全部批次 + 整体状态。 */
data class MedBoxEntry(
    val medication: Medication,
    val batches: List<MedicationBatch>,
    val status: ExpiryStatus
)

/** 提醒用：一条临期 / 过期批次摘要。 */
data class DueBatch(
    val name: String,
    val expiryDate: LocalDate,
    val status: ExpiryStatus
)
