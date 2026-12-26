package com.example.data.sync

import com.example.BuildConfig
import com.example.data.ExpenseCategory
import com.example.data.ExpenseGroup
import com.example.data.ExpenseItem
import com.example.data.ExpenseSplit
import com.example.data.GroupInvitation
import com.example.data.GroupType
import com.example.data.InviteChannel
import com.example.data.InvitePreviewResult
import com.example.data.Member
import com.example.data.MemberRole
import com.example.data.PaymentMethod
import com.example.data.SettlementItem
import com.example.data.SplitMode
import com.example.data.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SupabaseConfig(
    val url: String,
    val anonKey: String,
) {
    val normalizedBaseUrl: String get() = url.trim().trimEnd('/')
    val isConfigured: Boolean
        get() = normalizedBaseUrl.startsWith("https://") && anonKey.trim().isNotEmpty()

    companion object {
        fun fromBuildConfig(): SupabaseConfig = SupabaseConfig(
            url = BuildConfig.SUPABASE_URL,
            anonKey = BuildConfig.SUPABASE_ANON_KEY,
        )
    }
}

data class RemoteInviteDto(
    val id: String,
    val groupId: String,
    val inviteCode: String,
    val isActive: Boolean,
    val expiresAtMillis: Long,
    val createdAtMillis: Long,
)

data class RemoteCreateGroupResult(
    val groupId: String,
    val adminMemberId: String,
    val maxMembers: Int,
    val invitation: RemoteInviteDto,
)

sealed interface RemoteJoinResult {
    data class Joined(
        val groupId: String,
        val groupName: String,
        val memberId: String,
        val memberToken: String,
        val memberCount: Int,
        val maxMembers: Int,
    ) : RemoteJoinResult

    data class Duplicate(
        val groupName: String,
        val memberName: String,
        val reason: String,
    ) : RemoteJoinResult

    data class Rejected(val reason: String) : RemoteJoinResult
}

data class RemoteGroupSnapshot(
    val group: ExpenseGroup,
    val members: List<Member>,
    val invitations: List<GroupInvitation>,
    val expenses: List<ExpenseItem>,
    val settlements: List<SettlementItem>,
)

class SupabaseApiException(
    message: String,
    val statusCode: Int = 0,
) : IOException(message)

/**
 * Lightweight Supabase PostgREST RPC client using OkHttp + org.json.
 * Zero Firebase dependencies; communicates exclusively with SECURITY DEFINER RPCs
 * protected by SHA-256 token hashes and default-deny Row Level Security.
 */
class SupabaseClient(
    val config: SupabaseConfig = SupabaseConfig.fromBuildConfig(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    val isConfigured: Boolean get() = config.isConfigured

    private suspend fun callRpc(functionName: String, body: JSONObject): Result<String> =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) {
                return@withContext Result.failure(
                    SupabaseApiException("Supabase backend is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets.")
                )
            }
            val cleanKey = config.anonKey.trim()
            val endpoint = "${config.normalizedBaseUrl}/rest/v1/rpc/$functionName"
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .addHeader("apikey", cleanKey)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            // Only send Authorization: Bearer for legacy JWT anon keys; modern sb_publishable_* keys use apikey header.
            if (cleanKey.count { it == '.' } == 2) {
                reqBuilder.addHeader("Authorization", "Bearer $cleanKey")
            }
            val request = reqBuilder.build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val parsedMsg = extractErrorMessage(raw, response.code)
                        return@withContext Result.failure(SupabaseApiException(parsedMsg, response.code))
                    }
                    Result.success(raw)
                }
            } catch (e: IOException) {
                Result.failure(SupabaseApiException("Network error reaching Supabase: ${e.message ?: "check internet connection"}"))
            }
        }

    suspend fun createGroupWithInvite(
        groupId: String,
        name: String,
        description: String,
        type: GroupType,
        tripDateLabel: String,
        maxMembers: Int,
        adminName: String,
        adminEmail: String,
        adminPhone: String,
        adminMemberId: String,
        adminToken: String,
        expiryHours: Long,
        initialMembers: List<Member>,
    ): Result<RemoteCreateGroupResult> {
        val extrasJson = JSONArray().apply {
            initialMembers.forEach { m ->
                put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("display_name", m.displayName)
                        put("email", m.email)
                        put("phone_number", m.phoneNumber)
                        put("avatar_color_hex", m.avatarColorHex)
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_name", name)
            put("p_description", description)
            put("p_type", type.name)
            put("p_trip_date_label", tripDateLabel)
            put("p_max_members", maxMembers)
            put("p_admin_name", adminName)
            put("p_admin_email", adminEmail)
            put("p_admin_phone", adminPhone)
            put("p_admin_member_id", adminMemberId)
            put("p_admin_token", adminToken)
            put("p_expiry_hours", expiryHours.toInt())
            put("p_initial_members", extrasJson)
        }
        return callRpc("create_group_with_invite", payload).mapCatching { raw ->
            val obj = JSONObject(raw)
            val invObj = obj.getJSONObject("invitation")
            RemoteCreateGroupResult(
                groupId = obj.getString("group_id"),
                adminMemberId = obj.getString("admin_member_id"),
                maxMembers = obj.getInt("max_members"),
                invitation = RemoteInviteDto(
                    id = invObj.getString("id"),
                    groupId = invObj.getString("group_id"),
                    inviteCode = invObj.getString("invite_code"),
                    isActive = invObj.optBoolean("is_active", true),
                    expiresAtMillis = invObj.getLong("expires_at_millis"),
                    createdAtMillis = invObj.optLong("created_at_millis", System.currentTimeMillis()),
                ),
            )
        }
    }

    suspend fun getInvitePreview(inviteCode: String): Result<InvitePreviewResult> {
        val payload = JSONObject().apply { put("p_invite_code", inviteCode) }
        return callRpc("get_invite_preview", payload).mapCatching { raw ->
            val obj = JSONObject(raw)
            val status = obj.optString("status", "NOT_FOUND")
            val code = obj.optString("invite_code", inviteCode)
            when (status) {
                "VALID" -> {
                    val now = System.currentTimeMillis()
                    val groupId = obj.getString("group_id")
                    val group = ExpenseGroup(
                        id = groupId,
                        name = obj.getString("group_name"),
                        description = obj.optString("group_description", ""),
                        type = runCatching { GroupType.valueOf(obj.optString("group_type", "TRIP")) }
                            .getOrDefault(GroupType.TRIP),
                        coverKey = obj.optString("cover_key", "default"),
                        isSampleData = false,
                        createdByUserId = "remote",
                        maxMembers = obj.optInt("max_members", 6),
                        tripDateLabel = obj.optString("trip_date_label", ""),
                        createdAt = now,
                        updatedAt = now,
                        syncStatus = SyncStatus.SYNCED,
                        isSyncedToCloud = true,
                        isRemoteAdmin = false,
                    )
                    val invite = GroupInvitation(
                        id = obj.getString("invitation_id"),
                        groupId = groupId,
                        channel = InviteChannel.LINK,
                        contactValue = "",
                        inviteCode = code,
                        isActive = true,
                        expiresAtMillis = obj.getLong("expires_at_millis"),
                        createdAt = now,
                        syncStatus = SyncStatus.SYNCED,
                    )
                    InvitePreviewResult.Valid(
                        invitation = invite,
                        group = group,
                        adminName = obj.optString("admin_name", "Group Admin"),
                        currentMemberCount = obj.optInt("member_count", 1),
                        availableSlots = obj.optInt("available_slots", 0),
                        existingMemberNames = emptyList(),
                    )
                }
                "DEACTIVATED" -> InvitePreviewResult.Deactivated(
                    groupName = obj.optString("group_name", "TripMate Group"),
                    inviteCode = code,
                )
                "EXPIRED" -> InvitePreviewResult.Expired(
                    groupName = obj.optString("group_name", "TripMate Group"),
                    inviteCode = code,
                    expiredAtMillis = obj.optLong("expires_at_millis", System.currentTimeMillis()),
                )
                "GROUP_FULL" -> InvitePreviewResult.GroupFull(
                    groupName = obj.optString("group_name", "TripMate Group"),
                    memberCount = obj.optInt("member_count", 6),
                    maxMembers = obj.optInt("max_members", 6),
                )
                else -> InvitePreviewResult.NotFound(code)
            }
        }
    }

    suspend fun joinGroupByInvite(
        inviteCode: String,
        displayName: String,
        email: String,
        phone: String,
    ): Result<RemoteJoinResult> {
        val payload = JSONObject().apply {
            put("p_invite_code", inviteCode)
            put("p_display_name", displayName)
            put("p_email", email)
            put("p_phone", phone)
        }
        return callRpc("join_group_by_invite", payload).mapCatching { raw ->
            val obj = JSONObject(raw)
            when (obj.optString("status", "REJECTED")) {
                "JOINED" -> RemoteJoinResult.Joined(
                    groupId = obj.getString("group_id"),
                    groupName = obj.getString("group_name"),
                    memberId = obj.getString("member_id"),
                    memberToken = obj.getString("member_token"),
                    memberCount = obj.optInt("member_count", 1),
                    maxMembers = obj.optInt("max_members", 6),
                )
                "DUPLICATE" -> RemoteJoinResult.Duplicate(
                    groupName = obj.optString("group_name", "TripMate Group"),
                    memberName = obj.optString("member_name", displayName),
                    reason = obj.optString("reason", "You are already a member of this group."),
                )
                else -> RemoteJoinResult.Rejected(
                    obj.optString("reason", "Could not join this group.")
                )
            }
        }
    }

    suspend fun regenerateInvite(
        groupId: String,
        adminToken: String,
        expiryHours: Long,
    ): Result<RemoteInviteDto> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
            put("p_expiry_hours", expiryHours.toInt())
        }
        return callRpc("regenerate_group_invite", payload).mapCatching { raw ->
            val obj = JSONObject(raw)
            RemoteInviteDto(
                id = obj.getString("id"),
                groupId = obj.getString("group_id"),
                inviteCode = obj.getString("invite_code"),
                isActive = obj.optBoolean("is_active", true),
                expiresAtMillis = obj.getLong("expires_at_millis"),
                createdAtMillis = obj.optLong("created_at_millis", System.currentTimeMillis()),
            )
        }
    }

    suspend fun deactivateInvite(
        groupId: String,
        adminToken: String,
        invitationId: String,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
            put("p_invitation_id", invitationId)
        }
        return callRpc("deactivate_group_invite", payload).map { Unit }
    }

    suspend fun removeMember(
        groupId: String,
        adminToken: String,
        targetMemberId: String,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
            put("p_target_member_id", targetMemberId)
        }
        return callRpc("remove_group_member", payload).map { Unit }
    }

    suspend fun addMemberDirect(
        groupId: String,
        adminToken: String,
        memberId: String,
        displayName: String,
        email: String,
        phone: String,
        avatarColorHex: Long,
    ): Result<String> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
            put("p_member_id", memberId)
            put("p_display_name", displayName)
            put("p_email", email)
            put("p_phone", phone)
            put("p_avatar_color_hex", avatarColorHex)
        }
        return callRpc("add_group_member_direct", payload).mapCatching { raw ->
            JSONObject(raw).getString("member_id")
        }
    }

    suspend fun updateGroupSettings(
        groupId: String,
        adminToken: String,
        name: String,
        description: String,
        type: GroupType,
        maxMembers: Int,
        tripDateLabel: String,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
            put("p_name", name)
            put("p_description", description)
            put("p_type", type.name)
            put("p_max_members", maxMembers)
            put("p_trip_date_label", tripDateLabel)
        }
        return callRpc("update_group_settings", payload).map { Unit }
    }

    suspend fun deleteGroup(
        groupId: String,
        adminToken: String,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_admin_token", adminToken)
        }
        return callRpc("delete_group_remote", payload).map { Unit }
    }

    suspend fun pullGroupSnapshot(
        groupId: String,
        accessToken: String,
        isRemoteAdmin: Boolean,
        localSelfMemberId: String?,
    ): Result<RemoteGroupSnapshot> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_access_token", accessToken)
        }
        return callRpc("sync_pull_group", payload).mapCatching { raw ->
            val root = JSONObject(raw)
            val gObj = root.getJSONObject("group")
            val group = ExpenseGroup(
                id = gObj.getString("id"),
                name = gObj.getString("name"),
                description = gObj.optString("description", ""),
                type = runCatching { GroupType.valueOf(gObj.optString("type", "TRIP")) }
                    .getOrDefault(GroupType.TRIP),
                coverKey = gObj.optString("cover_key", "default"),
                isSampleData = false,
                createdByUserId = "remote",
                maxMembers = gObj.optInt("max_members", 6),
                tripDateLabel = gObj.optString("trip_date_label", ""),
                createdAt = gObj.optLong("created_at_millis", System.currentTimeMillis()),
                updatedAt = gObj.optLong("updated_at_millis", System.currentTimeMillis()),
                syncStatus = SyncStatus.SYNCED,
                isSyncedToCloud = true,
                isRemoteAdmin = isRemoteAdmin,
            )

            val membersArr = root.optJSONArray("members") ?: JSONArray()
            val members = buildList {
                for (i in 0 until membersArr.length()) {
                    val m = membersArr.getJSONObject(i)
                    val mId = m.getString("id")
                    val role = runCatching { MemberRole.valueOf(m.optString("role", "MEMBER")) }
                        .getOrDefault(MemberRole.MEMBER)
                    val isSelf = if (localSelfMemberId != null) {
                        mId == localSelfMemberId
                    } else {
                        isRemoteAdmin && role == MemberRole.OWNER
                    }
                    add(
                        Member(
                            id = mId,
                            groupId = group.id,
                            userId = if (isSelf) "local_user_self" else null,
                            displayName = m.getString("display_name"),
                            email = m.optString("email", ""),
                            phoneNumber = m.optString("phone_number", ""),
                            role = role,
                            isCurrentUser = isSelf,
                            isSampleData = false,
                            avatarColorHex = m.optLong("avatar_color_hex", 0xFF0A724F),
                            syncStatus = SyncStatus.SYNCED,
                        )
                    )
                }
            }

            val invArr = root.optJSONArray("invitations") ?: JSONArray()
            val invitations = buildList {
                for (i in 0 until invArr.length()) {
                    val inv = invArr.getJSONObject(i)
                    add(
                        GroupInvitation(
                            id = inv.getString("id"),
                            groupId = inv.getString("group_id"),
                            channel = runCatching { InviteChannel.valueOf(inv.optString("channel", "LINK")) }
                                .getOrDefault(InviteChannel.LINK),
                            contactValue = inv.optString("contact_value", ""),
                            inviteCode = inv.getString("invite_code"),
                            isActive = inv.optBoolean("is_active", false),
                            expiresAtMillis = inv.optLong("expires_at_millis", 0L),
                            createdByMemberId = inv.optString("created_by_member_id", ""),
                            createdAt = inv.optLong("created_at_millis", System.currentTimeMillis()),
                            syncStatus = SyncStatus.SYNCED,
                        )
                    )
                }
            }

            val expArr = root.optJSONArray("expenses") ?: JSONArray()
            val expenses = buildList {
                for (i in 0 until expArr.length()) {
                    val e = expArr.getJSONObject(i)
                    val splitsArr = e.optJSONArray("splits") ?: JSONArray()
                    val splits = buildList {
                        for (j in 0 until splitsArr.length()) {
                            val s = splitsArr.getJSONObject(j)
                            add(
                                ExpenseSplit(
                                    id = s.getString("id"),
                                    expenseId = s.getString("expense_id"),
                                    memberId = s.getString("member_id"),
                                    sharePaise = s.getLong("share_paise"),
                                    percentageBasisPoints = if (s.isNull("percentage_basis_points")) null
                                    else s.getInt("percentage_basis_points"),
                                )
                            )
                        }
                    }
                    add(
                        ExpenseItem(
                            id = e.getString("id"),
                            groupId = e.getString("group_id"),
                            description = e.getString("description"),
                            amountPaise = e.getLong("amount_paise"),
                            payerMemberId = e.getString("payer_member_id"),
                            createdByMemberId = e.optString("created_by_member_id", ""),
                            category = runCatching { ExpenseCategory.valueOf(e.optString("category", "OTHER")) }
                                .getOrDefault(ExpenseCategory.OTHER),
                            splitMode = runCatching { SplitMode.valueOf(e.optString("split_mode", "EQUAL")) }
                                .getOrDefault(SplitMode.EQUAL),
                            dateMillis = e.getLong("date_millis"),
                            notes = e.optString("notes", ""),
                            isSampleData = false,
                            createdAt = e.optLong("created_at_millis", System.currentTimeMillis()),
                            updatedAt = e.optLong("updated_at_millis", System.currentTimeMillis()),
                            syncStatus = SyncStatus.SYNCED,
                            splits = splits,
                        )
                    )
                }
            }

            val setArr = root.optJSONArray("settlements") ?: JSONArray()
            val settlements = buildList {
                for (i in 0 until setArr.length()) {
                    val st = setArr.getJSONObject(i)
                    add(
                        SettlementItem(
                            id = st.getString("id"),
                            groupId = st.getString("group_id"),
                            fromMemberId = st.getString("from_member_id"),
                            toMemberId = st.getString("to_member_id"),
                            amountPaise = st.getLong("amount_paise"),
                            paymentMethod = runCatching { PaymentMethod.valueOf(st.optString("payment_method", "UPI")) }
                                .getOrDefault(PaymentMethod.UPI),
                            dateMillis = st.getLong("date_millis"),
                            note = st.optString("note", ""),
                            isSampleData = false,
                            createdAt = st.optLong("created_at_millis", System.currentTimeMillis()),
                            syncStatus = SyncStatus.SYNCED,
                        )
                    )
                }
            }

            RemoteGroupSnapshot(
                group = group,
                members = members,
                invitations = invitations,
                expenses = expenses,
                settlements = settlements,
            )
        }
    }

    suspend fun upsertExpense(
        groupId: String,
        accessToken: String,
        expense: ExpenseItem,
    ): Result<Unit> {
        val splitsJson = JSONArray().apply {
            expense.splits.forEach { s ->
                put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("member_id", s.memberId)
                        put("share_paise", s.sharePaise)
                        if (s.percentageBasisPoints != null) {
                            put("percentage_basis_points", s.percentageBasisPoints)
                        }
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_access_token", accessToken)
            put("p_expense_id", expense.id)
            put("p_description", expense.description)
            put("p_amount_paise", expense.amountPaise)
            put("p_payer_member_id", expense.payerMemberId)
            put("p_created_by_member_id", expense.createdByMemberId.ifBlank { expense.payerMemberId })
            put("p_category", expense.category.name)
            put("p_split_mode", expense.splitMode.name)
            put("p_date_millis", expense.dateMillis)
            put("p_notes", expense.notes)
            put("p_splits", splitsJson)
        }
        return callRpc("upsert_group_expense", payload).map { Unit }
    }

    suspend fun deleteExpense(
        groupId: String,
        accessToken: String,
        expenseId: String,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_access_token", accessToken)
            put("p_expense_id", expenseId)
        }
        return callRpc("delete_group_expense", payload).map { Unit }
    }

    suspend fun recordSettlement(
        groupId: String,
        accessToken: String,
        settlement: SettlementItem,
    ): Result<Unit> {
        val payload = JSONObject().apply {
            put("p_group_id", groupId)
            put("p_access_token", accessToken)
            put("p_settlement_id", settlement.id)
            put("p_from_member_id", settlement.fromMemberId)
            put("p_to_member_id", settlement.toMemberId)
            put("p_amount_paise", settlement.amountPaise)
            put("p_payment_method", settlement.paymentMethod.name)
            put("p_date_millis", settlement.dateMillis)
            put("p_note", settlement.note)
        }
        return callRpc("record_group_settlement", payload).map { Unit }
    }

    private fun extractErrorMessage(raw: String, code: Int): String {
        return runCatching {
            val obj = JSONObject(raw)
            val pgCode = obj.optString("code")
            val message = obj.optString("message").ifBlank {
                obj.optString("error_description").ifBlank {
                    obj.optString("details")
                }
            }
            when {
                pgCode == "PGRST202" || pgCode == "PGRST205" ||
                    message.contains("schema cache", ignoreCase = true) ->
                    "Supabase database schema is not installed yet. Run supabase/schema.sql in your Supabase SQL Editor and try again."
                code == 401 || code == 403 ->
                    "Supabase rejected the API key (HTTP $code). Verify SUPABASE_ANON_KEY is your project's public anon/publishable key."
                message.isNotBlank() -> message
                else -> "Supabase error (HTTP $code)"
            }
        }.getOrDefault(if (raw.isNotBlank()) raw.take(180) else "Supabase error (HTTP $code)")
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
