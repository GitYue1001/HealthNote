package com.yue.health.core.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room 实体，字段定义对应需求文档 §2.1 / §3.1 / §4.1 / §5.4。
 * 日期一律存 ISO 字符串（yyyy-MM-dd，LocalDate.toString()），时间戳存毫秒。
 */

// ---------------- 模块一：女性生理周期 ----------------

@Entity(tableName = "period_record", indices = [Index("startDate")])
data class PeriodRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startDate: String,
    val endDate: String? = null,
    /** LIGHT / MEDIUM / HEAVY */
    val flow: String? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 单行设置表，固定 id = 1。 */
@Entity(tableName = "cycle_settings")
data class CycleSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val cycleLength: Int = 28,
    val periodLength: Int = 5,
    /** AUTO / MANUAL */
    val cycleMode: String = "AUTO",
    val manualCycleLength: Int? = null,
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 1,
    /** 本地时间 HH:mm */
    val reminderTime: String = "09:00",
    val updatedAt: Long = System.currentTimeMillis()
)

// ---------------- 模块二：身体围度 ----------------

/** 身体指标字段定义：7 项预设 + 用户自定义字段。 */
@Entity(
    tableName = "body_field",
    indices = [Index(value = ["presetKey"], unique = true), Index(value = ["name"], unique = true)]
)
data class BodyFieldEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 预设字段的稳定键（HEIGHT / WEIGHT …）；自定义字段为 null */
    val presetKey: String? = null,
    val name: String,
    val unit: String,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val decimals: Int = 1,
    val isPreset: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/** 单个字段某一天的一个数值（字段之间相互独立；同一字段同一天唯一）。 */
@Entity(
    tableName = "body_value",
    indices = [Index(value = ["fieldId", "date"], unique = true), Index("date")],
    foreignKeys = [
        ForeignKey(
            entity = BodyFieldEntity::class,
            parentColumns = ["id"],
            childColumns = ["fieldId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BodyValueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fieldId: Long,
    val date: String,
    val value: Double,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// ---------------- 模块三：验光与眼镜 ----------------

@Entity(tableName = "refraction_exam", indices = [Index("examDate")])
data class RefractionExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examDate: String,
    val leftSph: Double,
    val rightSph: Double,
    /** 负柱镜，范围 −10.00 ~ 0.00 */
    val leftCyl: Double,
    val rightCyl: Double,
    val leftAxis: Int? = null,
    val rightAxis: Int? = null,
    val pd: Double,
    val leftPd: Double? = null,
    val rightPd: Double? = null,
    val optometrist: String? = null,
    val org: String? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "glasses",
    indices = [Index("isCurrent"), Index("sourceExamId")],
    foreignKeys = [
        ForeignKey(
            entity = RefractionExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceExamId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class GlassesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String? = null,
    val purchaseDate: String? = null,
    val isCurrent: Boolean = false,
    val leftSph: Double,
    val rightSph: Double,
    val leftCyl: Double,
    val rightCyl: Double,
    val leftAxis: Int? = null,
    val rightAxis: Int? = null,
    val pd: Double,
    val leftPd: Double? = null,
    val rightPd: Double? = null,
    val refractiveIndex: Double? = null,
    val weightG: Double,
    val frameMaterial: String? = null,
    val frameNote: String? = null,
    val sourceExamId: Long? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
