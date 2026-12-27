package com.partfinder.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.Distributor
import com.partfinder.app.domain.model.LifecycleStatus
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.model.SortOption
import com.partfinder.app.domain.repository.BomRepository
import com.partfinder.app.domain.repository.PartRepository
import com.partfinder.app.ui.compare.CompareSelectionStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val filter: SearchFilter = SearchFilter(),
    val results: List<Component> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val userMessage: String? = null,
)

class SearchViewModel(
    private val partRepository: PartRepository,
    private val bomRepository: BomRepository,
    private val compareStore: CompareSelectionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val selectedForCompare: StateFlow<List<Component>> = compareStore.selectedParts

    val bomProjects: StateFlow<List<BomProject>> = bomRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var searchJob: Job? = null

    init {
        executeSearch(immediate = true)
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(filter = it.filter.copy(query = query)) }
        executeSearch(immediate = false)
    }

    fun toggleInStockOnly() {
        _uiState.update { it.copy(filter = it.filter.copy(inStockOnly = !it.filter.inStockOnly)) }
        executeSearch(immediate = true)
    }

    fun toggleFootprint(footprint: String) {
        _uiState.update { state ->
            val current = state.filter.footprints
            val next = if (footprint in current) current - footprint else current + footprint
            state.copy(filter = state.filter.copy(footprints = next))
        }
        executeSearch(immediate = true)
    }

    fun toggleDistributor(distributor: Distributor) {
        _uiState.update { state ->
            val current = state.filter.distributors
            val next = if (distributor in current) current - distributor else current + distributor
            state.copy(filter = state.filter.copy(distributors = next))
        }
        executeSearch(immediate = true)
    }

    fun toggleActiveLifecycleOnly() {
        _uiState.update { state ->
            val activeOnly = state.filter.lifecycleStatuses == setOf(LifecycleStatus.ACTIVE)
            val next = if (activeOnly) emptySet() else setOf(LifecycleStatus.ACTIVE)
            state.copy(filter = state.filter.copy(lifecycleStatuses = next))
        }
        executeSearch(immediate = true)
    }

    fun setSortOption(option: SortOption) {
        _uiState.update { it.copy(filter = it.filter.copy(sortBy = option)) }
        executeSearch(immediate = true)
    }

    fun clearFilters() {
        _uiState.update { state ->
            state.copy(filter = SearchFilter(query = state.filter.query))
        }
        executeSearch(immediate = true)
    }

    fun toggleCompare(component: Component) {
        val accepted = compareStore.toggle(component)
        if (!accepted) {
            _uiState.update {
                it.copy(userMessage = "You can compare up to ${CompareSelectionStore.MAX_COMPARE_ITEMS} parts at once.")
            }
        }
    }

    fun addPartToExistingBom(projectId: Long, component: Component, quantity: Int, designator: String) {
        viewModelScope.launch {
            bomRepository.addOrUpdatePart(projectId, component, quantity, designator)
            _uiState.update { it.copy(userMessage = "Added ${component.mpn} (qty $quantity) to BOM.") }
        }
    }

    fun createBomAndAddPart(projectName: String, component: Component, quantity: Int, designator: String) {
        viewModelScope.launch {
            val id = bomRepository.createProject(projectName)
            bomRepository.addOrUpdatePart(id, component, quantity, designator)
            _uiState.update { it.copy(userMessage = "Created \"$projectName\" with ${component.mpn}.") }
        }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun executeSearch(immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(200)
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = partRepository.searchParts(_uiState.value.filter)
            result.onSuccess { parts ->
                _uiState.update { it.copy(results = parts, isLoading = false, errorMessage = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to load parts",
                    )
                }
            }
        }
    }

    class Factory(
        private val partRepository: PartRepository,
        private val bomRepository: BomRepository,
        private val compareStore: CompareSelectionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(partRepository, bomRepository, compareStore) as T
    }
}
