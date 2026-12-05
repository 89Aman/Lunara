# App Flows

## Navigation and session rules

- **Authentication gate:** Owners and partners must authenticate with Supabase Auth (verified email OTP or active valid session) before opening onboarding, tracker, or shared screens. Guest mode and local guest-data import are excluded.
- **Owner destinations:** Today, Calendar, and Sharing, with Settings accessible from Today.
- **Partner view:** Read-only shared view refreshed on foreground and never persisted to disk.
- **Sign-out:** Clears account-scoped local cache and session tokens, prompting before discarding unsynced edits.

## Product flows

| Flow | Happy path | Edge cases and recovery |
|---|---|---|
| Sign-in (Owner & Partner) | Launch → enter email → complete Supabase OTP verification or restore valid session → route to owner onboarding (first run), Today (returning owner), or partner join/view (invite link). | Expired or invalid OTP offers a new code. Unverified accounts cannot bypass the gate. Network failure displays inline retry. |
| Single-screen onboarding (Owner) | Post-auth first run → single screen for optional confirmed start date and optional usual cycle length → finish → Today. Users may omit both during onboarding. | Omitting both fields is valid and opens Today with no fabricated dates. Invalid dates or lengths stay inline with an explanation. |
| Logging & Calendar (Owner) | Today → log confirmed start and optional end date → sync via API → Calendar shows solid and dotted markers with accessible text labels. | End date before start date stays inline. Overlapping period or revision conflict returns server state (`409`) for explicit resolution. |
| Forecast (Owner) | Today shows the next-start estimate and basis. ONE confirmed start + usual cycle length gives an immediate estimate anchored to that date (no range). 1–2 completed intervals show an early historical point estimate (no range). 3+ completed intervals (up to latest 6) show median plus descriptive range. | With neither history nor a stated usual cycle length (or no confirmed start), prompt for more information without fabricating dates. Past-due windows prompt for an updated log. Edits and deletes recompute immediately. |
| Owner sharing & consent | Sharing → toggle forecast view, owner-written support request, and automatic care suggestions consent (all off by default) → preview partner view → issue 24-hour invite link → view active connection after redemption. | Pending invites display separately from active connections. Owner can cancel pending invites, edit toggles, or stop sharing (requires online confirmation); revocation applies on the next partner read. |
| Partner join & care suggestions | Open verified Android App Link → complete Supabase Auth → `POST /v1/shares/redeem` → read permitted fields via `GET /v1/shared/{id}` and consent-gated suggestions (up to 4) via `GET /v1/shared/{id}/care` → tap opens public Blinkit URL externally. | Expired, revoked, or claimed invites prompt for a new invite. Offline or revoked state clears the partner view. Suggestions clear immediately on period end, deletion, consent/share revocation, or 7-day expiry; UI makes no claim of Blinkit cart integration. |
| Export & account deletion (Owner) | Settings → `POST /v1/exports` → download private 24-hour JSON export from `tracker-exports`. Delete account → fresh auth check → confirm → `DELETE /v1/account` → purge DB, Storage, and Auth user. | UI notes downloaded copies remain under user control. Deferred cleanup (`202`) blocks reads/writes and shows pending status while the cleanup job retries. |
| Two-build upgrade | Install signed build N+1 over signed build N → relaunch directly into authenticated state with preserved records and settings. | No forced re-onboarding, lost local preferences, or duplicate synced entries after upgrade. |

## Evidence and verification boundaries

Flows above define target product behavior and are distinct from verified evidence. Only pre-auth welcome and sign-in sheets were observed in [reference/REFERENCE.md](reference/REFERENCE.md); post-auth flows in the reference APK remain unverified.

Live cloud verification is pending.
