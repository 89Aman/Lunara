# Lunara Privacy Policy

**Effective Date:** December 7, 2026

This Privacy Policy explains what data Lunara collects, how it is stored and used, and the controls you have.

## 1. Data We Collect and Where It Lives

### A. Account and Synced Cycle Data (Backend Database)
Stored in our Supabase PostgreSQL database with row-level security and least-privilege access controls:
- **Account identifier & email:** Used for authentication and account deletion verification.
- **Cycle records:** Period start and end dates, revision numbers, and deletion flags.
- **Daily logs:** Flow level, pain level, mood and symptom selections, custom tags, optional notes, and log dates.
- **Cycle preferences:** Usual cycle length, Irregular/PCOS Mode setting, and IANA timezone.
- **Care & Partner sharing:** Hidden care product categories, active partner share links, share visibility flags (forecast window, care suggestions), and optional support requests.

### B. Local-Only Encrypted Data (Your Android Device)
Stored locally on your device using Android DataStore encrypted with an **Android Keystore AES-256-GCM** key:
- **Personal profile:** Display name, birthday, birth location, preferred language, and optional Cosmos personality quiz title/answers.
- **Daily horoscope cache:** Cached daily reading for your sign.
- **App Lock PIN:** If you enable App Lock, your 4–6 digit PIN is never stored in plaintext. It is hashed locally using **PBKDF2WithHmacSHA256** (120,000 iterations with a random salt). Biometric unlock uses Android's native `BiometricPrompt` / device credentials.

### C. Feedback and Bug Reports (Optional)
If you choose to submit feedback or use "Shake to send feedback", your category, message, and optional screenshot (if you toggle it on) are uploaded to a private Supabase Storage feedback bucket.

## 2. Lumi AI Companion & Opt-In Cycle Context
- **Opt-in cycle-phase sharing (default OFF):** By default, Lumi does **not** receive your cycle data. If you turn on the "Share cycle phase" toggle in Lumi, only a minimal summary (current cycle phase, cycle day, whether Irregular/PCOS Mode is active, and delayed-period day count if applicable) is sent with your message. Lunara **never** sends your full period history, daily notes, or personal profile to Lumi.
- **Ephemeral server chat sessions:** Lumi chat history is kept only in server memory for your active session (maximum 10 turns, automatically expired after 30 minutes of inactivity) and is cleared when you sign out or start a new chat.
- **Zero chat-content logging:** The Lunara backend does not log the contents of your Lumi chat messages.
- **AI provider processing:** Messages you send to Lumi are transmitted to the configured AI provider (such as Google Gemini, OpenRouter, Groq, or a configured Ollama instance) solely to generate a reply.

## 3. Data Exports
- **1-Page Doctor Visit PDF:** Generated locally on your device for you to save or share directly.
- **24-Hour JSON Export:** Created on request and stored in a private Supabase Storage bucket for 24 hours, after which expired exports are cleaned up.

## 4. Account Deletion
You can delete your account from **Settings → Delete Account & Data**. Deletion requires fresh email verification and permanently revokes all partner shares and purges your period records, daily logs, exports, and account.

## 5. Security Practices
- All network traffic between the app, our Google Cloud Run API, Supabase, and AI providers uses HTTPS/TLS in transit.
- Sensitive API responses include `Cache-Control: no-store`.
- Lunara is a personal wellness app and is **not** HIPAA-covered or certified under medical device regulations. While we encrypt local session/profile state via Android Keystore and enforce database access controls, we do not claim end-to-end (zero-knowledge) server encryption.

## 6. Third-Party Links
Care suggestions may link to external merchants such as Blinkit (`blinkit.com`). Leaving Lunara to visit an external link is subject to that third party's privacy policy.
