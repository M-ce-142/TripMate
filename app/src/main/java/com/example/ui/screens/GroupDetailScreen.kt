package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ActivityEntry
import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.Formatters
import com.example.data.GroupSummary
import com.example.data.Member
import com.example.data.MemberRole
import com.example.ui.components.AvatarCircle
import com.example.ui.components.BalanceAmountBadge
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.EmptyExpensesState
import com.example.ui.components.GroupCoverImage
import com.example.ui.components.SampleDataBadge
import com.example.ui.components.SectionHeader
import com.example.ui.sheets.SettlePrefill
import com.example.ui.theme.TripMateThemeTokens

@Composable
fun GroupDetailScreen(
    summary: GroupSummary,
    activeMemberId: String,
    onSelectActiveMember: (String) -> Unit,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onSettleUp: (SettlePrefill?) -> Unit,
    onInviteMember: () -> Unit,
    onOpenAdminSettings: () -> Unit,
    onRemoveMember: (Member) -> Unit,
    onExportPdf: () -> Unit,
    onDeleteGroup: () -> Unit,
    onExpenseClick: (ActivityEntry.Expense) -> Unit,
) {
    BackHandler(onBack = onBack)

    var selectedCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var memberPendingRemoval by remember { mutableStateOf<Member?>(null) }

    val membersById = remember(summary.members) { summary.members.associateBy { it.id } }
    val activeMember = remember(summary.members, activeMemberId) {
        summary.members.firstOrNull { it.id == activeMemberId }
            ?: summary.members.firstOrNull { it.isCurrentUser }
            ?: summary.members.firstOrNull()
    }
    val isAdmin = activeMember?.role == MemberRole.OWNER
    val myMemberId = remember(summary.members) { summary.members.firstOrNull { it.isCurrentUser }?.id }
    val ext = TripMateThemeTokens.colors
    val capacityRatio = (summary.members.size.toFloat() / summary.group.maxMembers.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val openSlots = (summary.group.maxMembers - summary.members.size).coerceAtLeast(0)

    val entries = remember(summary, selectedCategory) {
        val list = mutableListOf<ActivityEntry>()
        summary.expenses
            .filter { selectedCategory == null || it.category == selectedCategory }
            .forEach { exp ->
                list.add(
                    ActivityEntry.Expense(
                        item = exp,
                        groupName = summary.group.name,
                        payerName = membersById[exp.payerMemberId]?.displayName ?: "Member",
                        myImpactPaise = BalanceCalculator.expenseImpactForCurrentUser(exp, myMemberId),
                    )
                )
            }
        if (selectedCategory == null) {
            summary.settlements.forEach { st ->
                list.add(
                    ActivityEntry.Settlement(
                        item = st,
                        groupName = summary.group.name,
                        fromName = membersById[st.fromMemberId]?.displayName ?: "Member",
                        toName = membersById[st.toMemberId]?.displayName ?: "Member",
                    )
                )
            }
        }
        list.sortedByDescending { it.dateMillis }
    }

    CenteredMaxWidthColumn {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Banner Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp),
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
                                    listOf(
                                        Color.Black.copy(alpha = 0.35f),
                                        Color.Black.copy(alpha = 0.15f),
                                        Color.Black.copy(alpha = 0.80f),
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (summary.group.isSampleData) SampleDataBadge()
                            IconButton(
                                onClick = onExportPdf,
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, "Export PDF report", tint = Color.White)
                            }
                            if (isAdmin) {
                                IconButton(
                                    onClick = onOpenAdminSettings,
                                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
                                ) {
                                    Icon(Icons.Rounded.Settings, "Admin settings", tint = Color.White)
                                }
                                IconButton(
                                    onClick = { showDeleteConfirm = true },
                                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete group", tint = Color.White)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = summary.group.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                        )
                        val subtitle = listOfNotNull(
                            summary.group.tripDateLabel.takeIf { it.isNotBlank() },
                            summary.group.description.takeIf { it.isNotBlank() },
                        ).joinToString(" • ")
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Active Role Switcher (to test Admin vs Member permissions directly on device)
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isAdmin) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isAdmin) MaterialTheme.colorScheme.primary else ext.sampleText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isAdmin) "Acting as Admin (${activeMember?.displayName ?: "You"})"
                            else "Acting as Member (${activeMember?.displayName ?: "Member"}) — Admin settings locked",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isAdmin) MaterialTheme.colorScheme.primary else ext.sampleText,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        summary.members.forEach { m ->
                            val selected = activeMember?.id == m.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectActiveMember(m.id) },
                                label = {
                                    Text(
                                        if (m.role == MemberRole.OWNER) "${m.displayName.substringBefore(" ")} (Admin)"
                                        else m.displayName.substringBefore(" ")
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Stats & Quick Actions
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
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
                                Column {
                                    Text("Total Group Spend", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(Formatters.formatInr(summary.totalSpendPaise), style = MaterialTheme.typography.headlineSmall)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Your balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    BalanceAmountBadge(summary.myNetBalancePaise)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Member Capacity: ${summary.members.size} / ${summary.group.maxMembers}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (openSlots > 0) "$openSlots slots open" else "Full",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (openSlots > 0) ext.owedText else ext.oweText,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { capacityRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = if (openSlots > 0) MaterialTheme.colorScheme.primary else ext.oweText,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = onAddExpense, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Expense")
                        }
                        OutlinedButton(onClick = { onSettleUp(SettlePrefill(summary.group.id)) }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.Handshake, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Settle")
                        }
                        if (isAdmin) {
                            OutlinedButton(
                                onClick = onInviteMember,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Invite")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onExportPdf,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Report")
                            }
                        }
                    }
                }
            }

            // Members Roster (Admin can remove non-admin members)
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionHeader(
                        title = "Members (${summary.members.size}/${summary.group.maxMembers})",
                        actionLabel = if (isAdmin) "Settings" else null,
                        onActionClick = if (isAdmin) onOpenAdminSettings else null,
                    )
                    summary.memberLedgers.forEach { ledger ->
                        val member = membersById[ledger.memberId]
                        val isOwner = member?.role == MemberRole.OWNER
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AvatarCircle(ledger.displayName, ledger.avatarColorHex, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            if (ledger.isCurrentUser) "${ledger.displayName} (You)" else ledger.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        if (isOwner) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(999.dp),
                                            ) {
                                                Text(
                                                    "Admin",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "Paid ${Formatters.formatInr(ledger.totalPaidPaise)} • Share ${Formatters.formatInr(ledger.totalSharePaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = Formatters.formatInr(ledger.netBalancePaise, showSign = true),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = when {
                                        ledger.netBalancePaise > 0L -> ext.owedText
                                        ledger.netBalancePaise < 0L -> ext.oweText
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.Bold,
                                )
                                if (isAdmin && !isOwner && member != null) {
                                    IconButton(onClick = { memberPendingRemoval = member }) {
                                        Icon(
                                            Icons.Rounded.PersonRemove,
                                            contentDescription = "Remove ${member.displayName}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Simplified "Who owes whom"
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionHeader(
                        title = "Who owes whom",
                        subtitle = "Minimized transfer plan",
                    )
                    if (summary.simplifiedDebts.isEmpty()) {
                        Surface(
                            color = ext.owedContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "All balances in this group are settled.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.owedText,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        summary.simplifiedDebts.forEach { debt ->
                            val from = membersById[debt.fromMemberId]
                            val to = membersById[debt.toMemberId]
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = from?.let { if (it.isCurrentUser) "You" else it.displayName.substringBefore(" ") } ?: "?",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = to?.let { if (it.isCurrentUser) "You" else it.displayName.substringBefore(" ") } ?: "?",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = Formatters.formatInr(debt.amountPaise),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ext.owedText,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    TextButton(
                                        onClick = {
                                            onSettleUp(
                                                SettlePrefill(
                                                    groupId = summary.group.id,
                                                    fromMemberId = debt.fromMemberId,
                                                    toMemberId = debt.toMemberId,
                                                    amountPaise = debt.amountPaise,
                                                )
                                            )
                                        },
                                    ) {
                                        Text("Settle")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Category filter chips + Expense List
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SectionHeader(
                        title = "Expenses & Repayments",
                        subtitle = "${entries.size} entries • Any member can add expenses",
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All") },
                        )
                        ExpenseCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat.label) },
                            )
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EmptyExpensesState(
                            title = "No expenses yet",
                            description = "Add the first bill to automatically split costs and calculate who owes whom.",
                            ctaLabel = "Add Expense",
                            onCtaClick = onAddExpense,
                        )
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    ActivityRowCard(
                        entry = entry,
                        onClick = {
                            if (entry is ActivityEntry.Expense) onExpenseClick(entry)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${summary.group.name}\"?") },
            text = { Text("This removes the group, its members, expenses, invitations, and settlements from local storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteGroup()
                        onBack()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    memberPendingRemoval?.let { target ->
        AlertDialog(
            onDismissRequest = { memberPendingRemoval = null },
            title = { Text("Remove ${target.displayName}?") },
            text = { Text("Only the group administrator can remove members. Existing historical expenses will remain recorded.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        memberPendingRemoval = null
                        onRemoveMember(target)
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { memberPendingRemoval = null }) { Text("Cancel") }
            },
        )
    }
}
