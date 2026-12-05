# Stardust reference observations

## Source and environment

The supplied four-split archive has SHA-256 `DBC9CE2AAE1A00C0A81E94636323A2F22AF65DCAAD1DC1E238C42A78CB6B1B0B`. Android aapt2 identified package `com.stardust.app`, version 5.30.0, build 2692 and target SDK 36. All four original APKs installed successfully on the API 37 Medium Phone emulator with ARM64 translation. The application launched using its declared splash activity.

## Runtime observations

| Interaction | Evidence |
|---|---|
| Cold launch reaches a dark purple welcome screen. A multicolored lunar motif sits near the top, a centered wordmark fills the middle, and the bottom offers Google signup and existing account login. | [Welcome](welcome.png) |
| Tapping existing account login opens an indigo bottom sheet with rounded corners, a drag handle and a star animation. | [Login loading](signin.png) |
| The settled form offers Apple, Google, phone or email authentication, a create-account link, and terms and privacy links. | [Sign-in options](signin-form.png) |

The images are reference captures. The independent app uses its own names, artwork and identity provider.

## Baseline acceptance

1. Replay a fresh launch and compare the ordering, placement and accessibility of the primary and returning-user actions.
2. Follow the returning-user action and verify the transition to the independent app’s identity provider. Document any substituted login method.
3. With a dedicated test account, record a synthetic period, open the calendar, correct the start and reopen the application. Compare saved dates and the displayed forecast before and after.
4. With two dedicated test accounts, create and accept an invitation. Compare the recipient view before and after revocation.

Steps 1 and 2 were observed in the supplied reference. Steps 3 and 4 remain pending for the original app because an authenticated test account was unavailable. Static resources include cycle-phase and cycle-disruptor drawables. They give no runtime evidence of calendar behavior, sharing permissions or the prediction formula. The REA JADX provider lacked its configured JAR. Archive inspection, aapt2 and direct emulator observations supplied the evidence above.

## Independent backend integration checks

The customized service’s compiled PostgreSQL repository was exercised with the restricted API login on a disposable PostgreSQL 17 database. The fixture supplied minimal Supabase Auth and Storage schema definitions and applied all four project SQL scripts. It used synthetic accounts, period dates and invite tokens.

All 16 checks passed. Onboarding accepted an omitted start. A care-only invitation allowed exactly one redemption across parallel requests. Before an actual start, care was inactive. Saving a start made three catalog products visible to the linked partner and denied an unrelated account. A partner could still see care at 23:59:59 on the last eligible day in Asia/Kolkata, and the first second of day eight returned inactive. Hiding a category removed its product. Ending the period cleared care, revocation denied the next read, and a pending-deletion marker blocked subsequent owner reads and writes.

The restricted-role period insert, export snapshot and deletion-marker operations were also exercised. These checks cover database behavior with Auth/Storage fixtures. External email delivery, Storage uploads, Blinkit checkout and Cloud Run deployment require separate end-to-end verification.
