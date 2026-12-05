-- Apply the canonical tracker migrations with psql as the Supabase migration owner.
-- Run: psql -v ON_ERROR_STOP=1 -f schema.sql
-- In the Supabase SQL Editor, execute the referenced files individually in order.
-- Provision login passwords separately. The SQL files contain no credentials.
\set ON_ERROR_STOP on
\ir backend/sql/001_private_schema.sql
\ir backend/sql/002_least_privilege_roles.sql
\ir backend/sql/003_audit_storage_policies.sql
\ir backend/sql/004_care.sql
