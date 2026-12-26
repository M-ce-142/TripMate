-- ============================================================================
-- TripMate Supabase Backend Schema (Zero Firebase, Zero Mandatory Login)
-- Run this complete script in your Supabase Project -> SQL Editor.
-- ============================================================================

create extension if not exists pgcrypto;

-- 1. Groups table (enforces strict 2..6 member limit at the database level)
create table if not exists public.groups (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(trim(name)) between 1 and 120),
  description text not null default '',
  type text not null default 'TRIP' check (type in ('TRIP', 'HOME', 'COUPLE', 'EVENT', 'OTHER')),
  cover_key text not null default 'default',
  max_members integer not null default 6 check (max_members between 2 and 6),
  trip_date_label text not null default '',
  admin_token_hash text not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 2. Group members table (with case-insensitive duplicate guards per group)
create table if not exists public.group_members (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  display_name text not null check (char_length(trim(display_name)) between 1 and 100),
  email text not null default '',
  phone_number text not null default '',
  role text not null default 'MEMBER' check (role in ('OWNER', 'MEMBER')),
  avatar_color_hex bigint not null default 4278874703, -- 0xFF0A724F
  member_token_hash text,
  created_at timestamptz not null default now()
);

create unique index if not exists idx_group_members_unique_name
  on public.group_members (group_id, lower(trim(display_name)));

create unique index if not exists idx_group_members_unique_email
  on public.group_members (group_id, lower(trim(email)))
  where trim(email) <> '';

create unique index if not exists idx_group_members_unique_phone
  on public.group_members (group_id, regexp_replace(phone_number, '[^0-9+]', '', 'g'))
  where char_length(regexp_replace(phone_number, '[^0-9+]', '', 'g')) >= 8;

create index if not exists idx_group_members_group on public.group_members (group_id);

-- 3. Group invitations table (unique code + expiry + active/deactivated flag)
create table if not exists public.group_invitations (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  invite_code text not null unique,
  channel text not null default 'LINK' check (channel in ('EMAIL', 'PHONE', 'LINK')),
  contact_value text not null default '',
  is_active boolean not null default true,
  expires_at timestamptz not null,
  created_by_member_id uuid references public.group_members(id) on delete set null,
  created_at timestamptz not null default now()
);

create index if not exists idx_group_invitations_group on public.group_invitations (group_id);
create index if not exists idx_group_invitations_code_upper on public.group_invitations (upper(invite_code));

-- 4. Expenses table
create table if not exists public.expenses (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  description text not null check (char_length(trim(description)) between 1 and 200),
  amount_paise bigint not null check (amount_paise > 0),
  payer_member_id uuid not null,
  created_by_member_id uuid,
  category text not null default 'OTHER',
  split_mode text not null default 'EQUAL',
  date_millis bigint not null,
  notes text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_expenses_group on public.expenses (group_id);

-- 5. Expense splits table
create table if not exists public.expense_splits (
  id uuid primary key default gen_random_uuid(),
  expense_id uuid not null references public.expenses(id) on delete cascade,
  member_id uuid not null,
  share_paise bigint not null check (share_paise >= 0),
  percentage_basis_points integer
);

create index if not exists idx_expense_splits_expense on public.expense_splits (expense_id);

-- 6. Settlements table
create table if not exists public.settlements (
  id uuid primary key default gen_random_uuid(),
  group_id uuid not null references public.groups(id) on delete cascade,
  from_member_id uuid not null,
  to_member_id uuid not null,
  amount_paise bigint not null check (amount_paise > 0),
  payment_method text not null default 'UPI',
  date_millis bigint not null,
  note text not null default '',
  created_at timestamptz not null default now()
);

create index if not exists idx_settlements_group on public.settlements (group_id);

-- ============================================================================
-- Strict Row Level Security (Default Deny for anon/public)
-- All access is mediated exclusively through SECURITY DEFINER RPC functions.
-- ============================================================================
alter table public.groups enable row level security;
alter table public.group_members enable row level security;
alter table public.group_invitations enable row level security;
alter table public.expenses enable row level security;
alter table public.expense_splits enable row level security;
alter table public.settlements enable row level security;

revoke all on table public.groups from anon, authenticated;
revoke all on table public.group_members from anon, authenticated;
revoke all on table public.group_invitations from anon, authenticated;
revoke all on table public.expenses from anon, authenticated;
revoke all on table public.expense_splits from anon, authenticated;
revoke all on table public.settlements from anon, authenticated;

-- Helper: SHA-256 hex digest for access tokens
create or replace function public.hash_token(p_token text)
returns text
language sql
immutable
set search_path = public, extensions
as $$
  select encode(extensions.digest(convert_to(coalesce(p_token, ''), 'UTF8'), 'sha256'), 'hex');
$$;

-- Helper: Verify caller is the group administrator
create or replace function public.assert_group_admin(p_group_id uuid, p_admin_token text)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_hash text;
begin
  if p_admin_token is null or char_length(trim(p_admin_token)) < 16 then
    raise exception 'ADMIN_UNAUTHORIZED: Missing administrator token';
  end if;
  select admin_token_hash into v_hash from public.groups where id = p_group_id;
  if v_hash is null then
    raise exception 'GROUP_NOT_FOUND: Group does not exist';
  end if;
  if v_hash <> public.hash_token(p_admin_token) then
    raise exception 'ADMIN_UNAUTHORIZED: Only the group administrator can perform this action';
  end if;
end;
$$;

-- Helper: Verify caller holds either the group admin token or a member token for this group
create or replace function public.assert_group_access(p_group_id uuid, p_access_token text)
returns boolean
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_token_hash text;
  v_admin_hash text;
  v_member_ok boolean;
begin
  if p_access_token is null or char_length(trim(p_access_token)) < 16 then
    raise exception 'UNAUTHORIZED: Missing group access token';
  end if;
  v_token_hash := public.hash_token(p_access_token);
  select admin_token_hash into v_admin_hash from public.groups where id = p_group_id;
  if v_admin_hash is null then
    raise exception 'GROUP_NOT_FOUND: Group does not exist';
  end if;
  if v_admin_hash = v_token_hash then
    return true;
  end if;
  select exists (
    select 1 from public.group_members
    where group_id = p_group_id and member_token_hash = v_token_hash
  ) into v_member_ok;
  if not v_member_ok then
    raise exception 'UNAUTHORIZED: Invalid group access token';
  end if;
  return false;
end;
$$;

-- Helper: Generate unique TM-XXXXXX code
create or replace function public.generate_invite_code()
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_code text;
  v_try int := 0;
begin
  loop
    v_code := 'TM-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 6));
    exit when not exists (select 1 from public.group_invitations where upper(invite_code) = v_code);
    v_try := v_try + 1;
    if v_try > 10 then
      v_code := 'TM-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8));
      exit;
    end if;
  end loop;
  return v_code;
end;
$$;

-- ============================================================================
-- RPC 1: Create group + admin owner + initial unique invite link
-- ============================================================================
create or replace function public.create_group_with_invite(
  p_group_id uuid,
  p_name text,
  p_description text,
  p_type text,
  p_trip_date_label text,
  p_max_members integer,
  p_admin_name text,
  p_admin_email text,
  p_admin_phone text,
  p_admin_member_id uuid,
  p_admin_token text,
  p_expiry_hours integer default 168,
  p_initial_members jsonb default '[]'::jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_max integer := greatest(2, least(coalesce(p_max_members, 6), 6));
  v_invite_id uuid := gen_random_uuid();
  v_invite_code text := public.generate_invite_code();
  v_expires_at timestamptz := now() + make_interval(hours => greatest(1, least(coalesce(p_expiry_hours, 168), 720)));
  v_item jsonb;
  v_count integer := 1;
begin
  if char_length(trim(coalesce(p_name, ''))) = 0 then
    raise exception 'VALIDATION: Group name is required';
  end if;
  if char_length(trim(coalesce(p_admin_token, ''))) < 16 then
    raise exception 'VALIDATION: Admin token must be at least 16 characters';
  end if;

  insert into public.groups (
    id, name, description, type, cover_key, max_members, trip_date_label, admin_token_hash
  ) values (
    coalesce(p_group_id, gen_random_uuid()),
    trim(p_name),
    trim(coalesce(p_description, '')),
    case when p_type in ('TRIP','HOME','COUPLE','EVENT','OTHER') then p_type else 'TRIP' end,
    'default',
    v_max,
    trim(coalesce(p_trip_date_label, '')),
    public.hash_token(p_admin_token)
  )
  returning id into p_group_id;

  insert into public.group_members (
    id, group_id, display_name, email, phone_number, role, avatar_color_hex, member_token_hash
  ) values (
    coalesce(p_admin_member_id, gen_random_uuid()),
    p_group_id,
    coalesce(nullif(trim(p_admin_name), ''), 'Admin'),
    trim(coalesce(p_admin_email, '')),
    trim(coalesce(p_admin_phone, '')),
    'OWNER',
    4278874703,
    public.hash_token(p_admin_token)
  )
  returning id into p_admin_member_id;

  for v_item in select * from jsonb_array_elements(coalesce(p_initial_members, '[]'::jsonb))
  loop
    exit when v_count >= v_max;
    if trim(coalesce(v_item->>'display_name', '')) <> '' then
      insert into public.group_members (
        id, group_id, display_name, email, phone_number, role, avatar_color_hex
      ) values (
        coalesce((v_item->>'id')::uuid, gen_random_uuid()),
        p_group_id,
        trim(v_item->>'display_name'),
        trim(coalesce(v_item->>'email', '')),
        trim(coalesce(v_item->>'phone_number', '')),
        'MEMBER',
        coalesce((v_item->>'avatar_color_hex')::bigint, 4279788677)
      ) on conflict do nothing;
      select count(*) into v_count from public.group_members where group_id = p_group_id;
    end if;
  end loop;

  insert into public.group_invitations (
    id, group_id, invite_code, channel, contact_value, is_active, expires_at, created_by_member_id
  ) values (
    v_invite_id, p_group_id, v_invite_code, 'LINK', '', true, v_expires_at, p_admin_member_id
  );

  return jsonb_build_object(
    'group_id', p_group_id,
    'admin_member_id', p_admin_member_id,
    'max_members', v_max,
    'invitation', jsonb_build_object(
      'id', v_invite_id,
      'group_id', p_group_id,
      'invite_code', v_invite_code,
      'is_active', true,
      'expires_at_millis', (extract(epoch from v_expires_at) * 1000)::bigint,
      'created_at_millis', (extract(epoch from now()) * 1000)::bigint
    )
  );
end;
$$;

-- ============================================================================
-- RPC 2: Public invite preview (NEVER exposes emails, phones, or tokens)
-- ============================================================================
create or replace function public.get_invite_preview(p_invite_code text)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_code text := upper(trim(coalesce(p_invite_code, '')));
  v_inv record;
  v_group record;
  v_count integer;
  v_admin_name text;
begin
  if v_code = '' then
    return jsonb_build_object('status', 'NOT_FOUND', 'invite_code', '');
  end if;

  select * into v_inv
  from public.group_invitations
  where upper(invite_code) = v_code
  limit 1;

  if not found then
    return jsonb_build_object('status', 'NOT_FOUND', 'invite_code', v_code);
  end if;

  select id, name, description, type, cover_key, max_members, trip_date_label
  into v_group
  from public.groups
  where id = v_inv.group_id;

  if not found then
    return jsonb_build_object('status', 'NOT_FOUND', 'invite_code', v_code);
  end if;

  select count(*) into v_count from public.group_members where group_id = v_group.id;
  select display_name into v_admin_name from public.group_members
    where group_id = v_group.id and role = 'OWNER' limit 1;

  if not v_inv.is_active then
    return jsonb_build_object(
      'status', 'DEACTIVATED',
      'invite_code', v_inv.invite_code,
      'group_name', v_group.name
    );
  end if;

  if now() > v_inv.expires_at then
    return jsonb_build_object(
      'status', 'EXPIRED',
      'invite_code', v_inv.invite_code,
      'group_name', v_group.name,
      'expires_at_millis', (extract(epoch from v_inv.expires_at) * 1000)::bigint
    );
  end if;

  if v_count >= v_group.max_members then
    return jsonb_build_object(
      'status', 'GROUP_FULL',
      'invite_code', v_inv.invite_code,
      'group_name', v_group.name,
      'member_count', v_count,
      'max_members', v_group.max_members
    );
  end if;

  return jsonb_build_object(
    'status', 'VALID',
    'invitation_id', v_inv.id,
    'invite_code', v_inv.invite_code,
    'expires_at_millis', (extract(epoch from v_inv.expires_at) * 1000)::bigint,
    'group_id', v_group.id,
    'group_name', v_group.name,
    'group_description', v_group.description,
    'group_type', v_group.type,
    'cover_key', v_group.cover_key,
    'trip_date_label', v_group.trip_date_label,
    'admin_name', coalesce(v_admin_name, 'Group Admin'),
    'member_count', v_count,
    'max_members', v_group.max_members,
    'available_slots', greatest(0, v_group.max_members - v_count)
  );
end;
$$;

-- ============================================================================
-- RPC 3: Atomic join group by invite code (row-locked, duplicate-safe)
-- ============================================================================
create or replace function public.join_group_by_invite(
  p_invite_code text,
  p_display_name text,
  p_email text default '',
  p_phone text default ''
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_code text := upper(trim(coalesce(p_invite_code, '')));
  v_name text := trim(coalesce(p_display_name, ''));
  v_email text := lower(trim(coalesce(p_email, '')));
  v_phone text := regexp_replace(coalesce(p_phone, ''), '[^0-9+]', '', 'g');
  v_inv record;
  v_group record;
  v_count integer;
  v_dup boolean;
  v_member_id uuid := gen_random_uuid();
  v_member_token text := replace(gen_random_uuid()::text, '-', '') || replace(gen_random_uuid()::text, '-', '');
begin
  if v_name = '' then
    return jsonb_build_object('status', 'REJECTED', 'reason', 'Please enter your name to join the group.');
  end if;

  select * into v_inv
  from public.group_invitations
  where upper(invite_code) = v_code
  limit 1;

  if not found then
    return jsonb_build_object('status', 'REJECTED', 'reason', 'Invitation code was not found or is invalid.');
  end if;

  -- Lock group row to prevent concurrent over-joining past max_members (6)
  select * into v_group
  from public.groups
  where id = v_inv.group_id
  for update;

  if not found then
    return jsonb_build_object('status', 'REJECTED', 'reason', 'This group no longer exists.');
  end if;

  if not v_inv.is_active then
    return jsonb_build_object('status', 'REJECTED', 'reason', 'This invitation link has been deactivated by the group administrator.');
  end if;

  if now() > v_inv.expires_at then
    return jsonb_build_object('status', 'REJECTED', 'reason', 'This invitation link has expired. Ask the group administrator for a new link.');
  end if;

  select exists (
    select 1 from public.group_members m
    where m.group_id = v_group.id
      and (
        lower(trim(m.display_name)) = lower(v_name)
        or (v_email <> '' and lower(trim(m.email)) = v_email)
        or (char_length(v_phone) >= 8 and regexp_replace(m.phone_number, '[^0-9+]', '', 'g') = v_phone)
      )
  ) into v_dup;

  if v_dup then
    return jsonb_build_object(
      'status', 'DUPLICATE',
      'group_name', v_group.name,
      'member_name', v_name,
      'reason', format('"%s" is already a member of "%s".', v_name, v_group.name)
    );
  end if;

  select count(*) into v_count from public.group_members where group_id = v_group.id;
  if v_count >= v_group.max_members then
    return jsonb_build_object(
      'status', 'REJECTED',
      'reason', format('"%s" has reached its maximum limit of %s members.', v_group.name, v_group.max_members)
    );
  end if;

  insert into public.group_members (
    id, group_id, display_name, email, phone_number, role, avatar_color_hex, member_token_hash
  ) values (
    v_member_id, v_group.id, v_name, trim(coalesce(p_email, '')), trim(coalesce(p_phone, '')),
    'MEMBER', 4279788677, public.hash_token(v_member_token)
  );

  return jsonb_build_object(
    'status', 'JOINED',
    'group_id', v_group.id,
    'group_name', v_group.name,
    'member_id', v_member_id,
    'member_token', v_member_token,
    'member_count', v_count + 1,
    'max_members', v_group.max_members
  );
end;
$$;

-- ============================================================================
-- RPC 4-8: Admin-only controls (strictly verified against admin_token_hash)
-- ============================================================================
create or replace function public.regenerate_group_invite(
  p_group_id uuid,
  p_admin_token text,
  p_expiry_hours integer default 168
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_admin_member_id uuid;
  v_invite_id uuid := gen_random_uuid();
  v_code text := public.generate_invite_code();
  v_expires_at timestamptz := now() + make_interval(hours => greatest(1, least(coalesce(p_expiry_hours, 168), 720)));
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  update public.group_invitations set is_active = false where group_id = p_group_id and is_active = true;
  select id into v_admin_member_id from public.group_members where group_id = p_group_id and role = 'OWNER' limit 1;

  insert into public.group_invitations (
    id, group_id, invite_code, channel, contact_value, is_active, expires_at, created_by_member_id
  ) values (
    v_invite_id, p_group_id, v_code, 'LINK', '', true, v_expires_at, v_admin_member_id
  );

  return jsonb_build_object(
    'id', v_invite_id,
    'group_id', p_group_id,
    'invite_code', v_code,
    'is_active', true,
    'expires_at_millis', (extract(epoch from v_expires_at) * 1000)::bigint,
    'created_at_millis', (extract(epoch from now()) * 1000)::bigint
  );
end;
$$;

create or replace function public.deactivate_group_invite(
  p_group_id uuid,
  p_admin_token text,
  p_invitation_id uuid
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  update public.group_invitations
  set is_active = false
  where id = p_invitation_id and group_id = p_group_id;
end;
$$;

create or replace function public.remove_group_member(
  p_group_id uuid,
  p_admin_token text,
  p_target_member_id uuid
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_role text;
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  select role into v_role from public.group_members where id = p_target_member_id and group_id = p_group_id;
  if v_role is null then
    raise exception 'MEMBER_NOT_FOUND: Member does not exist in this group';
  end if;
  if v_role = 'OWNER' then
    raise exception 'ADMIN_PROTECTED: The group administrator cannot be removed';
  end if;
  delete from public.group_members where id = p_target_member_id and group_id = p_group_id;
end;
$$;

create or replace function public.add_group_member_direct(
  p_group_id uuid,
  p_admin_token text,
  p_member_id uuid,
  p_display_name text,
  p_email text default '',
  p_phone text default '',
  p_avatar_color_hex bigint default 4279788677
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_max integer;
  v_count integer;
  v_name text := trim(coalesce(p_display_name, ''));
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  if v_name = '' then
    raise exception 'VALIDATION: Member name is required';
  end if;
  select max_members into v_max from public.groups where id = p_group_id for update;
  select count(*) into v_count from public.group_members where group_id = p_group_id;
  if v_count >= v_max then
    raise exception 'GROUP_FULL: Group has reached its maximum limit of % members', v_max;
  end if;

  insert into public.group_members (
    id, group_id, display_name, email, phone_number, role, avatar_color_hex
  ) values (
    coalesce(p_member_id, gen_random_uuid()), p_group_id, v_name,
    trim(coalesce(p_email, '')), trim(coalesce(p_phone, '')), 'MEMBER', coalesce(p_avatar_color_hex, 4279788677)
  ) returning id into p_member_id;

  return jsonb_build_object('member_id', p_member_id, 'member_count', v_count + 1);
end;
$$;

create or replace function public.update_group_settings(
  p_group_id uuid,
  p_admin_token text,
  p_name text,
  p_description text,
  p_type text,
  p_max_members integer,
  p_trip_date_label text
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_count integer;
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  select count(*) into v_count from public.group_members where group_id = p_group_id;
  if p_max_members < 2 or p_max_members > 6 then
    raise exception 'VALIDATION: Maximum member limit must be between 2 and 6';
  end if;
  if p_max_members < v_count then
    raise exception 'VALIDATION: Limit (%) cannot be below current member count (%)', p_max_members, v_count;
  end if;

  update public.groups set
    name = trim(p_name),
    description = trim(coalesce(p_description, '')),
    type = case when p_type in ('TRIP','HOME','COUPLE','EVENT','OTHER') then p_type else type end,
    max_members = p_max_members,
    trip_date_label = trim(coalesce(p_trip_date_label, '')),
    updated_at = now()
  where id = p_group_id;
end;
$$;

create or replace function public.delete_group_remote(
  p_group_id uuid,
  p_admin_token text
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
begin
  perform public.assert_group_admin(p_group_id, p_admin_token);
  delete from public.groups where id = p_group_id;
end;
$$;

-- ============================================================================
-- RPC 9-13: Authenticated group sync & expense/settlement operations
-- ============================================================================
create or replace function public.sync_pull_group(
  p_group_id uuid,
  p_access_token text
)
returns jsonb
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_is_admin boolean;
  v_group jsonb;
  v_members jsonb;
  v_invitations jsonb;
  v_expenses jsonb;
  v_settlements jsonb;
begin
  v_is_admin := public.assert_group_access(p_group_id, p_access_token);

  select jsonb_build_object(
    'id', id, 'name', name, 'description', description, 'type', type,
    'cover_key', cover_key, 'max_members', max_members, 'trip_date_label', trip_date_label,
    'created_at_millis', (extract(epoch from created_at) * 1000)::bigint,
    'updated_at_millis', (extract(epoch from updated_at) * 1000)::bigint
  ) into v_group
  from public.groups where id = p_group_id;

  select coalesce(jsonb_agg(jsonb_build_object(
    'id', id, 'group_id', group_id, 'display_name', display_name,
    'email', email, 'phone_number', phone_number, 'role', role,
    'avatar_color_hex', avatar_color_hex
  ) order by role desc, display_name asc), '[]'::jsonb)
  into v_members
  from public.group_members where group_id = p_group_id;

  if v_is_admin then
    select coalesce(jsonb_agg(jsonb_build_object(
      'id', id, 'group_id', group_id, 'invite_code', invite_code,
      'channel', channel, 'contact_value', contact_value,
      'is_active', is_active,
      'expires_at_millis', (extract(epoch from expires_at) * 1000)::bigint,
      'created_by_member_id', coalesce(created_by_member_id::text, ''),
      'created_at_millis', (extract(epoch from created_at) * 1000)::bigint
    ) order by created_at desc), '[]'::jsonb)
    into v_invitations
    from public.group_invitations where group_id = p_group_id;
  else
    v_invitations := '[]'::jsonb;
  end if;

  select coalesce(jsonb_agg(jsonb_build_object(
    'id', e.id, 'group_id', e.group_id, 'description', e.description,
    'amount_paise', e.amount_paise, 'payer_member_id', e.payer_member_id,
    'created_by_member_id', coalesce(e.created_by_member_id::text, ''),
    'category', e.category, 'split_mode', e.split_mode,
    'date_millis', e.date_millis, 'notes', e.notes,
    'created_at_millis', (extract(epoch from e.created_at) * 1000)::bigint,
    'updated_at_millis', (extract(epoch from e.updated_at) * 1000)::bigint,
    'splits', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', s.id, 'expense_id', s.expense_id, 'member_id', s.member_id,
        'share_paise', s.share_paise, 'percentage_basis_points', s.percentage_basis_points
      )) from public.expense_splits s where s.expense_id = e.id
    ), '[]'::jsonb)
  ) order by e.date_millis desc), '[]'::jsonb)
  into v_expenses
  from public.expenses e where e.group_id = p_group_id;

  select coalesce(jsonb_agg(jsonb_build_object(
    'id', id, 'group_id', group_id, 'from_member_id', from_member_id,
    'to_member_id', to_member_id, 'amount_paise', amount_paise,
    'payment_method', payment_method, 'date_millis', date_millis,
    'note', note, 'created_at_millis', (extract(epoch from created_at) * 1000)::bigint
  ) order by date_millis desc), '[]'::jsonb)
  into v_settlements
  from public.settlements where group_id = p_group_id;

  return jsonb_build_object(
    'group', v_group,
    'members', v_members,
    'invitations', v_invitations,
    'expenses', v_expenses,
    'settlements', v_settlements
  );
end;
$$;

create or replace function public.upsert_group_expense(
  p_group_id uuid,
  p_access_token text,
  p_expense_id uuid,
  p_description text,
  p_amount_paise bigint,
  p_payer_member_id uuid,
  p_created_by_member_id uuid,
  p_category text,
  p_split_mode text,
  p_date_millis bigint,
  p_notes text,
  p_splits jsonb
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_split jsonb;
begin
  perform public.assert_group_access(p_group_id, p_access_token);

  insert into public.expenses (
    id, group_id, description, amount_paise, payer_member_id, created_by_member_id,
    category, split_mode, date_millis, notes, updated_at
  ) values (
    p_expense_id, p_group_id, trim(p_description), p_amount_paise, p_payer_member_id,
    p_created_by_member_id, p_category, p_split_mode, p_date_millis, trim(coalesce(p_notes, '')), now()
  )
  on conflict (id) do update set
    description = excluded.description,
    amount_paise = excluded.amount_paise,
    payer_member_id = excluded.payer_member_id,
    category = excluded.category,
    split_mode = excluded.split_mode,
    date_millis = excluded.date_millis,
    notes = excluded.notes,
    updated_at = now()
  where public.expenses.group_id = p_group_id;

  if not exists (
    select 1 from public.expenses where id = p_expense_id and group_id = p_group_id
  ) then
    raise exception 'UNAUTHORIZED: Expense belongs to another group';
  end if;

  delete from public.expense_splits where expense_id = p_expense_id;

  for v_split in select * from jsonb_array_elements(coalesce(p_splits, '[]'::jsonb))
  loop
    insert into public.expense_splits (id, expense_id, member_id, share_paise, percentage_basis_points)
    values (
      coalesce((v_split->>'id')::uuid, gen_random_uuid()),
      p_expense_id,
      (v_split->>'member_id')::uuid,
      (v_split->>'share_paise')::bigint,
      nullif(v_split->>'percentage_basis_points', '')::integer
    );
  end loop;
end;
$$;

create or replace function public.delete_group_expense(
  p_group_id uuid,
  p_access_token text,
  p_expense_id uuid
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
begin
  perform public.assert_group_access(p_group_id, p_access_token);
  delete from public.expenses where id = p_expense_id and group_id = p_group_id;
end;
$$;

create or replace function public.record_group_settlement(
  p_group_id uuid,
  p_access_token text,
  p_settlement_id uuid,
  p_from_member_id uuid,
  p_to_member_id uuid,
  p_amount_paise bigint,
  p_payment_method text,
  p_date_millis bigint,
  p_note text
)
returns void
language plpgsql
security definer
set search_path = public, extensions
as $$
begin
  perform public.assert_group_access(p_group_id, p_access_token);
  insert into public.settlements (
    id, group_id, from_member_id, to_member_id, amount_paise, payment_method, date_millis, note
  ) values (
    p_settlement_id, p_group_id, p_from_member_id, p_to_member_id, p_amount_paise,
    p_payment_method, p_date_millis, trim(coalesce(p_note, ''))
  ) on conflict (id) do nothing;
end;
$$;

-- Lock down internal helper functions; expose ONLY the 13 public RPC functions
revoke execute on function public.hash_token(text) from public, anon, authenticated;
revoke execute on function public.assert_group_admin(uuid, text) from public, anon, authenticated;
revoke execute on function public.assert_group_access(uuid, text) from public, anon, authenticated;
revoke execute on function public.generate_invite_code() from public, anon, authenticated;

grant execute on function public.create_group_with_invite to anon, authenticated;
grant execute on function public.get_invite_preview to anon, authenticated;
grant execute on function public.join_group_by_invite to anon, authenticated;
grant execute on function public.regenerate_group_invite to anon, authenticated;
grant execute on function public.deactivate_group_invite to anon, authenticated;
grant execute on function public.remove_group_member to anon, authenticated;
grant execute on function public.add_group_member_direct to anon, authenticated;
grant execute on function public.update_group_settings to anon, authenticated;
grant execute on function public.delete_group_remote to anon, authenticated;
grant execute on function public.sync_pull_group to anon, authenticated;
grant execute on function public.upsert_group_expense to anon, authenticated;
grant execute on function public.delete_group_expense to anon, authenticated;
grant execute on function public.record_group_settlement to anon, authenticated;

-- Immediately refresh PostgREST schema cache so RPCs are callable right away
notify pgrst, 'reload schema';
