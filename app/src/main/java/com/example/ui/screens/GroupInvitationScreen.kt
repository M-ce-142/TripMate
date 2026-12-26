package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.GroupInvitation
import com.example.data.GroupSummary
import com.example.data.MemberRole
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.sheets.InviteLinkActions
import com.example.ui.theme.TripMateThemeTokens
import kotlinx.coroutines.delay

@Composable
fun GroupInvitationScreen(
    groupSummary: GroupSummary,
    invitations: List<GroupInvitation>,
    isAdmin: Boolean,
    isJustCreated: Boolean,
    onDismiss: () -> Unit,
    onRegenerateLink: (expiryHours: Long) -> Unit,
    onDeactivateLink: (invitationId: String) -> Unit,
    onPreviewJoinScreen: (linkUrl: String) -> Unit,
    onFeedback: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val ext = TripMateThemeTokens.colors

    val adminName = remember(groupSummary.members) {
        groupSummary.members.firstOrNull { it.role == MemberRole.OWNER }?.displayName ?: "Group Admin"
    }
    val groupInvites = remember(invitations, groupSummary.group.id) {
        invitations.filter { it.groupId == groupSummary.group.id }
    }
    val activeInvite = groupInvites.firstOrNull { it.isActive && !it.isExpired() }
    val deactivatedCount = groupInvites.count { !it.isActive || it.isExpired() }
    val openSlots = (groupSummary.group.maxMembers - groupSummary.members.size).coerceAtLeast(0)

    var expiryHours by remember { mutableLongStateOf(24L * 7L) }
    var justCopied by remember { mutableStateOf(false) }
    var showDeactivateConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2000L)
            justCopied = false
        }
    }

    CenteredMaxWidthColumn(maxWidth = 600.dp) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isJustCreated) "Group Created!" else "Group Invitation Link",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = if (isJustCreated) {
                            "Share this unique link so friends can join"
                        } else {
                            "Manage and share your group invite link"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_invite_screen_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close invitation screen")
                }
            }

            // Emerald Group Summary Banner
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                                )
                            )
                        )
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = groupSummary.group.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Admin: $adminName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.90f),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            InviteBannerStat(
                                label = "Members",
                                value = "${groupSummary.members.size} / ${groupSummary.group.maxMembers}",
                                modifier = Modifier.weight(1f),
                            )
                            InviteBannerStat(
                                label = "Available Slots",
                                value = if (openSlots > 0) "$openSlots open" else "Full",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            val isCloudSynced = groupSummary.group.isSyncedToCloud
            // Honest Supabase vs local-only transparency notice
            Surface(
                color = if (isCloudSynced) ext.owedContainer.copy(alpha = 0.65f) else ext.sampleContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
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
                            "Shared via Supabase — works across Android phones and desktop browsers. Only you (Admin) can regenerate or deactivate this link."
                        } else {
                            "Local-only mode — add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets for cross-device invitations and expense sync."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Active Invite Link Card OR Deactivated State
            if (activeInvite != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = ext.owedContainer,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "Active Link",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.owedText,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Text(
                                text = "Expires ${Formatters.formatFullDate(activeInvite.expiresAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val webUrl = activeInvite.webLinkUrl
                                if (webUrl != null) {
                                    Text(
                                        text = webUrl,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("invite_web_link_text"),
                                    )
                                    Text(
                                        text = "App link: ${activeInvite.deepLinkUrl}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("invite_deep_link_text"),
                                    )
                                } else {
                                    Text(
                                        text = activeInvite.deepLinkUrl,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("invite_deep_link_text"),
                                    )
                                    Text(
                                        text = "Web link disabled until INVITE_WEB_BASE_URL is set in AI Studio Secrets (avoids broken browser redirects).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "Code: ${activeInvite.inviteCode}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Primary Copy & Share buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    InviteLinkActions.copyInviteLink(context, activeInvite, onFeedback)
                                    justCopied = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("copy_invite_link_button"),
                            ) {
                                Icon(
                                    if (justCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (justCopied) "Copied!" else "Copy Link")
                            }
                            Button(
                                onClick = {
                                    InviteLinkActions.shareInviteLink(context, groupSummary, activeInvite, onFeedback)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("share_invite_link_button"),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Link")
                            }
                        }

                        OutlinedButton(
                            onClick = { onPreviewJoinScreen(activeInvite.deepLinkUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("preview_join_screen_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test Join Group Screen")
                        }

                        if (isAdmin) {
                            HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Admin Link Controls", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(24L to "24 hours", 24L * 7L to "7 days", 24L * 30L to "30 days").forEach { (hrs, label) ->
                                        FilterChip(
                                            selected = expiryHours == hrs,
                                            onClick = { expiryHours = hrs },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onRegenerateLink(expiryHours) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("regenerate_invite_link_button"),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Regenerate")
                                    }
                                    OutlinedButton(
                                        onClick = { showDeactivateConfirm = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("deactivate_invite_link_button"),
                                    ) {
                                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Deactivate")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(ext.oweContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = ext.oweText, modifier = Modifier.size(26.dp))
                        }
                        Text("No Active Invitation Link", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (deactivatedCount > 0) {
                                "The previous link has been deactivated or expired. Old links will no longer allow anyone to join."
                            } else {
                                "Generate a unique link so friends can join \"${groupSummary.group.name}\"."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isAdmin) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(24L to "24 hours", 24L * 7L to "7 days", 24L * 30L to "30 days").forEach { (hrs, label) ->
                                    FilterChip(
                                        selected = expiryHours == hrs,
                                        onClick = { expiryHours = hrs },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            Button(
                                onClick = { onRegenerateLink(expiryHours) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("generate_new_invite_link_button"),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generate New Invitation Link")
                            }
                        }
                    }
                }
            }

            if (deactivatedCount > 0) {
                Text(
                    text = "$deactivatedCount previous link${if (deactivatedCount == 1) "" else "s"} deactivated or expired",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("continue_to_group_button"),
            ) {
                Text("Go to ${groupSummary.group.name}")
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }

    if (showDeactivateConfirm && activeInvite != null) {
        AlertDialog(
            onDismissRequest = { showDeactivateConfirm = false },
            title = { Text("Deactivate invitation link?") },
            text = {
                Text(
                    "Code ${activeInvite.inviteCode} will immediately stop working and anyone opening it will be rejected. You can generate a new link anytime."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeactivateConfirm = false
                        onDeactivateLink(activeInvite.id)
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

@Composable
private fun InviteBannerStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
            Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
