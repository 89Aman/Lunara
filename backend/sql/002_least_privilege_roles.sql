-- Provision restricted SQL logins for Cloud Run API and cleanup worker.
-- Roles are created without passwords; set credentials out-of-band via ALTER ROLE
-- using generated Secret Manager values before connecting.
begin;

do $$
begin
  if not exists (select 1 from pg_roles where rolname = 'tracker_api') then
    create role tracker_api login nosuperuser nocreatedb nocreaterole noinherit;
  end if;
  if not exists (select 1 from pg_roles where rolname = 'tracker_cleanup_worker') then
    create role tracker_cleanup_worker login nosuperuser nocreatedb nocreaterole noinherit;
  end if;
end $$;

revoke all on schema public from tracker_api, tracker_cleanup_worker;
revoke all on schema tracker from tracker_api, tracker_cleanup_worker;

grant usage on schema tracker to tracker_api, tracker_cleanup_worker;

-- API service privileges: read/write tracker tables, no DDL, no access to auth schema.
grant select, insert, update on tracker.periods to tracker_api;
grant select, insert, update on tracker.shares to tracker_api;
grant select, insert, update on tracker.deletions to tracker_api;

-- Cleanup worker privileges: read pending deletions and delete residual tracker rows.
grant select, delete on tracker.periods to tracker_cleanup_worker;
grant select, delete on tracker.shares to tracker_cleanup_worker;
grant select, delete on tracker.deletions to tracker_cleanup_worker;

commit;
