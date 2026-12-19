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

    init {
        viewModelScope.launch { repo.ensureDictSeeded() }
    }

    val uiState: StateFlow<LabUiState> = repo.observeReports()
        .map { reports -> LabUiState(loading = false, reports = reports) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LabUiState())

    /** 预读 PDF 内的报告日期（弹窗自动填写）；识别不到回调 null。 */
    fun peekReportDate(uri: Uri, onResult: (LocalDate?) -> Unit) {
        viewModelScope.launch { onResult(repo.peekReportDate(uri)) }
    }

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

    // ---- 报告详情 ----

    fun observeIndicators(reportId: Long) = repo.observeIndicators(reportId)

    fun openPlainPdf(reportId: Long, onReady: (java.io.File?) -> Unit) {
        viewModelScope.launch { onReady(repo.openPlainPdf(reportId)) }
    }

    fun releasePlainPdf(reportId: Long) = repo.releasePlainPdf(reportId)

    fun confirmAll(reportId: Long) {
        viewModelScope.launch { repo.confirmAll(reportId) }
    }

    fun addManual(reportId: Long, draft: IndicatorDraft) {
        viewModelScope.launch { repo.addManual(reportId, draft.rawName, draft.value, draft.unit, draft.refLow, draft.refHigh, draft.refText, draft.category) }
    }

    fun updateIndicator(id: Long, draft: IndicatorDraft) {
        viewModelScope.launch { repo.updateIndicator(id, draft) }
    }

    fun deleteIndicator(indicator: LabIndicator) {
        viewModelScope.launch { repo.deleteIndicator(indicator) }
    }

    // ---- 比较 ----

    fun buildCompare(reportIds: List<Long>, onResult: (CompareMatrix?) -> Unit) {
        viewModelScope.launch {
            onResult(
                try {
                    repo.buildCompare(reportIds)
                } catch (e: Exception) {
                    null
                }
            )
        }
    }
}
