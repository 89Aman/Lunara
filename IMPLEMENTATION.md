# Implementation plan

## Architecture and trust boundaries

Android keeps owner dates in an encrypted local database and protects credentials with Android Keystore. Supabase Auth handles email OTP and refresh. The mobile client sends its access token to an HTTPS Cloud Run API. Allow network invocation of that service and verify the Supabase asymmetric JWT signature, issuer, authenticated audience, expiry and subject on every data route using the project JWKS. Derive the acting user from the verified subject.

Supabase Postgres holds the private tracker schema outside the Data API exposed schemas. Provision a dedicated Cloud Run SQL login with schema usage and only the required table privileges. Every owner query includes the verified owner ID. The partner endpoint projects only permitted fields in one transaction. Configure a bounded pool via the Supabase pooler. Supabase Storage holds private exports under owner UUID/random UUID.json. Use a dedicated privileged worker for Auth administration and Storage writes. Audit existing Storage policies for overly broad reads. Never put privileged secrets in the APK.

## API contract

| Route | Behavior |
|---|---|
| GET /v1/periods | Return an owner snapshot including revisions and tombstones. |
| PUT /v1/periods/{uuid} | Client-generated UUID, expected revision and local dates. Atomically create, edit or tombstone. Return current row on a revision conflict. |
| GET /v1/forecast | Compute from the latest seven confirmed starts. Require three completed intervals. Add median interval (rounded to nearest day) to latest start. Use shortest and longest observed intervals as descriptive window bounds. |
| POST /v1/shares | Verify at least one field selected. Return a random 256-bit token once. Store its SHA-256 digest and 24-hour expiration. |
| POST /v1/shares/redeem | Atomically assign verified partner where digest matches, invite unclaimed, unexpired, active and owner differs. |
| PATCH or DELETE /v1/shares/{id} | Owner changes allowed fields or revokes. Partner may leave. Recheck authorization on every read. |
| GET /v1/shared/{id} | Match active partner and owner deletion status. Compute allowed forecast from current dates. Send Cache-Control: no-store. |
| POST /v1/exports | Serialize authenticated owner history to private Storage. Return object path for owner-authenticated download. Expire objects after 24 hours. |
| DELETE /v1/account | Require fresh authentication. Mark deletion pending, block subsequent reads and writes, delete Storage objects then Auth user. Retry until complete. |

## Build sequence and release gates

1. Establish separate staging and production Supabase and GCP projects. Apply schema.sql in staging. Configure OTP, email delivery, asymmetric signing and Android App Links. Verify an expired token and a token from another project both receive 401.
2. Build Today and Calendar with an offline mutation queue. Serialize overlapping-period validation per owner. Retain stable IDs across retries. On conflict fetch current state, acknowledge identical changes or offer explicit resolution. Gate on airplane-mode edits, reconnect and simultaneous edits from two devices.
3. Implement the same forecast specification locally and in the API. Share fixtures for uneven intervals, leap days, edits and deletions. Use date arithmetic independent of timezone. Gate on matching results across clients and API.
4. Build invitation preview, acceptance and revocation. Rate-limit issuance and redemption. Exclude tokens, dates, support text and emails from logs. Gate on concurrent redemption, unrelated-account reads, revoked links and offline partner screens.
5. Add exports and deletion. A scheduled Cloud Run Job retries pending purges and removes expired exports through the Storage API. Serialize export generation with deletion per owner. Test interrupted cleanup, empty exports and cross-account download denial.
6. Build the backend container in Cloud Build, push to Artifact Registry and deploy an immutable image digest to Cloud Run. Store SQL credentials and worker secrets in Secret Manager with separate runtime identities. Choose adjacent regions after confirming data residency. Limit instance count to fit the database connection budget. Alert on error rate, latency and failed cleanup jobs.
7. Run the complete two-device journey in staging. Apply backward-compatible migrations before routing production traffic to a new revision. Canary the revision, verify sign-in, sync, forecasts and revocation, then promote or route traffic back to the prior digest.

## Integration references

[Supabase JWT verification](https://supabase.com/docs/guides/auth/jwts) · [Supabase Storage access control](https://supabase.com/docs/guides/storage/security/access-control) · [Cloud Run public invocation](https://cloud.google.com/run/docs/authenticating/public)

