package com.partfinder.app.ui.bom

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.partfinder.app.data.mock.SampleComponents
import com.partfinder.app.domain.model.BomPricingCalculator
import com.partfinder.app.domain.model.BomProject
import com.partfinder.app.domain.model.CartComparisonSummary
import com.partfinder.app.domain.repository.BomRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BomListViewModel(
    private val bomRepository: BomRepository,
) : ViewModel() {

    val projects: StateFlow<List<BomProject>> = bomRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun createProject(name: String, notes: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            bomRepository.createProject(name, notes)
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            bomRepository.deleteProject(projectId)
        }
    }

    /**
     * Seeds a realistic 6-line BOM into Room so the Cart Optimizer
     * (All-DigiKey vs All-Mouser vs Split-Cart + stock warnings) can be tested immediately.
     */
    fun seedSampleBom() {
        viewModelScope.launch {
            val projectId = bomRepository.createProject(
                name = "IoT Sensor Board Rev A",
                notes = "Sample 10-board prototype run with mixed DigiKey/Mouser price breaks",
            )
            val byMpn = SampleComponents.catalog.associateBy { it.mpn }
            val sampleLines = listOf(
                Triple("RC0603FR-0710KL", 100, "R1-R10"),
                Triple("CL10B104KB8NNNC", 100, "C1-C10"),
                Triple("OPA2376AIDR", 10, "U1"),
                Triple("AO3400A", 25, "Q1-Q2"),
                Triple("2N7002LT1G", 50, "Q3-Q7"),
                Triple("TLV75533PDBVR", 10, "U2"),
            )
            sampleLines.forEach { (mpn, qty, designator) ->
                byMpn[mpn]?.let { component ->
                    bomRepository.addOrUpdatePart(projectId, component, qty, designator)
                }
            }
        }
    }

    class Factory(
        private val bomRepository: BomRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BomListViewModel(bomRepository) as T
    }
}

data class BomDetailUiState(
    val project: BomProject? = null,
    val summary: CartComparisonSummary? = null,
    val isLoading: Boolean = true,
)

class BomDetailViewModel(
    private val projectId: Long,
    private val bomRepository: BomRepository,
) : ViewModel() {

    val uiState: StateFlow<BomDetailUiState> = bomRepository.observeProject(projectId)
        .map { project ->
            BomDetailUiState(
                project = project,
                summary = project?.let { BomPricingCalculator.calculate(it.items) },
                isLoading = false,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BomDetailUiState())

    fun updateItemQuantity(itemId: Long, quantity: Int, designator: String) {
        viewModelScope.launch {
            bomRepository.updateItemQuantity(itemId, projectId, quantity.coerceAtLeast(1), designator)
        }
    }

    fun removeItem(itemId: Long) {
        viewModelScope.launch {
            bomRepository.removeItem(itemId, projectId)
        }
    }

    fun buildCsv(): String? {
        val project = uiState.value.project ?: return null
        return BomPricingCalculator.toCsv(project)
    }

    class Factory(
        private val projectId: Long,
        private val bomRepository: BomRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BomDetailViewModel(projectId, bomRepository) as T
    }
}
