package com.example.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseItem
import com.example.data.Formatters
import com.example.data.GroupInvitation
import com.example.data.GroupSummary
import com.example.data.GroupType
import com.example.data.InviteChannel
import com.example.data.InviteLinkConfig
import com.example.data.MemberRole
import com.example.data.icon
import com.example.data.sync.BackendConnectionState
import com.example.data.sync.BackendIntegrationStatus
import com.example.data.sync.PLANNED_SUPABASE_TABLES
import com.example.ui.components.AvatarCircle
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.SampleDataBadge
import com.example.ui.theme.TripMateThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupSheet(
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        description: String,
        type: GroupType,
        memberNames: List<String>,
        maxMembers: Int,
        tripDateLabel: String,
        inviteByLink: Boolean,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tripDateLabel by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(GroupType.TRIP) }
    var maxMembers by remember { mutableIntStateOf(6) }
    var inviteByLink by remember { mutableStateOf(true) }
    var friendInput by remember { mutableStateOf("") }
    val addedFriends = remember { mutableStateListOf<String>() }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Create New Group", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "You will be the group administrator",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Group name") },
                placeholder = { Text("e.g., Goa Weekend, Flat 402 Expenses") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_name_input"),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = tripDateLabel,
                onValueChange = { tripDateLabel = it },
                label = { Text("Trip dates (optional)") },
                placeholder = { Text("e.g., 10–14 Jan 2027") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Admin-defined Member Limit stepper
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Maximum members (2–${InviteLinkConfig.MAX_GROUP_MEMBERS})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Limit includes you as creator (Admin only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val minAllowed = (1 + addedFriends.size).coerceAtLeast(2)
                                if (maxMembers > minAllowed) maxMembers--
                            },
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease limit")
                        }
                        Text(
                            text = "$maxMembers",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        IconButton(onClick = { if (maxMembers < InviteLinkConfig.MAX_GROUP_MEMBERS) maxMembers++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase limit")
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GroupType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            leadingIcon = { Icon(t.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }

            // Invite Friends Using Link option
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Invite Friends Using Link",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "A unique invitation link is generated automatically right after you create this group. No need to type every member's name manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = inviteByLink,
                        onCheckedChange = { inviteByLink = it },
                        modifier = Modifier.testTag("invite_by_link_switch"),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add initial friends manually (optional)", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = friendInput,
                        onValueChange = { friendInput = it },
                        placeholder = { Text("Friend's name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val trimmed = friendInput.trim()
                            if (trimmed.isEmpty()) return@Button
                            if (1 + addedFriends.size >= InviteLinkConfig.MAX_GROUP_MEMBERS) {
                                errorMsg = "Maximum ${InviteLinkConfig.MAX_GROUP_MEMBERS} members allowed (you + ${InviteLinkConfig.MAX_GROUP_MEMBERS - 1} friends)."
                            } else if (addedFriends.none { it.equals(trimmed, true) }) {
                                addedFriends.add(trimmed)
                                if (1 + addedFriends.size > maxMembers) {
                                    maxMembers = (1 + addedFriends.size).coerceAtMost(InviteLinkConfig.MAX_GROUP_MEMBERS)
                                }
                                errorMsg = null
                                friendInput = ""
                            }
                        },
                        modifier = Modifier.height(54.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add member")
                    }
                }
                if (addedFriends.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        addedFriends.forEach { friend ->
                            FilterChip(
                                selected = true,
                                onClick = { addedFriends.remove(friend) },
                                label = { Text(friend) },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Remove", modifier = Modifier.size(14.dp)) },
                            )
                        }
                    }
                }
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Please enter a group name."
                    } else {
                        val pending = friendInput.trim()
                        val finalMembers = (if (pending.isNotEmpty() && addedFriends.none { it.equals(pending, true) }) addedFriends + pending else addedFriends.toList())
                        if (1 + finalMembers.size > InviteLinkConfig.MAX_GROUP_MEMBERS) {
                            errorMsg = "Groups are limited to ${InviteLinkConfig.MAX_GROUP_MEMBERS} members total (including you)."
                        } else {
                            val finalMax = maxMembers
                                .coerceAtLeast((1 + finalMembers.size).coerceAtLeast(2))
                                .coerceAtMost(InviteLinkConfig.MAX_GROUP_MEMBERS)
                            onCreate(
                                name.trim(),
                                description.trim(),
                                type,
                                finalMembers,
                                finalMax,
                                tripDateLabel.trim(),
                                inviteByLink,
                            )
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_create_group_button"),
            ) {
                Text(if (inviteByLink) "Create Group & Generate Link" else "Create Group")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminGroupSettingsSheet(
    groupSummary: GroupSummary,
    onDismiss: () -> Unit,
    onSaveSettings: (name: String, desc: String, type: GroupType, maxMembers: Int, tripDateLabel: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(groupSummary.group.name) }
    var description by remember { mutableStateOf(groupSummary.group.description) }
    var tripDates by remember { mutableStateOf(groupSummary.group.tripDateLabel) }
    var type by remember { mutableStateOf(groupSummary.group.type) }
    var maxMembers by remember { mutableIntStateOf(groupSummary.group.maxMembers) }
    val minAllowed = groupSummary.members.size.coerceAtLeast(2)
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Admin Group Settings", style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Group name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = tripDates,
                onValueChange = { tripDates = it },
                label = { Text("Trip dates") },
                placeholder = { Text("e.g., 14–19 Nov 2026") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Maximum Member Limit", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Currently ${groupSummary.members.size} joined • ${(maxMembers - groupSummary.members.size).coerceAtLeast(0)} slots open • Max ${InviteLinkConfig.MAX_GROUP_MEMBERS} members",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (maxMembers > minAllowed) maxMembers-- }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease limit")
                        }
                        Text(
                            "$maxMembers",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        IconButton(onClick = { if (maxMembers < InviteLinkConfig.MAX_GROUP_MEMBERS) maxMembers++ }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Increase limit")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GroupType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.label) },
                    )
                }
            }

            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Group name cannot be empty."
                    } else {
                        onSaveSettings(name.trim(), description.trim(), type, maxMembers, tripDates.trim())
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_admin_settings_button"),
            ) {
                Text("Save Settings")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteMemberSheet(
    groupSummary: GroupSummary,
    invitations: List<GroupInvitation>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onAddDirectMember: (name: String, email: String, phone: String) -> Unit,
    onGenerateInvite: (channel: InviteChannel, contactValue: String, expiryHours: Long, regenerate: Boolean, onReady: (GroupInvitation) -> Unit) -> Unit,
    onDeactivateInvite: (String) -> Unit,
    onTestOpenInvite: (String) -> Unit,
    onOpenFullInviteScreen: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableStateOf(1) } // 0 = Add directly, 1 = Invitation link
    var memberName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var expiryHours by remember { mutableLongStateOf(24L * 7L) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var justCopied by remember { mutableStateOf(false) }
    var showDeactivateConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2000L)
            justCopied = false
        }
    }

    val adminName = remember(groupSummary.members) {
        groupSummary.members.firstOrNull { it.role == MemberRole.OWNER }?.displayName ?: "Group Admin"
    }
    val groupInvites = invitations.filter { it.groupId == groupSummary.group.id }
    val activeInvite = groupInvites.firstOrNull { it.isActive && !it.isExpired() }
    val deactivatedCount = groupInvites.count { !it.isActive || it.isExpired() }
    val slotsOpen = (groupSummary.group.maxMembers - groupSummary.members.size).coerceAtLeast(0)
    val ext = TripMateThemeTokens.colors

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Invitations & Members", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${groupSummary.group.name} • Admin: $adminName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${groupSummary.members.size}/${groupSummary.group.maxMembers} members • $slotsOpen slots open",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (slotsOpen > 0) ext.owedText else ext.oweText,
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            if (!isAdmin) {
                Surface(
                    color = ext.oweContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = ext.oweText)
                        Text(
                            "Admin only: Only the group creator can generate, regenerate, or deactivate invitation links and add members.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Close")
                }
                return@Column
            }

            val isCloudSynced = groupSummary.group.isSyncedToCloud
            // Honest Supabase vs local-only architecture banner
            Surface(
                color = if (isCloudSynced) ext.owedContainer.copy(alpha = 0.65f) else ext.sampleContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        if (isCloudSynced) Icons.Rounded.CloudDone else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = if (isCloudSynced) ext.owedText else ext.sampleText,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        if (isCloudSynced) {
                            "Synced via Supabase: this invite link and member list sync across Android phones and desktop browsers (up to ${InviteLinkConfig.MAX_GROUP_MEMBERS} members)."
                        } else {
                            "Local-only group: add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets for cross-device invitations and expense sync."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Add Directly") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Invite Link") })
            }

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = memberName,
                    onValueChange = { memberName = it; errorMsg = null },
                    label = { Text("Full name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(
                    onClick = {
                        if (memberName.isBlank()) {
                            errorMsg = "Please enter the member's name."
                        } else {
                            onAddDirectMember(memberName.trim(), email.trim(), phone.trim())
                            onDismiss()
                        }
                    },
                    enabled = slotsOpen > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (slotsOpen > 0) "Add to Group" else "Group is Full")
                }
            } else {
                // Expiry selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Link expiration", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(24L to "24 hours", 24L * 7L to "7 days", 24L * 30L to "30 days").forEach { (hrs, label) ->
                            FilterChip(
                                selected = expiryHours == hrs,
                                onClick = { expiryHours = hrs },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                if (activeInvite != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Active Invite Link", style = MaterialTheme.typography.titleSmall, color = ext.owedText)
                                Text(
                                    "Expires ${Formatters.formatShortDate(activeInvite.expiresAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val webUrl = activeInvite.webLinkUrl
                            if (webUrl != null) {
                                Text(webUrl, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                Text("App link: ${activeInvite.deepLinkUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(activeInvite.deepLinkUrl, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Code: ${activeInvite.inviteCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        InviteLinkActions.copyInviteLink(context, activeInvite, onFeedback)
                                        justCopied = true
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_copy_invite_button"),
                                ) {
                                    Icon(
                                        if (justCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (justCopied) "Copied!" else "Copy Link")
                                }
                                Button(
                                    onClick = {
                                        InviteLinkActions.shareInviteLink(context, groupSummary, activeInvite, onFeedback)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_invite_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share Link")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onTestOpenInvite(activeInvite.deepLinkUrl)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Preview Join")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenFullInviteScreen()
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Full Screen")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onGenerateInvite(InviteChannel.LINK, "", expiryHours, true) {}
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_regenerate_invite_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Regenerate")
                                }
                                OutlinedButton(
                                    onClick = { showDeactivateConfirm = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("sheet_deactivate_invite_button"),
                                ) {
                                    Icon(Icons.Rounded.Block, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Deactivate")
                                }
                            }
                        }
                    }
                } else {
                    if (deactivatedCount > 0) {
                        Text(
                            "$deactivatedCount previous link${if (deactivatedCount == 1) "" else "s"} deactivated or expired. Generate a fresh link below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = {
                            onGenerateInvite(InviteChannel.LINK, "", expiryHours, true) {}
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("generate_invite_link_button"),
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Unique Invitation Link")
                    }
                }
            }
        }
    }

    if (showDeactivateConfirm && activeInvite != null) {
        AlertDialog(
            onDismissRequest = { showDeactivateConfirm = false },
            title = { Text("Deactivate invitation link?") },
            text = {
                Text("Code ${activeInvite.inviteCode} will immediately stop working. Anyone who tries to join with it will be rejected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeactivateConfirm = false
                        onDeactivateInvite(activeInvite.id)
                    }
                ) {
                    Text("Deactivate", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeactivateConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinByCodeSheet(
    onDismiss: () -> Unit,
    onLookupCode: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var codeInput by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Join via Invite Link / Code", style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }
            Text(
                "Paste a tripmate://join/... link, web invite link, or invite code (e.g., TM-XXXXXX).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = codeInput,
                onValueChange = { codeInput = it },
                label = { Text("Invite link or code") },
                placeholder = { Text("TM-XXXXXX or tripmate://join/TM-XXXXXX") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val v = codeInput.trim()
                    if (v.isNotEmpty()) {
                        onDismiss()
                        onLookupCode(v)
                    }
                },
                enabled = codeInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Check Invitation")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseDetailSheet(
    expense: ExpenseItem,
    groupSummary: GroupSummary,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val membersById = groupSummary.members.associateBy { it.id }
    val payer = membersById[expense.payerMemberId]

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryIconBadge(expense.category, size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(expense.description, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${groupSummary.group.name} • ${Formatters.formatFullDate(expense.dateMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (expense.isSampleData) SampleDataBadge()
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Total amount", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Formatters.formatInr(expense.amountPaise, trimZeroDecimals = false), style = MaterialTheme.typography.displaySmall)
                    Text(
                        "Paid by ${payer?.let { if (it.isCurrentUser) "You" else it.displayName } ?: "Member"} • ${expense.splitMode.label} split",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (expense.createdByMemberId.isNotBlank()) {
                        val creator = membersById[expense.createdByMemberId]?.displayName
                        if (!creator.isNullOrBlank()) {
                            Text(
                                "Added by $creator",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Text("Split breakdown", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                expense.splits.forEach { split ->
                    val member = membersById[split.memberId]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarCircle(member?.displayName ?: "?", member?.avatarColorHex ?: 0xFF0A724F, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member?.let { if (it.isCurrentUser) "${it.displayName} (You)" else it.displayName } ?: "Member",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            split.percentageBasisPoints?.let { bp ->
                                Text("${bp / 100.0}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = Formatters.formatInr(split.sharePaise, trimZeroDecimals = false),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }

            if (expense.notes.isNotBlank()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Notes", style = MaterialTheme.typography.labelLarge)
                    Text(expense.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onDelete(); onDismiss() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }
                Button(
                    onClick = { onDismiss(); onEdit() },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncStatusSheet(
    status: BackendIntegrationStatus,
    onDismiss: () -> Unit,
    onCheckSync: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = TripMateThemeTokens.colors
    val isConnected = status.connectionState == BackendConnectionState.SUPABASE_CONNECTED
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (isConnected) "Supabase Sync Status" else "Storage & Sync Status",
                    style = MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }

            StatusRowCard(
                icon = Icons.Rounded.Storage,
                title = "Offline Room Database",
                badge = "Active",
                subtitle = "All existing groups, invites, expenses, splits, and settlements persist safely on this device.",
            )
            StatusRowCard(
                icon = if (isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                title = "Supabase Cross-Device Sync",
                badge = if (isConnected) "Connected" else "Local only",
                subtitle = if (isConnected) {
                    "New groups, invitations (max ${InviteLinkConfig.MAX_GROUP_MEMBERS} members), members, expenses, and settlements sync with Supabase across phones and desktop browsers."
                } else {
                    "Add SUPABASE_URL, SUPABASE_ANON_KEY, and optional INVITE_WEB_BASE_URL in AI Studio Secrets, and apply supabase/schema.sql to enable cross-device invites and sync."
                },
                isWarning = !isConnected,
            )
            StatusRowCard(
                icon = Icons.Rounded.Lock,
                title = "No Firebase / Zero Auth Lock-in",
                badge = "RLS + RPC",
                subtitle = "All Supabase tables use default-deny RLS with SHA-256 hashed admin/member tokens inside SECURITY DEFINER RPC functions.",
            )

            Text("Required Supabase Tables", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PLANNED_SUPABASE_TABLES.forEach { (table, desc) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(table, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Surface(
                color = if (isConnected) ext.owedContainer.copy(alpha = 0.6f) else ext.sampleContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    "Status: ${status.providerName}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }

            OutlinedButton(
                onClick = onCheckSync,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(if (isConnected) "Sync Now with Supabase" else "Check Supabase Connection")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthPreviewSheet(
    onDismiss: () -> Unit,
    onSaveDraftContact: (email: String, phone: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var emailInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Local Contact Details", style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
            }
            Surface(
                color = TripMateThemeTokens.colors.sampleContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    "TripMate does not use Firebase or any external authentication service. Email and phone saved here stay locally on this device as unverified contact details.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
            OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                label = { Text("Email address (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text("Phone number (optional)") },
                placeholder = { Text("+91 98765 43210") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onSaveDraftContact(emailInput, phoneInput); onDismiss() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Save Locally")
            }
        }
    }
}

@Composable
private fun StatusRowCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badge: String,
    subtitle: String,
    isWarning: Boolean = false,
) {
    val ext = TripMateThemeTokens.colors
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (isWarning) ext.sampleText else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Surface(
                        color = if (isWarning) ext.sampleContainer else ext.owedContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isWarning) ext.sampleText else ext.owedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
