-- Provision restricted SQL logins for Cloud Run API and cleanup worker.
-- Replace password placeholders via Secret Manager / migration runner before applying.
begin;

do $$
begin
  if not exists (select 1 from pg_roles where rolname = 'tracker_api') then
    create role tracker_api login password 'REPLACE_WITH_SECRET_MANAGER_VALUE' nosuperuser nocreatedb nocreaterole noinherit;
  end if;
  if not exists (select 1 from pg_roles where rolname = 'tracker_cleanup_worker') then
    create role tracker_cleanup_worker login password 'REPLACE_WITH_SECRET_MANAGER_VALUE' nosuperuser nocreatedb nocreaterole noinherit;
  end if;
end $$;

revoke all on schema public from tracker_api, tracker_cleanup_worker;
revoke all on schema tracker from tracker_api, tracker_cleanup_worker;

grant usage on schema tracker to tracker_api, tracker_cleanup_worker;

-- API service privileges: read/write tracker tables, no DDL, no access to auth schema.
grant select, insert, update on tracker.periods to tracker_api;
grant select, insert, update on tracker.shares to tracker_api;
grant select, insert on tracker.deletions to tracker_api;

-- Cleanup worker privileges: read pending deletions and delete residual tracker rows.
grant select, delete on tracker.periods to tracker_cleanup_worker;
grant select, delete on tracker.shares to tracker_cleanup_worker;
grant select, delete on tracker.deletions to tracker_cleanup_worker;

commit;
