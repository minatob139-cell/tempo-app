# Vektor: personal voice scheduler for the Galaxy Z Flip6

Version 0.3.0 · Kotlin + Jetpack Compose · Android 8.0+ (made for Android 14–16 / One UI 6.1–8)

Vektor (called Tempo until v0.2) is a private, voice-first planner. You talk to it in English or Greek, it writes the appointment or task, reminds you on time and reads your day back to you. It keeps its **own schedule on the phone** (no Google, Outlook or Samsung Calendar sync, no account) and is built for one person's daily use, not for sale.

The app's internal id stays `com.tempo.planner`, so every new version installs over the old one and keeps your data.

---

## 1. Install and update

Every change that reaches the `main` branch is built automatically by GitHub Actions and published as a **Release**.

1. On the phone, open **github.com/minatob139-cell/tempo-app/releases** and take the newest *Vektor (build N)*.
2. Tap **app-release.apk**, then **Install**. The first time, Android asks you to allow "Install unknown apps" for your browser or My Files.
3. To update later, do the same with the newer release. It installs over the current app; your schedule and settings stay.

Updates install over each other only because every release is signed with the same permanent key (see section 8). Never uninstall to "fix" an update: uninstalling deletes the schedule. Make a backup first (section 5).

---

## 2. First-run setup on the Flip6 (2 minutes)

1. Open Vektor → **Allow notifications**.
2. Tap the orange mic → **Allow microphone**.
3. **Settings → Phone setup** should be all green. Tap **Fix** / **Allow** on anything amber. **Battery: unrestricted** matters most on Samsung; also add Vektor under **Settings → Battery → Background usage limits → Never sleeping apps**.
4. **Speech:** Vektor uses the phone's speech service. For Greek: **Google app → Settings → Voice → Languages** → add Ελληνικά. Offline speech packs for English and Greek make it faster.
5. **Greek voice for read-backs:** Settings → **Voice** → *Get voices* → install the Ελληνικά voice data, come back and pick it.
6. Test it: Settings → Phone setup → **Test a real reminder → In 10 s**, then lock the phone.

### Cover screen
- **Widget:** Settings → Cover screen → Widgets → Vektor. If it is not listed, add it on the home screen (long-press → Widgets → Vektor). It shows the next appointment, today's count and a mic button.
- **Whole app on the cover:** Galaxy Store → Good Lock → MultiStar → *I ♡ Galaxy Foldable* → Launcher Widget → add Vektor; then Settings → Cover screen → Widgets → MultiStar → Launcher. Folded, Vektor opens in its compact layout: Next up card, then **Type · mic · Today** along the bottom.
- If the automatic layout ever picks wrong, use **Settings → Layout → Cover style / Full**.

---

## 3. What it does

### Look: "Ceramic Night"
Matte black, warm off-white text and one safety-orange signal colour, used only for what matters now: the mic, today, the next event and your selections. The Day view has a **24-hour dial**: done entries dim, the next one orange, later ones white, with a hand at the current time.

### Talk to it (English and Greek)
- **Tell it:** "Call with Visa next Tuesday at 3 pm, remind me 30 minutes before", "Add a task to follow up with the partner on Friday", «Θύμισέ μου αύριο στις 9 να καλέσω τον πελάτη».
- **Ask it:** "What's next?", "What do I have tomorrow?", "Am I free tomorrow at 3?", «Τι έχω αύριο;», "What's the news?", «Τι νέα;».
- **Change things:** "Cancel the call with Visa", "Move the call with Visa to 5 pm", "Mark the partner follow-up as done". Every change has **Undo**. For a repeating entry, only the next occurrence changes.
- **Talks back** and asks follow-up questions out loud when something is unclear ("Which Tuesday?", "Morning or evening?").
- **Auto-save** (Settings → Assistant): a command with a clear date and time is saved at once, with Undo.
- **Voice picker** (Settings → Voice): choose the English and the Greek voice from the phone's own free voices, with speed, pitch and preview.

### Your day
- **Day / Week / Month** views. Swipe right = done, left = delete.
- Busy days stay short: lists show the first few items and a **Show N more** button; today starts at the first appointment that has not finished.
- **Repeats:** daily, chosen weekdays, monthly ("every first Monday", "on the 5th of every month").
- **Several reminders** per appointment, plus an optional **"Starting now"** notification for every appointment (Settings → Reminders, on by default).
- Reminders fire on time with sound and vibration, also on the cover screen, with **Done** and **Snooze 10 min**. They survive restarts, updates and time-zone changes.

### Morning game plan
At the time you choose, a notification with today's plan. Tap **Read aloud** (or say "What's my game plan?", "Brief me", «Ενημέρωσέ με») and Vektor speaks a short plan: how many meetings, the big one, your free hours, tasks, and promises due today or tomorrow. With **News in the briefing** on, 3 economy and 3 world headlines follow (see section 6).

### Promises
Say "I promised Maria the numbers by Thursday", "I owe the client a proposal by Monday" or «Υποσχέθηκα στη Μαρία τα νούμερα μέχρι την Πέμπτη». Vektor saves a promise due that day and reminds you the day before and on the day; with no deadline it asks "By when?". Ask "What did I promise (Maria)?" / «Τι υποσχέθηκα;», or tap **Promises** at the top of the main screen.

### End of the day
At 19:00 (Settings, on) a "What's still open?" notification lists unfinished tasks, with **Move all to tomorrow** or **Review**. Vektor reads the list and asks whether to move them; you can answer by voice. Any time: "what's still open", "move everything to tomorrow", «τι έμεινε».

### Smart modes
- **Cover screen "next move":** folded, Vektor shows the next appointment with a live countdown. The widget counts down too (within 24 hours).
- **Quiet mode** (off): reminders arrive silently while another appointment is on and/or at night (default 22:00–07:00).
- **Car mode** (off): pick your car from paired Bluetooth devices. When the phone connects, a notification offers to read the day's plan through the car, at most once every 2 hours.

### Birthdays and personal dates
"Maria's birthday is on 12 March" / «Τα γενέθλια της Μαρίας είναι στις 12 Μαρτίου» repeats every year, with an early reminder 3 days before (Settings; "remind me a week before" changes it). Ask "Whose birthday is coming up?" / «Ποιος έχει γενέθλια;».

### Backup and privacy (Settings → Backup & privacy)
- **Back up now:** pick a password (8+ characters) and where to save (Google Drive, Downloads, ...). One encrypted `.tempo` file with every appointment, task and setting.
- **Restore:** pick the file, type the password. It replaces what is on the phone and re-arms all reminders. A wrong password changes nothing.
- **Monthly backup reminder** (on).
- **Lock with fingerprint or face** (off): asks when you open Vektor; PIN works too. Reminders and the widget keep working while locked.
- **Hide details on lock screen** (off): the locked phone, cover screen and widget show "Appointment at 15:00" instead of the title.

---

## 4. Screens and sizes

The layout is checked on the Flip6's tall main screen (about 393 × 960 dp) and the small cover screen (about 360 × 374 dp), with display zoom in and out, font size 100 %, 130 % and 200 %, landscape, long Greek titles and the widget at several sizes. Every pull request renders all screens in these setups (Paparazzi screenshot tests in `app/src/test/.../ui/LayoutSnapshots.kt`) and uploads them as the `layout-screenshots` artifact.

- Times and weekday labels never break onto two lines; long titles end with "…".
- On the cover screen the Type, mic and Today buttons always stay on screen; with very large fonts, Today shows just the count.
- In landscape the dial is left out so the schedule stays visible.
- Half-folded (Flex mode), the screen keeps its normal layout; the mic and the Add / EN-ΕΛ bar sit on the lower half, within thumb reach.

---

## 5. Your data

- Everything lives only on the phone, in the app's private storage, separate from other calendars. Uninstalling deletes it, so back up first.
- Speech is handled by the phone's own speech services.
- The only thing Vektor ever does online is fetch the morning headlines, and only if that switch is on.
- Permissions: notifications, microphone, exact alarms, internet (headlines only), and Bluetooth only if you turn on Car mode.

---

## 6. Morning headlines (the only online feature)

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

## 7. How reminders work

- One exact alarm per entry for its **next** reminder; when it fires, the notification is posted and the following occurrence is armed.
- High-importance "Reminders" channel: sound + vibration, shown on the lock and cover screens, with **Done** and **Snooze 10 min**. Your sound, vibration and Do-Not-Disturb settings still apply.
- Restored after a restart, app update, time or time-zone change, and whenever you open the app.

---

## 8. For developers

### Build and release
- **Pull requests into `main`** run `.github/workflows/check.yml`: unit tests, a debug build and the layout screenshots. No release.
- **Every push to `main`** runs `.github/workflows/build.yml`: unit tests, a signed release APK and a new GitHub Release *Vektor (build N)*. So only merge to `main` when you want a new version on the phone.
- Local build: `./gradlew testDebugUnitTest assembleDebug` (needs the Android SDK). Layout screenshots: add `-PlayoutShots`; the images land in `app/build/reports/paparazzi/`.

### Signing key (never commit it)
Releases are signed with a permanent key so updates install over each other. It is stored only as two GitHub secrets (Settings → Secrets and variables → Actions):
- `TEMPO_KEYSTORE_BASE64`: the keystore file, base64-encoded.
- `TEMPO_KEY_PASSWORD`: its password (alias `tempo`).

The workflow restores it to `keystore/tempo.jks` during the build only. Without the secrets the APK is signed with a debug key, which will not install over the current app. Keep a private copy of the keystore and password outside GitHub: if they are lost, the next version cannot update the installed app.

### Code layout
```
app/src/main/java/com/tempo/planner/
  core/       Pure Kotlin, unit-tested: Model (entries, repeats, Schedule), VoiceParser (EN/EL),
              Assistant, ReadBack, GamePlan, Commitments (promises), DayModes (wrap, quiet, countdown, birthdays), Fold,
              Dial, Voices, News/NewsFetcher, BackupCrypto, Privacy
  data/       Repo (JSON storage + settings), EntryJson, BackupFile, SecurityPrefs, NewsStore
  reminders/  Reminders (alarms), Receivers, Notifications
  speech/     Dictation (in-app speech recognition), Speaker (text-to-speech)
  ui/         MainActivity, MainViewModel, Screens (main, cover, assistant), SettingsScreen,
              EntryForm, Components, DayDial, NewsCard, PromisesScreen, SmartModesUi, BackupUi, AppLock, Theme
  widget/     TempoWidget (next appointment + mic)
app/src/test/ Unit tests for core and data, plus LayoutSnapshots (screens at Flip6 sizes)
```
Rule of thumb: new behaviour goes into `core/` with tests in `app/src/test`.
