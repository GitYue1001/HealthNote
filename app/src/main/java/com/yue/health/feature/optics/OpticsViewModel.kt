package com.yue.health.feature.optics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class OpticsUiState(
    val loading: Boolean = true,
    val exams: List<RefractionExam> = emptyList(),
    val glasses: List<Glasses> = emptyList(),
    val today: LocalDate = LocalDate.now()
)

class OpticsViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = OpticsRepository(application)

    val uiState: StateFlow<OpticsUiState> = combine(
        repo.observeExams(),
        repo.observeGlasses()
    ) { exams, glasses ->
        OpticsUiState(loading = false, exams = exams, glasses = glasses, today = LocalDate.now())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OpticsUiState())

    /** 新增 / 更新验光记录；onResult(记录 id, 错误文案)。 */
    fun saveExam(examId: Long?, draft: ExamDraft, onResult: (Long, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val id = repo.saveExam(examId, draft)
                onResult(id, if (id == 0L) "保存失败：记录不存在" else null)
            } catch (e: Exception) {
                onResult(0L, "保存失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun deleteExam(examId: Long) {
        viewModelScope.launch { repo.deleteExam(examId) }
    }

    fun saveGlasses(glassesId: Long?, draft: GlassesDraft, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                val id = repo.saveGlasses(glassesId, draft)
                onResult(if (id == 0L) "保存失败：记录不存在" else null)
            } catch (e: Exception) {
                onResult("保存失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun setCurrentGlasses(glassesId: Long) {
        viewModelScope.launch { repo.setCurrent(glassesId) }
    }

    fun deleteGlasses(glassesId: Long) {
        viewModelScope.launch { repo.deleteGlasses(glassesId) }
    }
}
