# Lunara

**Lunara** is a free, privacy-first Android cycle tracker, cycle-phase calendar, consent-based partner sharing app, and daily women's wellness companion.

## Features

- **Cycle & Period Tracking:** Log period starts, end dates, and past cycles with transparent, timezone-independent forecasts and no fabricated dates.
- **Fast Daily Check-In:** Record flow (with spotting tracked separately from a full period), pain intensity (0–4), moods, symptoms, custom tags, and private notes in a calm, progressive bottom sheet.
- **Irregular / PCOS Mode:** Turn off "period is late" countdowns and 2-day reminders, replacing them with gentle observed cycle ranges.
- **On-Device Pattern Insights & 1-Page Doctor Visit PDF:** Discover how symptoms align with cycle phases and export a clean 1-page Doctor Visit Summary PDF rendered locally on your phone with zero cloud upload.
- **Swipeable Cycle-Phase Calendar:** View Confirmed Period, Predicted Period, High Pregnancy Chance (optional), Follicular, Luteal, Spotting, and Daily Check-In indicators at a glance.
- **Consent-Based Partner Sharing:** Share a 24-hour single-use invite link with your partner. Control predicted window visibility, support notes, and optional care suggestions independently, or revoke access anytime.
- **Cosmos & Personal Type:** Read your daily horoscope, take the 22-question Personal Type quiz, and browse phase-aware women's wellness guides.
- **Minimal UI & Smooth Flows:** Pull-to-refresh on Today, preserved scroll state across tabs, swipeable calendar months, full-height bottom sheets, and subtle haptic feedback.

## Privacy & Security

- **App-Lock Protection:** Optional 4–6 digit PIN (salted PBKDF2-HMAC-SHA256, 120,000 iterations) and Android biometric unlock when returning to the app.
- **Encrypted Local Cache:** Session tokens, cached cycle history, daily logs, and App-Lock config are encrypted using Android Keystore AES-256-GCM.
- **Strict Partner Isolation:** Partner views never receive historical period dates, fertility dates, daily symptoms, or private notes, and stay in memory only.
- **Full Data Control:** Request a private 24-hour JSON export or permanently delete your account, database rows, and storage files at any time.

## Releases & Automation

Every push to `main` runs the automated GitHub Actions pipeline ([release.yml](.github/workflows/release.yml)):

1. Runs backend lint, build, and tests (when `backend/` changes) in parallel with Android unit tests and APK compilation.
2. Uses Gradle caching, configuration cache, and R8 minification/resource shrinking for fast, compact builds.
3. Generates plain-English release notes using an AI provider (`GEMINI_API_KEY` if set, otherwise free built-in GitHub Models via `GITHUB_TOKEN`, with a clean commit fallback).
4. Publishes a new GitHub Release with the APK and its `.sha256` checksum attached.

Optional GitHub repository secrets for signed release APKs and custom AI keys:
- `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`
- `GEMINI_API_KEY` (optional; defaults to GitHub Models)
- `LUNARA_API_BASE_URL`, `LUNARA_SUPABASE_URL`, `LUNARA_SUPABASE_ANON_KEY`, `LUNARA_APP_LINK_HOST`

## Download

Get the latest Android APK and SHA-256 checksum from [Releases](https://github.com/89Aman/Lunara/releases).
