import fs from "node:fs";
import path from "node:path";

const env = process.env;

function firstNonEmpty(...keys) {
  for (const key of keys) {
    const val = (env[key] ?? "").trim();
    if (val) return val;
  }
  return "";
}

const supabaseUrl = firstNonEmpty(
  "SUPABASE_URL",
  "NEXT_PUBLIC_SUPABASE_URL",
  "VITE_SUPABASE_URL",
  "PUBLIC_SUPABASE_URL"
).replace(/\/+$/, "");

const supabaseAnonKey = firstNonEmpty(
  "SUPABASE_ANON_KEY",
  "NEXT_PUBLIC_SUPABASE_ANON_KEY",
  "VITE_SUPABASE_ANON_KEY",
  "PUBLIC_SUPABASE_ANON_KEY"
);

const inviteWebBaseUrl = firstNonEmpty(
  "INVITE_WEB_BASE_URL",
  "NEXT_PUBLIC_INVITE_WEB_BASE_URL",
  "VITE_INVITE_WEB_BASE_URL"
).replace(/\/+$/, "");

// Refuse secret/service keys at build time so they can never be exposed to browsers.
if (
  supabaseAnonKey.startsWith("sb_secret_") ||
  supabaseAnonKey.toLowerCase().includes("service_role")
) {
  console.error(
    "ERROR: Refusing to bundle a Supabase secret/service_role key into the browser PWA. Use your public anon/publishable key."
  );
  process.exit(1);
}

if (supabaseUrl && !supabaseUrl.startsWith("https://")) {
  console.error("ERROR: SUPABASE_URL must start with https://");
  process.exit(1);
}

const config = {
  supabaseUrl,
  supabaseAnonKey,
  inviteWebBaseUrl,
};

const output = `// Auto-generated at build time from environment variables (no secrets committed).
window.__TRIPMATE_CONFIG__ = Object.freeze(${JSON.stringify(config, null, 2)});
`;

const targetPath = path.resolve(process.cwd(), "config.js");
fs.writeFileSync(targetPath, output, "utf8");

console.log(
  `[TripMate PWA] config.js written (supabaseUrl: ${supabaseUrl ? "configured" : "not set"}, anonKey: ${supabaseAnonKey ? "configured" : "not set"})`
);
