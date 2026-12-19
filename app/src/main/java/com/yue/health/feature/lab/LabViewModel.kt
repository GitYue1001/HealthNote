package com.yue.health.feature.lab

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class LabUiState(
    val loading: Boolean = true,
    val reports: List<LabReport> = emptyList()
)

class LabViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = LabRepository(application)

    val uiState: StateFlow<LabUiState> = repo.observeReports()
        .map { reports -> LabUiState(loading = false, reports = reports) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LabUiState())

    /** 导入报告；onResult 错误文案为 null 表示成功（message 为提示语，如重复导入）。 */
    fun importReport(uri: Uri, fileName: String, reportDate: LocalDate, org: String, note: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            when (val r = repo.importReport(uri, fileName, reportDate, org, note)) {
                is LabRepository.ImportResult.Success -> onResult(null)
                is LabRepository.ImportResult.Duplicate -> onResult("该文件已导入过（按文件内容查重）")
                is LabRepository.ImportResult.Error -> onResult(r.message)
            }
        }
    }

    fun deleteReport(reportId: Long) {
        viewModelScope.launch { repo.deleteReport(reportId) }
    }

    /** 编辑报告元信息（日期/机构/备注）；onResult=false 表示报告已不存在。 */
    fun updateReportMeta(reportId: Long, reportDate: LocalDate, org: String, note: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch { onResult(repo.updateReportMeta(reportId, reportDate, org, note)) }
    }

    // ---- 报告详情 ----

    fun observeIndicators(reportId: Long) = repo.observeIndicators(reportId)

    fun openPlainPdf(reportId: Long, tag: String = "", onReady: (java.io.File?) -> Unit) {
        viewModelScope.launch { onReady(repo.openPlainPdf(reportId, tag)) }
    }

    fun releasePlainPdf(reportId: Long, tag: String = "") = repo.releasePlainPdf(reportId, tag)
}
