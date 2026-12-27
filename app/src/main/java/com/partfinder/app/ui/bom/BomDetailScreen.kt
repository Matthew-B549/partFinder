package com.partfinder.app.ui.bom

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.partfinder.app.domain.model.BomLineItem
import com.partfinder.app.domain.model.CartComparisonSummary
import com.partfinder.app.domain.model.Distributor
import com.partfinder.app.domain.model.DistributorCartTotal
import com.partfinder.app.ui.common.ClipboardHelper
import com.partfinder.app.ui.common.ComponentThumbnail
import com.partfinder.app.ui.common.FootprintBadge
import com.partfinder.app.ui.common.Formatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BomDetailScreen(
    viewModel: BomDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenPart: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var editingItem by remember { mutableStateOf<BomLineItem?>(null) }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(uiState.project?.name ?: "BOM Optimizer") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val csv = viewModel.buildCsv() ?: return@IconButton
                            ClipboardHelper.copyText(context, "BOM CSV", csv)
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied BOM CSV to clipboard")
                            }
                        },
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy CSV")
                    }
                    IconButton(
                        onClick = {
                            val csv = viewModel.buildCsv() ?: return@IconButton
                            val name = uiState.project?.name ?: "BOM"
                            ClipboardHelper.shareCsv(context, "$name.csv", csv)
                        },
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share CSV")
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.project == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Project not found")
                }
            }

            else -> {
                val project = uiState.project!!
                val summary = uiState.summary!!

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "cart_summary") {
                        CartComparisonHeader(summary = summary)
                    }

                    if (project.items.isEmpty()) {
                        item {
                            Text(
                                text = "No parts in this BOM yet. Add parts from the Search or Part Detail screens.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        item {
                            Text(
                                text = "Line Items (${project.items.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        items(project.items, key = { it.id }) { lineItem ->
                            val assignment = summary.splitCart.lineAssignments
                                .firstOrNull { it.mpn == lineItem.component.mpn }

                            BomLineItemCard(
                                item = lineItem,
                                chosenDistributor = assignment?.chosenDistributor,
                                onOpenPart = { onOpenPart(lineItem.component.mpn) },
                                onEditQuantity = { editingItem = lineItem },
                                onDelete = { viewModel.removeItem(lineItem.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { item ->
        EditBomItemDialog(
            item = item,
            onDismiss = { editingItem = null },
            onSave = { qty, designator ->
                viewModel.updateItemQuantity(item.id, qty, designator)
                editingItem = null
            },
        )
    }
}

@Composable
private fun CartComparisonHeader(summary: CartComparisonSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Cart Total Comparison",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        // Highlighted Split-Cart card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Split-Cart (Cheapest per Line)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = Formatters.formatCurrency(summary.splitCart.total),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "DigiKey: ${Formatters.formatCurrency(summary.splitCart.digiKeySubtotal)}  •  Mouser: ${Formatters.formatCurrency(summary.splitCart.mouserSubtotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )

                val singleCompleteTotals = listOf(summary.allDigiKey, summary.allMouser)
                    .filter { it.missingItems == 0 }
                    .map { it.subtotal }
                val cheapestSingle = singleCompleteTotals.minOrNull()
                if (cheapestSingle != null && cheapestSingle > summary.splitCart.total + 0.005) {
                    val saved = cheapestSingle - summary.splitCart.total
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Saves ${Formatters.formatCurrency(saved)} vs. cheapest single-distributor cart",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }

        // All-DigiKey vs All-Mouser side-by-side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SingleDistributorTotalCard(
                label = "All-DigiKey",
                total = summary.allDigiKey,
                modifier = Modifier.weight(1f),
            )
            SingleDistributorTotalCard(
                label = "All-Mouser",
                total = summary.allMouser,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SingleDistributorTotalCard(
    label: String,
    total: DistributorCartTotal,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = Formatters.formatCurrency(total.subtotal),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            val statusText = when {
                total.missingItems > 0 -> "${total.missingItems} unavailable"
                total.insufficientStockItems > 0 -> "${total.insufficientStockItems} low/out of stock"
                else -> "All ${total.coveredItems} in stock"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (total.missingItems > 0 || total.insufficientStockItems > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.tertiary
                },
            )
        }
    }
}

@Composable
private fun BomLineItemCard(
    item: BomLineItem,
    chosenDistributor: Distributor?,
    onOpenPart: () -> Unit,
    onEditQuantity: () -> Unit,
    onDelete: () -> Unit,
) {
    val dkOffer = item.component.offerFor(Distributor.DIGIKEY)
    val mouserOffer = item.component.offerFor(Distributor.MOUSER)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenPart),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComponentThumbnail(
                        imageUrl = item.component.imageUrl,
                        contentDescription = item.component.mpn,
                        size = 44.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = item.component.mpn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FootprintBadge(item.component.packageFootprint)
                        }
                        val subtitle = buildString {
                            if (item.designator.isNotBlank()) append("${item.designator} • ")
                            append("Qty: ${item.targetQuantity}")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEditQuantity) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit quantity", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove item", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OfferPriceBreakColumn(
                    distributorName = "DigiKey",
                    unitPrice = dkOffer?.unitPriceFor(item.targetQuantity),
                    extendedPrice = dkOffer?.extendedPriceFor(item.targetQuantity),
                    stockCount = dkOffer?.stockCount ?: 0,
                    requestedQty = item.targetQuantity,
                    isBest = chosenDistributor == Distributor.DIGIKEY,
                    modifier = Modifier.weight(1f),
                )
                OfferPriceBreakColumn(
                    distributorName = "Mouser",
                    unitPrice = mouserOffer?.unitPriceFor(item.targetQuantity),
                    extendedPrice = mouserOffer?.extendedPriceFor(item.targetQuantity),
                    stockCount = mouserOffer?.stockCount ?: 0,
                    requestedQty = item.targetQuantity,
                    isBest = chosenDistributor == Distributor.MOUSER,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun OfferPriceBreakColumn(
    distributorName: String,
    unitPrice: Double?,
    extendedPrice: Double?,
    stockCount: Int,
    requestedQty: Int,
    isBest: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isBest) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = distributorName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (isBest) {
                    Text(
                        text = "BEST",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (unitPrice == null || extendedPrice == null) {
                Text(
                    text = "Unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = Formatters.formatCurrency(extendedPrice),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${Formatters.formatPrice(unitPrice)} / ea",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (stockCount >= requestedQty) {
                        "In stock (${Formatters.formatStock(stockCount)})"
                    } else {
                        "Short stock (${Formatters.formatStock(stockCount)})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (stockCount >= requestedQty) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        }
    }
}

@Composable
private fun EditBomItemDialog(
    item: BomLineItem,
    onDismiss: () -> Unit,
    onSave: (quantity: Int, designator: String) -> Unit,
) {
    var qtyText by remember { mutableStateOf(item.targetQuantity.toString()) }
    var designator by remember { mutableStateOf(item.designator) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${item.component.mpn}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text("Target Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = designator,
                    onValueChange = { designator = it },
                    label = { Text("Designator") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1, designator.trim())
                },
            ) {
                Text("Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
