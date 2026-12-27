package com.partfinder.app.ui.compare

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.partfinder.app.data.mock.SampleComponents
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.Distributor
import com.partfinder.app.ui.common.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ComparisonRow(
    val label: String,
    val values: List<String>,
    val hasDifference: Boolean,
    val isPricingOrStock: Boolean = false,
)

data class CompareUiState(
    val parts: List<Component> = emptyList(),
    val rows: List<ComparisonRow> = emptyList(),
    val differencesOnly: Boolean = false,
) {
    val visibleRows: List<ComparisonRow>
        get() = if (differencesOnly) rows.filter { it.hasDifference } else rows

    val differenceCount: Int
        get() = rows.count { it.hasDifference }
}

class CompareViewModel(
    private val compareStore: CompareSelectionStore,
) : ViewModel() {

    private val _differencesOnly = MutableStateFlow(false)

    val uiState: StateFlow<CompareUiState> = combine(
        compareStore.selectedParts,
        _differencesOnly,
    ) { parts, diffOnly ->
        CompareUiState(
            parts = parts,
            rows = buildComparisonRows(parts),
            differencesOnly = diffOnly,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CompareUiState())

    fun toggleDifferencesOnly() {
        _differencesOnly.value = !_differencesOnly.value
    }

    fun removePart(mpn: String) {
        compareStore.remove(mpn)
    }

    fun clearAll() {
        compareStore.clear()
    }

    /**
     * Quick helper for previewing Comparison Mode immediately with 3 SOT-23 MOSFETs.
     */
    fun loadSampleComparison() {
        compareStore.clear()
        SampleComponents.catalog
            .filter { it.packageFootprint == "SOT-23" }
            .take(3)
            .forEach { compareStore.toggle(it) }
    }

    private fun buildComparisonRows(parts: List<Component>): List<ComparisonRow> {
        if (parts.isEmpty()) return emptyList()

        fun row(label: String, isPricingOrStock: Boolean = false, extract: (Component) -> String): ComparisonRow {
            val values = parts.map(extract)
            val normalizedDistinct = values.map { it.trim().lowercase() }.distinct()
            return ComparisonRow(
                label = label,
                values = values,
                hasDifference = parts.size >= 2 && normalizedDistinct.size > 1,
                isPricingOrStock = isPricingOrStock,
            )
        }

        val coreRows = listOf(
            row("Manufacturer") { it.manufacturer },
            row("Footprint") { it.packageFootprint },
            row("Lifecycle") { it.lifecycleStatus.displayName },
            row("Total Stock", isPricingOrStock = true) { Formatters.formatStock(it.totalStock) },
            row("Best Price (Qty 1)", isPricingOrStock = true) { Formatters.formatPrice(it.bestUnitPriceFor(1)) },
            row("Best Price (Qty 100)", isPricingOrStock = true) { Formatters.formatPrice(it.bestUnitPriceFor(100)) },
            row("DigiKey @10", isPricingOrStock = true) {
                Formatters.formatPrice(it.offerFor(Distributor.DIGIKEY)?.unitPriceFor(10))
            },
            row("Mouser @10", isPricingOrStock = true) {
                Formatters.formatPrice(it.offerFor(Distributor.MOUSER)?.unitPriceFor(10))
            },
        )

        val attributeKeys = linkedSetOf<String>()
        parts.forEach { part ->
            part.attributes.keys.forEach { key ->
                if (!key.equals("Lifecycle", ignoreCase = true)) {
                    attributeKeys += key
                }
            }
        }

        val specRows = attributeKeys.map { key ->
            row(key) { part -> part.attributes[key] ?: "—" }
        }

        return coreRows + specRows
    }

    class Factory(
        private val compareStore: CompareSelectionStore,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CompareViewModel(compareStore) as T
    }
}
