// Safe formatting, crypto tokens, color conversion, and exact BalanceCalculator math parity.

export const GROUP_TYPES = [
  { value: "TRIP", label: "Trip" },
  { value: "HOME", label: "Home" },
  { value: "COUPLE", label: "Couple" },
  { value: "EVENT", label: "Event" },
  { value: "OTHER", label: "Other" },
];

export const EXPENSE_CATEGORIES = [
  { value: "FOOD", label: "Food & Dining" },
  { value: "STAY", label: "Stay & Hotel" },
  { value: "TRANSPORT", label: "Transport" },
  { value: "FUEL", label: "Fuel" },
  { value: "ACTIVITIES", label: "Activities" },
  { value: "SHOPPING", label: "Shopping" },
  { value: "UTILITIES", label: "Utilities" },
  { value: "OTHER", label: "Other" },
];

export const SPLIT_MODES = [
  { value: "EQUAL", label: "Equal", desc: "Split evenly across all members" },
  { value: "SELECTED", label: "Selected", desc: "Split evenly among chosen members" },
  { value: "EXACT", label: "Exact ₹", desc: "Enter exact INR share per person" },
  { value: "PERCENT", label: "Percent %", desc: "Split by percentage totaling 100%" },
];

export const PAYMENT_METHODS = [
  { value: "UPI", label: "UPI" },
  { value: "CASH", label: "Cash" },
  { value: "BANK", label: "Bank Transfer" },
  { value: "CARD", label: "Card" },
  { value: "OTHER", label: "Other" },
];

// Exact ARGB Long values matching Android AvatarPalette in Models.kt
export const AVATAR_PALETTE = [
  0xFF0A724F, // Emerald
  0xFF186485, // Sky
  0xFF6B4C8A, // Plum
  0xFFB56B14, // Ochre
  0xFFC23E2E, // Coral
  0xFF0D7377, // Teal
  0xFF3E5C76, // Slate Blue
  0xFF2B6E52, // Forest
];

export function esc(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/**
 * Converts Android ARGB Long (e.g. 4278874703 / 0xFF0A724F) into CSS #RRGGBB hex.
 */
export function argbLongToHex(value) {
  if (typeof value === "string" && /^#[0-9a-f]{6}$/i.test(value.trim())) {
    return value.trim();
  }
  const num = Number(value);
  if (!Number.isFinite(num)) return "#0A724F";
  const rgb = (Math.trunc(num) >>> 0) & 0xFFFFFF;
  return "#" + rgb.toString(16).padStart(6, "0").toUpperCase();
}

export function initials(name) {
  const parts = String(name || "?").trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

export function uuidV4() {
  if (crypto && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export function generateAccessToken() {
  const bytes = new Uint8Array(32);
  crypto.getRandomValues(bytes);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

export function formatInr(paise, showSign = false) {
  const numeric = Number(paise) || 0;
  const absPaise = Math.abs(numeric);
  const rupees = absPaise / 100;
  const hasDecimals = absPaise % 100 !== 0;
  const formatted = new Intl.NumberFormat("en-IN", {
    minimumFractionDigits: hasDecimals ? 2 : 0,
    maximumFractionDigits: hasDecimals ? 2 : 0,
  }).format(rupees);
  const sign = numeric < 0 ? "−" : showSign && numeric > 0 ? "+" : "";
  return `${sign}₹${formatted}`;
}

export function parseInrToPaise(raw) {
  const clean = String(raw ?? "").replace(/[₹,\s]/g, "").trim();
  if (!clean) return 0;
  const num = Number(clean);
  if (!Number.isFinite(num) || num < 0) return 0;
  return Math.round(num * 100);
}

export function formatDate(millis) {
  const d = new Date(Number(millis) || Date.now());
  return d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });
}

export function formatMonthYear(year, monthZeroBased) {
  const d = new Date(year, monthZeroBased, 1);
  return d.toLocaleDateString("en-IN", { month: "long", year: "numeric" });
}

export function formatExpiry(millis) {
  const diff = Number(millis) - Date.now();
  if (diff <= 0) return "Expired";
  const hours = Math.floor(diff / 3600000);
  if (hours < 24) return hours <= 1 ? "Expires in < 1 hr" : `Expires in ${hours} hrs`;
  const days = Math.ceil(hours / 24);
  return days === 1 ? "Expires in 1 day" : `Expires in ${days} days`;
}

export function yearMonthKeyFromMillis(millis) {
  const d = new Date(Number(millis) || Date.now());
  return `${d.getFullYear()}-${String(d.getMonth()).padStart(2, "0")}`;
}

export function parseYearMonthKey(key) {
  const [y, m] = String(key).split("-").map(Number);
  return { year: y, monthZeroBased: m };
}

export function currentYearMonthKey() {
  return yearMonthKeyFromMillis(Date.now());
}

export function shiftYearMonthKey(key, delta) {
  const { year, monthZeroBased } = parseYearMonthKey(key);
  const d = new Date(year, monthZeroBased + delta, 1);
  return `${d.getFullYear()}-${String(d.getMonth()).padStart(2, "0")}`;
}

export function extractInviteCode(input) {
  const trimmed = String(input || "").trim();
  if (!trimmed) return "";
  const match = trimmed.match(/(?:\/join\/|code=)([A-Za-z0-9-]{4,24})/i);
  if (match && match[1]) return match[1].toUpperCase();
  const token = trimmed.match(/TM-[A-Za-z0-9]{4,12}/i);
  if (token) return token[0].toUpperCase();
  return trimmed.replace(/[^A-Za-z0-9-]/g, "").toUpperCase();
}

export function computeEqualSplits(totalPaise, participantIds) {
  if (!participantIds.length || totalPaise <= 0) return [];
  const count = participantIds.length;
  const base = Math.floor(totalPaise / count);
  const remainder = totalPaise % count;
  return participantIds.map((memberId, idx) => ({
    id: uuidV4(),
    member_id: memberId,
    share_paise: base + (idx < remainder ? 1 : 0),
    percentage_basis_points: null,
  }));
}

export function computeExactSplits(totalPaise, exactMap) {
  const entries = Object.entries(exactMap).filter(([, p]) => p > 0);
  if (!entries.length || totalPaise <= 0) return null;
  const sum = entries.reduce((acc, [, p]) => acc + p, 0);
  if (sum !== totalPaise) return null;
  return entries.map(([memberId, sharePaise]) => ({
    id: uuidV4(),
    member_id: memberId,
    share_paise: sharePaise,
    percentage_basis_points: null,
  }));
}

export function computePercentSplits(totalPaise, percentMap) {
  const entries = Object.entries(percentMap).filter(([, pct]) => pct > 0);
  if (!entries.length || totalPaise <= 0) return null;
  const sumPct = entries.reduce((acc, [, pct]) => acc + pct, 0);
  if (Math.abs(sumPct - 100) > 0.05) return null;
  let allocated = 0;
  return entries.map(([memberId, pct], idx) => {
    const share =
      idx === entries.length - 1
        ? totalPaise - allocated
        : Math.round((totalPaise * pct) / 100);
    allocated += share;
    return {
      id: uuidV4(),
      member_id: memberId,
      share_paise: share,
      percentage_basis_points: Math.round(pct * 100),
    };
  });
}

export function computeGroupSummary(snapshot, selfMemberId) {
  const group = snapshot.group;
  const members = snapshot.members || [];
  const expenses = [...(snapshot.expenses || [])].sort(
    (a, b) => Number(b.date_millis) - Number(a.date_millis)
  );
  const settlements = [...(snapshot.settlements || [])].sort(
    (a, b) => Number(b.date_millis) - Number(a.date_millis)
  );

  const paidMap = {};
  const shareMap = {};
  const netMap = {};

  for (const m of members) {
    paidMap[m.id] = 0;
    shareMap[m.id] = 0;
    netMap[m.id] = 0;
  }

  let totalSpendPaise = 0;
  for (const exp of expenses) {
    const amt = Number(exp.amount_paise) || 0;
    totalSpendPaise += amt;
    paidMap[exp.payer_member_id] = (paidMap[exp.payer_member_id] || 0) + amt;
    netMap[exp.payer_member_id] = (netMap[exp.payer_member_id] || 0) + amt;
    for (const s of exp.splits || []) {
      const sh = Number(s.share_paise) || 0;
      shareMap[s.member_id] = (shareMap[s.member_id] || 0) + sh;
      netMap[s.member_id] = (netMap[s.member_id] || 0) - sh;
    }
  }

  for (const st of settlements) {
    const amt = Number(st.amount_paise) || 0;
    netMap[st.from_member_id] = (netMap[st.from_member_id] || 0) + amt;
    netMap[st.to_member_id] = (netMap[st.to_member_id] || 0) - amt;
  }

  const resolvedSelfId =
    selfMemberId && members.some((m) => m.id === selfMemberId)
      ? selfMemberId
      : members.find((m) => m.role === "OWNER")?.id || null;

  const memberLedgers = members
    .map((m) => ({
      member: m,
      memberId: m.id,
      displayName: m.display_name,
      totalPaidPaise: paidMap[m.id] || 0,
      totalSharePaise: shareMap[m.id] || 0,
      netBalancePaise: netMap[m.id] || 0,
      colorHex: argbLongToHex(m.avatar_color_hex),
      isCurrentUser: m.id === resolvedSelfId,
    }))
    .sort((a, b) => b.netBalancePaise - a.netBalancePaise);

  const simplifiedDebts = simplifyDebts(netMap);
  const myNetBalancePaise = resolvedSelfId ? netMap[resolvedSelfId] || 0 : 0;

  return {
    group,
    members,
    invitations: snapshot.invitations || [],
    expenses,
    settlements,
    totalSpendPaise,
    myNetBalancePaise,
    selfMemberId: resolvedSelfId,
    memberLedgers,
    simplifiedDebts,
  };
}

export function simplifyDebts(netMap) {
  const debtors = Object.entries(netMap)
    .filter(([, v]) => v < 0)
    .map(([id, v]) => ({ id, amt: Math.abs(v) }))
    .sort((a, b) => b.amt - a.amt);

  const creditors = Object.entries(netMap)
    .filter(([, v]) => v > 0)
    .map(([id, v]) => ({ id, amt: v }))
    .sort((a, b) => b.amt - a.amt);

  const res = [];
  let di = 0;
  let ci = 0;
  while (di < debtors.length && ci < creditors.length) {
    const settled = Math.min(debtors[di].amt, creditors[ci].amt);
    if (settled > 0) {
      res.push({
        fromMemberId: debtors[di].id,
        toMemberId: creditors[ci].id,
        amountPaise: settled,
      });
    }
    debtors[di].amt -= settled;
    creditors[ci].amt -= settled;
    if (debtors[di].amt === 0) di++;
    if (creditors[ci].amt === 0) ci++;
  }
  return res;
}

export function expenseImpactForUser(expense, selfMemberId) {
  if (!selfMemberId) return 0;
  const paid = expense.payer_member_id === selfMemberId ? Number(expense.amount_paise) || 0 : 0;
  const split = (expense.splits || []).find((s) => s.member_id === selfMemberId);
  const owed = split ? Number(split.share_paise) || 0 : 0;
  return paid - owed;
}

export function buildCsvReport(summary) {
  const names = Object.fromEntries(summary.members.map((m) => [m.id, m.display_name]));
  const q = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const lines = ["Group,Type,Date,Description,Category,Paid By / From,Amount (INR),Split Mode / To"];
  for (const exp of summary.expenses) {
    lines.push([
      q(summary.group.name),
      "Expense",
      q(formatDate(exp.date_millis)),
      q(exp.description),
      q(exp.category),
      q(names[exp.payer_member_id] || "Unknown"),
      ((Number(exp.amount_paise) || 0) / 100).toFixed(2),
      q(exp.split_mode),
    ].join(","));
  }
  for (const st of summary.settlements) {
    lines.push([
      q(summary.group.name),
      "Settlement",
      q(formatDate(st.date_millis)),
      q(`Repayment (${st.payment_method})`),
      "Settlement",
      q(names[st.from_member_id] || "Unknown"),
      ((Number(st.amount_paise) || 0) / 100).toFixed(2),
      q(names[st.to_member_id] || "Unknown"),
    ].join(","));
  }
  return lines.join("\n");
}

export function buildInviteUrl(inviteCode, customBase) {
  const base = (
    customBase ||
    window.__TRIPMATE_CONFIG__?.inviteWebBaseUrl ||
    window.location.origin
  ).replace(/\/+$/, "");
  return `${base}/join/${encodeURIComponent(inviteCode)}`;
}

export async function copyToClipboard(text) {
  if (navigator.clipboard && window.isSecureContext) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch (_) {}
  }
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.style.position = "fixed";
  ta.style.opacity = "0";
  document.body.appendChild(ta);
  ta.select();
  try {
    document.execCommand("copy");
    return true;
  } catch (_) {
    return false;
  } finally {
    document.body.removeChild(ta);
  }
}

export async function shareInviteLink({ groupName, inviteCode, url }) {
  const text = `Join my TripMate group "${groupName}" using invite code ${inviteCode}: ${url}`;
  if (navigator.share) {
    try {
      await navigator.share({ title: `Join ${groupName} on TripMate`, text, url });
      return "shared";
    } catch (e) {
      if (e && e.name === "AbortError") return "cancelled";
    }
  }
  const ok = await copyToClipboard(text);
  return ok ? "copied" : "failed";
}

export function showToast(message, isError = false) {
  const root = document.getElementById("toast-root");
  if (!root) return;
  const el = document.createElement("div");
  el.className = `toast${isError ? " error" : ""}`;
  el.textContent = message;
  root.appendChild(el);
  setTimeout(() => {
    el.style.transition = "opacity 220ms ease, transform 220ms ease";
    el.style.opacity = "0";
    el.style.transform = "translateY(8px)";
    setTimeout(() => el.remove(), 240);
  }, 2800);
}
