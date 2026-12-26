package com.example.ui.sheets

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.data.GroupInvitation
import com.example.data.GroupSummary

object InviteLinkActions {

    fun buildShareMessage(
        groupSummary: GroupSummary,
        invite: GroupInvitation,
    ): String {
        val openSlots = (groupSummary.group.maxMembers - groupSummary.members.size).coerceAtLeast(0)
        val webUrl = invite.webLinkUrl
        val syncLabel = if (groupSummary.group.isSyncedToCloud) "Synced via Supabase" else "Local device invite"
        return buildString {
            appendLine("Join \"${groupSummary.group.name}\" on TripMate!")
            if (webUrl != null) {
                appendLine("Join link: $webUrl")
            }
            appendLine("Open in TripMate: ${invite.deepLinkUrl}")
            appendLine("Invite code: ${invite.inviteCode}")
            appendLine("If the link doesn't open automatically, open TripMate -> Groups -> Join and enter ${invite.inviteCode}.")
            append("(${groupSummary.members.size}/${groupSummary.group.maxMembers} members • $openSlots slots open • $syncLabel)")
        }
    }

    fun copyInviteLink(
        context: Context,
        invite: GroupInvitation,
        onFeedback: (String) -> Unit,
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            onFeedback("Clipboard unavailable on this device")
            return
        }
        val linkToCopy = invite.webLinkUrl ?: invite.deepLinkUrl
        val clip = ClipData.newPlainText("TripMate Invite Link", linkToCopy)
        clipboard.setPrimaryClip(clip)
        onFeedback("Copied invite link: $linkToCopy")
    }

    fun shareInviteLink(
        context: Context,
        groupSummary: GroupSummary,
        invite: GroupInvitation,
        onFeedback: (String) -> Unit,
    ) {
        val shareText = buildShareMessage(groupSummary, invite)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Join ${groupSummary.group.name} on TripMate")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try {
            val chooser = Intent.createChooser(sendIntent, "Share Invitation Link")
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            onFeedback("No sharing app available on this device")
        }
    }
}
