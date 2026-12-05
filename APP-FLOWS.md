# App flows

| Entry | Happy path | Recovery |
|---|---|---|
| First launch | Continue locally → Today → Log period → choose local calendar dates → save → Calendar. | Invalid end date stays in the editor with an inline explanation. |
| Forecast | Today → estimated window → explanation with interval count and observed variation. | With fewer than four starts show the logging prompt. If the predicted window has passed, ask for an updated log. |
| Sign in | Settings → email → enter Supabase OTP → preview local import → confirm → sync. | Preserve guest records on cancellation. Request a fresh code after expiry. Resolve conflicting dates before upload. |
| Owner shares | Sharing → choose fields → preview → invite → partner redeems → owner sees active connection. | Show pending invites separately. Allow cancellation, field edits and Stop sharing. Require online confirmation for revocation. |
| Partner joins | Open verified Android App Link → sign in → confirm → view permitted fields → refresh on foreground. | Expired or used invite offers a new invitation request. Offline or revoked access clears the view. Never persist partner data to disk. |
| Export and delete | Settings → create private export → download. Delete account → reauthenticate → confirm → purge. | Show pending deletion while cleanup retries. Explain that downloaded copies are under the recipient’s control. |

Today, Calendar and Sharing are the main destinations. Settings is accessible from Today. Sign-out clears account-scoped local records and tokens. Prompt about pending edits before clearing.
