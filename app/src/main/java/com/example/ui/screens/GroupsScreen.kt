package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.ui.TripMateUiState
import com.example.ui.components.AvatarCircle
import com.example.ui.components.BalanceAmountBadge
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.EmptyExpensesState
import com.example.ui.components.GroupCoverImage
import com.example.ui.components.SampleDataBadge

private enum class GroupFilter(val label: String) { ALL("All"), MINE("My Groups"), SAMPLE("Sample") }

@Composable
fun GroupsScreen(
    uiState: TripMateUiState,
    onOpenGroup: (String) -> Unit,
    onCreateGroup: () -> Unit,
    onJoinByCode: () -> Unit,
    onRestoreSample: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(GroupFilter.ALL) }

    val filtered = remember(uiState.groupSummaries, searchQuery, filter) {
        uiState.groupSummaries.filter { s ->
            val matchesFilter = when (filter) {
                GroupFilter.ALL -> true
                GroupFilter.MINE -> !s.group.isSampleData
                GroupFilter.SAMPLE -> s.group.isSampleData
            }
            val matchesQuery = searchQuery.isBlank() ||
                s.group.name.contains(searchQuery, ignoreCase = true) ||
                s.group.description.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    CenteredMaxWidthColumn {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Groups", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${uiState.realGroupCount} personal • ${if (uiState.hasSampleData) "1 sample" else "0 sample"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.OutlinedButton(onClick = onJoinByCode) {
                            Text("Join")
                        }
                        Button(
                            onClick = onCreateGroup,
                            modifier = Modifier.testTag("groups_new_group_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search trips, flatmates, events...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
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
                    GroupFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyExpensesState(
                        title = if (filter == GroupFilter.SAMPLE && !uiState.hasSampleData) {
                            "Sample group removed"
                        } else {
                            "No groups found"
                        },
                        description = if (filter == GroupFilter.SAMPLE && !uiState.hasSampleData) {
                            "You can restore the \"Gujarat Trip 2026\" sample group anytime to explore TripMate."
                        } else {
                            "Create a new group for your next trip, home, couple, or weekend event."
                        },
                        ctaLabel = if (filter == GroupFilter.SAMPLE && !uiState.hasSampleData) "Restore Sample" else "Create Group",
                        onCtaClick = if (filter == GroupFilter.SAMPLE && !uiState.hasSampleData) onRestoreSample else onCreateGroup,
                    )
                }
            } else {
                items(filtered, key = { it.group.id }) { summary ->
                    GroupShowcaseCard(
                        summary = summary,
                        onClick = { onOpenGroup(summary.group.id) },
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun GroupShowcaseCard(
    summary: GroupSummary,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
            ) {
                GroupCoverImage(
                    coverKey = summary.group.coverKey,
                    contentDescription = summary.group.name,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(color = Color.Black.copy(alpha = 0.45f), shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = summary.group.type.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    if (summary.group.isSampleData) {
                        SampleDataBadge()
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                ) {
                    Text(
                        text = summary.group.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                    if (summary.group.description.isNotBlank()) {
                        Text(
                            text = summary.group.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        summary.members.take(5).forEachIndexed { idx, member ->
                            AvatarCircle(
                                name = member.displayName,
                                colorHex = member.avatarColorHex,
                                size = 30.dp,
                                modifier = if (idx > 0) Modifier.padding(start = 2.dp) else Modifier,
                            )
                        }
                        if (summary.members.size > 5) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "+${summary.members.size - 5}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${summary.members.size} members • ${summary.expenses.size} bills",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Total spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Formatters.formatInr(summary.totalSpendPaise), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BalanceAmountBadge(summary.myNetBalancePaise)
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open group",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
