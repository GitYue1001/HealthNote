package com.yue.health.feature.body

import android.content.Context
import androidx.room.withTransaction
import com.yue.health.HealthApp
import com.yue.health.core.db.BodyFieldEntity
import com.yue.health.core.db.BodyValueEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * 身体数据仓库：字段与数值分表存储，各字段数据相互独立。
 * 保存某天时只增删改本次涉及的字段，清空字段只会删除该字段当天的数值。
 */
class BodyRepository(context: Context) {
    private val app = context.applicationContext as HealthApp
    private val db = app.database
    private val dao = db.bodyDao()

    fun observeFields(): Flow<List<BodyField>> =
        dao.observeFields().map { list -> list.map { it.toDomain() } }

    fun observeValues(): Flow<List<BodyValue>> =
        dao.observeValues().map { list -> list.map { it.toDomain() } }

    /**
     * 保存某一天的字段数值（[inputs] 需包含表单中所有字段，null 表示清空该字段当天的数据）。
     * 返回错误文案，null 表示成功。
     */
    suspend fun saveDay(
        date: LocalDate,
        inputs: Map<Long, Double?>,
        note: String?
    ): String? {
        if (date > LocalDate.now()) return "测量日期不能晚于今天"
        if (inputs.values.all { it == null }) return "至少填写一项数值；如需删除请到趋势页删除对应字段"
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanNote != null && cleanNote.length > 200) return "备注最多 200 字"
        val now = System.currentTimeMillis()
        var error: String? = null
        db.withTransaction {
            val activeIds = dao.getAllFields().map { it.id }.toSet()
            if (inputs.any { (fieldId, value) -> value != null && fieldId !in activeIds }) {
                error = "字段不存在或已被删除"
                return@withTransaction
            }
            val existing = dao.getValuesByDate(date.toString()).associateBy { it.fieldId }
            inputs.forEach { (fieldId, newValue) ->
                val old = existing[fieldId]
                when {
                    newValue == null -> if (old != null) dao.deleteValue(old)
                    old == null -> dao.insertValue(
                        BodyValueEntity(
                            fieldId = fieldId,
                            date = date.toString(),
                            value = newValue,
                            note = cleanNote,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    old.value != newValue || old.note != cleanNote -> dao.updateValue(
                        old.copy(value = newValue, note = cleanNote, updatedAt = now)
                    )
                }
            }
        }
        return error
    }

    /** 只删除某字段某天的数值，不影响同一天的其他字段。 */
    suspend fun deleteValue(fieldId: Long, date: LocalDate) {
        dao.deleteValueAt(fieldId, date.toString())
    }

    /** 新增自定义字段；返回错误文案，null 表示成功。 */
    suspend fun addField(name: String, unit: String, decimals: Int): String? {
        val existing = dao.getAllFields().map { it.toDomain() }
        validateNewField(name, unit, decimals, existing)?.let { return it }
        val sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.insertField(
            BodyFieldEntity(
                presetKey = null,
                name = name.trim(),
                unit = unit.trim(),
                minValue = null,
                maxValue = null,
                decimals = decimals,
                isPreset = false,
                sortOrder = sortOrder,
                createdAt = System.currentTimeMillis()
            )
        )
        return null
    }

    /** 按 [orderedIds] 重排字段（首页长按拖动松手后调用），未在列表中的字段保持在后；首页卡片顺序与之一致。 */
    suspend fun reorderFields(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        db.withTransaction {
            val all = dao.getAllFields()
                .sortedWith(compareBy<BodyFieldEntity> { it.sortOrder }.thenBy { it.id })
            if (all.isEmpty()) return@withTransaction
            val byId = all.associateBy { it.id }
            val seen = orderedIds.toSet()
            val ordered = orderedIds.distinct().mapNotNull { byId[it] } + all.filter { it.id !in seen }
            ordered.forEachIndexed { index, field ->
                if (field.sortOrder != index) dao.updateFieldSortOrder(field.id, index)
            }
        }
    }

    /** 删除自定义字段（连同其全部历史数值）；预设字段不允许删除。 */
    suspend fun deleteField(fieldId: Long): String? {
        val field = dao.getField(fieldId) ?: return null
        if (field.isPreset) return "预设字段不能删除"
        db.withTransaction {
            dao.deleteValuesOfField(fieldId)
            dao.deleteField(field)
        }
        return null
    }
}
