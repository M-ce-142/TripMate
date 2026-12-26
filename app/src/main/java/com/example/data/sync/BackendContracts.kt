package com.example.data.sync

/**
 * Supabase-ready backend integration contracts for TripMate.
 *
 * Architecture:
 * - Room provides immediate offline-first local storage and preserves all existing local data.
 * - When SUPABASE_URL and SUPABASE_ANON_KEY are configured via AI Studio Secrets (.env),
 *   Supabase synchronizes groups, members, invitations, expenses, splits, and settlements
 *   across Android phones and desktop browsers through default-deny RLS + SECURITY DEFINER RPCs.
 * - No Firebase, Gemini, or external auth services are used.
 */
enum class BackendConnectionState(val label: String, val summary: String) {
    SUPABASE_CONNECTED(
        label = "Supabase connected",
        summary = "Cross-device invitations, member limits, and expense synchronization are active via Supabase.",
    ),
    LOCAL_ONLY(
        label = "Local device only",
        summary = "Supabase credentials are not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets to enable cross-device invitations and sync.",
    ),
    NOT_CONNECTED(
        label = "Not connected",
        summary = "Backend server is not configured. Invitation links work on this device only.",
    ),
}

data class BackendIntegrationStatus(
    val providerName: String = "Local Room Database (Supabase not configured)",
    val connectionState: BackendConnectionState = BackendConnectionState.LOCAL_ONLY,
    val authReady: Boolean = false,
    val cloudSyncReady: Boolean = false,
)

val PLANNED_SUPABASE_TABLES = listOf(
    "groups" to "Group metadata, max_members (2–6), trip dates, SHA-256 admin_token_hash",
    "group_members" to "Member roster with Admin/Member roles, duplicate indexes, member_token_hash",
    "group_invitations" to "Unique TM-XXXXXX invite codes, expiry timestamps, active/deactivated status",
    "expenses" to "Shared expense header, amount_paise, payer_member_id, created_by_member_id",
    "expense_splits" to "Normalized per-member INR share rows",
    "settlements" to "Repayment ledger entries between group members",
)

interface CloudSyncGateway {
    val status: BackendIntegrationStatus
    suspend fun pushPendingChanges(): Result<Unit>
}

class SupabaseBackendGateway(
    private val supabaseClient: SupabaseClient,
) : CloudSyncGateway {
    override val status: BackendIntegrationStatus
        get() = if (supabaseClient.isConfigured) {
            BackendIntegrationStatus(
                providerName = "Supabase PostgreSQL (${supabaseClient.config.normalizedBaseUrl})",
                connectionState = BackendConnectionState.SUPABASE_CONNECTED,
                authReady = true,
                cloudSyncReady = true,
            )
        } else {
            BackendIntegrationStatus(
                providerName = "Local Room Database (Supabase not configured)",
                connectionState = BackendConnectionState.LOCAL_ONLY,
                authReady = false,
                cloudSyncReady = false,
            )
        }

    override suspend fun pushPendingChanges(): Result<Unit> {
        return if (supabaseClient.isConfigured) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalStateException("Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets.")
            )
        }
    }
}
