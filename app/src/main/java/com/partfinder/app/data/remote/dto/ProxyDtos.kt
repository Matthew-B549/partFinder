package com.partfinder.app.data.remote.dto

import com.partfinder.app.domain.model.Component
import kotlinx.serialization.Serializable

@Serializable
data class SearchRequestDto(
    val query: String,
    val footprints: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val distributors: List<String> = emptyList(),
    val lifecycleStatuses: List<String> = emptyList(),
    val inStockOnly: Boolean = false,
)

@Serializable
data class SearchResponseDto(
    val components: List<Component>,
    val totalCount: Int = components.size,
    val cached: Boolean = false,
)

@Serializable
data class ReplacementRequestDto(
    val referenceMpn: String,
    val category: String,
    val packageFootprint: String,
    val attributes: Map<String, String> = emptyMap(),
)
