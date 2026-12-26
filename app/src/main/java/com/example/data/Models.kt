package com.example.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Ochre700
import com.example.ui.theme.Plum700
import com.example.ui.theme.Sky700
import com.example.ui.theme.SlateBlue700
import com.example.ui.theme.Teal700

enum class GroupType(val label: String) {
    TRIP("Trip"),
    HOME("Home"),
    COUPLE("Couple"),
    EVENT("Event"),
    OTHER("Other"),
}

enum class ExpenseCategory(val label: String, val icon: ImageVector, val color: Color) {
    FOOD("Food & Dining", Icons.Rounded.Restaurant, Ochre700),
    STAY("Stay & Hotel", Icons.Rounded.Hotel, Sky700),
    TRANSPORT("Transport", Icons.Rounded.DirectionsCar, Teal700),
    FUEL("Fuel", Icons.Rounded.LocalGasStation, Coral500),
    ACTIVITIES("Activities", Icons.Rounded.ConfirmationNumber, Plum700),
    SHOPPING("Shopping", Icons.Rounded.ShoppingBag, SlateBlue700),
    UTILITIES("Utilities", Icons.Rounded.Bolt, Emerald600),
    OTHER("Other", Icons.Rounded.MoreHoriz, Color(0xFF60786F)),
}

enum class SplitMode(val label: String, val description: String) {
    EQUAL("Equal", "Split evenly across all group members"),
    SELECTED("Selected", "Split evenly among chosen members"),
    EXACT("Exact ₹", "Enter exact INR share for each person"),
    PERCENT("Percent %", "Split by percentage totaling 100%"),
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    BANK("Bank Transfer"),
    CARD("Card"),
    OTHER("Other"),
}

enum class SyncStatus(val label: String) {
    LOCAL_ONLY("Local only"),
    PENDING_SYNC("Pending sync"),
    SYNCED("Synced"),
}

enum class MemberRole(val label: String) {
    OWNER("Admin"),
    MEMBER("Member"),
}

enum class InviteChannel(val label: String) {
    EMAIL("Email"),
    PHONE("Phone"),
    LINK("Invite Link"),
}

enum class AuthProviderTab(val label: String) {
    GOOGLE("Google"),
    EMAIL("Email"),
    PHONE_OTP("Phone OTP"),
}

data class UserProfile(
    val id: String,
    val displayName: String,
    val email: String = "",
    val phoneNumber: String = "",
    val isEmailVerified: Boolean = false,
    val isPhoneVerified: Boolean = false,
    val authConnected: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class Member(
    val id: String,
    val groupId: String,
    val userId: String?,
    val displayName: String,
    val email: String = "",
    val phoneNumber: String = "",
    val role: MemberRole = MemberRole.MEMBER,
    val isCurrentUser: Boolean = false,
    val isSampleData: Boolean = false,
    val avatarColorHex: Long = 0xFF0A724F,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

data class ExpenseGroup(
    val id: String,
    val name: String,
    val description: String = "",
    val type: GroupType = GroupType.TRIP,
    val coverKey: String = "default",
    val isSampleData: Boolean = false,
    val createdByUserId: String,
    val maxMembers: Int = InviteLinkConfig.MAX_GROUP_MEMBERS,
    val tripDateLabel: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val isSyncedToCloud: Boolean = false,
    val isRemoteAdmin: Boolean = true,
)

data class ExpenseSplit(
    val id: String,
    val expenseId: String,
    val memberId: String,
    val sharePaise: Long,
    val percentageBasisPoints: Int? = null, // 10000 = 100.00%
)

data class ExpenseItem(
    val id: String,
    val groupId: String,
    val description: String,
    val amountPaise: Long,
    val payerMemberId: String,
    val createdByMemberId: String = "",
    val category: ExpenseCategory,
    val splitMode: SplitMode,
    val dateMillis: Long,
    val notes: String = "",
    val isSampleData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val splits: List<ExpenseSplit> = emptyList(),
)

data class SettlementItem(
    val id: String,
    val groupId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val amountPaise: Long,
    val paymentMethod: PaymentMethod,
    val dateMillis: Long,
    val note: String = "",
    val isSampleData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

/**
 * Central configuration for TripMate invitation links.
 *
 * NOTE: https://tripmate.app currently responds with HTTP 301 self-redirect loops (Cloudflare)
 * and does NOT serve a TripMate /join fallback page or /.well-known/assetlinks.json.
 * Keep [VERIFIED_WEB_BASE_URL] null until a domain you control serves /join/{code} with HTTP 200
 * and a valid /.well-known/assetlinks.json file.
 */
object InviteLinkConfig {
    const val DEEP_LINK_SCHEME = "tripmate"
    const val DEEP_LINK_HOST = "join"
    const val LEGACY_UNVERIFIED_WEB_HOST = "tripmate.app"
    const val MAX_GROUP_MEMBERS = 6

    // Configured via INVITE_WEB_BASE_URL in AI Studio Secrets (.env) once hosting/join.html is live.
    val VERIFIED_WEB_BASE_URL: String?
        get() = com.example.BuildConfig.INVITE_WEB_BASE_URL.trim().takeIf { it.startsWith("https://") }

    fun buildDeepLinkUrl(inviteCode: String): String = "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST/$inviteCode"

    fun buildWebLinkUrl(inviteCode: String): String? {
        val base = VERIFIED_WEB_BASE_URL?.trimEnd('/') ?: return null
        return "$base/join/$inviteCode"
    }
}

data class GroupInvitation(
    val id: String,
    val groupId: String,
    val channel: InviteChannel,
    val contactValue: String,
    val inviteCode: String,
    val isActive: Boolean = true,
    val expiresAtMillis: Long = System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L,
    val createdByMemberId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
) {
    val deepLinkUrl: String get() = InviteLinkConfig.buildDeepLinkUrl(inviteCode)
    val webLinkUrl: String? get() = InviteLinkConfig.buildWebLinkUrl(inviteCode)
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean = nowMillis > expiresAtMillis
}

sealed interface InvitePreviewResult {
    data class Valid(
        val invitation: GroupInvitation,
        val group: ExpenseGroup,
        val adminName: String,
        val currentMemberCount: Int,
        val availableSlots: Int,
        val existingMemberNames: List<String>,
    ) : InvitePreviewResult

    data class Deactivated(val groupName: String, val inviteCode: String) : InvitePreviewResult
    data class Expired(val groupName: String, val inviteCode: String, val expiredAtMillis: Long) : InvitePreviewResult
    data class GroupFull(val groupName: String, val memberCount: Int, val maxMembers: Int) : InvitePreviewResult
    data class NotFound(val inviteCode: String) : InvitePreviewResult
    data class ServiceError(val inviteCode: String, val message: String) : InvitePreviewResult
}

sealed interface JoinGroupResult {
    data class Joined(val groupId: String, val memberId: String, val groupName: String) : JoinGroupResult
    data class DuplicateMember(val groupName: String, val memberName: String) : JoinGroupResult
    data class Rejected(val reason: String) : JoinGroupResult
}

class AdminPermissionException(message: String) : SecurityException(message)

data class PairwiseDebt(
    val groupId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val amountPaise: Long,
)

data class MemberLedger(
    val memberId: String,
    val displayName: String,
    val totalPaidPaise: Long,
    val totalSharePaise: Long,
    val netBalancePaise: Long, // +ve means owed money, -ve means owes money
    val avatarColorHex: Long,
    val isCurrentUser: Boolean,
)

data class GroupSummary(
    val group: ExpenseGroup,
    val members: List<Member>,
    val expenses: List<ExpenseItem>,
    val settlements: List<SettlementItem>,
    val totalSpendPaise: Long,
    val myNetBalancePaise: Long,
    val memberLedgers: List<MemberLedger>,
    val simplifiedDebts: List<PairwiseDebt>,
)

data class PersonAggregateBalance(
    val displayName: String,
    val email: String,
    val phoneNumber: String,
    val avatarColorHex: Long,
    val netWithMePaise: Long, // +ve they owe me, -ve I owe them
    val breakdownByGroup: List<GroupDebtBreakdown>,
    val isSampleData: Boolean,
)

data class GroupDebtBreakdown(
    val groupId: String,
    val groupName: String,
    val memberId: String,
    val myMemberId: String,
    val amountPaise: Long, // +ve they owe me, -ve I owe them
)

sealed interface ActivityEntry {
    val id: String
    val groupId: String
    val groupName: String
    val dateMillis: Long
    val isSampleData: Boolean
    val amountPaise: Long

    data class Expense(
        val item: ExpenseItem,
        override val groupName: String,
        val payerName: String,
        val myImpactPaise: Long,
    ) : ActivityEntry {
        override val id: String = "exp_${item.id}"
        override val groupId: String = item.groupId
        override val dateMillis: Long = item.dateMillis
        override val isSampleData: Boolean = item.isSampleData
        override val amountPaise: Long = item.amountPaise
    }

    data class Settlement(
        val item: SettlementItem,
        override val groupName: String,
        val fromName: String,
        val toName: String,
    ) : ActivityEntry {
        override val id: String = "set_${item.id}"
        override val groupId: String = item.groupId
        override val dateMillis: Long = item.dateMillis
        override val isSampleData: Boolean = item.isSampleData
        override val amountPaise: Long = item.amountPaise
    }
}

val GroupType.icon: ImageVector
    get() = when (this) {
        GroupType.TRIP -> Icons.Rounded.ConfirmationNumber
        GroupType.HOME -> Icons.Rounded.Home
        GroupType.COUPLE -> Icons.Rounded.AccountBalanceWallet
        GroupType.EVENT -> Icons.Rounded.Restaurant
        GroupType.OTHER -> Icons.Rounded.MoreHoriz
    }

val AvatarPalette: List<Long> = listOf(
    0xFF0A724F, // Emerald
    0xFF186485, // Sky
    0xFF6B4C8A, // Plum
    0xFFB56B14, // Ochre
    0xFFC23E2E, // Coral
    0xFF0D7377, // Teal
    0xFF3E5C76, // Slate Blue
    0xFF2B6E52, // Forest
)
