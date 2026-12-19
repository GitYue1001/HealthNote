package com.yue.health.feature.backup

import com.yue.health.core.db.AllergyRecordEntity
import com.yue.health.core.db.BodyFieldEntity
import com.yue.health.core.db.BodyValueEntity
import com.yue.health.core.db.CycleSettingsEntity
import com.yue.health.core.db.GlassesEntity
import com.yue.health.core.db.LabIndicatorEntity
import com.yue.health.core.db.LabReportEntity
import com.yue.health.core.db.MedicationBatchEntity
import com.yue.health.core.db.MedicationEntity
import com.yue.health.core.db.MedicationLogEntity
import com.yue.health.core.db.PeriodRecordEntity
import com.yue.health.core.db.RefractionExamEntity

/** 全部结构化数据的快照（备份 JSON / WebDAV 共用；不含词典与单位换算这类资产 seed）。 */
data class BackupSnapshot(
    val periodRecords: List<PeriodRecordEntity> = emptyList(),
    val cycleSettings: CycleSettingsEntity? = null,
    val bodyFields: List<BodyFieldEntity> = emptyList(),
    val bodyValues: List<BodyValueEntity> = emptyList(),
    val refractionExams: List<RefractionExamEntity> = emptyList(),
    val glasses: List<GlassesEntity> = emptyList(),
    val labReports: List<LabReportEntity> = emptyList(),
    val labIndicators: List<LabIndicatorEntity> = emptyList(),
    val medications: List<MedicationEntity> = emptyList(),
    val medicationBatches: List<MedicationBatchEntity> = emptyList(),
    val allergyRecords: List<AllergyRecordEntity> = emptyList(),
    val medicationLogs: List<MedicationLogEntity> = emptyList()
) {
    fun totalRows(): Int = periodRecords.size + (if (cycleSettings != null) 1 else 0) +
        bodyFields.size + bodyValues.size + refractionExams.size + glasses.size +
        labReports.size + labIndicators.size + medications.size + medicationBatches.size +
        allergyRecords.size + medicationLogs.size

    fun isEmpty(): Boolean = totalRows() == 0
}
