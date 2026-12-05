# Backend Deployment Guide

This guide covers database migrations, Supabase Auth hardening, Android App Links configuration, and Cloud Build deployment for the Lunara backend.

## 1. Database Migrations and Least-Privilege Roles

Run the SQL migrations in order as the database migration owner:

```bash
psql "$MIGRATION_DATABASE_URL" -v ON_ERROR_STOP=1 -f sql/001_private_schema.sql
psql "$MIGRATION_DATABASE_URL" -v ON_ERROR_STOP=1 -f sql/002_least_privilege_roles.sql
psql "$MIGRATION_DATABASE_URL" -v ON_ERROR_STOP=1 -f sql/004_care.sql
```

`sql/002_least_privilege_roles.sql` creates `tracker_api` and `tracker_cleanup_worker` without embedded passwords. Set strong random passwords out-of-band and store the connection strings in Google Secret Manager:

```sql
ALTER ROLE tracker_api WITH PASSWORD '<generated-secret-api-password>';
ALTER ROLE tracker_cleanup_worker WITH PASSWORD '<generated-secret-cleanup-password>';
```

Audit Storage RLS policies after applying migrations (must return 0 rows):

```bash
psql "$MIGRATION_DATABASE_URL" -v ON_ERROR_STOP=1 -f sql/003_audit_storage_policies.sql
```

## 2. Supabase Auth Configuration

Configure the Supabase project before accepting traffic:

1. **Disable Anonymous Sign-Ins**: Turn off anonymous authentication in Supabase Auth settings. The backend also rejects any signed JWT with `is_anonymous: true`, `role !== 'authenticated'`, or a missing email.
2. **Require Email Verification**: Enable **Confirm email** in Supabase Auth settings so users must verify their email before receiving an authenticated session. Keep `SUPABASE_REQUIRE_EMAIL_VERIFIED=true` in the backend environment.
3. **Asymmetric Signing Keys (JWKS)**: Verify that `${SUPABASE_URL}/auth/v1/.well-known/jwks.json` publishes the active asymmetric signing key. The backend rejects symmetric `HS256` tokens.
4. **Account Deletion Reauthentication**: `DELETE /v1/account` requires a fresh `auth_time` or `amr[].timestamp` within `FRESH_AUTH_MAX_AGE_SECONDS` (default 300s) and fails closed if neither claim is present.

## 3. Android App Links and `/invite` Fallback

Set the following environment variables on the Cloud Run service:

- `ANDROID_APP_PACKAGE_NAME`: Android application ID (for example `com.lunara.tracker`).
- `ANDROID_APP_SHA256_CERT_FINGERPRINTS`: Comma-separated SHA-256 signing certificate fingerprints (uppercase colon-separated hex).
- `INVITE_FALLBACK_DOWNLOAD_URL`: Optional HTTPS URL to the Android app download/install page.
- `APP_PUBLIC_NAME`: Display name shown on the `/invite` fallback page (default `Lunara`).

Verify both public endpoints after deployment:

- `GET /.well-known/assetlinks.json` returns the Digital Asset Links statement for Android.
- `GET /invite` returns the `no-store` / `no-referrer` HTML fallback page.

## 4. Manual Cloud Build Submit and Canary Rollout

`deploy/cloudbuild.yaml` uses `${BUILD_ID}` for image tagging (compatible with manual `gcloud builds submit` as well as Git triggers) and escapes bash variables with `$$`.

Submit a build from the `backend/` directory:

```bash
gcloud builds submit \
  --config=deploy/cloudbuild.yaml \
  --substitutions=_REGION=us-central1,_REPOSITORY=tracker-backend,_IMAGE_NAME=period-tracker-api,_SERVICE_NAME=period-tracker-api,_CLEANUP_JOB_NAME=period-tracker-cleanup \
  .
```

The build resolves the pushed image digest, deploys a zero-traffic `canary` revision of the Cloud Run service, and updates the cleanup Cloud Run Job to the same immutable digest.

Verify the canary revision (`/healthz`, `/.well-known/assetlinks.json`, `/invite`), then promote traffic:

```bash
gcloud run services update-traffic period-tracker-api \
  --region=us-central1 \
  --to-latest
```
