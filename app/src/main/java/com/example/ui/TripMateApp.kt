package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExpenseItem
import com.example.data.GroupSummary
import com.example.data.MemberRole
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GroupDetailScreen
import com.example.ui.screens.GroupInvitationScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.JoinGroupInviteScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.sheets.AddExpenseSheet
import com.example.ui.sheets.AdminGroupSettingsSheet
import com.example.ui.sheets.AuthPreviewSheet
import com.example.ui.sheets.CreateGroupSheet
import com.example.ui.sheets.ExpenseDetailSheet
import com.example.ui.sheets.InviteMemberSheet
import com.example.ui.sheets.JoinByCodeSheet
import com.example.ui.sheets.SettlePrefill
import com.example.ui.sheets.SettleUpSheet
import com.example.ui.sheets.SyncStatusSheet
import com.example.ui.theme.TripMateTheme

@Composable
fun TripMateApp(viewModel: TripMateViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingInvite by viewModel.pendingInvitePreview.collectAsStateWithLifecycle()
    val joinInviteError by viewModel.joinInviteError.collectAsStateWithLifecycle()
    val createdGroupInviteId by viewModel.createdGroupInviteId.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var currentTab by remember { mutableStateOf(MainDestination.DASHBOARD) }
    var openedGroupId by remember { mutableStateOf<String?>(null) }

    // Per-group active member selection (defaults to the group creator/Admin)
    val activeMemberByGroup = remember { mutableStateMapOf<String, String>() }

    // Sheet states
    var showCreateGroup by remember { mutableStateOf(false) }
    var showJoinByCode by remember { mutableStateOf(false) }
    var showAdminSettingsFor by remember { mutableStateOf<GroupSummary?>(null) }
    var showAddExpenseForGroup by remember { mutableStateOf<Pair<Boolean, String?>>(false to null) }
    var editingExpense by remember { mutableStateOf<ExpenseItem?>(null) }
    var settleSheetState by remember { mutableStateOf<Pair<Boolean, SettlePrefill?>>(false to null) }
    var inviteForGroup by remember { mutableStateOf<GroupSummary?>(null) }
    var inspectExpense by remember { mutableStateOf<Pair<ExpenseItem, GroupSummary>?>(null) }
    var showSyncStatus by remember { mutableStateOf(false) }
    var showAuthPreview by remember { mutableStateOf(false) }

    val openedGroupSummary = remember(uiState.groupSummaries, openedGroupId) {
        openedGroupId?.let { id -> uiState.groupSummaries.firstOrNull { it.group.id == id } }
    }

    LaunchedEffect(openedGroupId) {
        val id = openedGroupId ?: return@LaunchedEffect
        val summary = uiState.groupSummaries.firstOrNull { it.group.id == id }
        if (summary?.group?.isSyncedToCloud == true) {
            viewModel.refreshCloudSync(silent = true)
        }
    }

    fun activeMemberIdFor(summary: GroupSummary): String {
        val chosen = activeMemberByGroup[summary.group.id]
        if (chosen != null && summary.members.any { it.id == chosen }) return chosen
        return summary.members.firstOrNull { it.isCurrentUser }?.id
            ?: summary.members.firstOrNull()?.id.orEmpty()
    }

    fun isCurrentActorAdmin(summary: GroupSummary): Boolean {
        val actorId = activeMemberIdFor(summary)
        return summary.members.firstOrNull { it.id == actorId }?.role == MemberRole.OWNER
    }

    TripMateTheme(themePreference = uiState.themePreference) {
        // Full-screen deep-link invitation screen when an invite link is opened
        val inviteResult = pendingInvite
        if (inviteResult != null) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    JoinGroupInviteScreen(
                        preview = inviteResult,
                        isCloudConfigured = uiState.backendStatus.connectionState == com.example.data.sync.BackendConnectionState.SUPABASE_CONNECTED,
                        joinErrorMessage = joinInviteError,
                        onClearError = { viewModel.clearJoinInviteError() },
                        onRetry = { code -> viewModel.openInviteLinkOrCode(code) },
                        onDismiss = { viewModel.dismissInvitePreview() },
                        onJoinConfirmed = { code, name, email, phone ->
                            viewModel.joinByInvite(code, name, email, phone) { joinedGroupId, joinedMemberId ->
                                activeMemberByGroup[joinedGroupId] = joinedMemberId
                                openedGroupId = joinedGroupId
                            }
                        },
                    )
                }
            }
            return@TripMateTheme
        }

        // Full-screen Group Invitation screen shown automatically after creating a group (or when Admin opens it)
        val createdInviteState = createdGroupInviteId
        val createdInviteSummary = createdInviteState?.let { (id, _) ->
            uiState.groupSummaries.firstOrNull { it.group.id == id }
        }
        if (createdInviteSummary != null && createdInviteState != null) {
            val actorId = activeMemberIdFor(createdInviteSummary)
            val isAdmin = isCurrentActorAdmin(createdInviteSummary)
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    GroupInvitationScreen(
                        groupSummary = createdInviteSummary,
                        invitations = uiState.invitations,
                        isAdmin = isAdmin,
                        isJustCreated = createdInviteState.second,
                        onDismiss = { viewModel.dismissCreatedInviteScreen() },
                        onRegenerateLink = { expiryHours ->
                            viewModel.generateInvitation(
                                groupId = createdInviteSummary.group.id,
                                actorMemberId = actorId,
                                channel = com.example.data.InviteChannel.LINK,
                                contactValue = "",
                                expiryHours = expiryHours,
                                regenerate = true,
                            )
                        },
                        onDeactivateLink = { invitationId ->
                            viewModel.deactivateInvitation(createdInviteSummary.group.id, actorId, invitationId)
                        },
                        onPreviewJoinScreen = { linkUrl ->
                            viewModel.dismissCreatedInviteScreen()
                            viewModel.openInviteLinkOrCode(linkUrl)
                        },
                        onFeedback = { msg -> viewModel.notifyMessage(msg) },
                    )
                }
            }
            return@TripMateTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useSidebarRail = maxWidth >= 700.dp

            val contentBody: @Composable (Modifier) -> Unit = { modifier ->
                Box(modifier = modifier.fillMaxSize()) {
                    if (openedGroupSummary != null) {
                        val actorId = activeMemberIdFor(openedGroupSummary)
                        GroupDetailScreen(
                            summary = openedGroupSummary,
                            activeMemberId = actorId,
                            onSelectActiveMember = { newId ->
                                activeMemberByGroup[openedGroupSummary.group.id] = newId
                            },
                            onBack = { openedGroupId = null },
                            onAddExpense = { showAddExpenseForGroup = true to openedGroupSummary.group.id },
                            onSettleUp = { prefill -> settleSheetState = true to prefill },
                            onInviteMember = { inviteForGroup = openedGroupSummary },
                            onOpenAdminSettings = { showAdminSettingsFor = openedGroupSummary },
                            onRemoveMember = { member ->
                                viewModel.removeMember(
                                    groupId = openedGroupSummary.group.id,
                                    actorMemberId = actorId,
                                    targetMemberId = member.id,
                                    targetName = member.displayName,
                                )
                            },
                            onExportPdf = {
                                viewModel.exportPdfReport(context, openedGroupSummary, shareAfter = true)
                            },
                            onDeleteGroup = {
                                viewModel.deleteGroup(
                                    groupId = openedGroupSummary.group.id,
                                    actorMemberId = actorId,
                                    groupName = openedGroupSummary.group.name,
                                    onDeleted = { openedGroupId = null },
                                )
                            },
                            onExpenseClick = { expEntry ->
                                inspectExpense = expEntry.item to openedGroupSummary
                            },
                        )
                    } else {
                        when (currentTab) {
                            MainDestination.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                onOpenGroup = { openedGroupId = it },
                                onOpenGroupsTab = { currentTab = MainDestination.GROUPS },
                                onOpenActivityTab = { currentTab = MainDestination.ACTIVITY },
                                onAddExpense = { gid -> showAddExpenseForGroup = true to gid },
                                onSettleUp = { prefill -> settleSheetState = true to prefill },
                                onCreateGroup = { showCreateGroup = true },
                                onRemoveSampleData = { viewModel.removeSampleData() },
                                onOpenSyncStatus = { showSyncStatus = true },
                                onExpenseClick = { expEntry ->
                                    uiState.groupSummaries.firstOrNull { it.group.id == expEntry.groupId }?.let { gs ->
                                        inspectExpense = expEntry.item to gs
                                    }
                                },
                            )
                            MainDestination.GROUPS -> GroupsScreen(
                                uiState = uiState,
                                onOpenGroup = { openedGroupId = it },
                                onCreateGroup = { showCreateGroup = true },
                                onJoinByCode = { showJoinByCode = true },
                                onRestoreSample = { viewModel.restoreSampleData() },
                            )
                            MainDestination.ACTIVITY -> ActivityScreen(
                                uiState = uiState,
                                onExpenseClick = { expEntry ->
                                    uiState.groupSummaries.firstOrNull { it.group.id == expEntry.groupId }?.let { gs ->
                                        inspectExpense = expEntry.item to gs
                                    }
                                },
                                onAddExpense = { showAddExpenseForGroup = true to null },
                            )
                            MainDestination.REPORTS -> ReportsScreen(
                                uiState = uiState,
                                onExportCsv = { viewModel.buildCsvExport() },
                                onExportPdf = { summary, share ->
                                    viewModel.exportPdfReport(context, summary, share)
                                },
                            )
                            MainDestination.PROFILE -> ProfileScreen(
                                uiState = uiState,
                                onUpdateDisplayName = { viewModel.updateDisplayName(it) },
                                onOpenAuthPreview = { showAuthPreview = true },
                                onOpenSyncStatus = { showSyncStatus = true },
                                onThemeChanged = { viewModel.setThemePreference(it) },
                                onRemoveSampleData = { viewModel.removeSampleData() },
                                onRestoreSampleData = { viewModel.restoreSampleData() },
                            )
                        }
                    }
                }
            }

            if (useSidebarRail) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    floatingActionButton = {
                        if (uiState.groupSummaries.isNotEmpty() && currentTab != MainDestination.PROFILE && currentTab != MainDestination.REPORTS) {
                            FloatingActionButton(
                                onClick = { showAddExpenseForGroup = true to openedGroupId },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("main_add_expense_fab"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add Expense")
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                            header = {
                                Column {
                                    Spacer(Modifier.height(10.dp))
                                    Text("TM", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(6.dp))
                                }
                            },
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = openedGroupSummary == null && currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { openedGroupId = null; currentTab = dest },
                                    icon = { Icon(dest.icon(selected), contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                )
                            }
                        }
                        contentBody(Modifier.weight(1f))
                    }
                }
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            MainDestination.entries.forEach { dest ->
                                val selected = openedGroupSummary == null && currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { openedGroupId = null; currentTab = dest },
                                    icon = { Icon(dest.icon(selected), contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_tab_${dest.name.lowercase()}"),
                                )
                            }
                        }
                    },
                    floatingActionButton = {
                        if (uiState.groupSummaries.isNotEmpty() && (currentTab == MainDestination.DASHBOARD || currentTab == MainDestination.GROUPS || openedGroupSummary != null)) {
                            FloatingActionButton(
                                onClick = { showAddExpenseForGroup = true to openedGroupId },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("main_add_expense_fab"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add Expense")
                            }
                        }
                    },
                ) { innerPadding ->
                    contentBody(Modifier.padding(innerPadding))
                }
            }
        }

        // Modal Sheets
        if (showCreateGroup) {
            CreateGroupSheet(
                onDismiss = { showCreateGroup = false },
                onCreate = { name, desc, type, friends, maxMembers, dates, inviteByLink ->
                    viewModel.createGroup(
                        name = name,
                        description = desc,
                        type = type,
                        memberNames = friends,
                        maxMembers = maxMembers,
                        tripDateLabel = dates,
                        showInviteScreenAfterCreate = inviteByLink,
                    ) { newId ->
                        openedGroupId = newId
                    }
                },
            )
        }

        if (showJoinByCode) {
            JoinByCodeSheet(
                onDismiss = { showJoinByCode = false },
                onLookupCode = { code -> viewModel.openInviteLinkOrCode(code) },
            )
        }

        showAdminSettingsFor?.let { gs ->
            val liveSummary = uiState.groupSummaries.firstOrNull { it.group.id == gs.group.id } ?: gs
            AdminGroupSettingsSheet(
                groupSummary = liveSummary,
                onDismiss = { showAdminSettingsFor = null },
                onSaveSettings = { name, desc, type, maxMembers, dates ->
                    viewModel.updateGroupSettings(
                        groupId = liveSummary.group.id,
                        actorMemberId = activeMemberIdFor(liveSummary),
                        name = name,
                        description = desc,
                        type = type,
                        maxMembers = maxMembers,
                        tripDateLabel = dates,
                    )
                },
            )
        }

        if (showAddExpenseForGroup.first || editingExpense != null) {
            AddExpenseSheet(
                groupSummaries = uiState.groupSummaries,
                initialGroupId = showAddExpenseForGroup.second ?: openedGroupId,
                editingExpense = editingExpense,
                onDismiss = {
                    showAddExpenseForGroup = false to null
                    editingExpense = null
                },
                onSave = { existingId, groupId, desc, amt, payer, cat, splitMode, date, notes, isSample, splits ->
                    val targetGroup = uiState.groupSummaries.firstOrNull { it.group.id == groupId }
                    val creatorMemberId = targetGroup?.let { activeMemberIdFor(it) } ?: payer
                    viewModel.saveExpense(
                        existingExpenseId = existingId,
                        groupId = groupId,
                        description = desc,
                        amountPaise = amt,
                        payerMemberId = payer,
                        createdByMemberId = creatorMemberId,
                        category = cat,
                        splitMode = splitMode,
                        dateMillis = date,
                        notes = notes,
                        isSampleData = isSample,
                        splits = splits,
                    )
                },
            )
        }

        if (settleSheetState.first) {
            SettleUpSheet(
                groupSummaries = uiState.groupSummaries,
                prefill = settleSheetState.second,
                onDismiss = { settleSheetState = false to null },
                onConfirm = { gid, from, to, amt, method, date, note, isSample ->
                    viewModel.recordSettlement(gid, from, to, amt, method, date, note, isSample)
                },
            )
        }

        inviteForGroup?.let { groupSum ->
            val liveSummary = uiState.groupSummaries.firstOrNull { it.group.id == groupSum.group.id } ?: groupSum
            val actorId = activeMemberIdFor(liveSummary)
            val isAdmin = isCurrentActorAdmin(liveSummary)
            InviteMemberSheet(
                groupSummary = liveSummary,
                invitations = uiState.invitations,
                isAdmin = isAdmin,
                onDismiss = { inviteForGroup = null },
                onAddDirectMember = { name, email, phone ->
                    viewModel.addMember(
                        groupId = liveSummary.group.id,
                        actorMemberId = actorId,
                        displayName = name,
                        email = email,
                        phone = phone,
                        isSampleGroup = liveSummary.group.isSampleData,
                        existingCount = liveSummary.members.size,
                    )
                },
                onGenerateInvite = { channel, contact, expiryHours, regenerate, onReady ->
                    viewModel.generateInvitation(
                        groupId = liveSummary.group.id,
                        actorMemberId = actorId,
                        channel = channel,
                        contactValue = contact,
                        expiryHours = expiryHours,
                        regenerate = regenerate,
                        onReady = onReady,
                    )
                },
                onDeactivateInvite = { invId ->
                    viewModel.deactivateInvitation(liveSummary.group.id, actorId, invId)
                },
                onTestOpenInvite = { link ->
                    viewModel.openInviteLinkOrCode(link)
                },
                onOpenFullInviteScreen = {
                    viewModel.openGroupInviteScreen(liveSummary.group.id)
                },
                onFeedback = { msg -> viewModel.notifyMessage(msg) },
            )
        }

        inspectExpense?.let { (expense, groupSum) ->
            ExpenseDetailSheet(
                expense = expense,
                groupSummary = groupSum,
                onDismiss = { inspectExpense = null },
                onEdit = { editingExpense = expense },
                onDelete = { viewModel.deleteExpense(expense.id) },
            )
        }

        if (showSyncStatus) {
            SyncStatusSheet(
                status = uiState.backendStatus,
                onDismiss = { showSyncStatus = false },
                onCheckSync = { viewModel.triggerSyncCheck() },
            )
        }

        if (showAuthPreview) {
            AuthPreviewSheet(
                onDismiss = { showAuthPreview = false },
                onSaveDraftContact = { email, phone ->
                    viewModel.updateLocalContactDraft(email, phone)
                },
            )
        }
    }
}

private fun MainDestination.icon(selected: Boolean) = when (this) {
    MainDestination.DASHBOARD -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MainDestination.GROUPS -> if (selected) Icons.Rounded.Groups else Icons.Outlined.Groups
    MainDestination.ACTIVITY -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
    MainDestination.REPORTS -> if (selected) Icons.Rounded.BarChart else Icons.Outlined.BarChart
    MainDestination.PROFILE -> if (selected) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle
}
