package com.yue.health.feature.cycle

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CycleUiState(
    val loading: Boolean = true,
    val records: List<PeriodRecord> = emptyList(),
    val settings: CycleSettings = CycleSettings(),
    val firedFor: String? = null,
    val today: LocalDate = LocalDate.now()
)

class CycleViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = CycleRepository(application)

    val uiState: StateFlow<CycleUiState> = combine(
        repo.observeRecords(),
        repo.observeSettings(),
        repo.observeFiredFor()
    ) { records, settings, firedFor ->
        CycleUiState(
            loading = false,
            records = records,
            settings = settings,
            firedFor = firedFor,
            today = LocalDate.now()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CycleUiState())

    fun markStart(start: LocalDate, end: LocalDate?) {
        viewModelScope.launch { repo.markStart(start, end) }
    }

    fun markEnd(recordId: Long, end: LocalDate) {
        viewModelScope.launch { repo.markEnd(recordId, end) }
    }

    /** 保存记录；结果通过 onResult 回调（null 表示成功，否则为错误文案）。 */
    fun saveRecord(
        id: Long?,
        start: LocalDate,
        end: LocalDate?,
        flow: String?,
        note: String?,
        onResult: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val error = repo.saveRecord(id, start, end, flow, note)
            onResult(error)
        }
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch { repo.deleteRecord(id) }
    }

    fun updateSettings(transform: (CycleSettings) -> CycleSettings) {
        viewModelScope.launch {
            val current = repo.getSettings()
            repo.saveSettings(transform(current))
        }
    }

    fun completeOnboarding(start: LocalDate, periodLength: Int, cycleLength: Int) {
        viewModelScope.launch { repo.completeOnboarding(start, periodLength, cycleLength) }
    }
}
