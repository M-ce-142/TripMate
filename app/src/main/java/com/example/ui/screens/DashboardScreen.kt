package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ActivityEntry
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.data.PersonAggregateBalance
import com.example.ui.TripMateUiState
import com.example.ui.components.AvatarCircle
import com.example.ui.components.BalanceAmountBadge
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.EmptyExpensesState
import com.example.ui.components.GroupCoverImage
import com.example.ui.components.LocalStatusChip
import com.example.ui.components.SampleDataBadge
import com.example.ui.components.SampleWorkspaceNoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.sheets.SettlePrefill
import com.example.ui.theme.TripMateThemeTokens

@Composable
fun DashboardScreen(
    uiState: TripMateUiState,
    onOpenGroup: (String) -> Unit,
    onOpenGroupsTab: () -> Unit,
    onOpenActivityTab: () -> Unit,
    onAddExpense: (String?) -> Unit,
    onSettleUp: (SettlePrefill?) -> Unit,
    onCreateGroup: () -> Unit,
    onRemoveSampleData: () -> Unit,
    onOpenSyncStatus: () -> Unit,
    onExpenseClick: (ActivityEntry.Expense) -> Unit,
) {
    CenteredMaxWidthColumn { isWide ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "TripMate",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Welcome back, ${uiState.userProfile.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LocalStatusChip(onClick = onOpenSyncStatus)
                }
            }

            // Hero Balance Card
            item {
                HeroBalanceCard(
                    netBalancePaise = uiState.overallNetBalancePaise,
                    totalExpensesPaise = uiState.totalExpensesPaise,
                    totalOwedToYouPaise = uiState.totalOwedToYouPaise,
                    totalYouOwePaise = uiState.totalYouOwePaise,
                    canAddExpense = uiState.groupSummaries.isNotEmpty(),
                    onAddExpense = { onAddExpense(null) },
                    onSettleUp = { onSettleUp(null) },
                    onCreateGroup = onCreateGroup,
                )
            }

            // Clear Sample Data Banner
            if (uiState.hasSampleData) {
                item {
                    SampleWorkspaceNoticeBanner(
                        onCreateRealGroup = onCreateGroup,
                        onManageSample = onRemoveSampleData,
                    )
                }
            }

            // People who owe you / People you owe
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PeopleBalanceCard(
                            title = "People who owe you",
                            totalPaise = uiState.totalOwedToYouPaise,
                            isPositive = true,
                            people = uiState.peopleWhoOweYou,
                            emptyText = "No one owes you right now.",
                            onSettlePerson = { person ->
                                val b = person.breakdownByGroup.firstOrNull { it.amountPaise > 0L }
                                if (b != null) {
                                    onSettleUp(
                                        SettlePrefill(
                                            groupId = b.groupId,
                                            fromMemberId = b.memberId,
                                            toMemberId = b.myMemberId,
                                            amountPaise = b.amountPaise,
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PeopleBalanceCard(
                            title = "People you owe",
                            totalPaise = uiState.totalYouOwePaise,
                            isPositive = false,
                            people = uiState.peopleYouOwe,
                            emptyText = "You are all caught up.",
                            onSettlePerson = { person ->
                                val b = person.breakdownByGroup.firstOrNull { it.amountPaise < 0L }
                                if (b != null) {
                                    onSettleUp(
                                        SettlePrefill(
                                            groupId = b.groupId,
                                            fromMemberId = b.myMemberId,
                                            toMemberId = b.memberId,
                                            amountPaise = -b.amountPaise,
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PeopleBalanceCard(
                            title = "People who owe you",
                            totalPaise = uiState.totalOwedToYouPaise,
                            isPositive = true,
                            people = uiState.peopleWhoOweYou,
                            emptyText = "No one owes you right now.",
                            onSettlePerson = { person ->
                                val b = person.breakdownByGroup.firstOrNull { it.amountPaise > 0L }
                                if (b != null) {
                                    onSettleUp(
                                        SettlePrefill(
                                            groupId = b.groupId,
                                            fromMemberId = b.memberId,
                                            toMemberId = b.myMemberId,
                                            amountPaise = b.amountPaise,
                                        )
                                    )
                                }
                            },
                        )
                        PeopleBalanceCard(
                            title = "People you owe",
                            totalPaise = uiState.totalYouOwePaise,
                            isPositive = false,
                            people = uiState.peopleYouOwe,
                            emptyText = "You are all caught up.",
                            onSettlePerson = { person ->
                                val b = person.breakdownByGroup.firstOrNull { it.amountPaise < 0L }
                                if (b != null) {
                                    onSettleUp(
                                        SettlePrefill(
                                            groupId = b.groupId,
                                            fromMemberId = b.myMemberId,
                                            toMemberId = b.memberId,
                                            amountPaise = -b.amountPaise,
                                        )
                                    )
                                }
                            },
                        )
                    }
                }
            }

            // Groups Section
            item {
                SectionHeader(
                    title = "Your Groups",
                    subtitle = "${uiState.groupSummaries.size} active",
                    actionLabel = "See all",
                    onActionClick = onOpenGroupsTab,
                )
            }

            if (uiState.groupSummaries.isEmpty()) {
                item {
                    EmptyExpensesState(
                        title = "Start your first group",
                        description = "Create a group for trips, flatmates, events, or daily expenses and split bills effortlessly in INR.",
                        ctaLabel = "Create Group",
                        onCtaClick = onCreateGroup,
                    )
                }
            } else {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.groupSummaries, key = { it.group.id }) { summary ->
                            DashboardGroupCard(
                                summary = summary,
                                onClick = { onOpenGroup(summary.group.id) },
                            )
                        }
                        item {
                            NewGroupMiniCard(onClick = onCreateGroup)
                        }
                    }
                }
            }

            // Recent Activity
            item {
                SectionHeader(
                    title = "Recent Activity",
                    actionLabel = "History",
                    onActionClick = onOpenActivityTab,
                )
            }

            val recent = uiState.allActivity.take(5)
            if (recent.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = "No expenses or settlements yet. Add your first expense to see live balance updates.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(recent, key = { it.id }) { entry ->
                    ActivityRowCard(
                        entry = entry,
                        onClick = {
                            if (entry is ActivityEntry.Expense) onExpenseClick(entry)
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun HeroBalanceCard(
    netBalancePaise: Long,
    totalExpensesPaise: Long,
    totalOwedToYouPaise: Long,
    totalYouOwePaise: Long,
    canAddExpense: Boolean,
    onAddExpense: () -> Unit,
    onSettleUp: () -> Unit,
    onCreateGroup: () -> Unit,
) {
    val ext = TripMateThemeTokens.colors
    val statusLine = when {
        netBalancePaise > 0L -> "Overall, you are owed"
        netBalancePaise < 0L -> "Overall, you owe"
        else -> "You are all settled up"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(ext.heroStart, ext.heroEnd),
                )
            )
            .padding(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                    Text(
                        text = Formatters.formatInr(netBalancePaise, showSign = true),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                    )
                }
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = "Total Expenses",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Text(
                            text = Formatters.formatInr(totalExpensesPaise),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Lent / Borrowed strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroMiniMetric(
                    label = "Owed to you",
                    value = Formatters.formatInr(totalOwedToYouPaise),
                    icon = Icons.Rounded.TrendingUp,
                    modifier = Modifier.weight(1f),
                )
                HeroMiniMetric(
                    label = "You owe",
                    value = Formatters.formatInr(totalYouOwePaise),
                    icon = Icons.Rounded.TrendingDown,
                    modifier = Modifier.weight(1f),
                )
            }

            // Quick Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = if (canAddExpense) onAddExpense else onCreateGroup,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = ext.heroStart,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_add_expense_button"),
                ) {
                    Icon(
                        imageVector = if (canAddExpense) Icons.Rounded.Add else Icons.Rounded.GroupAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (canAddExpense) "Add Expense" else "Create Group",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Button(
                    onClick = onSettleUp,
                    enabled = canAddExpense,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.2f),
                        contentColor = Color.White,
                        disabledContainerColor = Color.White.copy(alpha = 0.1f),
                        disabledContentColor = Color.White.copy(alpha = 0.45f),
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_settle_up_button"),
                ) {
                    Icon(Icons.Rounded.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settle Up", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun HeroMiniMetric(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.13f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PeopleBalanceCard(
    title: String,
    totalPaise: Long,
    isPositive: Boolean,
    people: List<PersonAggregateBalance>,
    emptyText: String,
    onSettlePerson: (PersonAggregateBalance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = TripMateThemeTokens.colors
    val accent = if (isPositive) ext.owedText else ext.oweText
    val pillBg = if (isPositive) ext.owedContainer else ext.oweContainer

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Surface(color = pillBg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = Formatters.formatInr(totalPaise),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (people.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                people.take(4).forEach { person ->
                    val absAmt = if (person.netWithMePaise >= 0L) person.netWithMePaise else -person.netWithMePaise
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSettlePerson(person) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AvatarCircle(person.displayName, person.avatarColorHex, size = 36.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = person.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (person.isSampleData) {
                                    SampleDataBadge()
                                }
                            }
                            Text(
                                text = person.breakdownByGroup.joinToString(" • ") { it.groupName },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatInr(absAmt),
                                style = MaterialTheme.typography.titleSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (isPositive) "Record" else "Settle",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardGroupCard(
    summary: GroupSummary,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(260.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("dashboard_group_card_${summary.group.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp),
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
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                            )
                        )
                )
                if (summary.group.isSampleData) {
                    SampleDataBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = summary.group.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${summary.members.size} members • ${Formatters.formatInr(summary.totalSpendPaise)} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BalanceAmountBadge(summary.myNetBalancePaise)
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open group",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun NewGroupMiniCard(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .width(148.dp)
            .height(172.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "New Group",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Trip, flat or event",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ActivityRowCard(
    entry: ActivityEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = TripMateThemeTokens.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (entry) {
                is ActivityEntry.Expense -> {
                    CategoryIconBadge(entry.item.category, size = 42.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = entry.item.description,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (entry.isSampleData) SampleDataBadge()
                        }
                        Text(
                            text = "${entry.groupName} • Paid by ${entry.payerName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Formatters.formatInr(entry.item.amountPaise),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        val impact = entry.myImpactPaise
                        Text(
                            text = when {
                                impact > 0L -> "lent ${Formatters.formatInr(impact)}"
                                impact < 0L -> "owed ${Formatters.formatInr(-impact)}"
                                else -> "not involved"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                impact > 0L -> ext.owedText
                                impact < 0L -> ext.oweText
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                is ActivityEntry.Settlement -> {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ext.owedContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Handshake, contentDescription = "Settlement", tint = ext.owedText, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${entry.fromName} paid ${entry.toName}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (entry.isSampleData) SampleDataBadge()
                        }
                        Text(
                            text = "${entry.groupName} • ${entry.item.paymentMethod.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = Formatters.formatInr(entry.item.amountPaise),
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.owedText,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
