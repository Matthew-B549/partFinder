package com.partfinder.app.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.Distributor
import com.partfinder.app.domain.model.LifecycleStatus
import com.partfinder.app.domain.model.SearchFilter
import com.partfinder.app.domain.model.SortOption
import com.partfinder.app.ui.common.AddToBomDialog
import com.partfinder.app.ui.common.ComponentThumbnail
import com.partfinder.app.ui.common.FootprintBadge
import com.partfinder.app.ui.common.Formatters
import com.partfinder.app.ui.common.LifecycleBadge

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onPartClick: (String) -> Unit,
    onOpenCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val compareParts by viewModel.selectedForCompare.collectAsStateWithLifecycle()
    val bomProjects by viewModel.bomProjects.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var partForBomDialog by remember { mutableStateOf<Component?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (compareParts.size >= 2) {
                ExtendedFloatingActionButton(
                    onClick = onOpenCompare,
                    icon = { Icon(Icons.Default.CompareArrows, contentDescription = null) },
                    text = { Text("Compare (${compareParts.size})") },
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = if (compareParts.size >= 2) 88.dp else 16.dp),
        ) {
            stickyHeader {
                StickySearchHeader(
                    filter = uiState.filter,
                    resultCount = uiState.results.size,
                    showSortMenu = showSortMenu,
                    onShowSortMenuChange = { showSortMenu = it },
                    onQueryChange = viewModel::onQueryChange,
                    onToggleInStock = viewModel::toggleInStockOnly,
                    onToggleDistributor = viewModel::toggleDistributor,
                    onToggleFootprint = viewModel::toggleFootprint,
                    onToggleActiveOnly = viewModel::toggleActiveLifecycleOnly,
                    onSelectSort = viewModel::setSortOption,
                    onClearFilters = viewModel::clearFilters,
                )
            }

            when {
                uiState.isLoading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                uiState.errorMessage != null -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = uiState.errorMessage ?: "Error",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }

                uiState.results.isEmpty() -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "No matching parts found",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Try broadening your query or clearing active footprint/stock filters.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (uiState.filter.activeFilterCount > 0) {
                                TextButton(onClick = viewModel::clearFilters) {
                                    Text("Clear Filters")
                                }
                            }
                        }
                    }
                }

                else -> {
                    items(uiState.results, key = { it.mpn }) { component ->
                        val isCompared = compareParts.any { it.mpn.equals(component.mpn, ignoreCase = true) }
                        PartResultCard(
                            component = component,
                            isSelectedForCompare = isCompared,
                            onClick = { onPartClick(component.mpn) },
                            onToggleCompare = { viewModel.toggleCompare(component) },
                            onAddToBom = { partForBomDialog = component },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    partForBomDialog?.let { component ->
        AddToBomDialog(
            component = component,
            projects = bomProjects,
            onDismiss = { partForBomDialog = null },
            onAddToExistingProject = { projectId, qty, designator ->
                viewModel.addPartToExistingBom(projectId, component, qty, designator)
            },
            onCreateProjectAndAdd = { name, qty, designator ->
                viewModel.createBomAndAddPart(name, component, qty, designator)
            },
        )
    }
}

@Composable
private fun StickySearchHeader(
    filter: SearchFilter,
    resultCount: Int,
    showSortMenu: Boolean,
    onShowSortMenuChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleInStock: () -> Unit,
    onToggleDistributor: (Distributor) -> Unit,
    onToggleFootprint: (String) -> Unit,
    onToggleActiveOnly: () -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onClearFilters: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = 12.dp, bottom = 8.dp),
    ) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Search MPN, spec, or part (e.g., 10k 0603, LM358, MOSFET)") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = {
                if (filter.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Horizontal filter chips: In Stock, Distributor, Lifecycle, Footprints
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = filter.inStockOnly,
                onClick = onToggleInStock,
                label = { Text("In Stock") },
                leadingIcon = if (filter.inStockOnly) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )

            Distributor.entries.forEach { dist ->
                val selected = dist in filter.distributors
                FilterChip(
                    selected = selected,
                    onClick = { onToggleDistributor(dist) },
                    label = { Text(dist.displayName) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                )
            }

            val activeOnly = filter.lifecycleStatuses == setOf(LifecycleStatus.ACTIVE)
            FilterChip(
                selected = activeOnly,
                onClick = onToggleActiveOnly,
                label = { Text("Active") },
                leadingIcon = if (activeOnly) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )

            SearchFilter.CommonFootprints.forEach { fp ->
                val selected = fp in filter.footprints
                FilterChip(
                    selected = selected,
                    onClick = { onToggleFootprint(fp) },
                    label = { Text(fp) },
                )
            }
        }

        // Result count + Sort + Clear filters row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$resultCount parts",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (filter.activeFilterCount > 0) {
                    TextButton(onClick = onClearFilters) {
                        Text("Clear (${filter.activeFilterCount})")
                    }
                }
                Box {
                    TextButton(onClick = { onShowSortMenuChange(true) }) {
                        Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(filter.sortBy.displayName)
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { onShowSortMenuChange(false) },
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayName) },
                                onClick = {
                                    onSelectSort(option)
                                    onShowSortMenuChange(false)
                                },
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()
    }
}

@Composable
private fun PartResultCard(
    component: Component,
    isSelectedForCompare: Boolean,
    onClick: () -> Unit,
    onToggleCompare: () -> Unit,
    onAddToBom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = if (isSelectedForCompare) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                ComponentThumbnail(
                    imageUrl = component.imageUrl,
                    contentDescription = component.mpn,
                    size = 56.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = component.mpn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = component.manufacturer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FootprintBadge(component.packageFootprint)
                        LifecycleBadge(component.lifecycleStatus)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = component.description,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Stock + Best Unit Price strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Stock: ${Formatters.formatStock(component.totalStock)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (component.isInStock) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    val distSummary = component.offers.joinToString(" • ") { offer ->
                        "${offer.distributor.displayName}: ${Formatters.formatStock(offer.stockCount)}"
                    }
                    Text(
                        text = distSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${Formatters.formatPrice(component.bestUnitPriceFor(1))} / ea",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    component.bestUnitPriceFor(100)?.let { p100 ->
                        Text(
                            text = "${Formatters.formatPrice(p100)} @100",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onToggleCompare,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = if (isSelectedForCompare) Icons.Default.Check else Icons.Default.CompareArrows,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSelectedForCompare) "In Compare" else "Compare")
                }

                OutlinedButton(
                    onClick = onAddToBom,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.AddShoppingCart,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add to BOM")
                }
            }
        }
    }
}
