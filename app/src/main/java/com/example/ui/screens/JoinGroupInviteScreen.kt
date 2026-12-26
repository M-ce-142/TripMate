package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.InvitePreviewResult
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.components.GroupCoverImage
import com.example.ui.theme.TripMateThemeTokens

@Composable
fun JoinGroupInviteScreen(
    preview: InvitePreviewResult,
    isCloudConfigured: Boolean,
    joinErrorMessage: String?,
    onClearError: () -> Unit,
    onRetry: (inviteCode: String) -> Unit,
    onDismiss: () -> Unit,
    onJoinConfirmed: (inviteCode: String, name: String, email: String, phone: String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val ext = TripMateThemeTokens.colors

    val inviteKey = when (preview) {
        is InvitePreviewResult.Valid -> preview.invitation.inviteCode
        is InvitePreviewResult.Deactivated -> preview.inviteCode
        is InvitePreviewResult.Expired -> preview.inviteCode
        is InvitePreviewResult.GroupFull -> preview.groupName
        is InvitePreviewResult.NotFound -> preview.inviteCode
        is InvitePreviewResult.ServiceError -> "${preview.inviteCode}:${preview.message}"
    }
    var memberName by remember(inviteKey) { mutableStateOf("") }
    var email by remember(inviteKey) { mutableStateOf("") }
    var phone by remember(inviteKey) { mutableStateOf("") }
    var localErrorMsg by remember(inviteKey) { mutableStateOf<String?>(null) }
    val activeError = localErrorMsg ?: joinErrorMessage

    CenteredMaxWidthColumn(maxWidth = 600.dp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Group Invitation", style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close invitation")
                }
            }

            val isServiceError = preview is InvitePreviewResult.ServiceError
            val isCloudInvite = preview is InvitePreviewResult.Valid && preview.group.isSyncedToCloud
            // Honest Supabase vs local-only architecture reminder
            Surface(
                color = when {
                    isServiceError -> ext.oweContainer.copy(alpha = 0.72f)
                    isCloudConfigured || isCloudInvite -> ext.owedContainer.copy(alpha = 0.65f)
                    else -> ext.sampleContainer.copy(alpha = 0.72f)
                },
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        when {
                            isServiceError -> Icons.Rounded.ErrorOutline
                            isCloudConfigured || isCloudInvite -> Icons.Rounded.CloudDone
                            else -> Icons.Rounded.Info
                        },
                        contentDescription = null,
                        tint = when {
                            isServiceError -> ext.oweText
                            isCloudConfigured || isCloudInvite -> ext.owedText
                            else -> ext.sampleText
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        when {
                            isServiceError -> "Supabase is configured, but could not verify this invitation right now."
                            isCloudInvite -> "Shared Supabase invitation — joining syncs your membership and group expenses across all members' devices."
                            isCloudConfigured -> "Supabase is connected — checking cross-device invitations."
                            else -> "Local-only invite: configure SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets to resolve and join cross-device invitations."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            when (preview) {
                is InvitePreviewResult.Valid -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column {
                            GroupCoverImage(
                                coverKey = preview.group.coverKey,
                                contentDescription = preview.group.name,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                            )
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(preview.group.name, style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "Admin: ${preview.adminName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (preview.group.description.isNotBlank()) {
                                    Text(
                                        preview.group.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    InviteStatPill(
                                        label = "Members",
                                        value = "${preview.currentMemberCount} / ${preview.group.maxMembers}",
                                        bg = MaterialTheme.colorScheme.surfaceContainer,
                                        fg = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    InviteStatPill(
                                        label = "Available Slots",
                                        value = "${preview.availableSlots} open",
                                        bg = ext.owedContainer,
                                        fg = ext.owedText,
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Text(
                                    "Invite code: ${preview.invitation.inviteCode} • Expires ${Formatters.formatFullDate(preview.invitation.expiresAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                OutlinedTextField(
                                    value = memberName,
                                    onValueChange = { memberName = it; localErrorMsg = null; onClearError() },
                                    label = { Text("Your full name") },
                                    placeholder = { Text("e.g., Sneha Patel") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("join_invite_name_input"),
                                )
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it; localErrorMsg = null; onClearError() },
                                    label = { Text("Email (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = phone,
                                    onValueChange = { phone = it; localErrorMsg = null; onClearError() },
                                    label = { Text("Phone number (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                activeError?.let { msg ->
                                    Surface(
                                        color = ext.oweContainer.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ext.oweText, modifier = Modifier.size(18.dp))
                                            Text(
                                                msg,
                                                color = ext.oweText,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (memberName.isBlank()) {
                                            localErrorMsg = "Please enter your name to join this group."
                                        } else {
                                            localErrorMsg = null
                                            onClearError()
                                            onJoinConfirmed(
                                                preview.invitation.inviteCode,
                                                memberName.trim(),
                                                email.trim(),
                                                phone.trim(),
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("confirm_join_group_button"),
                                ) {
                                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Join Group")
                                }
                            }
                        }
                    }
                }

                is InvitePreviewResult.Deactivated -> InviteRejectedCard(
                    icon = Icons.Rounded.Block,
                    tint = ext.oweText,
                    title = "Invitation Deactivated",
                    message = "The administrator of \"${preview.groupName}\" deactivated invite code ${preview.inviteCode}. Please request a fresh invitation link.",
                    onClose = onDismiss,
                )

                is InvitePreviewResult.Expired -> InviteRejectedCard(
                    icon = Icons.Rounded.Schedule,
                    tint = ext.sampleText,
                    title = "Invitation Expired",
                    message = "This link for \"${preview.groupName}\" expired on ${Formatters.formatFullDate(preview.expiredAtMillis)}. Ask the group admin to regenerate a new link.",
                    onClose = onDismiss,
                )

                is InvitePreviewResult.GroupFull -> InviteRejectedCard(
                    icon = Icons.Rounded.Groups,
                    tint = ext.oweText,
                    title = "Group is Full",
                    message = "\"${preview.groupName}\" already has ${preview.memberCount}/${preview.maxMembers} members. Only the group administrator can raise the member limit.",
                    onClose = onDismiss,
                )

                is InvitePreviewResult.ServiceError -> InviteRejectedCard(
                    icon = Icons.Rounded.ErrorOutline,
                    tint = ext.oweText,
                    title = "Supabase Unavailable",
                    message = preview.message,
                    primaryActionLabel = "Retry",
                    onPrimaryAction = { onRetry(preview.inviteCode) },
                    onClose = onDismiss,
                )

                is InvitePreviewResult.NotFound -> InviteRejectedCard(
                    icon = Icons.Rounded.ErrorOutline,
                    tint = ext.oweText,
                    title = "Invalid Invitation Link",
                    message = when {
                        preview.inviteCode.isBlank() ->
                            "This invitation link is missing an invite code. Ask the group administrator to share the full invite link or code (e.g., TM-XXXXXX)."
                        isCloudConfigured ->
                            "Code \"${preview.inviteCode}\" was not found on Supabase or this device. Confirm the code is correct and that the group was created with Supabase connected."
                        else ->
                            "Code \"${preview.inviteCode}\" is invalid or does not match any group stored on this device. Valid TripMate codes look like TM-XXXXXX, and cross-device invites require Supabase configuration."
                    },
                    onClose = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun InviteStatPill(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = bg, shape = RoundedCornerShape(14.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.78f))
            Text(value, style = MaterialTheme.typography.titleMedium, color = fg, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InviteRejectedCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    message: String,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Button(onClick = onPrimaryAction, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(primaryActionLabel)
                }
            }
            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Back to TripMate")
            }
        }
    }
}
