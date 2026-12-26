// Complete Supabase PostgREST RPC Client (all 13 existing RPCs, exact parameter parity with schema.sql)
import { getEffectiveSupabaseConfig } from "./storage.js";

export class SupabaseError extends Error {
  constructor(message, status = 0, code = "") {
    super(message);
    this.name = "SupabaseError";
    this.status = status;
    this.code = code;
  }
}

export function isSupabaseConfigured() {
  const cfg = getEffectiveSupabaseConfig();
  return Boolean(cfg.url && cfg.anonKey);
}

async function callRpc(functionName, payload = {}) {
  const cfg = getEffectiveSupabaseConfig();
  if (!cfg.url || !cfg.anonKey) {
    throw new SupabaseError(
      "Supabase is not configured yet. Set SUPABASE_URL and SUPABASE_ANON_KEY in your host environment variables or connect in Settings.",
      0,
      "NOT_CONFIGURED"
    );
  }

  const endpoint = `${cfg.url}/rest/v1/rpc/${functionName}`;
  const headers = {
    apikey: cfg.anonKey,
    "Content-Type": "application/json",
    Accept: "application/json",
  };
  // Only include Authorization: Bearer for legacy 3-part JWT anon keys; modern sb_publishable_* uses apikey header.
  if (cfg.anonKey.split(".").length === 3) {
    headers.Authorization = `Bearer ${cfg.anonKey}`;
  }

  let res;
  try {
    res = await fetch(endpoint, {
      method: "POST",
      headers,
      body: JSON.stringify(payload),
    });
  } catch (err) {
    throw new SupabaseError(
      "Could not reach Supabase. Please check your internet connection and try again.",
      0,
      "NETWORK_ERROR"
    );
  }

  const rawText = await res.text();
  if (!res.ok) {
    let pgCode = "";
    let msg = "";
    try {
      const parsed = JSON.parse(rawText);
      pgCode = parsed.code || "";
      msg = parsed.message || parsed.error_description || parsed.details || "";
    } catch (_) {
      msg = rawText.slice(0, 180);
    }

    if (pgCode === "PGRST202" || pgCode === "PGRST205" || /schema cache/i.test(msg)) {
      throw new SupabaseError(
        "Supabase database schema is not installed yet. Run supabase/schema.sql in your Supabase SQL Editor and try again.",
        res.status,
        pgCode
      );
    }
    if (res.status === 401 || res.status === 403) {
      throw new SupabaseError(
        `Supabase rejected the API key (HTTP ${res.status}). Check that SUPABASE_ANON_KEY is your public anon/publishable key.`,
        res.status,
        pgCode
      );
    }
    throw new SupabaseError(msg || `Supabase error (HTTP ${res.status})`, res.status, pgCode);
  }

  if (!rawText || !rawText.trim()) return null;
  try {
    return JSON.parse(rawText);
  } catch (_) {
    return rawText;
  }
}

// RPC 1
export function createGroupWithInvite({
  groupId,
  name,
  description,
  type,
  tripDateLabel,
  maxMembers,
  adminName,
  adminEmail,
  adminPhone,
  adminMemberId,
  adminToken,
  expiryHours = 168,
  initialMembers = [],
}) {
  return callRpc("create_group_with_invite", {
    p_group_id: groupId,
    p_name: name,
    p_description: description || "",
    p_type: type || "TRIP",
    p_trip_date_label: tripDateLabel || "",
    p_max_members: maxMembers,
    p_admin_name: adminName,
    p_admin_email: adminEmail || "",
    p_admin_phone: adminPhone || "",
    p_admin_member_id: adminMemberId,
    p_admin_token: adminToken,
    p_expiry_hours: expiryHours,
    p_initial_members: initialMembers.map((m) => ({
      id: m.id,
      display_name: m.displayName,
      email: m.email || "",
      phone_number: m.phone || "",
      avatar_color_hex: m.avatarColorHex,
    })),
  });
}

// RPC 2
export function getInvitePreview(inviteCode) {
  return callRpc("get_invite_preview", {
    p_invite_code: String(inviteCode || "").trim().toUpperCase(),
  });
}

// RPC 3
export function joinGroupByInvite({ inviteCode, displayName, email = "", phone = "" }) {
  return callRpc("join_group_by_invite", {
    p_invite_code: String(inviteCode || "").trim().toUpperCase(),
    p_display_name: String(displayName || "").trim(),
    p_email: String(email || "").trim(),
    p_phone: String(phone || "").trim(),
  });
}

// RPC 4
export function regenerateGroupInvite({ groupId, adminToken, expiryHours = 168 }) {
  return callRpc("regenerate_group_invite", {
    p_group_id: groupId,
    p_admin_token: adminToken,
    p_expiry_hours: Number(expiryHours) || 168,
  });
}

// RPC 5
export function deactivateGroupInvite({ groupId, adminToken, invitationId }) {
  return callRpc("deactivate_group_invite", {
    p_group_id: groupId,
    p_admin_token: adminToken,
    p_invitation_id: invitationId,
  });
}

// RPC 6
export function removeGroupMember({ groupId, adminToken, targetMemberId }) {
  return callRpc("remove_group_member", {
    p_group_id: groupId,
    p_admin_token: adminToken,
    p_target_member_id: targetMemberId,
  });
}

// RPC 7
export function addGroupMemberDirect({
  groupId,
  adminToken,
  memberId,
  displayName,
  email = "",
  phone = "",
  avatarColorHex,
}) {
  return callRpc("add_group_member_direct", {
    p_group_id: groupId,
    p_admin_token: adminToken,
    p_member_id: memberId,
    p_display_name: displayName,
    p_email: email,
    p_phone: phone,
    p_avatar_color_hex: avatarColorHex,
  });
}

// RPC 8
export function updateGroupSettings({
  groupId,
  adminToken,
  name,
  description,
  type,
  maxMembers,
  tripDateLabel,
}) {
  return callRpc("update_group_settings", {
    p_group_id: groupId,
    p_admin_token: adminToken,
    p_name: name,
    p_description: description || "",
    p_type: type || "TRIP",
    p_max_members: Number(maxMembers),
    p_trip_date_label: tripDateLabel || "",
  });
}

// RPC 9
export function deleteGroupRemote({ groupId, adminToken }) {
  return callRpc("delete_group_remote", {
    p_group_id: groupId,
    p_admin_token: adminToken,
  });
}

// RPC 10
export function syncPullGroup({ groupId, accessToken }) {
  return callRpc("sync_pull_group", {
    p_group_id: groupId,
    p_access_token: accessToken,
  });
}

// RPC 11
export function upsertGroupExpense({ groupId, accessToken, expense }) {
  return callRpc("upsert_group_expense", {
    p_group_id: groupId,
    p_access_token: accessToken,
    p_expense_id: expense.id,
    p_description: expense.description,
    p_amount_paise: Math.round(expense.amountPaise),
    p_payer_member_id: expense.payerMemberId,
    p_created_by_member_id: expense.createdByMemberId || expense.payerMemberId,
    p_category: expense.category || "OTHER",
    p_split_mode: expense.splitMode || "EQUAL",
    p_date_millis: Math.round(expense.dateMillis),
    p_notes: expense.notes || "",
    p_splits: expense.splits.map((s) => ({
      id: s.id,
      member_id: s.member_id,
      share_paise: Math.round(s.share_paise),
      percentage_basis_points:
        s.percentage_basis_points == null ? null : Math.round(s.percentage_basis_points),
    })),
  });
}

// RPC 12
export function deleteGroupExpense({ groupId, accessToken, expenseId }) {
  return callRpc("delete_group_expense", {
    p_group_id: groupId,
    p_access_token: accessToken,
    p_expense_id: expenseId,
  });
}

// RPC 13
export function recordGroupSettlement({ groupId, accessToken, settlement }) {
  return callRpc("record_group_settlement", {
    p_group_id: groupId,
    p_access_token: accessToken,
    p_settlement_id: settlement.id,
    p_from_member_id: settlement.fromMemberId,
    p_to_member_id: settlement.toMemberId,
    p_amount_paise: Math.round(settlement.amountPaise),
    p_payment_method: settlement.paymentMethod || "UPI",
    p_date_millis: Math.round(settlement.dateMillis),
    p_note: settlement.note || "",
  });
}
