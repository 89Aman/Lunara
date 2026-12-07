# Lunara Terms of Service

**Effective Date:** December 7, 2026

By using the Lunara Android application and its related backend services ("Lunara"), you agree to these Terms of Service. If you do not agree, do not use Lunara.

## 1. Eligibility and Account Rules
- You must provide a valid email address to create and verify your account. You are responsible for keeping access to your email account and device secure.
- You may use Lunara as an **Owner** (tracking your own cycle) or as a **Partner** (viewing a shared summary using an invite code or link created by an Owner).
- You must not misuse Lunara, attempt to bypass authentication or rate limits, scrape or probe backend endpoints, or access another user's data without an active share invitation.

## 2. Wellness Purpose and Health Disclaimer
- Lunara is a personal cycle-tracking and wellness companion. It is **not** a medical device and does **not** provide medical advice, diagnosis, treatment, or contraception.
- Cycle predictions, ovulation estimates, and fertility phase indicators are mathematical estimates based on your logged dates and preferences. They must not be used to prevent or achieve pregnancy.
- Read our [Medical Disclaimer](./MEDICAL_DISCLAIMER.md) for full details.

## 3. Lumi AI Companion Limitations
- Lumi is an informational AI wellness companion. Lumi's responses are generated automatically by configured third-party or self-hosted AI models and may be inaccurate, incomplete, or unsuitable for your specific situation.
- Lumi does not diagnose conditions, prescribe medication, or replace a qualified healthcare professional.
- If you experience severe pelvic pain, heavy soaking bleeding, fainting, high fever, or any medical emergency, stop using the app and seek immediate medical care.

## 4. Partner Sharing
- Owners control whether partner sharing is active, whether forecast windows or care items are visible, and when to revoke a share.
- Partners only receive limited, read-only cycle summaries and care suggestions; they cannot edit an Owner's records.

## 5. Third-Party Services
Lunara relies on third-party infrastructure and external services to operate:
- **Supabase:** Authentication (email verification/OTP) and PostgreSQL database storage, plus private storage buckets for temporary JSON exports and optional bug/feedback reports.
- **Google Cloud Platform (GCP):** Cloud Run hosting for the Lunara backend API.
- **Configured AI Providers:** When you chat with Lumi, your prompt (and, only if you opt in, your current cycle phase summary) is sent to the active AI provider configured by the backend (such as Google Gemini, OpenRouter, Groq, or an administrator-configured Ollama instance).
- **Blinkit Links:** Care suggestions may include external product links to Blinkit (`blinkit.com`). Lunara does not process purchases, fulfill orders, or guarantee product availability or pricing on Blinkit. External websites are governed by their own terms and privacy policies.

## 6. Data Export and Account Deletion
- You can export your cycle records as a 1-page Doctor Visit PDF on your device or request a 24-hour JSON export stored in a private storage bucket.
- You can permanently delete your account from Settings after completing fresh email verification. Account deletion revokes all partner shares and purges your period records, daily logs, exports, and account.

## 7. Availability and Changes
- Lunara is provided "as is" and "as available" without warranties of uninterrupted availability or error-free operation.
- We may update these Terms or discontinue features at any time. Continued use of Lunara after updates means you accept the revised Terms.
