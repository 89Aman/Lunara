# Free Android period tracker

## Product outcome

A tracker owner can record a period offline, understand when the next one might start, and decide exactly what a partner can see. Every feature in the first release is free. The design uses original screens, copy and assets.

| User need | Release requirement | Acceptance criterion |
|---|---|---|
| Quick logging | Today opens with Log period. Calendar supports corrections and deletion. | A guest can enter past dates, restart offline and recover the same history. Solid and dotted calendar treatments have accessible text labels. |
| Understand the forecast | Show an estimated start window and the number of observed cycles used. | Editing a start date immediately recomputes the estimate. With insufficient history, show how many more starts are needed. |
| Keep history across devices | Optional email-code sign-in and explicit guest-data import. | A second device restores the same dates. Retrying import creates no duplicates. |
| Share selectively | Offer separate switches for the forecast and an owner-written support request. Both start off. | Preview exactly matches the recipient view. A partner cannot edit records or read historical dates. |
| Control personal data | Support sign-out, revocation, private JSON export and account deletion. | Revocation takes effect on the next read. Account deletion removes database rows and stored exports. |

The forecast is an estimate for planning. Fertility and contraceptive guidance are outside this release. Evaluate forecast quality by chronological backtesting, recording median absolute error, observed window coverage and width together. Use synthetic fixtures for correctness and separately approved, representative data for accuracy evaluation.
