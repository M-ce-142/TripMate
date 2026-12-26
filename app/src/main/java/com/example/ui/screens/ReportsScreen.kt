package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.ui.TripMateUiState
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.CategorySlice
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.EmptyExpensesState
import com.example.ui.components.MemberContributionChart
import com.example.ui.components.SampleDataBadge

@Composable
fun ReportsScreen(
    uiState: TripMateUiState,
    onExportCsv: () -> String,
    onExportPdf: (GroupSummary, shareAfter: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var selectedGroupId by remember { mutableStateOf<String?>(uiState.groupSummaries.firstOrNull()?.group?.id) }

    val activeSummaries = remember(uiState.groupSummaries, selectedGroupId) {
        if (selectedGroupId == null) uiState.groupSummaries
        else uiState.groupSummaries.filter { it.group.id == selectedGroupId }
    }
    val focusedSummary = remember(activeSummaries) {
        activeSummaries.firstOrNull()
    }

    val allExpenses = remember(activeSummaries) { activeSummaries.flatMap { it.expenses } }
    val totalSpend = remember(allExpenses) { allExpenses.sumOf { it.amountPaise } }
    val totalSettled = remember(activeSummaries) {
        activeSummaries.sumOf { s -> s.settlements.sumOf { it.amountPaise } }
    }
    val slices = remember(allExpenses, totalSpend) {
        if (totalSpend <= 0L) emptyList()
        else allExpenses
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amountPaise }
                CategorySlice(cat, sum, sum.toFloat() / totalSpend.toFloat())
            }
            .sortedByDescending { it.amountPaise }
    }

    val singleGroupLedgers = remember(activeSummaries) {
        if (activeSummaries.size == 1) activeSummaries.first().memberLedgers else emptyList()
    }

    CenteredMaxWidthColumn { isWide ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Expense Reports", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "Professional PDF & CSV reports in INR",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val csv = onExportCsv()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "TripMate Expense Report (INR)")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(intent, "Export TripMate CSV"))
                            },
                            enabled = allExpenses.isNotEmpty(),
                        ) {
                            Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }

                    // PDF Report Actions Card
                    if (focusedSummary != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "PDF Report: ${focusedSummary.group.name}",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            "Includes branding, members, category bars, itemized table & settlement plan",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onExportPdf(focusedSummary, false) },
                                        modifier = Modifier.weight(1f).height(46.dp),
                                    ) {
                                        Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Download PDF")
                                    }
                                    OutlinedButton(
                                        onClick = { onExportPdf(focusedSummary, true) },
                                        modifier = Modifier.weight(1f).height(46.dp),
                                    ) {
                                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share PDF")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.groupSummaries.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedGroupId == null,
                            onClick = { selectedGroupId = null },
                            label = { Text("All Groups") },
                        )
                        uiState.groupSummaries.forEach { s ->
                            FilterChip(
                                selected = selectedGroupId == s.group.id,
                                onClick = { selectedGroupId = s.group.id },
                                label = { Text(s.group.name) },
                            )
                        }
                    }
                }
            }

            if (allExpenses.isEmpty()) {
                item {
                    EmptyExpensesState(
                        title = "No report data yet",
                        description = "Add expenses to unlock category breakdowns, member charts, and PDF exports.",
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ReportMetricCard("Total Spend", Formatters.formatInr(totalSpend), Modifier.weight(1f))
                        ReportMetricCard("Expenses", "${allExpenses.size}", Modifier.weight(1f))
                        ReportMetricCard("Repaid", Formatters.formatInr(totalSettled), Modifier.weight(1f))
                    }
                }

                if (activeSummaries.any { it.group.isSampleData }) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SampleDataBadge()
                            Text(
                                "Report includes sample data from Gujarat Trip 2026.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    if (isWide && singleGroupLedgers.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            DonutCard(slices, totalSpend, Modifier.weight(1f))
                            ContributionCard(singleGroupLedgers, Modifier.weight(1f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            DonutCard(slices, totalSpend)
                            if (singleGroupLedgers.isNotEmpty()) {
                                ContributionCard(singleGroupLedgers)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun ReportMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun DonutCard(
    slices: List<CategorySlice>,
    totalSpend: Long,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Spending by Category", style = MaterialTheme.typography.titleLarge)
            CategoryDonutChart(slices = slices, totalPaise = totalSpend)
        }
    }
}

@Composable
private fun ContributionCard(
    ledgers: List<com.example.data.MemberLedger>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Member Contributions", style = MaterialTheme.typography.titleLarge)
            MemberContributionChart(ledgers = ledgers)
        }
    }
}
