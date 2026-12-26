package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityEntry
import com.example.data.BalanceCalculator
import com.example.data.ExpenseCategory
import com.example.data.ExpenseGroup
import com.example.data.ExpenseItem
import com.example.data.ExpenseSplit
import com.example.data.GroupInvitation
import com.example.data.GroupSummary
import com.example.data.GroupType
import com.example.data.InviteChannel
import com.example.data.InviteLinkConfig
import com.example.data.InvitePreviewResult
import com.example.data.JoinGroupResult
import com.example.data.Member
import com.example.data.PaymentMethod
import com.example.data.PdfReportGenerator
import com.example.data.PersonAggregateBalance
import com.example.data.SplitMode
import com.example.data.SyncStatus
import com.example.data.TripMateRepository
import com.example.data.UserProfile
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.SampleDataSeeder
import com.example.data.local.TripMateDatabase
import com.example.data.sync.BackendIntegrationStatus
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainDestination(val label: String) {
    DASHBOARD("Home"),
    GROUPS("Groups"),
    ACTIVITY("Activity"),
    REPORTS("Reports"),
    PROFILE("Account"),
}

data class TripMateUiState(
    val isLoading: Boolean = true,
    val userProfile: UserProfile = UserProfile(id = SampleDataSeeder.LOCAL_USER_ID, displayName = "You"),
    val groupSummaries: List<GroupSummary> = emptyList(),
    val personBalances: List<PersonAggregateBalance> = emptyList(),
    val peopleWhoOweYou: List<PersonAggregateBalance> = emptyList(),
    val peopleYouOwe: List<PersonAggregateBalance> = emptyList(),
    val allActivity: List<ActivityEntry> = emptyList(),
    val invitations: List<GroupInvitation> = emptyList(),
    val totalExpensesPaise: Long = 0L,
    val totalYouOwePaise: Long = 0L,
    val totalOwedToYouPaise: Long = 0L,
    val overallNetBalancePaise: Long = 0L,
    val hasSampleData: Boolean = false,
    val realGroupCount: Int = 0,
    val backendStatus: BackendIntegrationStatus = BackendIntegrationStatus(),
    val themePreference: ThemePreference = ThemePreference.LIGHT,
)

class TripMateViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TripMateRepository(
        TripMateDatabase.getInstance(application).tripMateDao()
    )

    private val _themePreference = MutableStateFlow(ThemePreference.LIGHT)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // Active deep-link / invite code preview state
    private val _pendingInvitePreview = MutableStateFlow<InvitePreviewResult?>(null)
    val pendingInvitePreview: StateFlow<InvitePreviewResult?> = _pendingInvitePreview.asStateFlow()

    // Inline error displayed inside Join Group screen (duplicate join, rejected, etc.)
    private val _joinInviteError = MutableStateFlow<String?>(null)
    val joinInviteError: StateFlow<String?> = _joinInviteError.asStateFlow()

    // Group ID + isJustCreated flag for the full-screen Group Invitation view
    private val _createdGroupInviteId = MutableStateFlow<Pair<String, Boolean>?>(null)
    val createdGroupInviteId: StateFlow<Pair<String, Boolean>?> = _createdGroupInviteId.asStateFlow()

    init {
        viewModelScope.launch {
            repository.initializeIfNeeded()
            if (repository.isCloudConfigured) {
                refreshCloudSync(silent = true)
            }
        }
    }

    private data class RawDataBundle(
        val profile: UserProfile,
        val groups: List<ExpenseGroup>,
        val members: List<Member>,
        val expenses: List<ExpenseEntity>,
        val splits: List<ExpenseSplitEntity>,
    )

    private val rawDataFlow = combine(
        repository.userProfile,
        repository.groups,
        repository.members,
        repository.expenses,
        repository.splits,
    ) { profile, groups, members, expenses, splits ->
        RawDataBundle(profile, groups, members, expenses, splits)
    }

    val uiState: StateFlow<TripMateUiState> = combine(
        rawDataFlow,
        repository.settlements,
        repository.invitations,
        _themePreference,
    ) { raw, settlements, invitations, themePref ->
        val splitsByExpense = raw.splits.groupBy { it.expenseId }
        val membersByGroup = raw.members.groupBy { it.groupId }
        val settlementsByGroup = settlements.groupBy { it.groupId }

        val domainExpenses = raw.expenses.map { entity ->
            val mappedSplits = splitsByExpense[entity.id].orEmpty().map { sp ->
                ExpenseSplit(
                    id = sp.id,
                    expenseId = sp.expenseId,
                    memberId = sp.memberId,
                    sharePaise = sp.sharePaise,
                    percentageBasisPoints = sp.percentageBasisPoints,
                )
            }
            ExpenseItem(
                id = entity.id,
                groupId = entity.groupId,
                description = entity.description,
                amountPaise = entity.amountPaise,
                payerMemberId = entity.payerMemberId,
                createdByMemberId = entity.createdByMemberId,
                category = runCatching { ExpenseCategory.valueOf(entity.category) }
                    .getOrDefault(ExpenseCategory.OTHER),
                splitMode = runCatching { SplitMode.valueOf(entity.splitMode) }
                    .getOrDefault(SplitMode.EQUAL),
                dateMillis = entity.dateMillis,
                notes = entity.notes,
                isSampleData = entity.isSampleData,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                syncStatus = runCatching { SyncStatus.valueOf(entity.syncStatus) }
                    .getOrDefault(SyncStatus.LOCAL_ONLY),
                splits = mappedSplits,
            )
        }
        val expensesByGroup = domainExpenses.groupBy { it.groupId }

        val summaries = raw.groups.map { group ->
            BalanceCalculator.computeGroupSummary(
                group = group,
                members = membersByGroup[group.id].orEmpty(),
                expenses = expensesByGroup[group.id].orEmpty(),
                settlements = settlementsByGroup[group.id].orEmpty(),
            )
        }

        val personAggregates = BalanceCalculator.computePersonAggregates(summaries)
        val oweYou = personAggregates.filter { it.netWithMePaise > 0L }
        val youOwe = personAggregates.filter { it.netWithMePaise < 0L }

        val activityItems = mutableListOf<ActivityEntry>()
        summaries.forEach { summary ->
            val memberNames = summary.members.associate { it.id to it.displayName }
            val myMemberId = summary.members.firstOrNull { it.isCurrentUser }?.id
            summary.expenses.forEach { exp ->
                activityItems.add(
                    ActivityEntry.Expense(
                        item = exp,
                        groupName = summary.group.name,
                        payerName = memberNames[exp.payerMemberId] ?: "Member",
                        myImpactPaise = BalanceCalculator.expenseImpactForCurrentUser(exp, myMemberId),
                    )
                )
            }
            summary.settlements.forEach { st ->
                activityItems.add(
                    ActivityEntry.Settlement(
                        item = st,
                        groupName = summary.group.name,
                        fromName = memberNames[st.fromMemberId] ?: "Member",
                        toName = memberNames[st.toMemberId] ?: "Member",
                    )
                )
            }
        }
        activityItems.sortByDescending { it.dateMillis }

        val totalSpend = summaries.sumOf { it.totalSpendPaise }
        val totalOwedToYou = oweYou.sumOf { it.netWithMePaise }
        val totalYouOwe = youOwe.sumOf { -it.netWithMePaise }
        val netBalance = totalOwedToYou - totalYouOwe

        TripMateUiState(
            isLoading = false,
            userProfile = raw.profile,
            groupSummaries = summaries,
            personBalances = personAggregates,
            peopleWhoOweYou = oweYou,
            peopleYouOwe = youOwe,
            allActivity = activityItems,
            invitations = invitations,
            totalExpensesPaise = totalSpend,
            totalYouOwePaise = totalYouOwe,
            totalOwedToYouPaise = totalOwedToYou,
            overallNetBalancePaise = netBalance,
            hasSampleData = raw.groups.any { it.isSampleData },
            realGroupCount = raw.groups.count { !it.isSampleData },
            backendStatus = repository.backendStatus,
            themePreference = themePref,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TripMateUiState(),
    )

    fun setThemePreference(pref: ThemePreference) {
        _themePreference.value = pref
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            repository.updateDisplayName(name)
            _messages.tryEmit("Display name saved locally")
        }
    }

    fun updateLocalContactDraft(email: String, phone: String) {
        viewModelScope.launch {
            repository.updateLocalContactDraft(email, phone)
            _messages.tryEmit("Saved locally (unverified — no external auth service connected)")
        }
    }

    fun createGroup(
        name: String,
        description: String,
        type: GroupType,
        memberNames: List<String>,
        maxMembers: Int = InviteLinkConfig.MAX_GROUP_MEMBERS,
        tripDateLabel: String = "",
        showInviteScreenAfterCreate: Boolean = true,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val cappedMax = maxMembers.coerceIn(2, InviteLinkConfig.MAX_GROUP_MEMBERS)
            val result = runCatching {
                repository.createGroupWithInvite(
                    name = name,
                    description = description,
                    type = type,
                    memberNames = memberNames,
                    maxMembers = cappedMax,
                    tripDateLabel = tripDateLabel,
                )
            }
            result.onSuccess { (id, _) ->
                if (showInviteScreenAfterCreate) {
                    _createdGroupInviteId.value = id to true
                }
                val scopeLabel = if (repository.isCloudConfigured) "synced via Supabase" else "local device only"
                _messages.tryEmit("Created \"$name\" with invite link ($scopeLabel)")
                onCreated(id)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to create group. Please check your connection and try again.")
            }
        }
    }

    fun openGroupInviteScreen(groupId: String) {
        _createdGroupInviteId.value = groupId to false
    }

    fun dismissCreatedInviteScreen() {
        _createdGroupInviteId.value = null
    }

    fun notifyMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun updateGroupSettings(
        groupId: String,
        actorMemberId: String,
        name: String,
        description: String,
        type: GroupType,
        maxMembers: Int,
        tripDateLabel: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val res = repository.updateGroupSettings(groupId, actorMemberId, name, description, type, maxMembers, tripDateLabel)
            res.onSuccess {
                _messages.tryEmit("Group settings updated")
                onDone(true)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Unable to update group settings")
                onDone(false)
            }
        }
    }

    fun updateMemberLimit(
        groupId: String,
        actorMemberId: String,
        newMaxMembers: Int,
    ) {
        viewModelScope.launch {
            repository.updateMemberLimit(groupId, actorMemberId, newMaxMembers)
                .onSuccess { _messages.tryEmit("Member limit set to $newMaxMembers") }
                .onFailure { _messages.tryEmit(it.message ?: "Only the Admin can change member limits") }
        }
    }

    fun removeMember(
        groupId: String,
        actorMemberId: String,
        targetMemberId: String,
        targetName: String,
    ) {
        viewModelScope.launch {
            repository.removeMember(groupId, actorMemberId, targetMemberId)
                .onSuccess { _messages.tryEmit("Removed $targetName from the group") }
                .onFailure { _messages.tryEmit(it.message ?: "Unable to remove member") }
        }
    }

    fun deleteGroup(groupId: String, actorMemberId: String, groupName: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteGroup(groupId, actorMemberId)
                .onSuccess {
                    _messages.tryEmit("Deleted \"$groupName\"")
                    onDeleted()
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Only the Admin can delete this group")
                }
        }
    }

    fun addMember(
        groupId: String,
        actorMemberId: String,
        displayName: String,
        email: String,
        phone: String,
        isSampleGroup: Boolean,
        existingCount: Int,
    ) {
        viewModelScope.launch {
            repository.addMember(groupId, actorMemberId, displayName, email, phone, isSampleGroup, existingCount)
                .onSuccess { _messages.tryEmit("Added $displayName to group") }
                .onFailure { _messages.tryEmit(it.message ?: "Could not add member") }
        }
    }

    fun generateInvitation(
        groupId: String,
        actorMemberId: String,
        channel: InviteChannel,
        contactValue: String,
        expiryHours: Long = 24L * 7L,
        regenerate: Boolean = true,
        onReady: (GroupInvitation) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.generateGroupInvitation(groupId, actorMemberId, channel, contactValue, expiryHours, regenerate)
                .onSuccess { inv ->
                    val modeText = if (repository.isCloudConfigured) "synced via Supabase" else "local device only"
                    _messages.tryEmit(
                        if (regenerate) "New invite link generated ($modeText)" else "Invite link created ($modeText)"
                    )
                    onReady(inv)
                }
                .onFailure { _messages.tryEmit(it.message ?: "Only the Admin can manage invitations") }
        }
    }

    fun deactivateInvitation(groupId: String, actorMemberId: String, invitationId: String) {
        viewModelScope.launch {
            repository.deactivateInvitation(groupId, actorMemberId, invitationId)
                .onSuccess { _messages.tryEmit("Invitation link deactivated") }
                .onFailure { _messages.tryEmit(it.message ?: "Only the Admin can deactivate invitations") }
        }
    }

    fun deactivateAllInvitations(groupId: String, actorMemberId: String) {
        viewModelScope.launch {
            repository.deactivateAllInvitations(groupId, actorMemberId)
                .onSuccess { _messages.tryEmit("All invitation links for this group deactivated") }
                .onFailure { _messages.tryEmit(it.message ?: "Only the Admin can deactivate invitations") }
        }
    }

    fun openInviteLinkOrCode(rawCodeOrUrl: String) {
        viewModelScope.launch {
            _joinInviteError.value = null
            _pendingInvitePreview.value = repository.previewInvitation(rawCodeOrUrl)
        }
    }

    fun dismissInvitePreview() {
        _joinInviteError.value = null
        _pendingInvitePreview.value = null
    }

    fun clearJoinInviteError() {
        _joinInviteError.value = null
    }

    fun joinByInvite(
        inviteCode: String,
        memberName: String,
        email: String,
        phone: String,
        onJoined: (groupId: String, memberId: String) -> Unit,
    ) {
        viewModelScope.launch {
            _joinInviteError.value = null
            when (val result = repository.joinGroupByInvitation(inviteCode, memberName, email, phone)) {
                is JoinGroupResult.Joined -> {
                    _pendingInvitePreview.value = null
                    _joinInviteError.value = null
                    _messages.tryEmit("Joined \"${result.groupName}\"")
                    onJoined(result.groupId, result.memberId)
                }
                is JoinGroupResult.DuplicateMember -> {
                    val msg = "\"${result.memberName}\" is already a member of \"${result.groupName}\". Duplicate joining is not allowed."
                    _joinInviteError.value = msg
                    _messages.tryEmit(msg)
                }
                is JoinGroupResult.Rejected -> {
                    _joinInviteError.value = result.reason
                    _messages.tryEmit(result.reason)
                    // Refresh preview so full/expired/deactivated state updates immediately
                    _pendingInvitePreview.value = repository.previewInvitation(inviteCode)
                }
            }
        }
    }

    fun saveExpense(
        existingExpenseId: String?,
        groupId: String,
        description: String,
        amountPaise: Long,
        payerMemberId: String,
        createdByMemberId: String,
        category: ExpenseCategory,
        splitMode: SplitMode,
        dateMillis: Long,
        notes: String,
        isSampleData: Boolean,
        splits: List<ExpenseSplit>,
    ) {
        viewModelScope.launch {
            repository.saveExpense(
                existingExpenseId = existingExpenseId,
                groupId = groupId,
                description = description,
                amountPaise = amountPaise,
                payerMemberId = payerMemberId,
                createdByMemberId = createdByMemberId,
                category = category,
                splitMode = splitMode,
                dateMillis = dateMillis,
                notes = notes,
                isSampleData = isSampleData,
                splits = splits,
            )
            val isCloudGroup = uiState.value.groupSummaries.firstOrNull { it.group.id == groupId }?.group?.isSyncedToCloud == true &&
                repository.isCloudConfigured && !isSampleData
            _messages.tryEmit(
                when {
                    isCloudGroup && existingExpenseId == null -> "Expense saved & synced"
                    isCloudGroup -> "Expense updated & synced"
                    existingExpenseId == null -> "Expense added locally"
                    else -> "Expense updated"
                }
            )
        }
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpense(expenseId)
            _messages.tryEmit("Expense removed")
        }
    }

    fun recordSettlement(
        groupId: String,
        fromMemberId: String,
        toMemberId: String,
        amountPaise: Long,
        paymentMethod: PaymentMethod,
        dateMillis: Long,
        note: String,
        isSampleData: Boolean,
    ) {
        viewModelScope.launch {
            repository.recordSettlement(
                groupId = groupId,
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                amountPaise = amountPaise,
                paymentMethod = paymentMethod,
                dateMillis = dateMillis,
                note = note,
                isSampleData = isSampleData,
            )
            val isCloudGroup = uiState.value.groupSummaries.firstOrNull { it.group.id == groupId }?.group?.isSyncedToCloud == true &&
                repository.isCloudConfigured && !isSampleData
            _messages.tryEmit(if (isCloudGroup) "Settlement recorded & synced" else "Settlement recorded locally")
        }
    }

    fun removeSampleData() {
        viewModelScope.launch {
            repository.removeSampleData()
            _messages.tryEmit("Sample data removed")
        }
    }

    fun restoreSampleData() {
        viewModelScope.launch {
            repository.restoreSampleGujaratTrip()
            _messages.tryEmit("Restored \"Gujarat Trip 2026\" sample group")
        }
    }

    fun refreshCloudSync(silent: Boolean = false) {
        viewModelScope.launch {
            repository.syncAllCloudGroups()
                .onSuccess { count ->
                    if (!silent) {
                        _messages.tryEmit(
                            if (count > 0) "Synced $count group${if (count == 1) "" else "s"} with Supabase"
                            else "Connected to Supabase — no synced groups yet"
                        )
                    }
                }
                .onFailure { err ->
                    if (!silent) {
                        _messages.tryEmit(err.message ?: "Unable to sync with Supabase")
                    }
                }
        }
    }

    fun triggerSyncCheck() {
        refreshCloudSync(silent = false)
    }

    fun buildCsvExport(): String = BalanceCalculator.buildCsvReport(uiState.value.groupSummaries)

    fun exportPdfReport(context: Context, summary: GroupSummary, shareAfter: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file: File = PdfReportGenerator.generateReportPdf(context, summary)
                    if (shareAfter) {
                        val uri = PdfReportGenerator.getShareUri(context, file)
                        uri to file.name
                    } else {
                        val location = PdfReportGenerator.savePdfToDownloads(context, file).getOrThrow()
                        null to location
                    }
                }
            }
            result.onSuccess { (shareUri, info) ->
                if (shareUri != null) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, shareUri)
                        putExtra(Intent.EXTRA_SUBJECT, "TripMate Expense Report - ${summary.group.name}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share PDF Report"))
                    _messages.tryEmit("PDF report ready to share")
                } else {
                    _messages.tryEmit("Saved PDF report to $info")
                }
            }.onFailure { err ->
                _messages.tryEmit("PDF export failed: ${err.message}")
            }
        }
    }
}
