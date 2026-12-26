# TripMate iPhone-Ready PWA & Invitation Hosting

This folder is the **mobile-first TripMate Web App (PWA)** backed by your existing Supabase schema (`../supabase/schema.sql`) — zero schema changes, zero Firebase, zero mandatory login.

## 1. Deploy on Vercel (Recommended)

1. Push/import this repo in **Vercel** and set **Root Directory** to `hosting`.
2. In **Settings → Environment Variables**, add:
   - `SUPABASE_URL` — your Supabase project URL (`https://<project-ref>.supabase.co`)
   - `SUPABASE_ANON_KEY` — your public `anon` / `sb_publishable_*` key (**never** use `service_role` or `sb_secret_*`)
   - `INVITE_WEB_BASE_URL` — your deployed URL (e.g. `https://tripmate-hosting.vercel.app`)
3. Vercel automatically runs `node build.mjs` (configured in `vercel.json`) to generate `config.js` from those environment variables and serves all routes (`/`, `/create`, `/join`, `/join/TM-XXXXXX`, `/group/:id`, `/group/:id/summary`, `/settings`) with zero-redirect `200` rewrites.

## 2. Install on iPhone (Safari → Add to Home Screen)

1. Open your deployed URL in **Safari** on iPhone.
2. Tap **Share** → **Add to Home Screen** → **Add**.
3. TripMate launches full-screen as a standalone app with custom icons, offline app-shell caching (`sw.js`), dark mode, and persistent `localStorage` group tokens.

## 3. Runtime Features Included

- **All 13 existing Supabase RPCs**: `create_group_with_invite`, `get_invite_preview`, `join_group_by_invite`, `regenerate_group_invite`, `deactivate_group_invite`, `remove_group_member`, `add_group_member_direct`, `update_group_settings`, `delete_group_remote`, `sync_pull_group`, `upsert_group_expense`, `delete_group_expense`, `record_group_settlement`.
- **Spending Summary**: Animated interactive SVG donut chart using each member's `avatar_color_hex`, tap-to-highlight breakdown list, and bottom `"All time"` / Month filter pill bar.
- **Native-parity splits & debt simplification**: Equal, Selected, Exact ₹, and Percent % splits with deterministic remainder handling and greedy minimum-transfer settlements.
- **Optional Android App Links**: Place your signing SHA-256 fingerprint in `.well-known/assetlinks.json`.
