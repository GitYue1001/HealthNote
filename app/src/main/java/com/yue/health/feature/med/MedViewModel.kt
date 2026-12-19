package com.yue.health.feature.med

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 药箱 UI 状态：分段（药箱/过敏）+ 搜索 + 分组排序后的列表。 */
data class MedUiState(
    val loading: Boolean = true,
    val box: List<MedBoxEntry> = emptyList(),
    val query: String = ""
)

class MedViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = MedRepository(application)

    /** 分段：true=药箱，false=过敏。 */
    val section = MutableStateFlow(true)
    val query = MutableStateFlow("")
    val today: LocalDate = LocalDate.now()

    val defaultRemindDays: StateFlow<Int> = repo.defaultRemindDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 30)
    val reminderEnabled: StateFlow<Boolean> = repo.reminderEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val allergies: StateFlow<List<AllergyRecord>> = repo.observeAllergies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val boxFlow = repo.defaultRemindDays.flatMapLatest { days ->
        repo.observeBox(days, LocalDate.now())
    }

    /** 药箱列表：已过期 → 临期 → 有效分组排序 + 搜索过滤。 */
    val uiState: StateFlow<MedUiState> = combine(boxFlow, query) { entries, q ->
        val filtered = repo.filterBox(entries, q)
        val sorted = sortMedicationsForBox(
            filtered.map { it.medication to it.status },
            earliestExpiryOf = { med -> entries.firstOrNull { it.medication.id == med.id }?.batches?.minOfOrNull { it.expiryDate } }
        ).map { (med, status) ->
            entries.first { it.medication.id == med.id }.copy(status = status)
        }
        MedUiState(loading = false, box = sorted, query = q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedUiState())

    fun setQuery(q: String) { query.value = q }

    // ---- 药物与批次 ----

    fun saveMedication(id: Long, name: String, genericName: String, brandName: String, usageDesc: String, dosageForm: String, note: String, onDone: (Long) -> Unit = {}) {
        viewModelScope.launch { onDone(repo.saveMedication(id, name, genericName, brandName, usageDesc, dosageForm, note)) }
    }

    fun deleteMedication(id: Long) {
        viewModelScope.launch { repo.deleteMedication(id) }
    }

    fun saveBatch(batch: MedicationBatch, onDone: () -> Unit = {}) {
        viewModelScope.launch { repo.saveBatch(batch); onDone() }
    }

    fun deleteBatch(batchId: Long) {
        viewModelScope.launch { repo.deleteBatch(batchId) }
    }

    fun observeBatches(medicationId: Long) = repo.observeBatchesOf(medicationId)

    // ---- 过敏 ----

    fun saveAllergy(id: Long, type: AllergyType, allergen: String, reaction: String, severity: AllergySeverity, confirmedDate: LocalDate?, note: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.saveAllergy(id, type, allergen, reaction, severity, confirmedDate, note)
            onDone()
        }
    }

    fun deleteAllergy(id: Long) {
        viewModelScope.launch { repo.deleteAllergy(id) }
    }

    /** 录入药物时的过敏原匹配提示（命中返回过敏原文本列表）。 */
    fun matchAllergensFor(name: String, genericName: String, brandName: String, usageDesc: String): List<String> =
        matchAllergens(listOf(name, genericName, brandName, usageDesc), allergies.value.map { it.allergen })

    // ---- 用药日志 ----

    fun observeLogs(medicationId: Long) = repo.observeLogs(medicationId)

    fun addLog(medicationId: Long, batchId: Long, takenAtMillis: Long, dose: String, note: String = "") {
        viewModelScope.launch { repo.addLog(medicationId, batchId, takenAtMillis, dose, note) }
    }

    fun deleteLog(id: Long) {
        viewModelScope.launch { repo.deleteLog(id) }
    }
}
