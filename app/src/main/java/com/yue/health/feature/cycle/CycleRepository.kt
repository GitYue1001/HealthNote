package com.yue.health.feature.cycle

import android.content.Context
import com.yue.health.HealthApp
import com.yue.health.core.db.PeriodRecordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * 经期数据仓库：所有写操作完成后统一重排经期提醒（方案 §2.4 重排时机）。
 */
class CycleRepository(context: Context) {
    private val app = context.applicationContext as HealthApp
    private val dao = app.database.periodDao()
    private val settingsStore = app.settingsStore

    fun observeRecords(): Flow<List<PeriodRecord>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeSettings(): Flow<CycleSettings> =
        dao.observeSettings().map { it?.toDomain() ?: CycleSettings() }

    fun observeFiredFor(): Flow<String?> = settingsStore.reminderFiredFor

    suspend fun getRecords(): List<PeriodRecord> = dao.getAll().map { it.toDomain() }

    suspend fun getSettings(): CycleSettings = dao.getSettings()?.toDomain() ?: CycleSettings()

    suspend fun getFiredFor(): String? = settingsStore.reminderFiredFor.first()

    /** 标记开始：新建一条记录（endDate 为 null 表示进行中）。 */
    suspend fun markStart(start: LocalDate, end: LocalDate?) {
        val now = System.currentTimeMillis()
        dao.insert(
            PeriodRecordEntity(
                startDate = start.toString(),
                endDate = end?.toString(),
                createdAt = now,
                updatedAt = now
            )
        )
        ReminderScheduler.reschedule(app)
    }

    /** 标记结束：把指定记录的结束日设为 end。 */
    suspend fun markEnd(recordId: Long, end: LocalDate) {
        val record = dao.getById(recordId) ?: return
        dao.update(record.copy(endDate = end.toString(), updatedAt = System.currentTimeMillis()))
        ReminderScheduler.reschedule(app)
    }

    /** 记录编辑页保存；返回错误文案，null 表示保存成功。 */
    suspend fun saveRecord(
        id: Long?,
        start: LocalDate,
        end: LocalDate?,
        flow: String?,
        note: String?
    ): String? {
        val error = CycleRules.validateRecord(
            records = getRecords(),
            editingId = id,
            start = start,
            end = end,
            today = LocalDate.now()
        )
        if (error != null) return error
        val now = System.currentTimeMillis()
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        if (id == null) {
            dao.insert(
                PeriodRecordEntity(
                    startDate = start.toString(),
                    endDate = end?.toString(),
                    flow = flow,
                    note = cleanNote,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            val old = dao.getById(id) ?: return "记录不存在或已被删除"
            dao.update(
                old.copy(
                    startDate = start.toString(),
                    endDate = end?.toString(),
                    flow = flow,
                    note = cleanNote,
                    updatedAt = now
                )
            )
        }
        ReminderScheduler.reschedule(app)
        return null
    }

    suspend fun deleteRecord(id: Long) {
        val record = dao.getById(id) ?: return
        dao.delete(record)
        ReminderScheduler.reschedule(app)
    }

    suspend fun saveSettings(settings: CycleSettings) {
        dao.upsertSettings(settings.toEntity())
        ReminderScheduler.reschedule(app)
    }

    /**
     * 首次引导：填写最近一次经期开始日 + 经期天数 + 周期长度。
     * 创建第一条记录：若按经期天数推算已结束（开始日 + P − 1 < 今天）则补上结束日，否则视为进行中。
     */
    suspend fun completeOnboarding(start: LocalDate, periodLength: Int, cycleLength: Int) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val current = getSettings()
        dao.upsertSettings(
            current.copy(
                periodLength = periodLength.coerceIn(2, 10),
                cycleLength = cycleLength.coerceIn(21, 45),
                cycleMode = CycleMode.AUTO
            ).toEntity(now)
        )
        val naturalEnd = start.plusDays((periodLength.coerceIn(2, 10) - 1).toLong())
        val endDate = if (naturalEnd >= today) null else naturalEnd
        dao.insert(
            PeriodRecordEntity(
                startDate = start.toString(),
                endDate = endDate?.toString(),
                createdAt = now,
                updatedAt = now
            )
        )
        ReminderScheduler.reschedule(app)
    }
}
