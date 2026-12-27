package com.partfinder.app.ui.compare

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.partfinder.app.domain.model.Component
import com.partfinder.app.ui.common.ComponentThumbnail
import com.partfinder.app.ui.common.FootprintBadge

private val LABEL_COL_WIDTH = 132.dp
private val PART_COL_WIDTH = 148.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CompareScreen(
    viewModel: CompareViewModel,
    onOpenPart: (String) -> Unit,
    onGoToSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val horizontalScrollState = rememberScrollState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Compare Parts (${uiState.parts.size}/4)") },
                actions = {
                    if (uiState.parts.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearAll) {
                            Text("Clear")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (uiState.parts.size < 2) {
            EmptyCompareState(
                selectedCount = uiState.parts.size,
                onGoToSearch = onGoToSearch,
                onLoadSample = viewModel::loadSampleComparison,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                // Controls bar: Diff legend + Differences Only toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${uiState.differenceCount} differing specs highlighted",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilterChip(
                        selected = uiState.differencesOnly,
                        onClick = viewModel::toggleDifferencesOnly,
                        label = { Text("Differences only") },
                        leadingIcon = if (uiState.differencesOnly) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                }

                HorizontalDivider()

                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    stickyHeader {
                        ComparisonHeaderRow(
                            parts = uiState.parts,
                            scrollState = horizontalScrollState,
                            onOpenPart = onOpenPart,
                            onRemovePart = viewModel::removePart,
                        )
                        HorizontalDivider()
                    }

                    items(uiState.visibleRows, key = { it.label }) { row ->
                        ComparisonDataRow(
                            row = row,
                            scrollState = horizontalScrollState,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonHeaderRow(
    parts: List<Component>,
    scrollState: ScrollState,
    onOpenPart: (String) -> Unit,
    onRemovePart: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(LABEL_COL_WIDTH)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = "Parameter",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(modifier = Modifier.horizontalScroll(scrollState)) {
            parts.forEach { part ->
                Column(
                    modifier = Modifier
                        .width(PART_COL_WIDTH)
                        .clickable { onOpenPart(part.mpn) }
                        .padding(horizontal = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = part.mpn,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onRemovePart(part.mpn) },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove ${part.mpn}",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ComponentThumbnail(
                            imageUrl = part.imageUrl,
                            contentDescription = part.mpn,
                            size = 40.dp,
                        )
                        FootprintBadge(part.packageFootprint)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonDataRow(
    row: ComparisonRow,
    scrollState: ScrollState,
) {
    val highlightColor = if (row.hasDifference) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(highlightColor)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .width(LABEL_COL_WIDTH)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (row.hasDifference) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (row.hasDifference) {
                Text(
                    text = "Differs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Row(modifier = Modifier.horizontalScroll(scrollState)) {
            row.values.forEach { value ->
                Box(
                    modifier = Modifier
                        .width(PART_COL_WIDTH)
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (row.hasDifference) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCompareState(
    selectedCount: Int,
    onGoToSearch: () -> Unit,
    onLoadSample: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.CompareArrows,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (selectedCount == 0) {
                "Select 2 to 4 parts to compare"
            } else {
                "Select at least 1 more part to compare"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tap Compare on any part card in Search to inspect parametric specs, stock, and tiered pricing side-by-side.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onGoToSearch) {
                Text("Browse Parts")
            }
            OutlinedButton(onClick = onLoadSample) {
                Text("Load Sample 3-Way")
            }
        }
    }
}
