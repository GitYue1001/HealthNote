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
