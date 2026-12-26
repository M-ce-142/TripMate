# TripMate Supabase + Invitation Hosting Setup

## 1. Set Up Supabase (Shared Backend — No Firebase)

1. Create a new project in [Supabase](https://supabase.com/).
2. Open **SQL Editor** in your Supabase dashboard and execute `/supabase/schema.sql`.
   - Creates the **6 required tables**: `groups`, `group_members`, `group_invitations`, `expenses`, `expense_splits`, and `settlements`.
   - Enables default-deny **Row Level Security (RLS)** on all 6 tables (`revoke all ... from anon, authenticated`).
   - Enforces the strict **6-member group limit** (`CHECK (max_members BETWEEN 2 AND 6)` + `FOR UPDATE` row locks).
   - Stores only **SHA-256 hashes** of admin and member access tokens inside `SECURITY DEFINER` RPC functions.
3. In **AI Studio Secrets** (do **not** use `local.properties` or commit `.env`), configure:
   - `SUPABASE_URL` — e.g. `https://<project-ref>.supabase.co`
   - `SUPABASE_ANON_KEY` — your project's public `anon` key
   - `INVITE_WEB_BASE_URL` — (optional) your HTTPS domain serving `hosting/join.html` (e.g. `https://invites.yourdomain.com`)

## 2. Host `/hosting/join.html` for Desktop & Android Browsers

1. Open `/hosting/join.html` and replace:
   - `REPLACE_WITH_SUPABASE_URL` with your `SUPABASE_URL`
   - `REPLACE_WITH_SUPABASE_ANON_KEY` with your public `SUPABASE_ANON_KEY`
2. Deploy `/hosting` to any HTTPS static host (Cloudflare Pages, Netlify, Vercel, or Nginx/Caddy) with a **200 rewrite** (never a `301`/`302` redirect) from `/join/*` to `/join.html`.
3. Opening `https://<your-domain>/join/TM-XXXXXX` on either **desktop browser** or **Android Chrome**:
   - Calls `get_invite_preview` on Supabase to show group name, admin name, member count, available slots (out of 6), and expiry.
   - Lets invited users enter their name (+ optional email/phone) and join directly via `join_group_by_invite`.
   - Displays clear error messages for invalid, expired, deactivated, full-group, duplicate, or network failures — **never** a fake success message and **never** auto-redirects.
   - Includes an **Open in TripMate Android App** button (`tripmate://join/TM-XXXXXX`).

## 3. Optional Android App Links (`/.well-known/assetlinks.json`)

1. Replace `REPLACE_WITH_YOUR_RELEASE_OR_DEBUG_SHA256_FINGERPRINT` in `/hosting/.well-known/assetlinks.json` with your APK signing SHA-256 fingerprint (`keytool -list -v -keystore <your.keystore>`).
2. Serve it at `https://<your-domain>/.well-known/assetlinks.json` with `HTTP 200` and `Content-Type: application/json` (exempt from redirects).
3. Set `INVITE_WEB_BASE_URL=https://<your-domain>` in AI Studio Secrets.

## 4. Prior Root Cause: `ERR_TOO_MANY_REDIRECTS` on `https://tripmate.app/join/TN`

Live HTTP checks performed on `2026-12-24` showed Cloudflare returning `HTTP/2 301` self-redirects on every path of `tripmate.app` (`/`, `/join/TN`, `/.well-known/assetlinks.json`, and `www.tripmate.app/join/TN`). The TripMate Android app itself does **not** emit redirects and no longer hardcodes `tripmate.app`. Set `INVITE_WEB_BASE_URL` only to a domain you control that serves `HTTP 200` on `/join/*`.
