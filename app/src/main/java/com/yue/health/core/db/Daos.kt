package com.yue.health.core.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodDao {
    @Query("SELECT * FROM period_record ORDER BY startDate DESC")
    fun observeAll(): Flow<List<PeriodRecordEntity>>

    @Query("SELECT * FROM period_record ORDER BY startDate ASC")
    suspend fun getAll(): List<PeriodRecordEntity>

    @Query("SELECT * FROM period_record WHERE id = :id")
    suspend fun getById(id: Long): PeriodRecordEntity?

    @Insert
    suspend fun insert(record: PeriodRecordEntity): Long

    @Update
    suspend fun update(record: PeriodRecordEntity)

    @Delete
    suspend fun delete(record: PeriodRecordEntity)

    @Query("SELECT * FROM cycle_settings WHERE id = 1")
    fun observeSettings(): Flow<CycleSettingsEntity?>

    @Query("SELECT * FROM cycle_settings WHERE id = 1")
    suspend fun getSettings(): CycleSettingsEntity?

    @Upsert
    suspend fun upsertSettings(settings: CycleSettingsEntity)
}

@Dao
interface BodyDao {
    // ---- 字段定义 ----
    @Query("SELECT * FROM body_field ORDER BY sortOrder ASC, id ASC")
    fun observeFields(): Flow<List<BodyFieldEntity>>

    @Query("SELECT * FROM body_field ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllFields(): List<BodyFieldEntity>

    @Query("SELECT * FROM body_field WHERE id = :id")
    suspend fun getField(id: Long): BodyFieldEntity?

    @Insert
    suspend fun insertField(field: BodyFieldEntity): Long

    @Delete
    suspend fun deleteField(field: BodyFieldEntity)

    @Query("UPDATE body_field SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateFieldSortOrder(id: Long, sortOrder: Int)

    // ---- 字段数值 ----
    @Query("SELECT * FROM body_value ORDER BY date DESC, id DESC")
    fun observeValues(): Flow<List<BodyValueEntity>>

    @Query("SELECT * FROM body_value WHERE date = :date ORDER BY id ASC")
    suspend fun getValuesByDate(date: String): List<BodyValueEntity>

    @Insert
    suspend fun insertValue(value: BodyValueEntity): Long

    @Update
    suspend fun updateValue(value: BodyValueEntity)

    @Delete
    suspend fun deleteValue(value: BodyValueEntity)

    @Query("DELETE FROM body_value WHERE fieldId = :fieldId AND date = :date")
    suspend fun deleteValueAt(fieldId: Long, date: String)

    @Query("DELETE FROM body_value WHERE fieldId = :fieldId")
    suspend fun deleteValuesOfField(fieldId: Long)
}

@Dao
interface OpticsDao {
    @Query("SELECT * FROM refraction_exam ORDER BY examDate DESC, id DESC")
    fun observeExams(): Flow<List<RefractionExamEntity>>

    @Query("SELECT * FROM refraction_exam WHERE id = :id")
    suspend fun getExamById(id: Long): RefractionExamEntity?

    @Insert
    suspend fun insertExam(exam: RefractionExamEntity): Long

    @Update
    suspend fun updateExam(exam: RefractionExamEntity)

    @Query("DELETE FROM refraction_exam WHERE id = :id")
    suspend fun deleteExamById(id: Long)

    @Query("UPDATE glasses SET sourceExamId = NULL WHERE sourceExamId = :examId")
    suspend fun clearExamSource(examId: Long)

    @Query("SELECT * FROM glasses ORDER BY isCurrent DESC, CASE WHEN purchaseDate IS NULL THEN 1 ELSE 0 END, purchaseDate DESC, id DESC")
    fun observeGlasses(): Flow<List<GlassesEntity>>

    @Query("SELECT * FROM glasses WHERE id = :id")
    suspend fun getGlassesById(id: Long): GlassesEntity?

    @Insert
    suspend fun insertGlasses(glasses: GlassesEntity): Long

    @Update
    suspend fun updateGlasses(glasses: GlassesEntity)

    @Query("DELETE FROM glasses WHERE id = :id")
    suspend fun deleteGlassesById(id: Long)

    @Query("UPDATE glasses SET isCurrent = 0")
    suspend fun clearCurrent()

    @Query("UPDATE glasses SET isCurrent = 1, updatedAt = :now WHERE id = :id")
    suspend fun setCurrent(id: Long, now: Long)
}

@Dao
interface LabDao {
    // ---- 报告 ----
    @Query("SELECT * FROM t_lab_report ORDER BY reportDate DESC, id DESC")
    fun observeReports(): Flow<List<LabReportEntity>>

    @Query("SELECT * FROM t_lab_report WHERE id = :id")
    suspend fun getReportById(id: Long): LabReportEntity?

    @Query("SELECT * FROM t_lab_report WHERE fileHash = :hash LIMIT 1")
    suspend fun getReportByHash(hash: String): LabReportEntity?

    @Insert
    suspend fun insertReport(report: LabReportEntity): Long

    @Update
    suspend fun updateReport(report: LabReportEntity)

    @Query("DELETE FROM t_lab_report WHERE id = :id")
    suspend fun deleteReportById(id: Long)

    // ---- 指标 ----
    @Query("SELECT * FROM t_lab_indicator WHERE reportId = :reportId ORDER BY sourcePage ASC, id ASC")
    fun observeIndicators(reportId: Long): Flow<List<LabIndicatorEntity>>

    @Query("SELECT * FROM t_lab_indicator WHERE reportId = :reportId ORDER BY sourcePage ASC, id ASC")
    suspend fun getIndicators(reportId: Long): List<LabIndicatorEntity>

    @Query("SELECT * FROM t_lab_indicator WHERE id = :id")
    suspend fun getIndicatorById(id: Long): LabIndicatorEntity?

    @Query("SELECT * FROM t_lab_indicator WHERE reportId IN (:reportIds)")
    suspend fun getIndicatorsOfReports(reportIds: List<Long>): List<LabIndicatorEntity>

    /** 词典回填用：所有「待确认」指标（含已归一但可能误归一的），词典升级后重归一；已确认行不动。 */
    @Query("SELECT * FROM t_lab_indicator WHERE status = 'PENDING'")
    suspend fun getPendingIndicators(): List<LabIndicatorEntity>

    @Insert
    suspend fun insertIndicator(indicator: LabIndicatorEntity): Long

    @Update
    suspend fun updateIndicator(indicator: LabIndicatorEntity)

    @Delete
    suspend fun deleteIndicator(indicator: LabIndicatorEntity)

    @Query("DELETE FROM t_lab_indicator WHERE reportId = :reportId")
    suspend fun deleteIndicatorsOfReport(reportId: Long)

    @Query("UPDATE t_lab_indicator SET status = 'CONFIRMED', updatedAt = :now WHERE reportId = :reportId")
    suspend fun confirmAllOfReport(reportId: Long, now: Long)

    // ---- 词典与换算 ----
    @Query("SELECT * FROM t_indicator_dict")
    suspend fun getAllDict(): List<IndicatorDictEntity>

    /** seed 用：资产里的 code 整行覆盖（更新别名/默认单位），用户自增 code 不在资产中、不受影响。 */
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertDictAll(entries: List<IndicatorDictEntity>)

    @Query("SELECT * FROM t_unit_conv")
    suspend fun getAllConv(): List<UnitConvEntity>

    @Query("DELETE FROM t_unit_conv")
    suspend fun deleteAllConv()

    @Insert
    suspend fun insertConvAll(entries: List<UnitConvEntity>)
}

@Dao
interface MedDao {
    // ---- 药物 ----
    @Query("SELECT * FROM t_medication ORDER BY updatedAt DESC, id DESC")
    fun observeMedications(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM t_medication WHERE id = :id")
    suspend fun getMedicationById(id: Long): MedicationEntity?

    @Insert
    suspend fun insertMedication(med: MedicationEntity): Long

    @Update
    suspend fun updateMedication(med: MedicationEntity)

    @Query("DELETE FROM t_medication WHERE id = :id")
    suspend fun deleteMedicationById(id: Long)

    @Query("SELECT * FROM t_medication")
    suspend fun getAllMedications(): List<MedicationEntity>

    // ---- 批次 ----
    @Query("SELECT * FROM t_medication_batch WHERE medicationId = :medicationId ORDER BY expiryDate ASC, id ASC")
    fun observeBatchesOf(medicationId: Long): Flow<List<MedicationBatchEntity>>

    @Query("SELECT * FROM t_medication_batch ORDER BY expiryDate ASC, id ASC")
    fun observeAllBatches(): Flow<List<MedicationBatchEntity>>

    @Query("SELECT * FROM t_medication_batch ORDER BY expiryDate ASC, id ASC")
    suspend fun getAllBatches(): List<MedicationBatchEntity>

    @Insert
    suspend fun insertBatch(batch: MedicationBatchEntity): Long

    @Update
    suspend fun updateBatch(batch: MedicationBatchEntity)

    @Query("DELETE FROM t_medication_batch WHERE id = :id")
    suspend fun deleteBatchById(id: Long)

    // ---- 过敏 ----
    @Query("SELECT * FROM t_allergy_record ORDER BY createdAt DESC, id DESC")
    fun observeAllergies(): Flow<List<AllergyRecordEntity>>

    @Query("SELECT * FROM t_allergy_record")
    suspend fun getAllAllergies(): List<AllergyRecordEntity>

    @Insert
    suspend fun insertAllergy(record: AllergyRecordEntity): Long

    @Update
    suspend fun updateAllergy(record: AllergyRecordEntity)

    @Query("DELETE FROM t_allergy_record WHERE id = :id")
    suspend fun deleteAllergyById(id: Long)

    // ---- 用药日志 ----
    @Query("SELECT * FROM t_medication_log WHERE medicationId = :medicationId ORDER BY takenAt DESC, id DESC")
    fun observeLogsOf(medicationId: Long): Flow<List<MedicationLogEntity>>

    @Insert
    suspend fun insertLog(log: MedicationLogEntity): Long

    @Query("DELETE FROM t_medication_log WHERE id = :id")
    suspend fun deleteLogById(id: Long)
}

/**
 * 备份 / 恢复专用读写（v1.10.0）：整表读取与覆盖写入，保留原 id 以维持外键关系。
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM period_record ORDER BY id ASC")
    suspend fun getPeriodRecords(): List<PeriodRecordEntity>

    @Query("DELETE FROM period_record")
    suspend fun clearPeriodRecords()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertPeriodRecords(items: List<PeriodRecordEntity>)

    @Query("SELECT * FROM cycle_settings")
    suspend fun getCycleSettings(): List<CycleSettingsEntity>

    @Query("DELETE FROM cycle_settings")
    suspend fun clearCycleSettings()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertCycleSettings(items: List<CycleSettingsEntity>)

    @Query("SELECT * FROM body_field ORDER BY id ASC")
    suspend fun getBodyFields(): List<BodyFieldEntity>

    @Query("DELETE FROM body_field")
    suspend fun clearBodyFields()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertBodyFields(items: List<BodyFieldEntity>)

    @Query("SELECT * FROM body_value ORDER BY id ASC")
    suspend fun getBodyValues(): List<BodyValueEntity>

    @Query("DELETE FROM body_value")
    suspend fun clearBodyValues()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertBodyValues(items: List<BodyValueEntity>)

    @Query("SELECT * FROM refraction_exam ORDER BY id ASC")
    suspend fun getExams(): List<RefractionExamEntity>

    @Query("DELETE FROM refraction_exam")
    suspend fun clearExams()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertExams(items: List<RefractionExamEntity>)

    @Query("SELECT * FROM glasses ORDER BY id ASC")
    suspend fun getGlasses(): List<GlassesEntity>

    @Query("DELETE FROM glasses")
    suspend fun clearGlasses()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertGlasses(items: List<GlassesEntity>)

    @Query("SELECT * FROM t_lab_report ORDER BY id ASC")
    suspend fun getLabReports(): List<LabReportEntity>

    @Query("DELETE FROM t_lab_report")
    suspend fun clearLabReports()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertLabReports(items: List<LabReportEntity>)

    @Query("SELECT * FROM t_lab_indicator ORDER BY id ASC")
    suspend fun getLabIndicators(): List<LabIndicatorEntity>

    @Query("DELETE FROM t_lab_indicator")
    suspend fun clearLabIndicators()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertLabIndicators(items: List<LabIndicatorEntity>)

    @Query("SELECT * FROM t_medication ORDER BY id ASC")
    suspend fun getMedications(): List<MedicationEntity>

    @Query("DELETE FROM t_medication")
    suspend fun clearMedications()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertMedications(items: List<MedicationEntity>)

    @Query("SELECT * FROM t_medication_batch ORDER BY id ASC")
    suspend fun getMedicationBatches(): List<MedicationBatchEntity>

    @Query("DELETE FROM t_medication_batch")
    suspend fun clearMedicationBatches()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertMedicationBatches(items: List<MedicationBatchEntity>)

    @Query("SELECT * FROM t_allergy_record ORDER BY id ASC")
    suspend fun getAllergyRecords(): List<AllergyRecordEntity>

    @Query("DELETE FROM t_allergy_record")
    suspend fun clearAllergyRecords()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertAllergyRecords(items: List<AllergyRecordEntity>)

    @Query("SELECT * FROM t_medication_log ORDER BY id ASC")
    suspend fun getMedicationLogs(): List<MedicationLogEntity>

    @Query("DELETE FROM t_medication_log")
    suspend fun clearMedicationLogs()

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun insertMedicationLogs(items: List<MedicationLogEntity>)
}
