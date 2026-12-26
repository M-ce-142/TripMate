// Pure screen view renderers (all dynamic strings strictly escaped via esc()).
import { categoryMeta, groupTypeIcon, icons } from "./icons.js";
import { renderDonutChartHtml } from "./donut.js";
import {
  argbLongToHex,
  buildInviteUrl,
  computeGroupSummary,
  currentYearMonthKey,
  esc,
  expenseImpactForUser,
  formatDate,
  formatExpiry,
  formatInr,
  formatMonthYear,
  GROUP_TYPES,
  initials,
  parseYearMonthKey,
  yearMonthKeyFromMillis,
} from "./utils.js";
import { getEffectiveSupabaseConfig, getThemePref, isIosSafariNotInstalled } from "./storage.js";

function renderIosInstallBanner() {
  if (!isIosSafariNotInstalled()) return "";
  return `
    <div class="banner info">
      ${icons.install(19)}
      <div class="banner-content">
        <strong>Install TripMate on iPhone</strong>
        <div class="mt-4">Tap Safari’s <strong>Share</strong> button, then <strong>Add to Home Screen</strong> for a full-screen app experience.</div>
        <div class="banner-actions">
          <button type="button" class="btn sm btn-outlined" data-action="dismiss-ios-hint">Got it</button>
        </div>
      </div>
    </div>
  `;
}

function renderNotConfiguredBanner() {
  const cfg = getEffectiveSupabaseConfig();
  if (cfg.url && cfg.anonKey) return "";
  return `
    <div class="banner warning">
      ${icons.alert(19)}
      <div class="banner-content">
        <strong>Supabase Not Connected</strong>
        <div class="mt-4">Connect your Supabase Project URL and public anon/publishable key to sync groups across devices.</div>
        <div class="banner-actions">
          <button type="button" class="btn sm btn-primary" data-action="nav" data-path="/settings">Connect Supabase</button>
        </div>
      </div>
    </div>
  `;
}

export function renderHomeView(state) {
  const groups = state.groups || [];
  let totalNet = 0;
  let totalGroupsSpend = 0;

  const summaries = groups
    .filter((g) => g.cachedSnapshot?.group)
    .map((g) => {
      const s = computeGroupSummary(g.cachedSnapshot, g.selfMemberId);
      totalNet += s.myNetBalancePaise;
      totalGroupsSpend += s.totalSpendPaise;
      return { stored: g, summary: s };
    });

  const netLabel =
    totalNet > 0 ? "Overall you are owed" : totalNet < 0 ? "Overall you owe" : "All settled across groups";
  const heroSub =
    summaries.length === 0
      ? "Create a group or join with a friend’s invite link"
      : `${summaries.length} ${summaries.length === 1 ? "group" : "groups"} • ${formatInr(totalGroupsSpend)} total tracked`;

  const listHtml =
    summaries.length === 0
      ? `
        <div class="card empty-state">
          <div class="empty-icon">${icons.users(28)}</div>
          <h2 class="empty-title">No groups yet</h2>
          <p class="empty-desc">Create your first trip or flatmate group to get a shareable invite link, or join an existing group with a TM-XXXXXX code.</p>
          <div class="btn-row full mt-8" style="width:100%">
            <button type="button" class="btn btn-primary" data-action="nav" data-path="/create">${icons.plus(18)} Create Group</button>
            <button type="button" class="btn btn-outlined" data-action="nav" data-path="/join">${icons.link(18)} Join</button>
          </div>
        </div>
      `
      : `
        <div class="list-stack">
          ${summaries
            .map(({ stored, summary }) => {
              const g = summary.group;
              const bal = summary.myNetBalancePaise;
              const balClass = bal > 0 ? "positive" : bal < 0 ? "negative" : "neutral";
              const balText = bal === 0 ? "Settled" : formatInr(bal, true);
              const balSub = bal > 0 ? "you get" : bal < 0 ? "you owe" : "all clear";
              const dateMeta = g.trip_date_label ? ` • ${g.trip_date_label}` : "";
              return `
                <button type="button" class="card clickable group-card" data-action="nav" data-path="/group/${esc(g.id)}">
                  <div class="group-avatar">${groupTypeIcon(g.type)}</div>
                  <div class="group-meta">
                    <h3 class="group-name">${esc(g.name)}</h3>
                    <p class="group-sub">${summary.members.length}/${g.max_members} members${esc(dateMeta)}</p>
                    <div class="group-badges">
                      <span class="badge">${esc(g.type)}</span>
                      ${stored.isAdmin ? `<span class="badge primary">${icons.shield(12)} Admin</span>` : ""}
                      <span class="badge">${formatInr(summary.totalSpendPaise)}</span>
                    </div>
                  </div>
                  <div class="group-right">
                    <div class="group-balance ${balClass}">${esc(balText)}</div>
                    <div class="group-balance-label">${balSub}</div>
                  </div>
                </button>
              `;
            })
            .join("")}
        </div>
      `;

  return `
    <header class="top-bar no-border">
      <div class="brand-row flex-1">
        <img src="/icons/icon.svg" alt="TripMate" class="brand-mark" />
        <div class="top-bar-title-wrap">
          <h1 class="top-bar-title">TripMate</h1>
          <p class="top-bar-subtitle">Cross-device group expenses</p>
        </div>
      </div>
      <button type="button" class="icon-btn" data-action="sync-all" aria-label="Sync all groups" ${state.syncingAll ? "disabled" : ""}>
        ${state.syncingAll ? `<div class="spinner" style="width:20px;height:20px;border-width:2.5px"></div>` : icons.refresh(20)}
      </button>
      <button type="button" class="icon-btn" data-action="nav" data-path="/settings" aria-label="Settings">
        ${icons.settings(20)}
      </button>
    </header>

    <main class="screen-body">
      ${renderNotConfiguredBanner()}
      ${renderIosInstallBanner()}

      <section class="hero-card">
        <div class="hero-label">${esc(netLabel)}</div>
        <div class="hero-amount">${esc(formatInr(totalNet, totalNet !== 0))}</div>
        <div class="hero-sub">${esc(heroSub)}</div>
        <div class="hero-actions">
          <button type="button" class="btn sm btn-hero-light flex-1" data-action="nav" data-path="/create">
            ${icons.plus(17)} Create Group
          </button>
          <button type="button" class="btn sm btn-hero-ghost flex-1" data-action="nav" data-path="/join">
            ${icons.link(17)} Join Code
          </button>
        </div>
      </section>

      <div class="section-header">
        <h2 class="section-title">Your Groups (${summaries.length})</h2>
      </div>
      ${listHtml}
    </main>

    ${
      summaries.length > 0
        ? `<button type="button" class="fab" data-action="nav" data-path="/create" aria-label="Create new group">${icons.plus(22)} New Group</button>`
        : ""
    }
  `;
}

export function renderCreateGroupView(state) {
  const draft = state.createDraft;
  const maxFriends = Math.max(0, draft.maxMembers - 1);

  return `
    <header class="top-bar">
      <button type="button" class="icon-btn" data-action="nav" data-path="/" aria-label="Back">
        ${icons.arrowBack(22)}
      </button>
      <div class="top-bar-title-wrap">
        <h1 class="top-bar-title">Create New Group</h1>
        <p class="top-bar-subtitle">Auto-generates a shareable invite link</p>
      </div>
    </header>

    <main class="screen-body compact-bottom">
      ${renderNotConfiguredBanner()}

      <form id="create-group-form" class="list-stack" style="gap:14px">
        <div class="card list-stack" style="gap:14px">
          <div class="field">
            <label for="cg-name">Group name *</label>
            <input id="cg-name" class="input" type="text" required maxlength="100" placeholder="e.g. Goa Roadtrip 2026" value="${esc(draft.name)}" />
          </div>

          <div class="field">
            <label for="cg-desc">Description</label>
            <input id="cg-desc" class="input" type="text" maxlength="200" placeholder="Hotel, fuel, food & beach plans" value="${esc(draft.description)}" />
          </div>

          <div class="field">
            <label for="cg-dates">Trip dates</label>
            <input id="cg-dates" class="input" type="text" maxlength="80" placeholder="e.g. 24–28 Dec 2026" value="${esc(draft.tripDateLabel)}" />
          </div>

          <div class="field">
            <label>Category</label>
            <div class="chip-group">
              ${GROUP_TYPES.map(
                (t) => `
                  <button type="button" class="chip ${draft.type === t.value ? "selected" : ""}" data-action="cg-type" data-value="${t.value}">
                    ${esc(t.label)}
                  </button>
                `
              ).join("")}
            </div>
          </div>

          <div class="row-between">
            <div>
              <div class="fw-bold" style="font-size:14px">Maximum members</div>
              <div class="text-xs">Allowed limit: 2 to 6 members</div>
            </div>
            <div class="stepper">
              <button type="button" class="icon-btn" data-action="cg-max" data-delta="-1" aria-label="Decrease limit" ${draft.maxMembers <= 2 ? "disabled" : ""}>${icons.minus(18)}</button>
              <span class="stepper-val">${draft.maxMembers} max</span>
              <button type="button" class="icon-btn" data-action="cg-max" data-delta="1" aria-label="Increase limit" ${draft.maxMembers >= 6 ? "disabled" : ""}>${icons.plus(18)}</button>
            </div>
          </div>
        </div>

        <div class="card list-stack" style="gap:12px">
          <div class="fw-bold" style="font-size:15px">Your Details (Group Admin)</div>
          <div class="field">
            <label for="cg-admin-name">Your name *</label>
            <input id="cg-admin-name" class="input" type="text" required maxlength="80" placeholder="e.g. Maan" value="${esc(draft.adminName)}" />
          </div>
          <div class="metrics-row">
            <div class="field">
              <label for="cg-admin-email">Email (optional)</label>
              <input id="cg-admin-email" class="input" type="email" maxlength="120" placeholder="you@email.com" value="${esc(draft.adminEmail)}" />
            </div>
            <div class="field">
              <label for="cg-admin-phone">Phone (optional)</label>
              <input id="cg-admin-phone" class="input" type="tel" maxlength="20" placeholder="+91…" value="${esc(draft.adminPhone)}" />
            </div>
          </div>
        </div>

        <div class="banner info">
          ${icons.link(19)}
          <div class="banner-content">
            <strong>Invite Friends Using Link</strong>
            <div class="mt-4">A unique cross-device invitation link will be generated automatically right after you create this group. You don’t need to enter every friend’s name now.</div>
          </div>
        </div>

        <div class="card list-stack" style="gap:10px">
          <div class="row-between">
            <div>
              <div class="fw-bold" style="font-size:14.5px">Add initial friends (optional)</div>
              <div class="text-xs">${draft.initialFriends.length} of ${maxFriends} extra slots used</div>
            </div>
            <button type="button" class="btn sm btn-tonal" data-action="cg-add-friend" ${draft.initialFriends.length >= maxFriends ? "disabled" : ""}>
              ${icons.userPlus(16)} Add
            </button>
          </div>
          ${draft.initialFriends
            .map(
              (f, idx) => `
                <div class="friend-draft">
                  <div class="avatar-circle sm" style="background:${argbLongToHex(f.avatarColorHex)}">${esc(initials(f.displayName || "F"))}</div>
                  <input class="input flex-1" style="min-height:40px" type="text" placeholder="Friend name" value="${esc(f.displayName)}" data-action="cg-friend-name" data-idx="${idx}" maxlength="80" />
                  <button type="button" class="icon-btn danger" data-action="cg-remove-friend" data-idx="${idx}" aria-label="Remove friend">${icons.x(18)}</button>
                </div>
              `
            )
            .join("")}
        </div>

        ${state.createError ? `<div class="banner danger">${icons.alert(18)}<div class="banner-content">${esc(state.createError)}</div></div>` : ""}

        <button type="submit" class="btn btn-primary full" ${state.creatingGroup ? "disabled" : ""}>
          ${state.creatingGroup ? `<div class="spinner inline"></div> Creating Group…` : `${icons.plus(19)} Create Group &amp; Generate Invite`}
        </button>
      </form>
    </main>
  `;
}

export function renderJoinView(state) {
  const j = state.joinState;
  const code = j.code || "";
  const androidDeepLink = code ? `tripmate://join/${encodeURIComponent(code)}` : "";

  let contentHtml = "";

  if (!code && !j.loading) {
    contentHtml = `
      <div class="card list-stack" style="gap:14px">
        <div class="empty-icon" style="margin:0 auto">${icons.link(26)}</div>
        <div style="text-align:center">
          <h2 class="empty-title">Join a TripMate Group</h2>
          <p class="empty-desc" style="margin:6px auto 0">Paste a full TripMate invitation link or enter the TM-XXXXXX code shared by your friend.</p>
        </div>
        <form id="lookup-invite-form" class="list-stack" style="gap:12px">
          <div class="field">
            <label for="join-code-input">Invite link or code</label>
            <input id="join-code-input" class="input" type="text" required placeholder="e.g. TM-AB12CD" autocapitalize="characters" autocomplete="off" />
          </div>
          <button type="submit" class="btn btn-primary full">Find Group Invitation</button>
        </form>
      </div>
    `;
  } else if (j.loading) {
    contentHtml = `
      <div class="card empty-state">
        <div class="spinner"></div>
        <h2 class="empty-title">Checking Invitation…</h2>
        <p class="empty-desc">Verifying code <strong>${esc(code)}</strong> with Supabase.</p>
      </div>
    `;
  } else if (j.error) {
    contentHtml = `
      <div class="banner danger">${icons.alert(18)}<div class="banner-content">Supabase could not verify this invitation right now.</div></div>
      <div class="card empty-state">
        <div class="empty-icon danger">${icons.alert(26)}</div>
        <h2 class="empty-title">Supabase Unavailable</h2>
        <p class="empty-desc">${esc(j.error)}</p>
        <div class="btn-row mt-8" style="width:100%">
          <button type="button" class="btn btn-primary" data-action="retry-invite">Retry</button>
          <button type="button" class="btn btn-outlined" data-action="nav" data-path="/">Back Home</button>
        </div>
      </div>
    `;
  } else if (j.preview) {
    const p = j.preview;
    if (p.status === "VALID") {
      contentHtml = `
        <div class="card list-stack" style="gap:14px">
          <div class="row-between">
            <span class="badge primary">${esc(p.group_type || "TRIP")}</span>
            <span class="badge">${p.member_count}/${p.max_members} members • ${p.available_slots} left</span>
          </div>
          <div>
            <h2 style="margin:0;font-size:23px;font-weight:800;letter-spacing:-0.02em">${esc(p.group_name)}</h2>
            ${p.group_description ? `<p class="text-muted mt-4" style="margin:4px 0 0">${esc(p.group_description)}</p>` : ""}
          </div>
          <div class="divider"></div>
          <div class="status-row"><span>Group Admin</span><span>${esc(p.admin_name || "Group Admin")}</span></div>
          ${p.trip_date_label ? `<div class="status-row"><span>Trip Dates</span><span>${esc(p.trip_date_label)}</span></div>` : ""}
          <div class="status-row"><span>Invite Code</span><span style="font-family:monospace">${esc(p.invite_code)}</span></div>
          <div class="status-row"><span>Validity</span><span>${esc(formatExpiry(p.expires_at_millis))}</span></div>
        </div>

        <form id="join-group-form" class="card list-stack" style="gap:13px">
          <div class="fw-bold" style="font-size:16px">Enter your details to join</div>
          <div class="field">
            <label for="jg-name">Your display name *</label>
            <input id="jg-name" class="input" type="text" required maxlength="80" placeholder="e.g. Priya" value="${esc(j.displayName)}" />
          </div>
          <div class="field">
            <label for="jg-email">Email (optional)</label>
            <input id="jg-email" class="input" type="email" maxlength="120" placeholder="priya@email.com" value="${esc(j.email)}" />
          </div>
          <div class="field">
            <label for="jg-phone">Phone (optional)</label>
            <input id="jg-phone" class="input" type="tel" maxlength="20" placeholder="+91…" value="${esc(j.phone)}" />
          </div>
          ${j.joinError ? `<div class="banner danger">${icons.alert(18)}<div class="banner-content">${esc(j.joinError)}</div></div>` : ""}
          <button type="submit" class="btn btn-primary full" ${j.joining ? "disabled" : ""}>
            ${j.joining ? `<div class="spinner inline"></div> Joining…` : `Join ${esc(p.group_name)}`}
          </button>
          <a class="btn btn-outlined full" href="${esc(androidDeepLink)}">${icons.external(17)} Open in TripMate Android App</a>
        </form>
      `;
    } else if (p.status === "DEACTIVATED") {
      contentHtml = renderJoinStatusCard("warning", "Invitation Deactivated", `The invitation link for "${p.group_name || "this group"}" has been deactivated by the group administrator.`, "Ask the admin to share a newly regenerated link.");
    } else if (p.status === "EXPIRED") {
      contentHtml = renderJoinStatusCard("warning", "Invitation Expired", `The invitation link for "${p.group_name || "this group"}" expired on ${formatDate(p.expires_at_millis)}.`, "Ask the admin to regenerate a fresh invitation link.");
    } else if (p.status === "GROUP_FULL") {
      contentHtml = renderJoinStatusCard("danger", "Group Is Full", `"${p.group_name || "This group"}" already has ${p.member_count} of ${p.max_members} members (strict 2–6 member limit).`, "Ask the admin to free a slot if needed.");
    } else {
      contentHtml = renderJoinStatusCard("danger", "Invalid Invitation Link", `Code "${code}" was not found or does not match an active group.`, "Check the link spelling and try again.");
    }
  }

  return `
    <header class="top-bar">
      <button type="button" class="icon-btn" data-action="nav" data-path="/" aria-label="Back">
        ${icons.arrowBack(22)}
      </button>
      <div class="top-bar-title-wrap">
        <h1 class="top-bar-title">Group Invitation</h1>
        ${code ? `<p class="top-bar-subtitle">Code: ${esc(code)}</p>` : ""}
      </div>
      ${code ? `<button type="button" class="icon-btn" data-action="clear-join-code" aria-label="Enter another code">${icons.x(20)}</button>` : ""}
    </header>
    <main class="screen-body compact-bottom">
      ${renderNotConfiguredBanner()}
      ${contentHtml}
    </main>
  `;
}

function renderJoinStatusCard(tone, title, msg, sub) {
  return `
    <div class="card empty-state">
      <div class="empty-icon ${tone}">${icons.alert(28)}</div>
      <h2 class="empty-title">${esc(title)}</h2>
      <p class="empty-desc">${esc(msg)}</p>
      <p class="text-xs">${esc(sub)}</p>
      <div class="btn-row mt-8" style="width:100%">
        <button type="button" class="btn btn-outlined" data-action="clear-join-code">Try Another Code</button>
        <button type="button" class="btn btn-primary" data-action="nav" data-path="/">Back to Home</button>
      </div>
    </div>
  `;
}

export function renderGroupDetailView(state, stored) {
  const summary = computeGroupSummary(stored.cachedSnapshot, stored.selfMemberId);
  const g = summary.group;
  const membersById = Object.fromEntries(summary.members.map((m) => [m.id, m]));
  const tab = state.groupTab || "expenses";
  const bal = summary.myNetBalancePaise;
  const balClass = bal > 0 ? "positive" : bal < 0 ? "negative" : "neutral";
  const balLabel = bal > 0 ? "You are owed" : bal < 0 ? "You owe" : "Settled up";

  let tabContent = "";
  if (tab === "expenses") {
    if (summary.expenses.length === 0) {
      tabContent = `
        <div class="card empty-state">
          <div class="empty-icon">${icons.receipt(26)}</div>
          <h3 class="empty-title">No expenses yet</h3>
          <p class="empty-desc">Add your first shared expense and TripMate will split it cleanly across group members.</p>
          <button type="button" class="btn btn-primary mt-8" data-action="open-expense-modal">${icons.plus(18)} Add Expense</button>
        </div>
      `;
    } else {
      tabContent = `
        <div class="list-stack">
          ${summary.expenses
            .map((exp) => {
              const cat = categoryMeta(exp.category);
              const payer = membersById[exp.payer_member_id]?.display_name || "Member";
              const impact = expenseImpactForUser(exp, summary.selfMemberId);
              const impactClass = impact > 0 ? "positive" : impact < 0 ? "negative" : "neutral";
              const impactText =
                impact > 0 ? `you lent ${formatInr(impact)}` : impact < 0 ? `you owe ${formatInr(Math.abs(impact))}` : "not involved";
              return `
                <button type="button" class="card clickable item-row" data-action="open-expense-modal" data-expense-id="${esc(exp.id)}">
                  <div class="item-icon" style="background:${cat.color}">${cat.icon}</div>
                  <div class="item-main">
                    <h3 class="item-title">${esc(exp.description)}</h3>
                    <p class="item-sub">${esc(payer)} paid • ${esc(formatDate(exp.date_millis))} • ${esc(exp.split_mode)}</p>
                  </div>
                  <div class="item-end">
                    <div class="item-amount">${esc(formatInr(exp.amount_paise))}</div>
                    <div class="item-impact ${impactClass}">${esc(impactText)}</div>
                  </div>
                </button>
              `;
            })
            .join("")}
        </div>
      `;
    }
  } else if (tab === "balances") {
    const debtsHtml =
      summary.simplifiedDebts.length === 0
        ? `
          <div class="card empty-state" style="padding:24px 16px">
            <div class="empty-icon">${icons.check(24)}</div>
            <h3 class="empty-title">All settled up!</h3>
            <p class="empty-desc">Nobody owes anything in this group right now.</p>
          </div>
        `
        : summary.simplifiedDebts
            .map((d) => {
              const from = membersById[d.fromMemberId]?.display_name || "Member";
              const to = membersById[d.toMemberId]?.display_name || "Member";
              return `
                <div class="card item-row">
                  <div class="item-main">
                    <h3 class="item-title">${esc(from)} <span style="color:var(--text-muted)">→</span> ${esc(to)}</h3>
                    <p class="item-sub">Suggested minimum transfer</p>
                  </div>
                  <div class="item-end" style="display:flex;align-items:center;gap:8px">
                    <span class="item-amount negative">${esc(formatInr(d.amountPaise))}</span>
                    <button type="button" class="btn sm btn-tonal" data-action="open-settle-modal" data-from="${esc(d.fromMemberId)}" data-to="${esc(d.toMemberId)}" data-amount="${d.amountPaise}">Settle</button>
                  </div>
                </div>
              `;
            })
            .join("");

    const ledgersHtml = summary.memberLedgers
      .map((l) => {
        const cls = l.netBalancePaise > 0 ? "positive" : l.netBalancePaise < 0 ? "negative" : "neutral";
        const netTxt = l.netBalancePaise === 0 ? "Settled" : formatInr(l.netBalancePaise, true);
        return `
          <div class="card item-row">
            <div class="avatar-circle sm" style="background:${l.colorHex}">${esc(initials(l.displayName))}</div>
            <div class="item-main">
              <h3 class="item-title">${esc(l.displayName)} ${l.isCurrentUser ? `<span class="badge primary">You</span>` : ""}</h3>
              <p class="item-sub">Paid ${esc(formatInr(l.totalPaidPaise))} • Share ${esc(formatInr(l.totalSharePaise))}</p>
            </div>
            <div class="item-amount ${cls}">${esc(netTxt)}</div>
          </div>
        `;
      })
      .join("");

    const settlementsHtml = summary.settlements
      .map((st) => {
        const from = membersById[st.from_member_id]?.display_name || "Member";
        const to = membersById[st.to_member_id]?.display_name || "Member";
        return `
          <div class="card item-row">
            <div class="item-icon" style="background:var(--emerald-700)">${icons.check(18)}</div>
            <div class="item-main">
              <h3 class="item-title">${esc(from)} paid ${esc(to)}</h3>
              <p class="item-sub">${esc(st.payment_method)} • ${esc(formatDate(st.date_millis))}${st.note ? ` • ${esc(st.note)}` : ""}</p>
            </div>
            <div class="item-amount positive">${esc(formatInr(st.amount_paise))}</div>
          </div>
        `;
      })
      .join("");

    tabContent = `
      <div class="list-stack">
        <div class="section-header">
          <h2 class="section-title">Suggested Settlements</h2>
          <button type="button" class="btn sm btn-outlined" data-action="open-settle-modal">${icons.wallet(15)} Record</button>
        </div>
        ${debtsHtml}

        <div class="section-header mt-8"><h2 class="section-title">Member Balances</h2></div>
        ${ledgersHtml}

        ${
          summary.settlements.length > 0
            ? `<div class="section-header mt-8"><h2 class="section-title">Settlement History</h2></div>${settlementsHtml}`
            : ""
        }
      </div>
    `;
  } else {
    // Members & Invite tab
    const activeInvite = summary.invitations.find((inv) => inv.is_active);
    const inviteUrl = activeInvite ? buildInviteUrl(activeInvite.invite_code) : "";
    const isExpired = activeInvite ? Date.now() > Number(activeInvite.expires_at_millis) : false;

    const inviteSection = stored.isAdmin
      ? `
        <div class="card list-stack" style="gap:12px">
          <div class="row-between">
            <div class="fw-bold" style="font-size:15.5px">Invitation Link</div>
            ${
              activeInvite
                ? isExpired
                  ? `<span class="badge warning">Expired</span>`
                  : `<span class="badge primary">Active</span>`
                : `<span class="badge danger">Inactive</span>`
            }
          </div>

          ${
            activeInvite
              ? `
                <div class="invite-code-box">
                  <div class="invite-code-value">${esc(activeInvite.invite_code)}</div>
                  <div class="invite-url-text">${esc(inviteUrl)}</div>
                  <div class="text-xs mt-4">${esc(formatExpiry(activeInvite.expires_at_millis))}</div>
                </div>
                <div class="btn-row">
                  <button type="button" class="btn sm btn-primary" data-action="copy-invite" data-url="${esc(inviteUrl)}">${icons.copy(16)} Copy Link</button>
                  <button type="button" class="btn sm btn-tonal" data-action="share-invite" data-code="${esc(activeInvite.invite_code)}" data-url="${esc(inviteUrl)}" data-name="${esc(g.name)}">${icons.share(16)} Share</button>
                </div>
              `
              : `<p class="text-muted" style="margin:0">No active invitation link. Generate a new link so friends can join.</p>`
          }

          <div class="btn-row">
            <button type="button" class="btn sm btn-outlined" data-action="open-regenerate-modal">${icons.refresh(16)} Regenerate</button>
            ${
              activeInvite
                ? `<button type="button" class="btn sm btn-danger-outline" data-action="deactivate-invite" data-invite-id="${esc(activeInvite.id)}">${icons.ban(15)} Deactivate</button>`
                : ""
            }
          </div>
        </div>
      `
      : `
        <div class="banner info">
          ${icons.shield(18)}
          <div class="banner-content">Only the group admin can regenerate, deactivate, or manage invitation links and member removal.</div>
        </div>
      `;

    const membersHtml = summary.members
      .map((m) => {
        const isSelf = m.id === summary.selfMemberId;
        const canRemove = stored.isAdmin && m.role !== "OWNER";
        return `
          <div class="card item-row">
            <div class="avatar-circle" style="background:${argbLongToHex(m.avatar_color_hex)}">${esc(initials(m.display_name))}</div>
            <div class="item-main">
              <h3 class="item-title">
                ${esc(m.display_name)}
                ${isSelf ? `<span class="badge primary">You</span>` : ""}
                ${m.role === "OWNER" ? `<span class="badge">Admin</span>` : ""}
              </h3>
              <p class="item-sub">${esc(m.email || m.phone_number || "Joined member")}</p>
            </div>
            ${
              canRemove
                ? `<button type="button" class="icon-btn danger" data-action="remove-member" data-member-id="${esc(m.id)}" data-member-name="${esc(m.display_name)}" aria-label="Remove ${esc(m.display_name)}">${icons.trash(18)}</button>`
                : ""
            }
          </div>
        `;
      })
      .join("");

    tabContent = `
      <div class="list-stack">
        ${inviteSection}
        <div class="section-header mt-8">
          <h2 class="section-title">Members (${summary.members.length}/${g.max_members})</h2>
          ${
            stored.isAdmin && summary.members.length < g.max_members
              ? `<button type="button" class="btn sm btn-tonal" data-action="open-add-member-modal">${icons.userPlus(15)} Add Directly</button>`
              : ""
          }
        </div>
        ${membersHtml}
      </div>
    `;
  }

  return `
    <header class="top-bar">
      <button type="button" class="icon-btn" data-action="nav" data-path="/" aria-label="Back">
        ${icons.arrowBack(22)}
      </button>
      <div class="top-bar-title-wrap">
        <h1 class="top-bar-title">${esc(g.name)}</h1>
        <p class="top-bar-subtitle">${summary.members.length}/${g.max_members} members${g.trip_date_label ? ` • ${esc(g.trip_date_label)}` : ""}</p>
      </div>
      <button type="button" class="icon-btn tinted" data-action="nav" data-path="/group/${esc(g.id)}/summary" aria-label="Spending Summary">
        ${icons.donut(20)}
      </button>
      <button type="button" class="icon-btn" data-action="sync-group" data-group-id="${esc(g.id)}" aria-label="Refresh group" ${state.syncingGroup ? "disabled" : ""}>
        ${state.syncingGroup ? `<div class="spinner" style="width:18px;height:18px;border-width:2.5px"></div>` : icons.refresh(19)}
      </button>
      <button type="button" class="icon-btn" data-action="open-group-settings" aria-label="Group settings">
        ${icons.settings(19)}
      </button>
    </header>

    <main class="screen-body">
      <div class="metrics-row">
        <button type="button" class="metric-card clickable" data-action="nav" data-path="/group/${esc(g.id)}/summary">
          <div class="metric-label"><span>Total Group Spend</span>${icons.donut(16)}</div>
          <div class="metric-value">${esc(formatInr(summary.totalSpendPaise))}</div>
          <div class="metric-hint">View spending summary ${icons.arrowRight(13)}</div>
        </button>
        <div class="metric-card">
          <div class="metric-label"><span>${esc(balLabel)}</span></div>
          <div class="metric-value ${balClass}">${esc(formatInr(bal, bal !== 0))}</div>
          <div class="metric-hint" style="color:var(--text-muted)">${summary.expenses.length} ${summary.expenses.length === 1 ? "expense" : "expenses"}</div>
        </div>
      </div>

      <div class="tabs" role="tablist">
        <button type="button" role="tab" class="tab-btn ${tab === "expenses" ? "active" : ""}" data-action="group-tab" data-tab="expenses">Expenses</button>
        <button type="button" role="tab" class="tab-btn ${tab === "balances" ? "active" : ""}" data-action="group-tab" data-tab="balances">Balances</button>
        <button type="button" role="tab" class="tab-btn ${tab === "members" ? "active" : ""}" data-action="group-tab" data-tab="members">Members</button>
      </div>

      ${tabContent}
    </main>

    ${
      tab === "expenses"
        ? `<button type="button" class="fab" data-action="open-expense-modal" aria-label="Add expense">${icons.plus(22)} Add Expense</button>`
        : tab === "balances"
          ? `<button type="button" class="fab" data-action="open-settle-modal" aria-label="Record settlement">${icons.wallet(20)} Settle Up</button>`
          : ""
    }
  `;
}

export function renderSpendingSummaryView(state, stored) {
  const summary = computeGroupSummary(stored.cachedSnapshot, stored.selfMemberId);
  const currentKey = currentYearMonthKey();
  const monthSet = new Set([currentKey]);
  for (const exp of summary.expenses) {
    monthSet.add(yearMonthKeyFromMillis(exp.date_millis));
  }
  const availableMonths = Array.from(monthSet).sort().reverse();
  const isAllTime = state.summaryAllTime !== false;
  const selectedMonthKey = state.summaryMonthKey || availableMonths[0] || currentKey;

  const filteredExpenses = isAllTime
    ? summary.expenses
    : summary.expenses.filter((exp) => yearMonthKeyFromMillis(exp.date_millis) === selectedMonthKey);

  const totalPaise = filteredExpenses.reduce((acc, e) => acc + (Number(e.amount_paise) || 0), 0);

  const memberRows = summary.members
    .map((m) => {
      let sharePaise = 0;
      for (const exp of filteredExpenses) {
        for (const s of exp.splits || []) {
          if (s.member_id === m.id) sharePaise += Number(s.share_paise) || 0;
        }
      }
      const percent = totalPaise > 0 ? Math.round((sharePaise / totalPaise) * 100) : 0;
      return {
        member: m,
        sharePaise,
        percent,
        colorHex: argbLongToHex(m.avatar_color_hex),
        isCurrentUser: m.id === summary.selfMemberId,
      };
    })
    .sort((a, b) => b.sharePaise - a.sharePaise || a.member.display_name.localeCompare(b.member.display_name));

  const { year, monthZeroBased } = parseYearMonthKey(selectedMonthKey);
  const monthLabel = formatMonthYear(year, monthZeroBased);
  const subtitle = isAllTime ? "All time spending" : monthLabel;
  const animateKey = `${summary.group.id}-${isAllTime ? "all" : selectedMonthKey}`;

  const rowsHtml =
    memberRows.length === 0
      ? `<div class="card empty-state"><p class="empty-desc">No members found in this group.</p></div>`
      : memberRows
          .map((row) => {
            const highlighted = state.summarySelectedMemberId === row.member.id;
            return `
              <button type="button" class="member-share-row ${highlighted ? "highlighted" : ""}" data-action="select-member" data-member-id="${esc(row.member.id)}">
                <span class="member-pill-bar" style="background:${esc(row.colorHex)}"></span>
                <div class="member-share-main">
                  <div class="member-share-name">
                    <span>${esc(row.member.display_name)}</span>
                    ${row.isCurrentUser ? `<span class="badge primary">You</span>` : ""}
                  </div>
                  <div class="member-share-pct">${row.percent}% of total group spending</div>
                </div>
                <div class="member-share-amt">${esc(formatInr(row.sharePaise))}</div>
              </button>
            `;
          })
          .join("");

  return `
    <header class="top-bar no-border">
      <button type="button" class="icon-btn" data-action="nav" data-path="/group/${esc(summary.group.id)}" aria-label="Back">
        ${icons.arrowBack(22)}
      </button>
      <div class="top-bar-title-wrap centered">
        <h1 class="top-bar-title">${esc(summary.group.name)}</h1>
        <p class="top-bar-subtitle">${esc(subtitle)}</p>
      </div>
      <button type="button" class="icon-btn" data-action="open-summary-info" aria-label="About Spending Summary">
        ${icons.info(22)}
      </button>
    </header>

    <main class="screen-body summary-screen">
      ${
        totalPaise === 0
          ? `
            ${renderDonutChartHtml({ rows: memberRows, totalPaise: 0, selectedMemberId: null, animateKey })}
            <div class="banner info">
              ${icons.receipt(18)}
              <div class="banner-content">No expenses recorded for <strong>${esc(subtitle.toLowerCase())}</strong>. Tap another month or All time below.</div>
            </div>
          `
          : renderDonutChartHtml({
              rows: memberRows,
              totalPaise,
              selectedMemberId: state.summarySelectedMemberId,
              animateKey,
            })
      }

      <div class="total-summary-row">
        <span class="total-summary-label">Total spent</span>
        <span class="total-summary-val">${esc(formatInr(totalPaise))}</span>
      </div>

      <div class="section-header">
        <h2 class="section-title">Member Breakdown (${memberRows.length})</h2>
        ${
          state.summarySelectedMemberId
            ? `<button type="button" class="text-xs fw-bold" style="color:var(--primary)" data-action="clear-member-selection">Clear highlight</button>`
            : ""
        }
      </div>

      <div class="list-stack">
        ${rowsHtml}
      </div>
    </main>

    <div class="floating-filter-wrap">
      <div class="floating-filter-bar" role="group" aria-label="Spending period filter">
        <button type="button" class="filter-pill-btn ${isAllTime ? "active" : ""}" data-action="summary-all-time">
          All time
        </button>
        <div class="month-nav-pill ${!isAllTime ? "active" : ""}">
          <button type="button" class="month-arrow-btn" data-action="summary-month-shift" data-delta="-1" aria-label="Previous month">
            ${icons.chevronLeft(18)}
          </button>
          <button type="button" class="month-label-btn" data-action="summary-month-dropdown" aria-expanded="${Boolean(state.summaryDropdownOpen)}">
            <span>${esc(monthLabel)}</span>
            ${icons.chevronDown(15)}
          </button>
          <button type="button" class="month-arrow-btn" data-action="summary-month-shift" data-delta="1" aria-label="Next month">
            ${icons.chevronRight(18)}
          </button>

          ${
            state.summaryDropdownOpen
              ? `
                <div class="month-dropdown" role="menu">
                  ${availableMonths
                    .map((k) => {
                      const pm = parseYearMonthKey(k);
                      const lbl = formatMonthYear(pm.year, pm.monthZeroBased);
                      const sel = !isAllTime && selectedMonthKey === k;
                      return `
                        <button type="button" class="month-option ${sel ? "selected" : ""}" data-action="summary-pick-month" data-key="${esc(k)}">
                          <span>${esc(lbl)}</span>
                          ${sel ? icons.check(16) : ""}
                        </button>
                      `;
                    })
                    .join("")}
                </div>
              `
              : ""
          }
        </div>
      </div>
    </div>
  `;
}

export function renderSettingsView() {
  const cfg = getEffectiveSupabaseConfig();
  const theme = getThemePref();

  return `
    <header class="top-bar">
      <button type="button" class="icon-btn" data-action="nav" data-path="/" aria-label="Back">
        ${icons.arrowBack(22)}
      </button>
      <div class="top-bar-title-wrap">
        <h1 class="top-bar-title">Settings</h1>
        <p class="top-bar-subtitle">Backend connection &amp; appearance</p>
      </div>
    </header>

    <main class="screen-body compact-bottom">
      <div class="card list-stack" style="gap:12px">
        <div class="row-between">
          <div class="fw-bold" style="font-size:15.5px">Appearance</div>
        </div>
        <div class="chip-group">
          <button type="button" class="chip ${theme === "system" ? "selected" : ""}" data-action="set-theme" data-theme="system">System</button>
          <button type="button" class="chip ${theme === "light" ? "selected" : ""}" data-action="set-theme" data-theme="light">${icons.sun(15)} Light</button>
          <button type="button" class="chip ${theme === "dark" ? "selected" : ""}" data-action="set-theme" data-theme="dark">${icons.moon(15)} Dark</button>
        </div>
      </div>

      <div class="card list-stack" style="gap:12px">
        <div class="row-between">
          <div class="fw-bold" style="font-size:15.5px">Supabase Connection</div>
          <span class="badge ${cfg.source !== "none" ? "primary" : "warning"}">
            ${cfg.source === "env" ? "Env Configured" : cfg.source === "local" ? "Device Saved" : "Not Connected"}
          </span>
        </div>

        ${
          cfg.source === "env"
            ? `<p class="text-muted" style="margin:0">Connected via deployment environment variables (<code>SUPABASE_URL</code> &amp; <code>SUPABASE_ANON_KEY</code>). Project: <strong>${esc(cfg.url)}</strong></p>`
            : `
              <p class="text-muted" style="margin:0">Paste your Supabase Project URL and public anon/publishable key. Never paste a <code>service_role</code> or <code>sb_secret_</code> key.</p>
              <form id="supabase-cfg-form" class="list-stack" style="gap:12px">
                <div class="field">
                  <label for="sb-url">Supabase Project URL</label>
                  <input id="sb-url" class="input" type="url" required placeholder="https://xxxx.supabase.co" value="${esc(cfg.url)}" />
                </div>
                <div class="field">
                  <label for="sb-key">Public Anon / Publishable Key</label>
                  <input id="sb-key" class="input" type="password" required placeholder="sb_publishable_... or eyJ..." value="${esc(cfg.anonKey)}" />
                </div>
                <div class="btn-row">
                  <button type="submit" class="btn btn-primary">Save &amp; Connect</button>
                  ${cfg.source === "local" ? `<button type="button" class="btn btn-outlined" data-action="clear-sb-cfg">Clear</button>` : ""}
                </div>
              </form>
            `
        }
      </div>

      <div class="card list-stack" style="gap:8px">
        <div class="fw-bold" style="font-size:15.5px">Add TripMate to iPhone Home Screen</div>
        <p class="text-muted" style="margin:0">1. Open this site in <strong>Safari</strong> on your iPhone.</p>
        <p class="text-muted" style="margin:0">2. Tap the <strong>Share</strong> icon (square with arrow).</p>
        <p class="text-muted" style="margin:0">3. Scroll down and tap <strong>Add to Home Screen</strong> → <strong>Add</strong>.</p>
        <p class="text-xs" style="margin:4px 0 0">TripMate will launch full-screen like a native app and keep your joined groups synced via localStorage.</p>
      </div>
    </main>
  `;
}
