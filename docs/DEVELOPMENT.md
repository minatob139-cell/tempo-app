# Vektor: developer notes

Technical notes for working on Vektor. The user-facing guide is the [README](../README.md).

## Build and release
- **Pull requests into `main`** run `.github/workflows/check.yml`: unit tests, a debug build and the layout screenshots. No release.
- **Every push to `main`** runs `.github/workflows/build.yml`: unit tests, a signed release APK and a new GitHub Release *Vektor (build N)*. So only merge to `main` when you want a new version on the phone.
- Local build: `./gradlew testDebugUnitTest assembleDebug` (needs the Android SDK). Layout screenshots: add `-PlayoutShots`; the images land in `app/build/reports/paparazzi/`.

## Signing key (never commit it)
Releases are signed with a permanent key so updates install over each other. It is stored only as two GitHub secrets (Settings → Secrets and variables → Actions):
- `TEMPO_KEYSTORE_BASE64`: the keystore file, base64-encoded.
- `TEMPO_KEY_PASSWORD`: its password (alias `tempo`).

The workflow restores it to `keystore/tempo.jks` during the build only. Without the secrets the APK is signed with a debug key, which will not install over the current app. Keep a private copy of the keystore and password outside GitHub: if they are lost, the next version cannot update the installed app.

## Code layout
```
app/src/main/java/com/tempo/planner/
  core/       Pure Kotlin, unit-tested: Model (entries, repeats, Schedule), VoiceParser (EN/EL),
              Assistant, ReadBack, GamePlan, Commitments (promises), DayModes (wrap, quiet, countdown, birthdays), Fold,
              Dial, DayLine, QuickAdd, Voices, News/NewsFetcher, BackupCrypto, Privacy,
              Calling ("call Maria", Greek ⇄ English name matching)
  data/       Repo (JSON storage + settings), EntryJson, BackupFile, SecurityPrefs, NewsStore
  calls/      PhoneCalls (reads contacts only when asked, dials or opens the dialler)
  reminders/  Reminders (alarms), Receivers, Notifications
  speech/     Dictation (in-app speech recognition), Speaker (text-to-speech)
  ui/         MainActivity, MainViewModel, Screens (main, cover, assistant), SettingsScreen,
              EntryForm, Components, DayTimeline, DayExtras, QuickAddSheet, SwipeRow, NewsCard, PromisesScreen, SmartModesUi, BackupUi, AppLock, Theme
  widget/     TempoWidget (next appointment + mic)
app/src/test/ Unit tests for core and data, plus LayoutSnapshots (screens at Flip6 sizes)
```
Rule of thumb: new behaviour goes into `core/` with tests in `app/src/test`.

New voice command? Add an example to `core/VoiceCommands.kt` (the in-app *Voice commands* list). `VoiceCommandsTest` checks that every example, in English and Greek, reaches the right intent, and fails if a command type has no example.

---

## Layout checks (Flip6 sizes)

The layout is checked on the Flip6's tall main screen (about 393 × 960 dp) and the small cover screen (about 360 × 374 dp), with display zoom in and out, font size 100 %, 130 % and 200 %, landscape, long Greek titles and the widget at several sizes. Every pull request renders all screens in these setups (Paparazzi screenshot tests in `app/src/test/.../ui/LayoutSnapshots.kt`) and uploads them as the `layout-screenshots` artifact.

- Times and weekday labels never break onto two lines; long titles end with "…".
- On the cover screen the Type, mic and Today buttons always stay on screen; with very large fonts, Today shows just the count.
- The Day view's day strip (DayTimeline, geometry in core/DayLine) is short, so it shows in landscape too. The news line uses NewsStore.top(): saved headlines, downloaded again at most every 2 hours, News on only.
- Half-folded (Flex mode), the screen keeps its normal layout; the mic and the Add / EN-ΕΛ bar sit on the lower half, within thumb reach.

---

## Morning headlines: how they stay safe

With **Settings → News in the briefing** on (default), the briefing brings **3 economy and 3 world headlines**, one per outlet: BBC, Financial Times, CNBC, The Guardian, DW (economy) and BBC, Al Jazeera, DW, France 24, NPR (world). Tap one to read it in your browser.

How it stays safe:
- **Only these feeds**, hardcoded in `core/News.kt` (`NewsSources`). Any other address, also after a redirect, is refused.
- **HTTPS only**: unencrypted traffic is blocked for the whole app (`res/xml/network_security_config.xml`), and only the phone's built-in certificates are trusted.
- **Text only**: just titles and https links are kept. Feeds with DTD/ENTITY declarations are refused before parsing. 1 MB, 40-item and 200-character limits.
- **Nothing about you is sent**: no account, cookies, trackers or ads.
- **Never blocks the briefing**: short timeouts; without internet you get the briefing without news (or this morning's saved headlines).
- Switch it off and Vektor never goes online.

Check that the feeds still work: `TEMPO_LIVE_FEEDS=1 ./gradlew testDebugUnitTest --tests '*LiveFeedsTest*'`.

---

## Calls

- `core/Calling.kt` turns a name into a sound key (`key()`), so «Νίκος», Nikos and Nickos meet; Greek case endings are dropped for comparison (Νίκο, Νίκου, της Μαρίας). A small nickname table adds George = Γιώργος, Mum = Μαμά and similar. Every word said must fit a word of the contact; a first name beats a surname that sounds the same; near misses ("Marina" for "Maria") are only offered with "Shall I call…?".
- A time or a day in the request makes it a reminder, not a call ("call the bank on Friday"). «Πάρε τη Μαρία» is "loose" (it can also mean take/buy): if no contact fits, it's understood as a normal request.
- READ_CONTACTS is asked the first time you ask to call someone, CALL_PHONE the first time a call is placed (once). Without CALL_PHONE the dialler opens with the number filled in.
- Reminder notifications whose title is a call get a **Call** button (`Notifications.callAction`).
- Messages: `core/Messaging.kt` parses "text Maria …" / «στείλε μήνυμα στη Μαρία ότι …». Without a split word ("that", «ότι»), the name is the longest start (up to 3 words) that is a contact. Every message is read back and waits for a yes or Send. SMS via SmsManager (SEND_SMS asked once; otherwise Messages opens prefilled). WhatsApp: `wa.me/<number>?text=` (Greek numbers without a country code get +30). Viber: `viber://forward?text=` (Viber can't be pointed at a person).

---

## How reminders work

- One exact alarm per entry for its **next** reminder; when it fires, the notification is posted and the following occurrence is armed.
- High-importance "Reminders" channel: sound + vibration, shown on the lock and cover screens, with **Done** and **Snooze 10 min**. Your sound, vibration and Do-Not-Disturb settings still apply.
- Restored after a restart, app update, time or time-zone change, and whenever you open the app.


---

## Notes
- The app's internal id stays `com.tempo.planner` (the old name Tempo) so updates install over the existing app and keep its data. Code packages and the `.tempo` backup extension also keep the old name.
- Releases are tagged `build-N`; Android checks `versionCode` in `app/build.gradle.kts`, so raise it with every release.
- The cloud sandbox used for development cannot download from Google Maven, so Android builds run only in GitHub Actions. Actions artifacts can't be downloaded there either; layout screenshots for the branch `claude/project-thread-wsglk5` are pushed to the `layout-shots` branch by `.github/workflows/layout-shots.yml`.
