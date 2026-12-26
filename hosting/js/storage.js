// Persistent localStorage store so users stay joined across reloads without mandatory login.
const GROUPS_KEY = "tripmate_groups_v1";
const RUNTIME_CFG_KEY = "tripmate_supabase_cfg_v1";
const THEME_KEY = "tripmate_theme";
const IOS_HINT_DISMISSED_KEY = "tripmate_ios_hint_dismissed";
const DEFAULT_USER_KEY = "tripmate_profile_v1";

function safeReadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch (_) {
    return fallback;
  }
}

function safeWriteJson(key, val) {
  try {
    localStorage.setItem(key, JSON.stringify(val));
    return true;
  } catch (_) {
    return false;
  }
}

export function getStoredGroupsMap() {
  const data = safeReadJson(GROUPS_KEY, {});
  return data && typeof data === "object" ? data : {};
}

export function getStoredGroupsList() {
  return Object.values(getStoredGroupsMap()).sort(
    (a, b) => (b.cachedSnapshot?.group?.updated_at_millis || b.joinedAt || 0) -
              (a.cachedSnapshot?.group?.updated_at_millis || a.joinedAt || 0)
  );
}

export function getStoredGroup(groupId) {
  return getStoredGroupsMap()[groupId] || null;
}

export function saveStoredGroup(entry) {
  const map = getStoredGroupsMap();
  map[entry.groupId] = {
    ...(map[entry.groupId] || {}),
    ...entry,
  };
  safeWriteJson(GROUPS_KEY, map);
  return map[entry.groupId];
}

export function removeStoredGroup(groupId) {
  const map = getStoredGroupsMap();
  delete map[groupId];
  safeWriteJson(GROUPS_KEY, map);
}

export function getProfileDefaults() {
  return safeReadJson(DEFAULT_USER_KEY, { name: "", email: "", phone: "" });
}

export function saveProfileDefaults(profile) {
  safeWriteJson(DEFAULT_USER_KEY, {
    name: String(profile.name || "").trim(),
    email: String(profile.email || "").trim(),
    phone: String(profile.phone || "").trim(),
  });
}

export function getEffectiveSupabaseConfig() {
  const buildCfg = window.__TRIPMATE_CONFIG__ || {};
  const urlFromEnv = String(buildCfg.supabaseUrl || "").trim().replace(/\/+$/, "");
  const keyFromEnv = String(buildCfg.supabaseAnonKey || "").trim();
  const webBase = String(buildCfg.inviteWebBaseUrl || "").trim().replace(/\/+$/, "");

  if (urlFromEnv.startsWith("https://") && keyFromEnv) {
    return {
      url: urlFromEnv,
      anonKey: keyFromEnv,
      inviteWebBaseUrl: webBase || window.location.origin,
      source: "env",
    };
  }

  const runtime = safeReadJson(RUNTIME_CFG_KEY, null);
  if (runtime && String(runtime.url || "").startsWith("https://") && String(runtime.anonKey || "").trim()) {
    return {
      url: String(runtime.url).trim().replace(/\/+$/, ""),
      anonKey: String(runtime.anonKey).trim(),
      inviteWebBaseUrl: webBase || window.location.origin,
      source: "local",
    };
  }

  return {
    url: "",
    anonKey: "",
    inviteWebBaseUrl: webBase || window.location.origin,
    source: "none",
  };
}

export function saveRuntimeSupabaseConfig(url, anonKey) {
  const cleanUrl = String(url || "").trim().replace(/\/+$/, "");
  const cleanKey = String(anonKey || "").trim();
  if (!cleanUrl.startsWith("https://")) {
    throw new Error("Supabase URL must start with https://");
  }
  if (!cleanKey) {
    throw new Error("Public anon/publishable key is required.");
  }
  if (cleanKey.startsWith("sb_secret_") || cleanKey.toLowerCase().includes("service_role")) {
    throw new Error("Never enter a secret/service_role key. Use your public anon/publishable key.");
  }
  safeWriteJson(RUNTIME_CFG_KEY, { url: cleanUrl, anonKey: cleanKey });
}

export function clearRuntimeSupabaseConfig() {
  try { localStorage.removeItem(RUNTIME_CFG_KEY); } catch (_) {}
}

export function getThemePref() {
  try {
    return localStorage.getItem(THEME_KEY) || "system";
  } catch (_) {
    return "system";
  }
}

export function applyTheme(pref) {
  const valid = ["system", "light", "dark"].includes(pref) ? pref : "system";
  try { localStorage.setItem(THEME_KEY, valid); } catch (_) {}
  const resolved =
    valid === "system"
      ? window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
        ? "dark"
        : "light"
      : valid;
  document.documentElement.setAttribute("data-theme", resolved);
  return resolved;
}

export function isIosSafariNotInstalled() {
  try {
    if (localStorage.getItem(IOS_HINT_DISMISSED_KEY) === "1") return false;
  } catch (_) {}
  const ua = navigator.userAgent || "";
  const isIos = /iPad|iPhone|iPod/.test(ua) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  const isStandalone = window.matchMedia?.("(display-mode: standalone)").matches || window.navigator.standalone === true;
  return isIos && !isStandalone;
}

export function dismissIosHint() {
  try { localStorage.setItem(IOS_HINT_DISMISSED_KEY, "1"); } catch (_) {}
}
