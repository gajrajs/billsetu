package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DataUiState
import com.example.data.model.LedgerTransaction
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.formatInr
import com.example.ui.components.AddPartyDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SmallMetaPill
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.ForestTeal
import com.example.ui.theme.LedgerIn
import com.example.ui.theme.LedgerOut

private enum class PartyFilter(val label: String) {
    ALL("All"),
    RECEIVABLE("Lena Hai"),
    PAYABLE("Dena Hai"),
    CUSTOMERS("Customers"),
    SUPPLIERS("Suppliers")
}

@Composable
fun PartiesScreen(
    partiesState: DataUiState<List<Party>>,
    txState: DataUiState<List<LedgerTransaction>>,
    onAddParty: (
        name: String,
        type: PartyType,
        phone: String,
        gstin: String,
        msme: Boolean,
        openingBalance: Double,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onDeleteParty: (Party) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PartyFilter.ALL) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedParty by remember { mutableStateOf<Party?>(null) }

    val allTxs = (txState as? DataUiState.Success)?.data.orEmpty()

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
                    Text("Party Ledger", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Customers & suppliers khata balances",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("add_party_button")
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
                placeholder = { Text("Search party name or phone…") },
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
                modifier = Modifier.fillMaxWidth().testTag("party_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PartyFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) }
                    )
                }
            }
        }

        when (partiesState) {
            DataUiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is DataUiState.Error -> {
                item {
                    Text(partiesState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is DataUiState.Success -> {
                val filtered = partiesState.data.filter { p ->
                    val matchesQuery = search.isBlank() ||
                        p.nameLower.contains(search.trim().lowercase()) ||
                        p.phone.contains(search.trim())
                    val matchesFilter = when (filter) {
                        PartyFilter.ALL -> true
                        PartyFilter.RECEIVABLE -> p.balance > 0.0
                        PartyFilter.PAYABLE -> p.balance < 0.0
                        PartyFilter.CUSTOMERS -> p.partyTypeEnum == PartyType.CUSTOMER || p.partyTypeEnum == PartyType.BOTH
                        PartyFilter.SUPPLIERS -> p.partyTypeEnum == PartyType.SUPPLIER || p.partyTypeEnum == PartyType.BOTH
                    }
                    matchesQuery && matchesFilter
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Groups,
                            title = if (partiesState.data.isEmpty()) "No parties yet" else "No matching parties",
                            subtitle = "Add a customer/supplier manually or just speak a transaction in BillSetu AI to auto-create them.",
                            actionLabel = "Add Party",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { party ->
                        PartyLedgerCard(
                            party = party,
                            onClick = { selectedParty = party },
                            onDelete = { onDeleteParty(party) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddPartyDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, type, phone, gstin, msme, opening ->
                onAddParty(name, type, phone, gstin, msme, opening) { ok ->
                    if (ok) showAddDialog = false
                }
            }
        )
    }

    selectedParty?.let { party ->
        val history = allTxs.filter { it.partyId == party.id }
        AlertDialog(
            onDismissRequest = { selectedParty = null },
            title = { Text(party.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val label = when {
                        party.balance > 0 -> "To Receive (Lena Hai): ${formatInr(party.balance)}"
                        party.balance < 0 -> "To Pay (Dena Hai): ${formatInr(-party.balance)}"
                        else -> "Settled (₹0)"
                    }
                    Text(
                        text = label,
                        style = AmountMediumStyle,
                        color = when {
                            party.balance > 0 -> LedgerIn
                            party.balance < 0 -> LedgerOut
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (party.phone.isNotBlank()) {
                        Text("Phone: ${party.phone}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (party.gstin.isNotBlank()) {
                        Text("GSTIN: ${party.gstin}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (party.msmeRegistered) {
                        SmallMetaPill(
                            text = "MSME Sec 43B(h) Registered",
                            bg = MaterialTheme.colorScheme.tertiaryContainer,
                            fg = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Ledger History (${history.size})", style = MaterialTheme.typography.titleMedium)
                    if (history.isEmpty()) {
                        Text(
                            "No transactions linked yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(220.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(history, key = { it.id }) { tx ->
                                TransactionRowCard(tx = tx)
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (party.balance > 0.0) {
                    TextButton(
                        onClick = {
                            val reminder = buildString {
                                append("Namaste ${party.name},\n")
                                append("Friendly payment reminder for pending balance of ${formatInr(party.balance)}.\n")
                                append("Please share confirmation once paid. Thank you!")
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, reminder)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Send Payment Reminder"))
                        },
                        modifier = Modifier.testTag("remind_party_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remind")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedParty = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PartyLedgerCard(
    party: Party,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .testTag("party_card_${party.id}"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ForestTeal.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = party.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    color = ForestTeal,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = party.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallMetaPill(
                        text = party.partyTypeEnum.label,
                        bg = MaterialTheme.colorScheme.surfaceVariant,
                        fg = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (party.msmeRegistered) {
                        SmallMetaPill(
                            text = "MSME",
                            bg = MaterialTheme.colorScheme.tertiaryContainer,
                            fg = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (party.gstin.isNotBlank()) {
                        SmallMetaPill(
                            text = "GST",
                            bg = MaterialTheme.colorScheme.primaryContainer,
                            fg = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (party.phone.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = party.phone,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                val color = when {
                    party.balance > 0 -> LedgerIn
                    party.balance < 0 -> LedgerOut
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = formatInr(kotlin.math.abs(party.balance)),
                    style = AmountMediumStyle,
                    color = color
                )
                Text(
                    text = when {
                        party.balance > 0 -> "Lena Hai"
                        party.balance < 0 -> "Dena Hai"
                        else -> "Settled"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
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
    }
}
