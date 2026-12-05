-- Private tracker schema outside Supabase Data API exposed schemas.
-- Run as migration owner.
begin;

create schema if not exists tracker;
revoke all on schema tracker from public, anon, authenticated;

create table if not exists tracker.periods (
  id uuid primary key,
  owner_id uuid not null references auth.users on delete cascade,
  starts_on date not null,
  ends_on date check (ends_on >= starts_on),
  revision bigint not null default 1 check (revision > 0),
  deleted boolean not null default false
);

create unique index if not exists period_start
  on tracker.periods (owner_id, starts_on)
  where not deleted;

create index if not exists periods_owner_starts_desc
  on tracker.periods (owner_id, starts_on desc)
  where not deleted;

create table if not exists tracker.shares (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users on delete cascade,
  partner_id uuid references auth.users on delete cascade,
  invite_digest bytea unique not null,
  expires_at timestamptz not null,
  show_window boolean not null default false,
  support_request text check (length(support_request) between 1 and 500),
  revoked_at timestamptz,
  check (owner_id <> partner_id),
  check (show_window or support_request is not null)
);

create unique index if not exists active_connection
  on tracker.shares (owner_id, partner_id)
  where revoked_at is null and partner_id is not null;

create table if not exists tracker.deletions (
  owner_id uuid primary key references auth.users on delete cascade,
  requested_at timestamptz not null default now()
);

insert into storage.buckets (id, name, public)
values ('tracker-exports', 'tracker-exports', false)
on conflict (id) do update set public = false;

drop policy if exists tracker_export_read on storage.objects;
create policy tracker_export_read
  on storage.objects
  for select
  to authenticated
  using (
    bucket_id = 'tracker-exports'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  );

commit;
