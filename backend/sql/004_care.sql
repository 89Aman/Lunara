-- Wave 2: onboarding profile, care consent, care preferences, and verified Blinkit care catalog.
-- Run as migration owner after 001_private_schema.sql and 002_least_privilege_roles.sql.
begin;

create table if not exists tracker.profiles (
  owner_id uuid primary key references auth.users on delete cascade,
  onboarding_completed_at timestamptz,
  usual_cycle_length integer check (usual_cycle_length between 15 and 90),
  time_zone text not null default 'UTC',
  updated_at timestamptz not null default now()
);

alter table tracker.shares
  add column if not exists show_care boolean not null default false;

do $$
declare
  constraint_rec record;
begin
  for constraint_rec in
    select conname
    from pg_constraint
    where conrelid = 'tracker.shares'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%show_window%'
      and pg_get_constraintdef(oid) ilike '%support_request%'
      and pg_get_constraintdef(oid) not ilike '%show_care%'
  loop
    execute format('alter table tracker.shares drop constraint %I', constraint_rec.conname);
  end loop;

  if not exists (
    select 1
    from pg_constraint
    where conrelid = 'tracker.shares'::regclass
      and conname = 'shares_field_selection_check'
  ) then
    alter table tracker.shares
      add constraint shares_field_selection_check
      check (show_window or show_care or support_request is not null);
  end if;
end $$;

create table if not exists tracker.care_products (
  id text primary key,
  name text not null,
  pack_size text not null,
  category text not null,
  url text not null,
  sort_order integer not null default 0,
  active boolean not null default true
);

insert into tracker.care_products (id, name, pack_size, category, url, sort_order, active)
values
  ('19501', 'Amul dark chocolate', '150 g', 'chocolate', 'https://blinkit.com/prn/product/prid/19501', 1, true),
  ('20227', 'Whisper Ultra Sanitary pads', '15 pcs', 'pads', 'https://blinkit.com/prn/product/prid/20227', 2, true),
  ('480464', 'Hicks C-19 Comfort hot water bag', '1 pc', 'heat', 'https://blinkit.com/prn/product/prid/480464', 3, true)
on conflict (id) do update
set
  name = excluded.name,
  pack_size = excluded.pack_size,
  category = excluded.category,
  url = excluded.url,
  sort_order = excluded.sort_order,
  active = excluded.active;

create table if not exists tracker.care_preferences (
  owner_id uuid primary key references auth.users on delete cascade,
  hidden_categories text[] not null default '{}',
  updated_at timestamptz not null default now()
);

do $$
begin
  if exists (select 1 from pg_roles where rolname = 'tracker_api') then
    grant select, insert, update on tracker.profiles to tracker_api;
    grant select on tracker.care_products to tracker_api;
    grant select, insert, update on tracker.care_preferences to tracker_api;
    grant select, insert, update on tracker.deletions to tracker_api;
  end if;

  if exists (select 1 from pg_roles where rolname = 'tracker_cleanup_worker') then
    grant select, delete on tracker.profiles to tracker_cleanup_worker;
    grant select, delete on tracker.care_preferences to tracker_cleanup_worker;
  end if;
end $$;

commit;
