# Free Android Period Tracker — Product Requirements Document (PRD)

## Product goals

An authenticated owner records period dates, views a transparent next-start estimate, and controls what an authenticated partner can see. Every feature in this release is free. All screens, copy, and assets are original.

Fertility, ovulation, and contraceptive guidance are excluded. Forecasts are planning estimates only.

## Requirements

| Area | Product goal | Acceptance criterion |
|---|---|---|
| Mandatory authentication | Require Supabase email verification or a valid Supabase session for both owner and partner roles. Exclude guest mode, optional sign-in, and local guest imports. | Unauthenticated launch shows sign-in only. Both roles verify email or restore a valid session before viewing tracker or shared screens. API routes reject missing, expired, or invalid JWTs with `401`. |
| Single-screen onboarding | Show one onboarding screen after first owner sign-in for an optional confirmed start date and an optional usual cycle length. Users may omit both during onboarding. | A new owner finishes onboarding with both fields, one field, or neither and enters Today without blocking errors or fabricated dates. |
| Quick logging and edits | Today opens with period logging. Calendar creates, edits, and deletes period records with accessible text labels for solid and dotted markers. | Owners log, edit, and delete confirmed starts and optional end dates. Authenticated sessions sync without duplicating records. |
| Transparent forecast | Compute timezone-independent calendar-date estimates without fabricated dates. ONE confirmed start plus a stated usual cycle length gives an immediate estimate anchored to that date (no range). With neither history nor a stated length, prompt for more information. With 1–2 completed intervals (2–3 starts), show an early historical point estimate (no range). With 3+ completed intervals (4+ starts, up to latest 6), show the median rounded to the nearest day plus the shortest-to-longest observed range. | Each history tier displays the matching estimate or prompt. No date is fabricated when required inputs are absent. Editing or deleting a start recomputes immediately. |
| Selective partner sharing | Provide separate owner switches for forecast view, owner-written support request, and automatic care suggestions. All default off. | Owner preview matches partner view. Partners cannot edit records or see historical dates. Revocation applies on the next read. |
| Consent-gated care suggestions | Serve up to 4 automatic care suggestions via `GET /v1/shared/{id}/care` only when owner consent is enabled and a confirmed period start is active within 7 days. | Unconfirmed or predicted dates never trigger suggestions. Period end, period deletion, consent or share revocation, or 7-day expiry clears suggestions on the next read. |
| Partner checkout handoff | Link each care suggestion to a public Blinkit product or search URL opened externally. Make no claim of Blinkit cart integration, API sync, or in-app checkout. | Tapping a suggestion opens a public Blinkit URL outside the app. Copy states checkout happens externally on Blinkit. |
| Data control | Support sign-out, share revocation, private 24-hour JSON export in Supabase Storage, and fresh-auth account deletion. | Exports live under the owner's UUID in private Storage and expire after 24 hours. Account deletion blocks reads/writes immediately and purges DB rows, Storage objects, and the Auth user. |
| Two-build upgrade acceptance | Preserve user state across consecutive signed releases. | Upgrading in place from signed build N to build N+1 (higher `versionCode`, same `applicationId` and signing key) retains auth session, synced records, and settings without crash, data loss, or re-onboarding. |

### Forecast evaluation policy

Evaluate forecast quality via chronological backtesting, tracking median absolute error, observed window coverage, and window width together. Use synthetic fixtures for deterministic correctness tests and separately approved representative data for accuracy checks.

## Evidence and verification boundaries

Requirements above state product goals and are distinct from verified runtime evidence. Reference observations in [reference/REFERENCE.md](reference/REFERENCE.md) verified only pre-auth cold launch and sign-in options on `com.stardust.app` v5.30.0 (build 2692); post-auth logging, calendar edits, forecasts, and partner sharing were not verified in the reference app.

Live cloud verification is pending.
