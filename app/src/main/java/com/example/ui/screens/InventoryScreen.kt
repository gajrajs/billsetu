package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DashboardSummary
import com.example.data.model.DataUiState
import com.example.data.model.FeatureFlags
import com.example.data.model.InventoryItem
import com.example.data.model.formatInr
import com.example.data.model.formatQty
import com.example.ui.components.AddItemDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SmallMetaPill
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.ForestTeal
import com.example.ui.theme.LedgerIn
import com.example.ui.theme.LedgerOut

@Composable
fun InventoryScreen(
    itemsState: DataUiState<List<InventoryItem>>,
    summary: DashboardSummary,
    featureFlags: FeatureFlags,
    onAddItem: (
        name: String,
        unit: String,
        salePrice: Double,
        purchasePrice: Double,
        qty: Double,
        alert: Double,
        hsn: String,
        gstRate: Double,
        mrp: Double,
        batchNo: String,
        expiryDate: String,
        serialNo: String,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onAdjustStock: (itemId: String, delta: Double) -> Unit,
    onDeleteItem: (InventoryItem) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var lowStockOnly by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Stock & Items", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Live inventory value ${formatInr(summary.totalStockValue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("add_item_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search items…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("stock_search_input")
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !lowStockOnly,
                    onClick = { lowStockOnly = false },
                    label = { Text("All Items") }
                )
                FilterChip(
                    selected = lowStockOnly,
                    onClick = { lowStockOnly = true },
                    label = { Text("Low Stock (${summary.lowStockCount})") }
                )
            }
        }

        when (itemsState) {
            DataUiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is DataUiState.Error -> {
                item { Text(itemsState.message, color = MaterialTheme.colorScheme.error) }
            }
            is DataUiState.Success -> {
                val filtered = itemsState.data.filter { item ->
                    val matchQuery = search.isBlank() || item.nameLower.contains(search.trim().lowercase())
                    val matchLow = !lowStockOnly || item.needsRestock
                    matchQuery && matchLow
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Inventory2,
                            title = if (itemsState.data.isEmpty()) "No items in stock" else "No matching items",
                            subtitle = "Add products to track stock automatically when you record sales or purchases via voice.",
                            actionLabel = "Add Item",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        StockItemCard(
                            item = item,
                            onAdjust = { delta -> onAdjustStock(item.id, delta) },
                            onDelete = { onDeleteItem(item) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddItemDialog(
            featureFlags = featureFlags,
            onDismiss = { showAddDialog = false },
            onSave = { name, unit, sale, buy, qty, alert, hsn, gst, mrp, batch, exp, serial ->
                onAddItem(name, unit, sale, buy, qty, alert, hsn, gst, mrp, batch, exp, serial) { ok ->
                    if (ok) showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun StockItemCard(
    item: InventoryItem,
    onAdjust: (Double) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (item.needsRestock) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = if (item.needsRestock) LedgerOut else ForestTeal,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.needsRestock) {
                            SmallMetaPill(
                                text = "Low",
                                bg = MaterialTheme.colorScheme.errorContainer,
                                fg = LedgerOut
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("Sale ${formatInr(item.salePrice)} • Buy ${formatInr(item.purchasePrice)}")
                            if (item.mrp > 0.0) append(" • MRP ${formatInr(item.mrp)}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.hsnCode.isNotBlank() || item.gstRate > 0.0 || item.batchNo.isNotBlank() || item.expiryDate.isNotBlank() || item.serialNo.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (item.hsnCode.isNotBlank()) {
                                SmallMetaPill(
                                    text = "HSN ${item.hsnCode}",
                                    bg = MaterialTheme.colorScheme.surfaceVariant,
                                    fg = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.gstRate > 0.0) {
                                SmallMetaPill(
                                    text = "GST ${formatQty(item.gstRate)}%",
                                    bg = MaterialTheme.colorScheme.primaryContainer,
                                    fg = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (item.batchNo.isNotBlank()) {
                                SmallMetaPill(
                                    text = "Batch ${item.batchNo}",
                                    bg = MaterialTheme.colorScheme.secondaryContainer,
                                    fg = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (item.expiryDate.isNotBlank()) {
                                SmallMetaPill(
                                    text = "Exp ${item.expiryDate}",
                                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                                    fg = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            if (item.serialNo.isNotBlank()) {
                                SmallMetaPill(
                                    text = "S/N ${item.serialNo}",
                                    bg = MaterialTheme.colorScheme.surfaceVariant,
                                    fg = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "On Hand",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${formatQty(item.stockQty)} ${item.unit}",
                        style = AmountMediumStyle,
                        fontWeight = FontWeight.Bold,
                        color = if (item.needsRestock) LedgerOut else LedgerIn
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onAdjust(-1.0) },
                                modifier = Modifier.testTag("stock_dec_${item.id}")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease stock", modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "Adjust",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { onAdjust(1.0) },
                                modifier = Modifier.testTag("stock_inc_${item.id}")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase stock", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
