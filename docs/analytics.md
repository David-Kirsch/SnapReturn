# Analytics events

All events go through `presentation/utils/AnalyticsManager.kt` (Firebase Analytics / GA4).
Never log user-entered text (questions, item names, emails) as a parameter.

## Screens (`screen_view`, `screen_name`)
Automatic screen reporting is off (manifest), so every `screen_view` is one of:
- Bottom-nav tabs, logged by `HomeScreen`: `tab_home`, `tab_tasks`, `tab_scan`, `tab_wishlist`, `tab_settings`, `tab_stores`
- NavHost routes, logged by `AppNavigation` in `MainActivity`: `splash`, `onboarding_1`, `onboarding_2`, `onboarding_gesture`, `onboarding_3`, `insights`, `assistant_chat`, `help_faq`, `report_issue`, `meet_the_creator`, `email_auth`

## Onboarding
| Event | Params |
|---|---|
| `onboarding_started` | `type`: first_run / replay |
| `onboarding_step_viewed` | `step` (1-4), `step_name` (route), `type` |
| `onboarding_completed` | `calendar_granted` (bool), `type` |

## Scan funnel
| Event | Params | When |
|---|---|---|
| `scan_started` | `method`: camera / gallery | Scanner or photo picker opened |
| `scan_canceled` | `method` | Closed without capturing |
| `receipt_scanned` | `success`, `method`, `merchant` | OCR/parsing finished |
| `item_selection_canceled` | | Backed out of item selection |
| `receipt_saved` | `item_count` | Selected items saved |
| `receipt_save_failed` | | Save failed |
| `receipt_manual_added` | | Manual entry saved |
| `first_item_added` | `method`: scan / manual, `item_count` | **Once per install** — activation event |

## Items
`item_detail_opened` (`source`: list / deep_link / price_drop / shared_link), `item_edit_opened`, `item_edited`,
`item_marked_returned`, `item_return_reverted`, `item_deleted`, `warranty_detail_opened`, `warranty_lookup`, `item_match_reset`

## AI assistant
`assistant_notice_accepted`, `assistant_question_sent` (`source`: typed / suggestion), `assistant_answer_received`,
`assistant_error` (`reason`: daily_limit / error), `assistant_reply_rated` (`rating`: up / down / cleared),
`assistant_reply_reported` (`reason`), `assistant_chat_cleared`

## Account
- `login` (`method`: google / email / other) — a guest switched to a permanent account (not fired for restored sessions)
- `sign_out` — a signed-in user went back to being a guest (also fires after account deletion)
- User property `account_type`: guest / signed_in
- User property `build_type`: debug / release — exclude `debug` to keep your own test installs (and reinstalls) out of reports

## Internal (developer) traffic
**Your own phones (release builds):** analytics is never switched on at all. Collection is off in the manifest
and `AnalyticsManager.startCollection()` turns it on at startup unless the phone's ID is in
`AnalyticsManager.INTERNAL_DEVICE_IDS`. The ID survives reinstalls (only a factory reset changes it), so even
a fresh install's first launch sends nothing. To add a phone: install the release build, Settings → App Info →
tap **Version** 7 times (shows and copies the Device ID), add it to the list, ship.

**Everything else from you:** every event from your own installs carries `traffic_type = internal` (a default event parameter), and the GA4
**Internal traffic** data filter drops them. An install counts as internal when any of these is true:
- it's a debug build
- the hidden toggle is on: Settings → App Info → tap **Version** 7 times (7 more to turn it off; resets on reinstall)
- it's signed in with an account in `AnalyticsManager.INTERNAL_ACCOUNT_EMAILS`

The user property `internal_user` records why (`debug_build` / `device_toggle` / `internal_account` / `no`).

## Monetization
`paywall_opened` (`source`: home / scan / settings / store_policies / wishlist, `tier`), `regwall_shown`,
`regwall_create_account_clicked`, `subscription_option_clicked`, `trial_started`, `billing_flow_canceled`,
`locked_policy_tapped`, `search` (store policies)

## Other
- `app_opened` is logged from `Application.onCreate()`, so it also fires when the process starts in the
  background (reminder worker, push messages). Use `session_start` to count real opens.

## GA4 setup (one-time, in the console)
1. Admin → Events → mark `first_item_added` as a **key event**; optionally `onboarding_completed` and `receipt_saved`.
2. Admin → Custom definitions → create event-scoped dimensions for the params you want to break down by:
   `method`, `source`, `step`, `step_name`, `type`, `success`, `reason`, `rating`, `calendar_granted`, and a
   user-scoped dimensions for `account_type` and `build_type`. (Params aren't reportable until registered; not retroactive.)
3. Explore → Funnel exploration: `first_open` → `onboarding_completed` → `scan_started` → `receipt_scanned` (success = true) → `receipt_saved`.
4. Google Ads: Tools → Data manager → link Firebase, then import `first_item_added` as a conversion.
