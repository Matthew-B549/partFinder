package com.partfinder.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.repository.BomRepository
import com.partfinder.app.domain.repository.PartRepository
import com.partfinder.app.ui.compare.CompareSelectionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PartDetailUiState(
    val component: Component? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val replacements: List<Component> = emptyList(),
    val isLoadingReplacements: Boolean = false,
    val replacementsLoaded: Boolean = false,
    val userMessage: String? = null,
)

class PartDetailViewModel(
    private val mpn: String,
    private val partRepository: PartRepository,
    private val bomRepository: BomRepository,
    private val compareStore: CompareSelectionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PartDetailUiState())
    val uiState: StateFlow<PartDetailUiState> = _uiState.asStateFlow()

    val selectedForCompare: StateFlow<List<Component>> = compareStore.selectedParts

    val bomProjects: StateFlow<List<BomProject>> = bomRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        loadPart()
    }

    private fun loadPart() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            partRepository.getPartByMpn(mpn)
                .onSuccess { part ->
                    _uiState.update {
                        it.copy(
                            component = part,
                            isLoading = false,
                            errorMessage = if (part == null) "Part $mpn not found." else null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load part")
                    }
                }
        }
    }

    fun findReplacements() {
        val ref = _uiState.value.component ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReplacements = true) }
            partRepository.findReplacements(ref)
                .onSuccess { candidates ->
                    _uiState.update {
                        it.copy(
                            replacements = candidates,
                            isLoadingReplacements = false,
                            replacementsLoaded = true,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingReplacements = false,
                            userMessage = err.message ?: "Replacement lookup failed",
                        )
                    }
                }
        }
    }

    fun toggleCompare(component: Component) {
        val ok = compareStore.toggle(component)
        if (!ok) {
            _uiState.update {
                it.copy(userMessage = "Compare tray is full (max ${CompareSelectionStore.MAX_COMPARE_ITEMS} parts).")
            }
        }
    }

    fun addToExistingBom(projectId: Long, quantity: Int, designator: String) {
        val part = _uiState.value.component ?: return
        viewModelScope.launch {
            bomRepository.addOrUpdatePart(projectId, part, quantity, designator)
            _uiState.update { it.copy(userMessage = "Saved ${part.mpn} (qty $quantity) to BOM.") }
        }
    }

    fun createBomAndAdd(projectName: String, quantity: Int, designator: String) {
        val part = _uiState.value.component ?: return
        viewModelScope.launch {
            val id = bomRepository.createProject(projectName)
            bomRepository.addOrUpdatePart(id, part, quantity, designator)
            _uiState.update { it.copy(userMessage = "Created \"$projectName\" with ${part.mpn}.") }
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    class Factory(
        private val mpn: String,
        private val partRepository: PartRepository,
        private val bomRepository: BomRepository,
        private val compareStore: CompareSelectionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PartDetailViewModel(mpn, partRepository, bomRepository, compareStore) as T
    }
}
