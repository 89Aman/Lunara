# Implementation Specification

## Architecture and trust boundaries

- **Mandatory authentication:** Owners and partners sign in via Supabase Auth (verified email OTP or valid session). Android stores tokens in Keystore-backed storage and sends `Authorization: Bearer <access_token>`.
- **Cloud Run API verification:** `period-tracker-api` allows public HTTPS invocation and verifies every `/v1/*` Supabase asymmetric JWT (JWKS, issuer, `authenticated` audience, `exp`, `iat`, UUID `sub`). Acting user ID comes exclusively from verified `sub`.
- **Private database and storage:** Tables live in the private `tracker` schema outside Supabase Data API exposure, accessed over the pooler with least-privilege roles (`tracker_api`, `tracker_cleanup_worker`). Exports write to private bucket `tracker-exports` (`<owner_uuid>/<random_uuid>.json`) with owner-scoped read RLS. Privileged Storage and Auth admin calls use Secret Manager `SUPABASE_SERVICE_ROLE_KEY`, never shipped in the APK.
- **Log hygiene:** Exclude tokens, period dates, support text, and email addresses from logs.

## API and domain contract

| Route / Component | Target behavior |
|---|---|
| Auth gate (`/v1/*`) | Reject missing, malformed, expired, or wrong-project JWTs with `401`. |
| `GET/PUT /v1/onboarding`, `GET/PUT /v1/care/preferences` | Store optional last start and usual cycle length during setup, and hidden product categories. |
| `GET /v1/periods`, `PUT /v1/periods/{uuid}` | Return owner snapshot (`Cache-Control: no-store`, `403` when deletion is pending). Atomically create, edit, or tombstone with `expectedRevision`, serialized overlap validation, and `409` conflict state. |
| `GET /v1/forecast` | Timezone-independent calendar arithmetic with no fabricated dates. ONE confirmed start + stated usual cycle length → immediate estimate anchored to that date (no range). Neither history nor stated length → prompt for more information (`insufficient_history`). 1–2 completed intervals → early historical point estimate (no range). 3+ completed intervals (up to latest 6) → median (nearest day) + shortest-to-longest range. |
| `GET/POST /v1/shares`, `PATCH/DELETE /v1/shares/{id}`, `POST /v1/shares/redeem` | 256-bit single-display invite token (SHA-256 digest stored, 24h TTL, rate-limited). Separate opt-in switches (all default off): forecast view, support request (1–500 chars), and care suggestions consent. Atomic redeem enforces `partner_id <> owner_id`. |
| `GET /v1/shared/{id}` | Single-transaction active partner check (`Cache-Control: no-store`); strips historical anchor dates from partner forecast. Partner data is never persisted to disk. |
| `GET /v1/shared/{id}/care` | Separate endpoint (`Cache-Control: no-store`) returning up to 4 automatic care suggestions with external public Blinkit URLs (no cart integration claim) only when owner consent is enabled and an active confirmed start exists within 7 days. Clears immediately on period end, deletion, consent/share revocation, or 7-day expiry. |
| `POST /v1/exports`, `DELETE /v1/account` | Private 24-hour JSON export serialized against deletion. Fresh-auth deletion marks pending, blocks reads/writes, and purges DB, Storage, and Auth user (or defers `202` to the cleanup job). |
| Android client | Mandatory Auth gate, single-screen onboarding (may omit both confirmed start and usual cycle length), authenticated Cloud Run sync, verified App Links, and no fertility/ovulation UI. |

## Build, test, start, and deployment pointers

- **Backend (`backend/`, Node.js `>=22`):** Configuration schema lives in [backend/src/config.ts](backend/src/config.ts) with defaults in [backend/.env.example](backend/.env.example) (required: `DATABASE_URL`, `SUPABASE_URL`; Secret Manager-only for privileged cleanup: `SUPABASE_SERVICE_ROLE_KEY`).
  - Install: `npm ci`
  - Lint / typecheck: `npm run lint`
  - Build: `npm run build`
  - Test: `npm test`
  - Start API: `npm start`
  - Run cleanup job: `node dist/jobs/cleanup.js`
  - SQL migrations and storage audit: [backend/sql/](backend/sql/) (`001_private_schema.sql`, `002_least_privilege_roles.sql`, `003_audit_storage_policies.sql`, `004_care.sql`).
  - Cloud Build and Cloud Run manifests: [backend/deploy/](backend/deploy/) (`cloudbuild.yaml`, `cloudrun-service.yaml`, `cloudrun-cleanup-job.yaml`).
- **Android (`android/`, Android Studio JBR 25, Java 17 compile target):**
  - Build debug APK: `./gradlew :app:assembleDebug` (Windows: `.\gradlew.bat :app:assembleDebug`)
  - Unit tests: `./gradlew :app:testDebugUnitTest` (Windows: `.\gradlew.bat :app:testDebugUnitTest`)
  - Install and start: `./gradlew :app:installDebug` then `adb shell am start -n com.lunara.tracker/.MainActivity`

## Acceptance and verification boundaries

- **Two-build upgrade acceptance:** Install signed build N+1 over signed build N (same `applicationId` and signing key, higher `versionCode`) and verify auth session, synced records, preferences, and active shares survive without crash, data loss, or re-onboarding. Apply backward-compatible SQL migrations before Cloud Run canary rollout and verify rollback to the prior immutable digest.
- **Goals vs. evidence:** This document specifies target architecture and acceptance criteria, distinct from verified evidence in [reference/REFERENCE.md](reference/REFERENCE.md) (pre-auth source behavior and independent backend checks). Live cloud verification is pending.
