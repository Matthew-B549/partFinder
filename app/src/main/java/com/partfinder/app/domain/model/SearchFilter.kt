package com.partfinder.app.domain.model

data class SearchFilter(
    val query: String = "",
    val footprints: Set<String> = emptySet(),
    val categories: Set<ComponentCategory> = emptySet(),
    val distributors: Set<Distributor> = emptySet(),
    val lifecycleStatuses: Set<LifecycleStatus> = emptySet(),
    val inStockOnly: Boolean = false,
    val sortBy: SortOption = SortOption.RELEVANCE,
) {
    val activeFilterCount: Int
        get() = footprints.size +
            categories.size +
            distributors.size +
            lifecycleStatuses.size +
            if (inStockOnly) 1 else 0

    companion object {
        val CommonFootprints = listOf(
            "0402",
            "0603",
            "0805",
            "SOT-23",
            "SOT-23-5",
            "SOIC-8",
            "VSSOP-8",
            "QFN-8",
            "QFN-24",
        )
    }
}

enum class SortOption(val displayName: String) {
    RELEVANCE("Relevance"),
    PRICE_LOW_TO_HIGH("Price: Low to High"),
    STOCK_HIGH_TO_LOW("Stock: High to Low"),
    MPN_ASC("MPN (A-Z)"),
}
