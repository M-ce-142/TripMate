package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.ActivityEntry
import com.example.data.Formatters
import com.example.ui.TripMateUiState
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.EmptyExpensesState

private enum class ActivityFilter(val label: String) {
    ALL("All"),
    EXPENSES("Expenses"),
    SETTLEMENTS("Settlements"),
    MY_DATA("My Data"),
    SAMPLE("Sample"),
}

@Composable
fun ActivityScreen(
    uiState: TripMateUiState,
    onExpenseClick: (ActivityEntry.Expense) -> Unit,
    onAddExpense: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ActivityFilter.ALL) }

    val grouped = remember(uiState.allActivity, search, filter) {
        uiState.allActivity
            .filter { entry ->
                val matchFilter = when (filter) {
                    ActivityFilter.ALL -> true
                    ActivityFilter.EXPENSES -> entry is ActivityEntry.Expense
                    ActivityFilter.SETTLEMENTS -> entry is ActivityEntry.Settlement
                    ActivityFilter.MY_DATA -> !entry.isSampleData
                    ActivityFilter.SAMPLE -> entry.isSampleData
                }
                val matchSearch = search.isBlank() || when (entry) {
                    is ActivityEntry.Expense -> entry.item.description.contains(search, true) ||
                        entry.groupName.contains(search, true) ||
                        entry.payerName.contains(search, true)
                    is ActivityEntry.Settlement -> entry.fromName.contains(search, true) ||
                        entry.toName.contains(search, true) ||
                        entry.groupName.contains(search, true)
                }
                matchFilter && matchSearch
            }
            .groupBy { Formatters.formatDateBucket(it.dateMillis) }
    }

    CenteredMaxWidthColumn {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text("Activity", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "All expenses and repayments across your groups",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search description, member, or group...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActivityFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                        )
                    }
                }
            }

            if (grouped.isEmpty()) {
                item {
                    EmptyExpensesState(
                        title = "No matching activity",
                        description = "Try another filter or record a new expense.",
                        ctaLabel = if (uiState.groupSummaries.isNotEmpty()) "Add Expense" else null,
                        onCtaClick = if (uiState.groupSummaries.isNotEmpty()) onAddExpense else null,
                    )
                }
            } else {
                grouped.forEach { (dateLabel, list) ->
                    item(key = "hdr_$dateLabel") {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(list, key = { it.id }) { entry ->
                        ActivityRowCard(
                            entry = entry,
                            onClick = {
                                if (entry is ActivityEntry.Expense) onExpenseClick(entry)
                            },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}
