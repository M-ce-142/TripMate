// TripMate PWA Controller — Zero-redirect SPA router, RPC orchestration, modals, & offline SW.
import { icons } from "./icons.js";
import { triggerDonutSweep } from "./donut.js";
import {
  applyTheme,
  clearRuntimeSupabaseConfig,
  dismissIosHint,
  getProfileDefaults,
  getStoredGroup,
  getStoredGroupsList,
  removeStoredGroup,
  saveProfileDefaults,
  saveRuntimeSupabaseConfig,
  saveStoredGroup,
} from "./storage.js";
import {
  addGroupMemberDirect,
  createGroupWithInvite,
  deactivateGroupInvite,
  deleteGroupExpense,
  deleteGroupRemote,
  getInvitePreview,
  isSupabaseConfigured,
  joinGroupByInvite,
  recordGroupSettlement,
  regenerateGroupInvite,
  removeGroupMember,
  syncPullGroup,
  updateGroupSettings,
  upsertGroupExpense,
} from "./supabase.js";
import {
  AVATAR_PALETTE,
  buildCsvReport,
  buildInviteUrl,
  computeEqualSplits,
  computeExactSplits,
  computeGroupSummary,
  computePercentSplits,
  copyToClipboard,
  currentYearMonthKey,
  esc,
  EXPENSE_CATEGORIES,
  extractInviteCode,
  formatInr,
  generateAccessToken,
  GROUP_TYPES,
  PAYMENT_METHODS,
  parseInrToPaise,
  shareInviteLink,
  shiftYearMonthKey,
  showToast,
  SPLIT_MODES,
  uuidV4,
} from "./utils.js";
import {
  renderCreateGroupView,
  renderGroupDetailView,
  renderHomeView,
  renderJoinView,
  renderSettingsView,
  renderSpendingSummaryView,
} from "./views.js";

const appEl = document.getElementById("app");
const modalRoot = document.getElementById("modal-root");

const defaults = getProfileDefaults();

const state = {
  route: { name: "home", params: {} },
  groups: getStoredGroupsList(),
  syncingAll: false,
  syncingGroup: false,
  groupTab: "expenses",
  // Spending summary filters
  summaryAllTime: true,
  summaryMonthKey: currentYearMonthKey(),
  summarySelectedMemberId: null,
  summaryDropdownOpen: false,
  lastDonutKey: "",
  // Create group draft
  createDraft: freshCreateDraft(),
  creatingGroup: false,
  createError: "",
  // Join invite state
  joinState: {
    code: "",
    loading: false,
    preview: null,
    error: "",
    displayName: defaults.name || "",
    email: defaults.email || "",
    phone: defaults.phone || "",
    joining: false,
    joinError: "",
  },
};

function freshCreateDraft() {
  const p = getProfileDefaults();
  return {
    name: "",
    description: "",
    type: "TRIP",
    tripDateLabel: "",
    maxMembers: 6,
    adminName: p.name || "",
    adminEmail: p.email || "",
    adminPhone: p.phone || "",
    initialFriends: [],
  };
}

function parseRoute(pathname) {
  const clean = String(pathname || "/").replace(/\/+$/, "") || "/";
  const joinMatch = clean.match(/^\/join\/([^/]+)$/i);
  if (joinMatch) {
    return { name: "join", params: { code: extractInviteCode(decodeURIComponent(joinMatch[1])) } };
  }
  if (clean === "/join") {
    const qp = new URLSearchParams(window.location.search).get("code");
    return { name: "join", params: { code: qp ? extractInviteCode(qp) : "" } };
  }
  if (clean === "/create") return { name: "create", params: {} };
  if (clean === "/settings") return { name: "settings", params: {} };
  const summaryMatch = clean.match(/^\/group\/([^/]+)\/summary$/i);
  if (summaryMatch) {
    return { name: "summary", params: { groupId: decodeURIComponent(summaryMatch[1]) } };
  }
  const groupMatch = clean.match(/^\/group\/([^/]+)$/i);
  if (groupMatch) {
    return { name: "group", params: { groupId: decodeURIComponent(groupMatch[1]) } };
  }
  return { name: "home", params: {} };
}

function navigate(path, { replace = false } = {}) {
  state.summaryDropdownOpen = false;
  closeModal();
  const prevPath = window.location.pathname + window.location.search;
  if (path !== prevPath) {
    if (replace) history.replaceState({}, "", path);
    else history.pushState({}, "", path);
  }
  onRouteEntered(parseRoute(window.location.pathname));
}

function onRouteEntered(route) {
  state.route = route;
  state.groups = getStoredGroupsList();
  window.scrollTo({ top: 0, behavior: "instant" });

  if (route.name === "join") {
    const p = getProfileDefaults();
    state.joinState.displayName = state.joinState.displayName || p.name || "";
    state.joinState.email = state.joinState.email || p.email || "";
    state.joinState.phone = state.joinState.phone || p.phone || "";
    state.joinState.joinError = "";
    state.joinState.code = route.params.code || "";
    if (state.joinState.code) {
      fetchInvitePreview(state.joinState.code);
    } else {
      state.joinState.preview = null;
      state.joinState.error = "";
      state.joinState.loading = false;
      render();
    }
    return;
  }

  if (route.name === "group" || route.name === "summary") {
    const stored = getStoredGroup(route.params.groupId);
    if (!stored) {
      navigate("/", { replace: true });
      showToast("That group is not stored on this device.", true);
      return;
    }
    if (route.name === "summary") {
      state.summarySelectedMemberId = null;
      state.summaryDropdownOpen = false;
      state.lastDonutKey = "";
    }
    render();
    // Silent background sync from Supabase for fresh cross-device updates
    syncSingleGroup(route.params.groupId, { silent: true });
    return;
  }

  if (route.name === "create") {
    state.createError = "";
  }

  render();
}

function render() {
  let html = "";
  switch (state.route.name) {
    case "create":
      html = renderCreateGroupView(state);
      break;
    case "join":
      html = renderJoinView(state);
      break;
    case "group": {
      const stored = getStoredGroup(state.route.params.groupId);
      html = stored ? renderGroupDetailView(state, stored) : renderHomeView(state);
      break;
    }
    case "summary": {
      const stored = getStoredGroup(state.route.params.groupId);
      html = stored ? renderSpendingSummaryView(state, stored) : renderHomeView(state);
      break;
    }
    case "settings":
      html = renderSettingsView();
      break;
    default:
      html = renderHomeView(state);
      break;
  }
  appEl.innerHTML = html;

  // Trigger donut entry sweep/scale/rotation animation on entry or filter change
  if (state.route.name === "summary") {
    const donutWrap = appEl.querySelector(".donut-wrap");
    if (donutWrap) {
      const key = donutWrap.getAttribute("data-donut-key") || "";
      if (key !== state.lastDonutKey) {
        state.lastDonutKey = key;
        triggerDonutSweep(donutWrap);
      } else {
        // Avoid replaying entry spin on pure slice highlight toggle
        const svg = donutWrap.querySelector(".donut-svg");
        if (svg) svg.classList.remove("animate-entry");
      }
    }
  }
}

/* ============================================================================
 * Supabase Sync Operations
 * ============================================================================ */

async function fetchInvitePreview(code) {
  state.joinState.code = code;
  state.joinState.loading = true;
  state.joinState.error = "";
  state.joinState.preview = null;
  state.joinState.joinError = "";
  render();
  try {
    const preview = await getInvitePreview(code);
    state.joinState.preview = preview;
  } catch (err) {
    state.joinState.error = err.message || "Could not verify invitation.";
  } finally {
    state.joinState.loading = false;
    render();
  }
}

async function syncSingleGroup(groupId, { silent = false } = {}) {
  const stored = getStoredGroup(groupId);
  if (!stored || !isSupabaseConfigured()) return;
  if (!silent) {
    state.syncingGroup = true;
    render();
  }
  try {
    const snapshot = await syncPullGroup({
      groupId: stored.groupId,
      accessToken: stored.accessToken,
    });
    saveStoredGroup({
      ...stored,
      cachedSnapshot: snapshot,
      lastSyncedAt: Date.now(),
    });
    state.groups = getStoredGroupsList();
    if (!silent) showToast("Group synced");
  } catch (err) {
    if (!silent) showToast(err.message || "Sync failed", true);
  } finally {
    if (!silent) state.syncingGroup = false;
    if (state.route.name === "group" || state.route.name === "summary" || state.route.name === "home") {
      render();
    }
  }
}

async function syncAllGroups({ silent = false } = {}) {
  const list = getStoredGroupsList();
  if (!list.length || !isSupabaseConfigured()) {
    if (!silent && !isSupabaseConfigured()) showToast("Connect Supabase first in Settings", true);
    return;
  }
  if (!silent) {
    state.syncingAll = true;
    render();
  }
  let ok = 0;
  for (const g of list) {
    try {
      const snapshot = await syncPullGroup({ groupId: g.groupId, accessToken: g.accessToken });
      saveStoredGroup({ ...g, cachedSnapshot: snapshot, lastSyncedAt: Date.now() });
      ok++;
    } catch (_) {}
  }
  state.groups = getStoredGroupsList();
  state.syncingAll = false;
  if (!silent) showToast(ok ? `Synced ${ok} group${ok === 1 ? "" : "s"}` : "Could not reach Supabase", !ok);
  render();
}

/* ============================================================================
 * Bottom Sheet / Modal System
 * ============================================================================ */

function openModal(innerHtml) {
  modalRoot.innerHTML = `
    <div class="modal-backdrop" data-action="close-modal"></div>
    <div class="modal-sheet" role="dialog" aria-modal="true">
      <div class="sheet-handle"></div>
      ${innerHtml}
    </div>
  `;
  modalRoot.classList.add("open");
  modalRoot.setAttribute("aria-hidden", "false");
}

function closeModal() {
  modalRoot.classList.remove("open");
  modalRoot.setAttribute("aria-hidden", "true");
  modalRoot.innerHTML = "";
}

function openInviteShareModal(groupId, inviteCode, groupName) {
  const url = buildInviteUrl(inviteCode);
  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">Group Created! 🎉</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <p class="text-muted" style="margin:0">Share this cross-device invitation link for <strong>${esc(groupName)}</strong>. Friends can join from iPhone, Android, or desktop browser.</p>
    <div class="invite-code-box">
      <div class="invite-code-value">${esc(inviteCode)}</div>
      <div class="invite-url-text">${esc(url)}</div>
    </div>
    <div class="btn-row">
      <button type="button" class="btn btn-primary" data-action="copy-invite" data-url="${esc(url)}">${icons.copy(17)} Copy Link</button>
      <button type="button" class="btn btn-tonal" data-action="share-invite" data-code="${esc(inviteCode)}" data-url="${esc(url)}" data-name="${esc(groupName)}">${icons.share(17)} Share</button>
    </div>
    <button type="button" class="btn btn-outlined full" data-action="open-created-group" data-group-id="${esc(groupId)}">Open Group Dashboard</button>
  `);
}

function openSummaryInfoModal() {
  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">About Spending Summary</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <p class="text-muted" style="margin:0">This chart breaks down every group member’s <strong>allocated share</strong> across expenses in the selected period (All time or a specific month).</p>
    <p class="text-muted" style="margin:0">Tap any colored donut slice or member row to highlight that person’s share and percentage. Settlement repayments are excluded from total spending so totals reflect real group costs.</p>
    <button type="button" class="btn btn-primary full" data-action="close-modal">Got it</button>
  `);
}

function openExpenseModal(groupId, existingExpenseId = null) {
  const stored = getStoredGroup(groupId);
  if (!stored) return;
  const summary = computeGroupSummary(stored.cachedSnapshot, stored.selfMemberId);
  const existing = existingExpenseId
    ? summary.expenses.find((e) => e.id === existingExpenseId)
    : null;
  const members = summary.members;
  const defaultPayer = existing?.payer_member_id || summary.selfMemberId || members[0]?.id || "";
  const defaultDate = new Date(existing ? Number(existing.date_millis) : Date.now()).toISOString().slice(0, 10);
  const existingSplitMap = Object.fromEntries(
    (existing?.splits || []).map((s) => [s.member_id, s])
  );
  const currentSplitMode = existing?.split_mode || "EQUAL";

  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">${existing ? "Edit Expense" : "Add Expense"}</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <form id="expense-form" class="list-stack" style="gap:12px" data-group-id="${esc(groupId)}" data-expense-id="${esc(existing?.id || "")}">
      <div class="field">
        <label for="exp-desc">Description *</label>
        <input id="exp-desc" class="input" type="text" required maxlength="180" placeholder="e.g. Beach shack dinner" value="${esc(existing?.description || "")}" />
      </div>
      <div class="metrics-row">
        <div class="field">
          <label for="exp-amt">Amount (₹) *</label>
          <input id="exp-amt" class="input" type="number" step="0.01" min="0.01" inputmode="decimal" required placeholder="0" value="${existing ? (Number(existing.amount_paise) / 100).toString() : ""}" />
        </div>
        <div class="field">
          <label for="exp-date">Date</label>
          <input id="exp-date" class="input" type="date" value="${esc(defaultDate)}" />
        </div>
      </div>
      <div class="metrics-row">
        <div class="field">
          <label for="exp-cat">Category</label>
          <select id="exp-cat" class="select">
            ${EXPENSE_CATEGORIES.map((c) => `<option value="${c.value}" ${existing?.category === c.value ? "selected" : ""}>${esc(c.label)}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label for="exp-payer">Paid by</label>
          <select id="exp-payer" class="select">
            ${members.map((m) => `<option value="${esc(m.id)}" ${m.id === defaultPayer ? "selected" : ""}>${esc(m.display_name)}</option>`).join("")}
          </select>
        </div>
      </div>
      <div class="field">
        <label for="exp-split-mode">Split mode</label>
        <select id="exp-split-mode" class="select">
          ${SPLIT_MODES.map((s) => `<option value="${s.value}" ${currentSplitMode === s.value ? "selected" : ""}>${esc(s.label)} — ${esc(s.desc)}</option>`).join("")}
        </select>
      </div>
      <div id="split-fields-area" class="list-stack" style="gap:8px">
        ${renderSplitInputs(members, currentSplitMode, existingSplitMap)}
      </div>
      <div class="field">
        <label for="exp-notes">Notes (optional)</label>
        <input id="exp-notes" class="input" type="text" maxlength="200" placeholder="Receipt note" value="${esc(existing?.notes || "")}" />
      </div>
      <div id="exp-form-error"></div>
      <div class="btn-row">
        ${existing ? `<button type="button" class="btn btn-danger-outline" data-action="delete-expense" data-group-id="${esc(groupId)}" data-expense-id="${esc(existing.id)}">${icons.trash(16)} Delete</button>` : ""}
        <button type="submit" class="btn btn-primary">${existing ? "Save Changes" : "Add Expense"}</button>
      </div>
    </form>
  `);

  const modeSelect = document.getElementById("exp-split-mode");
  const area = document.getElementById("split-fields-area");
  modeSelect?.addEventListener("change", () => {
    area.innerHTML = renderSplitInputs(members, modeSelect.value, existingSplitMap);
  });
}

function renderSplitInputs(members, mode, existingSplitMap = {}) {
  if (mode === "EQUAL") {
    return `<div class="text-xs">Split evenly across all ${members.length} members.</div>`;
  }
  return members
    .map((m) => {
      const existingSplit = existingSplitMap[m.id];
      const checked = Object.keys(existingSplitMap).length ? Boolean(existingSplit) : true;
      if (mode === "SELECTED") {
        return `
          <div class="split-row">
            <label><input type="checkbox" name="split_member" value="${esc(m.id)}" ${checked ? "checked" : ""} /> <span>${esc(m.display_name)}</span></label>
          </div>
        `;
      }
      if (mode === "EXACT") {
        const val = existingSplit ? (Number(existingSplit.share_paise) / 100).toString() : "";
        return `
          <div class="split-row">
            <label>${esc(m.display_name)}</label>
            <input type="number" step="0.01" min="0" inputmode="decimal" class="split-input" data-split-exact="${esc(m.id)}" placeholder="₹ 0" value="${esc(val)}" />
          </div>
        `;
      }
      const pctVal =
        existingSplit && existingSplit.percentage_basis_points != null
          ? (Number(existingSplit.percentage_basis_points) / 100).toString()
          : (100 / Math.max(1, members.length)).toFixed(2);
      return `
        <div class="split-row">
          <label>${esc(m.display_name)}</label>
          <input type="number" step="0.01" min="0" max="100" inputmode="decimal" class="split-input" data-split-pct="${esc(m.id)}" placeholder="%" value="${esc(pctVal)}" />
        </div>
      `;
    })
    .join("");
}

function openSettlementModal(groupId, prefill = {}) {
  const stored = getStoredGroup(groupId);
  if (!stored) return;
  const members = stored.cachedSnapshot.members || [];
  if (members.length < 2) {
    showToast("Add at least 2 members to record a settlement.", true);
    return;
  }
  const fromId = prefill.from || stored.selfMemberId || members[0].id;
  const toId = prefill.to || members.find((m) => m.id !== fromId)?.id || members[1].id;
  const amtVal = prefill.amount ? (Number(prefill.amount) / 100).toString() : "";

  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">Record Settlement</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <form id="settlement-form" class="list-stack" style="gap:12px" data-group-id="${esc(groupId)}">
      <div class="metrics-row">
        <div class="field">
          <label for="st-from">Paid by</label>
          <select id="st-from" class="select">
            ${members.map((m) => `<option value="${esc(m.id)}" ${m.id === fromId ? "selected" : ""}>${esc(m.display_name)}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label for="st-to">Paid to</label>
          <select id="st-to" class="select">
            ${members.map((m) => `<option value="${esc(m.id)}" ${m.id === toId ? "selected" : ""}>${esc(m.display_name)}</option>`).join("")}
          </select>
        </div>
      </div>
      <div class="metrics-row">
        <div class="field">
          <label for="st-amt">Amount (₹) *</label>
          <input id="st-amt" class="input" type="number" step="0.01" min="0.01" inputmode="decimal" required value="${esc(amtVal)}" />
        </div>
        <div class="field">
          <label for="st-method">Method</label>
          <select id="st-method" class="select">
            ${PAYMENT_METHODS.map((pm) => `<option value="${pm.value}">${esc(pm.label)}</option>`).join("")}
          </select>
        </div>
      </div>
      <div class="field">
        <label for="st-note">Note (optional)</label>
        <input id="st-note" class="input" type="text" maxlength="120" placeholder="e.g. GPay transfer" />
      </div>
      <div id="st-form-error"></div>
      <button type="submit" class="btn btn-primary full">Save Settlement</button>
    </form>
  `);
}

function openAddMemberModal(groupId) {
  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">Add Member Directly</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <form id="add-member-form" class="list-stack" style="gap:12px" data-group-id="${esc(groupId)}">
      <div class="field">
        <label for="am-name">Display name *</label>
        <input id="am-name" class="input" type="text" required maxlength="80" placeholder="e.g. Rohan" />
      </div>
      <div class="field">
        <label for="am-email">Email (optional)</label>
        <input id="am-email" class="input" type="email" maxlength="120" placeholder="rohan@email.com" />
      </div>
      <div class="field">
        <label for="am-phone">Phone (optional)</label>
        <input id="am-phone" class="input" type="tel" maxlength="20" placeholder="+91…" />
      </div>
      <div id="am-form-error"></div>
      <button type="submit" class="btn btn-primary full">Add Member</button>
    </form>
  `);
}

function openRegenerateModal(groupId) {
  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">Regenerate Invite Link</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    <p class="text-muted" style="margin:0">This immediately deactivates the previous link and creates a fresh unique code.</p>
    <form id="regen-invite-form" class="list-stack" style="gap:12px" data-group-id="${esc(groupId)}">
      <div class="field">
        <label for="rg-expiry">Link expiry</label>
        <select id="rg-expiry" class="select">
          <option value="24">24 hours</option>
          <option value="168" selected>7 days</option>
          <option value="336">14 days</option>
          <option value="720">30 days</option>
        </select>
      </div>
      <button type="submit" class="btn btn-primary full">Generate New Link</button>
    </form>
  `);
}

function openGroupSettingsModal(groupId) {
  const stored = getStoredGroup(groupId);
  if (!stored) return;
  const g = stored.cachedSnapshot.group;
  const memberCount = (stored.cachedSnapshot.members || []).length;

  openModal(`
    <div class="sheet-header">
      <h2 class="sheet-title">Group Settings</h2>
      <button type="button" class="icon-btn" data-action="close-modal" aria-label="Close">${icons.x(20)}</button>
    </div>
    ${
      stored.isAdmin
        ? `
          <form id="group-settings-form" class="list-stack" style="gap:12px" data-group-id="${esc(groupId)}">
            <div class="field">
              <label for="gs-name">Group name *</label>
              <input id="gs-name" class="input" type="text" required maxlength="100" value="${esc(g.name)}" />
            </div>
            <div class="field">
              <label for="gs-desc">Description</label>
              <input id="gs-desc" class="input" type="text" maxlength="200" value="${esc(g.description || "")}" />
            </div>
            <div class="metrics-row">
              <div class="field">
                <label for="gs-type">Category</label>
                <select id="gs-type" class="select">
                  ${GROUP_TYPES.map((t) => `<option value="${t.value}" ${g.type === t.value ? "selected" : ""}>${esc(t.label)}</option>`).join("")}
                </select>
              </div>
              <div class="field">
                <label for="gs-max">Max members</label>
                <select id="gs-max" class="select">
                  ${[2, 3, 4, 5, 6]
                    .filter((n) => n >= memberCount)
                    .map((n) => `<option value="${n}" ${g.max_members === n ? "selected" : ""}>${n} members</option>`)
                    .join("")}
                </select>
              </div>
            </div>
            <div class="field">
              <label for="gs-dates">Trip dates</label>
              <input id="gs-dates" class="input" type="text" maxlength="80" value="${esc(g.trip_date_label || "")}" />
            </div>
            <button type="submit" class="btn btn-primary full">Save Group Settings</button>
          </form>
          <div class="divider"></div>
        `
        : ""
    }
    <button type="button" class="btn btn-outlined full" data-action="export-csv" data-group-id="${esc(groupId)}">${icons.download(17)} Export CSV Report</button>
    <button type="button" class="btn btn-outlined full" data-action="remove-local-group" data-group-id="${esc(groupId)}">Remove From This Device</button>
    ${
      stored.isAdmin
        ? `<button type="button" class="btn btn-danger-outline full" data-action="delete-remote-group" data-group-id="${esc(groupId)}">${icons.trash(16)} Delete Group Permanently</button>`
        : ""
    }
  `);
}

/* ============================================================================
 * Event Delegation (Clicks, Inputs, Forms)
 * ============================================================================ */

document.addEventListener("click", async (e) => {
  const target = e.target.closest("[data-action]");
  if (!target) {
    // Close month dropdown when clicking outside
    if (state.summaryDropdownOpen && !e.target.closest(".month-nav-pill")) {
      state.summaryDropdownOpen = false;
      render();
    }
    return;
  }

  const action = target.dataset.action;

  switch (action) {
    case "nav":
      navigate(target.dataset.path);
      break;
    case "close-modal":
      closeModal();
      break;
    case "dismiss-ios-hint":
      dismissIosHint();
      render();
      break;
    case "set-theme":
      applyTheme(target.dataset.theme);
      render();
      break;
    case "sync-all":
      await syncAllGroups();
      break;
    case "sync-group":
      await syncSingleGroup(target.dataset.groupId);
      break;
    case "clear-sb-cfg":
      clearRuntimeSupabaseConfig();
      showToast("Saved Supabase connection cleared");
      render();
      break;
    case "cg-type":
      syncCreateFormInputsToDraft();
      state.createDraft.type = target.dataset.value;
      render();
      break;
    case "cg-max": {
      syncCreateFormInputsToDraft();
      const next = Math.min(6, Math.max(2, state.createDraft.maxMembers + Number(target.dataset.delta)));
      state.createDraft.maxMembers = next;
      if (state.createDraft.initialFriends.length > next - 1) {
        state.createDraft.initialFriends = state.createDraft.initialFriends.slice(0, next - 1);
      }
      render();
      break;
    }
    case "cg-add-friend": {
      syncCreateFormInputsToDraft();
      const color = AVATAR_PALETTE[(state.createDraft.initialFriends.length + 1) % AVATAR_PALETTE.length];
      state.createDraft.initialFriends.push({ id: uuidV4(), displayName: "", avatarColorHex: color });
      render();
      break;
    }
    case "cg-remove-friend":
      syncCreateFormInputsToDraft();
      state.createDraft.initialFriends.splice(Number(target.dataset.idx), 1);
      render();
      break;
    case "retry-invite":
      if (state.joinState.code) await fetchInvitePreview(state.joinState.code);
      break;
    case "clear-join-code":
      navigate("/join");
      break;
    case "group-tab":
      state.groupTab = target.dataset.tab;
      render();
      break;
    case "open-created-group":
      closeModal();
      navigate(`/group/${target.dataset.groupId}`);
      break;
    case "open-expense-modal":
      openExpenseModal(state.route.params.groupId, target.dataset.expenseId || null);
      break;
    case "open-settle-modal":
      openSettlementModal(state.route.params.groupId, {
        from: target.dataset.from,
        to: target.dataset.to,
        amount: target.dataset.amount,
      });
      break;
    case "open-add-member-modal":
      openAddMemberModal(state.route.params.groupId);
      break;
    case "open-regenerate-modal":
      openRegenerateModal(state.route.params.groupId);
      break;
    case "open-group-settings":
      openGroupSettingsModal(state.route.params.groupId);
      break;
    case "open-summary-info":
      openSummaryInfoModal();
      break;
    case "copy-invite": {
      const ok = await copyToClipboard(target.dataset.url);
      showToast(ok ? "Invitation link copied!" : "Could not copy link", !ok);
      break;
    }
    case "share-invite": {
      const res = await shareInviteLink({
        groupName: target.dataset.name,
        inviteCode: target.dataset.code,
        url: target.dataset.url,
      });
      if (res === "copied") showToast("Invite link copied to clipboard!");
      else if (res === "failed") showToast("Could not share link", true);
      break;
    }
    case "deactivate-invite": {
      const stored = getStoredGroup(state.route.params.groupId);
      if (!stored || !confirm("Deactivate this invitation link? Nobody else will be able to join with it.")) return;
      try {
        await deactivateGroupInvite({
          groupId: stored.groupId,
          adminToken: stored.adminToken,
          invitationId: target.dataset.inviteId,
        });
        await syncSingleGroup(stored.groupId, { silent: true });
        showToast("Invitation link deactivated");
      } catch (err) {
        showToast(err.message || "Could not deactivate link", true);
      }
      break;
    }
    case "remove-member": {
      const stored = getStoredGroup(state.route.params.groupId);
      if (!stored || !confirm(`Remove "${target.dataset.memberName}" from this group?`)) return;
      try {
        await removeGroupMember({
          groupId: stored.groupId,
          adminToken: stored.adminToken,
          targetMemberId: target.dataset.memberId,
        });
        await syncSingleGroup(stored.groupId, { silent: true });
        showToast(`${target.dataset.memberName} removed`);
      } catch (err) {
        showToast(err.message || "Could not remove member", true);
      }
      break;
    }
    case "delete-expense": {
      const stored = getStoredGroup(target.dataset.groupId);
      if (!stored || !confirm("Delete this expense for everyone in the group?")) return;
      try {
        await deleteGroupExpense({
          groupId: stored.groupId,
          accessToken: stored.accessToken,
          expenseId: target.dataset.expenseId,
        });
        closeModal();
        await syncSingleGroup(stored.groupId, { silent: true });
        showToast("Expense deleted");
      } catch (err) {
        showToast(err.message || "Failed to delete expense", true);
      }
      break;
    }
    case "export-csv": {
      const stored = getStoredGroup(target.dataset.groupId);
      if (!stored) return;
      const csv = buildCsvReport(computeGroupSummary(stored.cachedSnapshot, stored.selfMemberId));
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `${stored.cachedSnapshot.group.name.replace(/[^a-z0-9]+/gi, "_")}_tripmate.csv`;
      a.click();
      URL.revokeObjectURL(url);
      showToast("CSV exported");
      break;
    }
    case "remove-local-group":
      if (!confirm("Remove this group from this device? (It stays safely in Supabase.)")) return;
      removeStoredGroup(target.dataset.groupId);
      closeModal();
      navigate("/");
      showToast("Removed from this device");
      break;
    case "delete-remote-group": {
      const stored = getStoredGroup(target.dataset.groupId);
      if (!stored || !confirm(`Permanently delete "${stored.cachedSnapshot.group.name}" for ALL members?`)) return;
      try {
        await deleteGroupRemote({ groupId: stored.groupId, adminToken: stored.adminToken });
        removeStoredGroup(stored.groupId);
        closeModal();
        navigate("/");
        showToast("Group deleted permanently");
      } catch (err) {
        showToast(err.message || "Could not delete group", true);
      }
      break;
    }
    // Spending Summary actions
    case "select-member": {
      const id = target.dataset.memberId;
      state.summarySelectedMemberId = state.summarySelectedMemberId === id ? null : id;
      render();
      break;
    }
    case "clear-member-selection":
      state.summarySelectedMemberId = null;
      render();
      break;
    case "summary-all-time":
      state.summaryAllTime = true;
      state.summaryDropdownOpen = false;
      state.summarySelectedMemberId = null;
      render();
      break;
    case "summary-month-shift":
      state.summaryAllTime = false;
      state.summaryMonthKey = shiftYearMonthKey(state.summaryMonthKey, Number(target.dataset.delta));
      state.summaryDropdownOpen = false;
      state.summarySelectedMemberId = null;
      render();
      break;
    case "summary-month-dropdown":
      state.summaryDropdownOpen = !state.summaryDropdownOpen;
      render();
      break;
    case "summary-pick-month":
      state.summaryAllTime = false;
      state.summaryMonthKey = target.dataset.key;
      state.summaryDropdownOpen = false;
      state.summarySelectedMemberId = null;
      render();
      break;
  }
});

document.addEventListener("input", (e) => {
  if (e.target.matches('[data-action="cg-friend-name"]')) {
    const idx = Number(e.target.dataset.idx);
    if (state.createDraft.initialFriends[idx]) {
      state.createDraft.initialFriends[idx].displayName = e.target.value;
    }
  }
});

function syncCreateFormInputsToDraft() {
  const n = document.getElementById("cg-name");
  if (n) state.createDraft.name = n.value;
  const d = document.getElementById("cg-desc");
  if (d) state.createDraft.description = d.value;
  const t = document.getElementById("cg-dates");
  if (t) state.createDraft.tripDateLabel = t.value;
  const an = document.getElementById("cg-admin-name");
  if (an) state.createDraft.adminName = an.value;
  const ae = document.getElementById("cg-admin-email");
  if (ae) state.createDraft.adminEmail = ae.value;
  const ap = document.getElementById("cg-admin-phone");
  if (ap) state.createDraft.adminPhone = ap.value;
}

document.addEventListener("submit", async (e) => {
  e.preventDefault();
  const form = e.target;

  if (form.id === "create-group-form") {
    syncCreateFormInputsToDraft();
    const d = state.createDraft;
    if (!d.name.trim() || !d.adminName.trim()) {
      state.createError = "Group name and your name are required.";
      render();
      return;
    }
    state.creatingGroup = true;
    state.createError = "";
    render();
    try {
      const groupId = uuidV4();
      const adminMemberId = uuidV4();
      const adminToken = generateAccessToken();
      const validFriends = d.initialFriends.filter((f) => f.displayName.trim());

      const res = await createGroupWithInvite({
        groupId,
        name: d.name.trim(),
        description: d.description.trim(),
        type: d.type,
        tripDateLabel: d.tripDateLabel.trim(),
        maxMembers: d.maxMembers,
        adminName: d.adminName.trim(),
        adminEmail: d.adminEmail.trim(),
        adminPhone: d.adminPhone.trim(),
        adminMemberId,
        adminToken,
        expiryHours: 168,
        initialMembers: validFriends,
      });

      saveProfileDefaults({ name: d.adminName, email: d.adminEmail, phone: d.adminPhone });
      const snapshot = await syncPullGroup({ groupId: res.group_id, accessToken: adminToken });
      saveStoredGroup({
        groupId: res.group_id,
        accessToken: adminToken,
        adminToken,
        isAdmin: true,
        selfMemberId: res.admin_member_id,
        joinedAt: Date.now(),
        lastSyncedAt: Date.now(),
        cachedSnapshot: snapshot,
      });
      state.createDraft = freshCreateDraft();
      state.groups = getStoredGroupsList();
      state.groupTab = "members";
      navigate(`/group/${res.group_id}`);
      openInviteShareModal(res.group_id, res.invitation.invite_code, d.name.trim());
    } catch (err) {
      state.createError = err.message || "Could not create group.";
      render();
    } finally {
      state.creatingGroup = false;
    }
    return;
  }

  if (form.id === "lookup-invite-form") {
    const raw = document.getElementById("join-code-input")?.value || "";
    const code = extractInviteCode(raw);
    if (!code) {
      showToast("Enter a valid invitation code", true);
      return;
    }
    navigate(`/join/${encodeURIComponent(code)}`);
    return;
  }

  if (form.id === "join-group-form") {
    const name = document.getElementById("jg-name")?.value.trim() || "";
    const email = document.getElementById("jg-email")?.value.trim() || "";
    const phone = document.getElementById("jg-phone")?.value.trim() || "";
    state.joinState.displayName = name;
    state.joinState.email = email;
    state.joinState.phone = phone;
    if (!name) {
      state.joinState.joinError = "Please enter your name.";
      render();
      return;
    }
    state.joinState.joining = true;
    state.joinState.joinError = "";
    render();
    try {
      const res = await joinGroupByInvite({
        inviteCode: state.joinState.code,
        displayName: name,
        email,
        phone,
      });
      if (res.status === "JOINED") {
        saveProfileDefaults({ name, email, phone });
        const snapshot = await syncPullGroup({
          groupId: res.group_id,
          accessToken: res.member_token,
        });
        saveStoredGroup({
          groupId: res.group_id,
          accessToken: res.member_token,
          adminToken: null,
          isAdmin: false,
          selfMemberId: res.member_id,
          joinedAt: Date.now(),
          lastSyncedAt: Date.now(),
          cachedSnapshot: snapshot,
        });
        state.groups = getStoredGroupsList();
        state.groupTab = "expenses";
        navigate(`/group/${res.group_id}`);
        showToast(`Joined ${res.group_name}!`);
      } else {
        state.joinState.joinError = res.reason || "Could not join this group.";
        render();
      }
    } catch (err) {
      state.joinState.joinError = err.message || "Could not join group.";
      render();
    } finally {
      state.joinState.joining = false;
    }
    return;
  }

  if (form.id === "expense-form") {
    const groupId = form.dataset.groupId;
    const stored = getStoredGroup(groupId);
    const errBox = document.getElementById("exp-form-error");
    if (!stored) return;
    const members = stored.cachedSnapshot.members || [];
    const description = document.getElementById("exp-desc").value.trim();
    const amountPaise = parseInrToPaise(document.getElementById("exp-amt").value);
    const dateVal = document.getElementById("exp-date").value;
    const dateMillis = dateVal ? new Date(`${dateVal}T12:00:00`).getTime() : Date.now();
    const category = document.getElementById("exp-cat").value;
    const payerMemberId = document.getElementById("exp-payer").value;
    const splitMode = document.getElementById("exp-split-mode").value;
    const notes = document.getElementById("exp-notes").value.trim();

    if (!description || amountPaise <= 0) {
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Enter a description and valid amount greater than ₹0.</div></div>`;
      return;
    }

    let splits = null;
    if (splitMode === "EQUAL") {
      splits = computeEqualSplits(amountPaise, members.map((m) => m.id));
    } else if (splitMode === "SELECTED") {
      const checked = Array.from(form.querySelectorAll('input[name="split_member"]:checked')).map((el) => el.value);
      if (!checked.length) {
        errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Select at least one member to split with.</div></div>`;
        return;
      }
      splits = computeEqualSplits(amountPaise, checked);
    } else if (splitMode === "EXACT") {
      const map = {};
      form.querySelectorAll("[data-split-exact]").forEach((el) => {
        map[el.dataset.splitExact] = parseInrToPaise(el.value);
      });
      splits = computeExactSplits(amountPaise, map);
      if (!splits) {
        errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Exact shares must add up to exactly ${esc(formatInr(amountPaise))}.</div></div>`;
        return;
      }
    } else if (splitMode === "PERCENT") {
      const map = {};
      form.querySelectorAll("[data-split-pct]").forEach((el) => {
        map[el.dataset.splitPct] = Number(el.value) || 0;
      });
      splits = computePercentSplits(amountPaise, map);
      if (!splits) {
        errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Percentages must add up to 100%.</div></div>`;
        return;
      }
    }

    const submitBtn = form.querySelector('button[type="submit"]');
    submitBtn.disabled = true;
    try {
      await upsertGroupExpense({
        groupId,
        accessToken: stored.accessToken,
        expense: {
          id: form.dataset.expenseId || uuidV4(),
          description,
          amountPaise,
          payerMemberId,
          createdByMemberId: stored.selfMemberId || payerMemberId,
          category,
          splitMode,
          dateMillis,
          notes,
          splits,
        },
      });
      closeModal();
      await syncSingleGroup(groupId, { silent: true });
      showToast(form.dataset.expenseId ? "Expense updated" : "Expense added");
    } catch (err) {
      submitBtn.disabled = false;
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">${esc(err.message || "Could not save expense.")}</div></div>`;
    }
    return;
  }

  if (form.id === "settlement-form") {
    const groupId = form.dataset.groupId;
    const stored = getStoredGroup(groupId);
    const errBox = document.getElementById("st-form-error");
    if (!stored) return;
    const fromMemberId = document.getElementById("st-from").value;
    const toMemberId = document.getElementById("st-to").value;
    const amountPaise = parseInrToPaise(document.getElementById("st-amt").value);
    const paymentMethod = document.getElementById("st-method").value;
    const note = document.getElementById("st-note").value.trim();

    if (fromMemberId === toMemberId) {
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Payer and recipient must be different members.</div></div>`;
      return;
    }
    if (amountPaise <= 0) {
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">Amount must be greater than ₹0.</div></div>`;
      return;
    }

    try {
      await recordGroupSettlement({
        groupId,
        accessToken: stored.accessToken,
        settlement: {
          id: uuidV4(),
          fromMemberId,
          toMemberId,
          amountPaise,
          paymentMethod,
          dateMillis: Date.now(),
          note,
        },
      });
      closeModal();
      await syncSingleGroup(groupId, { silent: true });
      showToast("Settlement recorded!");
    } catch (err) {
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">${esc(err.message || "Could not record settlement.")}</div></div>`;
    }
    return;
  }

  if (form.id === "add-member-form") {
    const groupId = form.dataset.groupId;
    const stored = getStoredGroup(groupId);
    const errBox = document.getElementById("am-form-error");
    if (!stored) return;
    const displayName = document.getElementById("am-name").value.trim();
    const email = document.getElementById("am-email").value.trim();
    const phone = document.getElementById("am-phone").value.trim();
    const color = AVATAR_PALETTE[(stored.cachedSnapshot.members.length + 1) % AVATAR_PALETTE.length];
    try {
      await addGroupMemberDirect({
        groupId,
        adminToken: stored.adminToken,
        memberId: uuidV4(),
        displayName,
        email,
        phone,
        avatarColorHex: color,
      });
      closeModal();
      await syncSingleGroup(groupId, { silent: true });
      showToast(`${displayName} added to group`);
    } catch (err) {
      errBox.innerHTML = `<div class="banner danger">${icons.alert(16)}<div class="banner-content">${esc(err.message || "Could not add member.")}</div></div>`;
    }
    return;
  }

  if (form.id === "regen-invite-form") {
    const groupId = form.dataset.groupId;
    const stored = getStoredGroup(groupId);
    if (!stored) return;
    const expiryHours = Number(document.getElementById("rg-expiry").value) || 168;
    try {
      const inv = await regenerateGroupInvite({ groupId, adminToken: stored.adminToken, expiryHours });
      closeModal();
      await syncSingleGroup(groupId, { silent: true });
      openInviteShareModal(groupId, inv.invite_code, stored.cachedSnapshot.group.name);
    } catch (err) {
      showToast(err.message || "Could not regenerate link", true);
    }
    return;
  }

  if (form.id === "group-settings-form") {
    const groupId = form.dataset.groupId;
    const stored = getStoredGroup(groupId);
    if (!stored) return;
    try {
      await updateGroupSettings({
        groupId,
        adminToken: stored.adminToken,
        name: document.getElementById("gs-name").value.trim(),
        description: document.getElementById("gs-desc").value.trim(),
        type: document.getElementById("gs-type").value,
        maxMembers: Number(document.getElementById("gs-max").value),
        tripDateLabel: document.getElementById("gs-dates").value.trim(),
      });
      closeModal();
      await syncSingleGroup(groupId, { silent: true });
      showToast("Group settings updated");
    } catch (err) {
      showToast(err.message || "Could not update settings", true);
    }
    return;
  }

  if (form.id === "supabase-cfg-form") {
    const url = document.getElementById("sb-url").value.trim();
    const key = document.getElementById("sb-key").value.trim();
    try {
      saveRuntimeSupabaseConfig(url, key);
      showToast("Supabase connected!");
      render();
    } catch (err) {
      showToast(err.message, true);
    }
  }
});

// History navigation & auto-sync when app resumes
window.addEventListener("popstate", () => onRouteEntered(parseRoute(window.location.pathname)));
window.addEventListener("online", () => syncAllGroups({ silent: true }));
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible" && state.route.name === "group") {
    syncSingleGroup(state.route.params.groupId, { silent: true });
  }
});

// Register offline-first Service Worker
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => {});
  });
}

// Boot
onRouteEntered(parseRoute(window.location.pathname));
