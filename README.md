# Nyali Phone

*Magyar leírás: [README.hu.md](README.hu.md)*

A small personal Android dialer (default phone app) with a Hungarian UI, a contact search that
actually finds people, and caller context on the call screen. Version 0.3.0, sideload only.

## Features

- **Default phone app**: requests the dialer role (`RoleManager.ROLE_DIALER`), handles `ACTION_DIAL`
  and `tel:` links, and implements an `InCallService` with its own call screen: answer, reject,
  hang up, mute, speaker, in-call keypad (DTMF). The incoming call screen shows over the lock
  screen, and a full-screen-intent `CallStyle` notification is posted for incoming calls.
  Outgoing calls go through `TelecomManager.placeCall`. Ringing is left to the system (Telecom).
- **Contact search**: matches given and family name in either order, any word prefix,
  accent-insensitive (`csoti` finds `Csóti`, `ő`/`ű` folded), organization and notes, and phone
  numbers (digits only, `+36` / `0036` / `06` treated as equal).
- **T9 on the keypad**: Hungarian letters folded to keys (á→2, é→3, í→4, ó/ö/ő→6, ú/ü/ű→8),
  matches the start of any name word, words joined in either name order, joined initials, and
  number substrings. Ranking: word-start matches, then starred, then call frequency, then
  Hungarian alphabetical order (`Collator` for `hu`).
- **Caller context** on the call screen, loaded asynchronously: name, initial avatar, company,
  last related calendar event (90 days back) and next one (60 days ahead), matched by attendee
  email or by the family name in the title/description, and the last SMS with that number
  (date, direction, first 120 characters). Unknown numbers show the formatted number and
  "nem ismert".
- **Calendar match by phone number**: phone-number-like runs in an event's title, description or
  location ("+36 20 ...", "06-20/...", "0036...", 8-9 significant digits; dates, times, prices and
  short ids are ignored) are compared with the caller's number. Works for unknown callers too
  ("Naptárban szerepel ez a szám"); for known contacts it is merged with the email/name matches,
  each event shown once with its strongest reason (number > email > name), location included.
- **Contacts management**: long-press a contact (list, favorites, recents, T9 results) for Hívás,
  SMS, Részletek, Szerkesztés, Törlés. Editing and creating use the system contact editor; "+" on
  the Contacts tab and "Mentés névjegyként" for unknown numbers (Recents long-press, Keypad).
  Deleting happens in the app after a confirmation dialog.
- **A-Z rail** on the Contacts tab with sticky letter headers, a big letter bubble while dragging
  and a haptic tick per letter. Accented letters sit under their base letter; Hungarian digraphs
  (CS, GY, LY, NY, SZ, TY, ZS) get their own entry only when the device's sort order keeps them as a
  separate block after the base letter (checked on the actual sorted list), so rail and list agree.
- **Glass call screen**: blurred caller photo (or a gradient from the initial colour) behind a dark
  scrim, frosted cards for company / events / SMS, large round translucent answer and decline
  buttons (the answer button also answers on swipe-up). Scrim and card alphas are checked in unit
  tests for at least 4.5:1 contrast of white text over a pure white photo.
- **Contact photos** everywhere (lists, recents, call screen, notification), loaded asynchronously
  with a small in-memory LRU cache; coloured initial circle when there is no photo.
- **Tabs**: Favorites (grid of large photos; tap calls, long-press opens the contact), Recents
  (grouped call log), Contacts (search), Keypad (T9).
- Light and dark theme follow the system (dynamic colour on Android 12+).

The search and matching logic is plain Kotlin in `app/src/main/java/hu/jozsi/phone/search/`
with JVM unit tests in `app/src/test/`.

An extension point `CallerInsightProvider` (`data/CallerInsightProvider.kt`) exists for an
external caller lookup; the shipped implementation is a no-op and the app makes no network calls.

## Permissions and why

| Permission | Used for |
|---|---|
| READ_CONTACTS | names, search, caller name on the call screen |
| WRITE_CONTACTS | deleting a contact only; asked the first time you delete |
| READ_CALL_LOG | Recents tab, frequency ranking |
| CALL_PHONE | placing calls |
| READ_PHONE_STATE | telephony state for the dialer role |
| ANSWER_PHONE_CALLS | answering from the notification |
| READ_CALENDAR | last / next related event on the call screen |
| READ_SMS | last SMS with the caller |
| POST_NOTIFICATIONS | incoming / ongoing call notification |
| USE_FULL_SCREEN_INTENT | incoming call screen over the lock screen |

Every permission is optional: a denied one turns its feature off and shows a short Hungarian hint.

## Build

Requirements: Android SDK (platform 36, build-tools 36), JDK 21 for Gradle.

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk  (arm64-v8a only)
```

`local.properties` must point `sdk.dir` at your SDK.

## Install and set as default dialer

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open the app: the first-run screen asks for (1) the default phone app role, (2) the runtime
permissions and (3) the full-screen incoming call permission (Android 14+). The role can also be
changed later in system Settings → Apps → Default apps → Phone app.

## Xiaomi / HyperOS

On Xiaomi phones the call screen over the lock screen also needs MIUI's own permissions. The
setup screen has a button that opens the MIUI permission editor (falls back to App info). The menu
names below are approximate and may differ between HyperOS versions and languages:

- Other permissions → Show on Lock screen
- Other permissions → Display pop-up windows while running in the background
- Possibly also: Autostart on, Battery saver → No restrictions, and lock-screen / floating
  notifications enabled for the "Bejövő hívások" channel.

The incoming call screen is started directly from the `InCallService`; the full-screen-intent
notification remains as a fallback.

## Known limits (0.3.0)

- Tested so far on one Xiaomi phone (HyperOS): setup, dialer role, search and T9. Call handling
  (answering, lock screen, speaker), the calendar number match and contact editing are still being tested.
- No conference/merge/swap UI; with two calls the screen focuses the ringing one, then the active one.
- No Bluetooth route picker (speaker toggles between speaker and the best non-speaker route).
- No call blocking, voicemail, call recording, video calls. Contact editing uses the system contact editor.
- SMS lookup needs READ_SMS; some OEM builds restrict SMS access for non-SMS apps.
- Debug-signed build only.

## License

MIT, see `LICENSE`.
