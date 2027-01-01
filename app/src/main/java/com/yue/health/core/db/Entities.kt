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
    /** 镜框尺寸：镜框宽□鼻梁宽-镜腿长（如 52□18-145）；可空。 */
    val frameParams: String? = null,
    val sourceExamId: Long? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// ---------------- 模块五：体检报告（v1.6.0） ----------------

/** 一份体检报告：原始 PDF 加密存私有目录，结构化指标存 t_lab_indicator。 */
@Entity(tableName = "t_lab_report")
data class LabReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    /** SHA-256，用于防重复导入。 */
    val fileHash: String,
    /** 加密 PDF 在私有目录下的绝对路径。 */
    val pdfPath: String,
    val importAt: Long = System.currentTimeMillis(),
    /** 报告日期（ISO，yyyy-MM-dd）。 */
    val reportDate: String,
    val orgName: String = "",
    val note: String = "",
    val pageCount: Int = 0,
    /** PENDING / TEXT_OK / SCANNED / PARSE_FAILED */
    val parseStatus: String = "PENDING"
)

/** 报告中的单个指标；参考范围按本报告独立保存，不用新报告覆盖。 */
@Entity(
    tableName = "t_lab_indicator",
    indices = [Index(value = ["reportId"])],
    foreignKeys = [ForeignKey(
        entity = LabReportEntity::class,
        parentColumns = ["id"],
        childColumns = ["reportId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class LabIndicatorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reportId: Long,
    /** 归一后的词典 code；未归一时为 null，用 rawName 展示。 */
    val standardKey: String? = null,
    val rawName: String,
    val value: Double,
    val unit: String,
    val refLow: Double? = null,
    val refHigh: Double? = null,
    /** 报告原文里的参考范围片段（如「3.9-6.1 mmol/L」）。 */
    val refText: String? = null,
    /** 报告自带异常标记（↑/↓/H/L）：true=异常；null=报告未标。 */
    val abnormalFlag: Boolean? = null,
    /** 无报告标记时按参考范围推断，展示时须注明「按参考范围推断」。 */
    val abnormalInferred: Boolean = false,
    val category: String = "",
    /** PENDING（提取待确认）/ CONFIRMED */
    val status: String = "PENDING",
    /** 来源页码（从 1 开始），便于回跳原始 PDF。 */
    val sourcePage: Int? = null,
    /** 提取时的原始文本片段，供追溯。 */
    val rawSnippet: String? = null,
    /** 识别置信度（如可得）；规则解析暂无置信度，保留字段。 */
    val confidence: Float? = null,
    /** 定性结果（阴性/阳性等）；非空时展示此文本而非数值。 */
    val textValue: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

/** 指标词典：标准名 + 别名（逗号分隔）+ 默认单位 + 分类；首启从 assets JSON seed。 */
@Entity(tableName = "t_indicator_dict")
data class IndicatorDictEntity(
    @PrimaryKey val code: String,
    val standardName: String,
    val aliases: String,
    val defaultUnit: String,
    val category: String
)

/**
 * 单位换算表：to = from × factor。
 * scopeCode 为空表示通用换算；否则仅对指定标准指标 code 生效
 * （mmol/L → mg/dL 的系数随分析物不同：血糖 ×18、总胆固醇 ×38.67、甘油三酯 ×88.57）。
 */
@Entity(tableName = "t_unit_conv")
data class UnitConvEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromUnit: String,
    val toUnit: String,
    val factor: Double,
    val scopeCode: String = ""
)

// ---------------- 模块六：药品与过敏（v1.8.0） ----------------

/** 药物条目：一个药物可有多个批次（t_medication_batch）。 */
@Entity(tableName = "t_medication")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val genericName: String = "",
    /** 用途（如「细菌感染」），用于搜索与过敏原匹配。 */
    val usageDesc: String = "",
    /** 用量（如「每次 1 粒，每日 3 次」），用于列表小字、详情与搜索（1.18.0）。 */
    val dosage: String = "",
    /** 片剂 / 胶囊 / 颗粒 / 液体 / 外用 / 其他 */
    val dosageForm: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 批次：有效期是提醒的依据；一药多批次。 */
@Entity(
    tableName = "t_medication_batch",
    indices = [Index(value = ["medicationId"])],
    foreignKeys = [ForeignKey(
        entity = MedicationEntity::class,
        parentColumns = ["id"],
        childColumns = ["medicationId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class MedicationBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val quantity: Double = 0.0,
    val unit: String = "",
    /** 有效期（ISO，yyyy-MM-dd），必填。 */
    val expiryDate: String,
    val purchaseDate: String = "",
    val storageLocation: String = "",
    /** 临期提醒提前天数；0 表示沿用全局默认。 */
    val remindDaysBefore: Int = 0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** 过敏记录：药物过敏与其他过敏同表，按 type 区分筛选。 */
@Entity(tableName = "t_allergy_record")
data class AllergyRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** DRUG / FOOD / ENVIRONMENT / OTHER */
    val type: String,
    val allergen: String,
    val reaction: String = "",
    /** MILD / MODERATE / SEVERE / SHOCK */
    val severity: String,
    /** 确认时间（ISO，yyyy-MM-dd，可为空表示不确定）。 */
    val confirmedDate: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** 用药日志：可选功能，记录某批次的一次用药。 */
@Entity(
    tableName = "t_medication_log",
    indices = [Index(value = ["medicationId", "takenAt"])],
    foreignKeys = [ForeignKey(
        entity = MedicationEntity::class,
        parentColumns = ["id"],
        childColumns = ["medicationId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class MedicationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val batchId: Long = 0,
    /** 服药时间（epoch 毫秒）。 */
    val takenAt: Long = System.currentTimeMillis(),
    val dose: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
