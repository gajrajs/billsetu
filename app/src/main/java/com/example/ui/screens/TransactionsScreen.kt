package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DataUiState
import com.example.data.model.DocType
import com.example.data.model.LedgerTransaction
import com.example.data.model.TxType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.TransactionRowCard

@Composable
fun TransactionsScreen(
    txState: DataUiState<List<LedgerTransaction>>,
    onOpenQuickVoucher: () -> Unit,
    onOpenInvoice: (LedgerTransaction) -> Unit,
    onDeleteTx: (LedgerTransaction) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<TxType?>(null) }
    var selectedDocType by remember { mutableStateOf<DocType?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("All Transactions", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Tap any voucher to preview GST invoice / UPI QR",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onOpenQuickVoucher,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("add_tx_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search party, item, invoice no, HSN…") },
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
                modifier = Modifier.fillMaxWidth().testTag("tx_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { selectedType = null },
                    label = { Text("All Types") }
                )
                TxType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(t.shortLabel) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedDocType == null,
                    onClick = { selectedDocType = null },
                    label = { Text("All Docs") }
                )
                DocType.entries.forEach { d ->
                    FilterChip(
                        selected = selectedDocType == d,
                        onClick = { selectedDocType = d },
                        label = { Text(d.label) }
                    )
                }
            }
        }

        when (txState) {
            DataUiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is DataUiState.Error -> {
                item { Text(txState.message, color = MaterialTheme.colorScheme.error) }
            }
            is DataUiState.Success -> {
                val filtered = txState.data.filter { tx ->
                    val typeMatch = selectedType == null || tx.txTypeEnum == selectedType
                    val docMatch = selectedDocType == null || tx.docTypeEnum == selectedDocType
                    val q = search.trim().lowercase()
                    val queryMatch = q.isEmpty() ||
                        tx.partyName.lowercase().contains(q) ||
                        tx.itemName.lowercase().contains(q) ||
                        tx.invoiceNo.lowercase().contains(q) ||
                        tx.hsnCode.lowercase().contains(q) ||
                        tx.partyGstin.lowercase().contains(q) ||
                        tx.notes.lowercase().contains(q)
                    typeMatch && docMatch && queryMatch
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.ReceiptLong,
                            title = if (txState.data.isEmpty()) "No transactions recorded" else "No matching entries",
                            subtitle = "Use BillSetu AI voice assistant, scan a bill, or tap New to record a GST voucher.",
                            actionLabel = "Add Entry",
                            onAction = onOpenQuickVoucher
                        )
                    }
                } else {
                    val grouped = filtered.groupBy { it.txDate }
                    grouped.forEach { (date, list) ->
                        item(key = "header_$date") {
                            Text(
                                text = date,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(list, key = { it.id }) { tx ->
                            TransactionRowCard(
                                tx = tx,
                                onClick = { onOpenInvoice(tx) },
                                onDelete = { onDeleteTx(tx) }
                            )
                        }
                    }
                }
            }
        }
    }
}
