package com.yue.health.feature.body

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class BodyUiState(
    val loading: Boolean = true,
    val fields: List<BodyField> = emptyList(),
    val values: List<BodyValue> = emptyList(),
    val today: LocalDate = LocalDate.now()
)

class BodyViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = BodyRepository(application)

    val uiState: StateFlow<BodyUiState> = combine(
        repo.observeFields(),
        repo.observeValues()
    ) { fields, values ->
        BodyUiState(loading = false, fields = fields, values = values, today = LocalDate.now())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyUiState())

    fun saveDay(
        date: LocalDate,
        inputs: Map<Long, Double?>,
        note: String?,
        onResult: (String?) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repo.saveDay(date, inputs, note))
        }
    }

    fun deleteValue(fieldId: Long, date: LocalDate) {
        viewModelScope.launch { repo.deleteValue(fieldId, date) }
    }

    fun addField(name: String, unit: String, decimals: Int, onResult: (String?) -> Unit) {
        viewModelScope.launch { onResult(repo.addField(name, unit, decimals)) }
    }

    fun deleteField(fieldId: Long, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch { onResult(repo.deleteField(fieldId)) }
    }

    /** 首页长按拖动排序后保存新顺序。 */
    fun reorderFields(orderedIds: List<Long>) {
        viewModelScope.launch { repo.reorderFields(orderedIds) }
    }
}
