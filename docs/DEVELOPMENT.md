# Vektor: developer notes

Technical notes for working on Vektor. The user-facing guide is the [README](../README.md).

## Build and release
- **Pull requests into `main`** run `.github/workflows/check.yml`: unit tests, a debug build and the layout screenshots. No release.
- **Every push to `main`** runs `.github/workflows/build.yml`: unit tests, a signed release APK and a new GitHub Release *Vektor (build N)*. So only merge to `main` when you want a new version on the phone. Pushes that change only Markdown files or `docs/` (README, screenshots) don't make a release.
- **Every release** updates `README.md` (new user-facing features) and the README screenshots in `docs/screenshots/` (`deck.png`, `cover.png`, `repeat.png`, `promise.png`, `alert-sounds.png`, `deck-greek.png`, `language.png`, `settings.png`, `add.png`, `welcome.png`, `whats-new.png`, `wide.png`). They come from the layout screenshots (`main_default` / `cover_default` runs of `deck_home`, `cover_deck`, `overlay_repeat_scope_en`, `form_promise_filled`, `settings_alert_sounds`, `deck_home_el`, `settings_el`, `settings_menu`, `add_menu`, `intro_welcome_1`, `intro_whats_new`; `wide.png` is `deck_home` in the `wide_fold` config); run `layout-shots.yml` by hand on the release branch to get them.
- Local build: `./gradlew testDebugUnitTest assembleDebug` (needs the Android SDK). Layout screenshots: add `-PlayoutShots`; the images land in `app/build/reports/paparazzi/`.

## Signing key (never commit it)
Releases are signed with a permanent key so updates install over each other. It is stored only as two GitHub secrets (Settings → Secrets and variables → Actions):
- `TEMPO_KEYSTORE_BASE64`: the keystore file, base64-encoded.
- `TEMPO_KEY_PASSWORD`: its password (alias `tempo`).

The workflow restores it to `keystore/tempo.jks` during the build only. The release workflow refuses to run without both secrets (`TEMPO_REQUIRE_RELEASE_KEY=1` makes Gradle fail rather than fall back to the debug key), and before publishing it checks with `apksigner` that the APK has exactly one signer whose certificate SHA-256 is `EXPECTED_CERT_SHA256` in `build.yml` (`bd630a24…4d74`, CN=Tempo). Local builds without the key still use the debug key, which will not install over the released app. Keep a private copy of the keystore and password outside GitHub: if they are lost, the next version cannot update the installed app.

## Code layout
```
app/src/main/java/com/tempo/planner/
  core/       Pure Kotlin, unit-tested: Model (entries, repeats, Schedule), VoiceParser (EN/EL),
              Assistant, ReadBack, GamePlan, Commitments (promises), DayModes (wrap, quiet, countdown, birthdays), Fold,
              Dial, DayLine, QuickAdd, Voices, News/NewsFetcher, BackupCrypto, Privacy,
              Calling ("call Maria", Greek ⇄ English name matching),
              Weather (Open-Meteo forecast + speech), Lists (lists and notes), Clock (timers, alarms), AlertSounds,
              Places (place reminders + contact birthdays sync)
  data/       Repo (JSON storage + settings), EntryJson, BackupFile, SecurityPrefs, NewsStore,
              Extras (lists, place reminders, WeatherStore, ContactBirthdaySync)
  calls/      PhoneCalls (reads contacts only when asked, dials or opens the dialler)
  location/   Geofences (place reminders: the phone's own geofencing, Play Services)
  reminders/  Reminders (alarms), Receivers, Notifications
  speech/     Dictation (in-app speech recognition), Speaker (text-to-speech)
  ui/         MainActivity, MainViewModel, Screens (main, cover, assistant), SettingsScreen,
              EntryForm, Components, ExtrasUi (Lists screen, weather/places/birthdays settings, permissions, Clock app), DayTimeline, DayExtras, QuickAddSheet, SwipeRow, NewsCard, PromisesScreen, SmartModesUi, BackupUi, AppLock, Theme
  car/        Android Auto: VektorCarService/Session, CarScreens (Today, entry, voice), CarListener (car mic), CarLink (spoken reminders)
  widget/     TempoWidget (next appointment + mic)
app/src/test/ Unit tests for core and data, plus LayoutSnapshots (screens at Flip6 sizes)
```
Rule of thumb: new behaviour goes into `core/` with tests in `app/src/test`.

Repeats: cancelling or changing one occurrence goes through `core/Series.kt` (scope THIS / FOLLOWING / ALL, each with its undo). "This and the following" ends the series with `Entry.until` (stored as `"until"` in EntryJson; entries and backups without it have no end) and, for a change, starts a new series from that day. Voice asks with `Reply.AskScope` unless the scope is said in the command.

Welcome and What's new: `core/Intro.kt`. `Intro.decide()` picks what shows when the app opens: the welcome cards on a new install (installed, not updated, and no entries yet), the What's new card after an update, nothing otherwise. The versionCode whose card was last closed is kept in `introSeenVersion` (device-only, not in backups). The welcome examples come from `VoiceCommands`, so `VoiceCommandsTest` checks them. **With every release that has something to tell, add a `ReleaseNotes` entry at the top of `Intro.releases`** (its versionCode as in `app/build.gradle.kts`, a few short lines in English and Greek); `IntroTest` checks the list. Not shown when the app is opened for a voice command or from a notification; the notification permission is asked after the welcome cards close.

New voice command? Add an example to `core/VoiceCommands.kt` (the in-app *Voice commands* list). `VoiceCommandsTest` checks that every example, in English and Greek, reaches the right intent, and fails if a command type has no example.

---

## Layout checks (Flip6 sizes)

The layout is checked on the Flip6's tall main screen (about 393 × 960 dp) and the small cover screen (about 360 × 374 dp), with display zoom in and out, font size 100 %, 130 % and 200 %, landscape, long Greek titles and the widget at several sizes. Every pull request renders all screens in these setups (Paparazzi screenshot tests in `app/src/test/.../ui/LayoutSnapshots.kt`) and uploads them as the `layout-screenshots` artifact.

- Times and weekday labels never break onto two lines; long titles end with "…".
- On the cover screen the Type, mic and Today buttons always stay on screen; with very large fonts, Today shows just the count.
- The Day view's day strip (DayTimeline, geometry in core/DayLine) is short, so it shows in landscape too. The news line uses NewsStore.top(): saved headlines, downloaded again at most every 2 hours, News on only.
- Half-folded (Flex mode), the screen keeps its normal layout; the mic and the Add / EN-ΕΛ bar sit on the lower half, within thumb reach.

### Big screens (Fold inner screen, tablets)

`core/WideLayout.kt` decides the layout from the window size: **cover** (the old rule: under 560 dp tall and under 600 dp wide), **phone**, or **wide** (at least 600 dp wide *and* 480 dp tall). The Flip6 main screen is always *phone*, in portrait and landscape (about 960 × 393 dp is too short), so on the Flip6 nothing changes; `WideLayoutTest` checks every Flip6 size. On a wide screen only:
- **Deck**: two columns, Next up and Today on the left, the small tiles on the right (`WideLayout.deckColumns`), at most 1200 dp wide; the dock stays 640 dp wide, centred.
- **Settings**: the menu stays on the left (340 dp) and the open page shows beside it; Back leaves Settings in one step.
- **Day / Week / Month, Promises, Lists, Voice commands, the assistant**: a readable width (720 dp), centred (`ReadableWidth` in `ui/Adaptive.kt`). Bottom sheets are at most 640 dp wide (Material default).

Layout shots for big screens: configs `wide_fold` (710 × 830 dp), `wide_fold_landscape`, `wide_tablet` (800 × 1280 dp), `wide_tablet_landscape`. The Flip6 configs and their image names are unchanged, so before/after pictures can be compared one to one.

---

## Morning headlines: how they stay safe

With **Settings → News in the briefing** on (default), the briefing brings headlines from the topics you pick (**Top stories, Economy, Business, Sport**; one or more) and region (**Greece**: Greek outlets in Greek; **World**: international outlets in English; or **Both**). You choose how many in all (**3, 5 or 8**, default 5); `NewsChoice.split()` shares them between the topics in order (5 over two topics = 3 + 2). One per outlet first, round-robin. Each voice reads the headlines in its own language (`Headline.greek`) and points to the screen for the rest. Choice saved in `tempo_settings` as `newsChoice` (`NewsChoice.encode()`); changing it clears `news.json`, and only the chosen feeds (`NewsChoice.sources()`) are ever downloaded. Feeds per topic and region are in `NewsSources.all` (at least 4 each, checked December 2026). Tap a headline to read it in your browser.

How it stays safe:
- **Only these feeds**, hardcoded in `core/News.kt` (`NewsSources`). Any other address, also after a redirect, is refused.
- **HTTPS only**: unencrypted traffic is blocked for the whole app (`res/xml/network_security_config.xml`), and only the phone's built-in certificates are trusted.
- **Text only**: just titles and https links are kept. Feeds with DTD/ENTITY declarations are refused before parsing. 1 MB, 40-item and 200-character limits.
- **Nothing about you is sent**: no account, cookies, trackers or ads.
- **Never blocks the briefing**: short timeouts; without internet you get the briefing without news (or this morning's saved headlines).
- Switch it off and Vektor never goes online.

Check that the feeds still work: `TEMPO_LIVE_FEEDS=1 ./gradlew testDebugUnitTest --tests '*LiveFeedsTest*'`.

---

## Alert sounds

- `core/AlertSounds.kt`: `AlertKind` (one per kind of alert, EN/EL labels), `SoundChoice` (phone default, silent, bundled Vektor tone, phone sound URI; saved as a short string in `tempo_settings` as `sound_<kind>`, so backups carry it), defaults, and `AlertChannels.plan()`.
- Android fixes a channel's sound when it is created, and re-creating a deleted channel id brings back its old settings. So every kind has its own channel, and a new sound means a new id `alert_<kind>_<time code>`; the old channel of that kind is then deleted (no duplicates in Android's settings). The new channel copies importance, vibration, lights and badge from the old one (or from its parent kind the first time).
- The pre-sounds channels `reminders_v1` and `briefing_v1` are kept as the Reminders and Briefing channels until their sound is changed, so existing settings carry over. `reminders_quiet_v1` (quiet mode) is never touched.
- `data/AlertSoundStore.kt` keeps the channel ids (and the choice each was made with) in `tempo_channels`, which is not backed up. After a restore, a different saved choice moves that kind to a new channel.
- Bundled sounds are `res/raw/vektor_*.ogg` (synthesized for Vektor, a few KB each), referenced by name (`android.resource://<package>/raw/<name>`) so the reference stays valid across versions. Adding one: add the file and a `VektorTone` in `VektorTones`; `BundledTonesTest` checks the file exists.

## Calls

- `core/Calling.kt` turns a name into a sound key (`key()`), so «Νίκος», Nikos and Nickos meet; Greek case endings are dropped for comparison (Νίκο, Νίκου, της Μαρίας). A small nickname table adds George = Γιώργος, Mum = Μαμά and similar. Every word said must fit a word of the contact; a first name beats a surname that sounds the same; near misses ("Marina" for "Maria") are only offered with "Shall I call…?".
- A time or a day in the request makes it a reminder, not a call ("call the bank on Friday"). «Πάρε τη Μαρία» is "loose" (it can also mean take/buy): if no contact fits, it's understood as a normal request.
- READ_CONTACTS is asked the first time you ask to call someone, CALL_PHONE the first time a call is placed (once). Without CALL_PHONE the dialler opens with the number filled in.
- Reminder notifications whose title is a call get a **Call** button (`Notifications.callAction`).
- Messages: `core/Messaging.kt` parses "text Maria …" / «στείλε μήνυμα στη Μαρία ότι …». Without a split word ("that", «ότι»), the name is the longest start (up to 3 words) that is a contact. Every message is read back and waits for a yes or Send. SMS via SmsManager (SEND_SMS asked once; otherwise Messages opens prefilled). SMS only: WhatsApp/Viber support was removed in 0.6.4 (old `whatsappEnabled`/`viberEnabled` preference keys, if present, are simply unused).

---

## Weather, lists, timers, places, birthdays

Voice routing order (MainViewModel.onUtterance, mirrored in VoiceCommandsTest): help → news → weather → timers/alarms → place reminders → messages → lists/notes → calls → the assistant. Each parser only takes whole requests ("Weather station call at 3" stays an appointment); `ExtrasTest.appointmentsStillReachTheAssistant` guards that.

- **Weather** (`core/Weather.kt`, `data/Extras.kt` WeatherStore): Open-Meteo, no key. Only `api.open-meteo.com` over HTTPS, no redirects, 256 KB cap, short timeouts. The position is rounded to 0.1° (about 10 km) before it's saved or sent. It comes from the phone's last known location when the app opens (ACCESS_COARSE_LOCATION, asked on the first weather question), so the morning notification can use it with the app closed; home is the fallback. Forecast (current reading + daily + hourly temperature, code and rain chance) cached for 1 hour (`WeatherFreshness`); it is downloaded again only while the app is on screen (on resume, or from the 20-second tick, which runs only while the activity is started, at most one try per 15 minutes), never in the background. The tile's refresh button downloads at once (`WeatherStore.forecast(force = true)`, at most every 30 seconds) and shows a message if it fails. The tile and "right now" use Open-Meteo's `current` block while it is under 75 minutes old, then the hourly forecast. Hourly wind (`wind_speed_10m`) picks the wind scene. The tile reads the current hour from the cached hourly forecast, so it follows the day without new downloads; past 2 hours old (offline) it shows "Updated HH:MM". Briefing: spoken line after "Good morning", short line on the briefing notification.
- **Lists and notes** (`core/Lists.kt`): stored as JSON in the settings file (`lists`), so encrypted backups include them. Shopping list aliases: groceries, supermarket, «ψώνια», «σούπερ μάρκετ». "I bought milk" ticks it off only if it's on the list. Screen: list button at the top of the main screen.
- **Timers and alarms** (`core/Clock.kt`): handed to the phone's Clock app with `AlarmClock.ACTION_SET_TIMER` / `ACTION_SET_ALARM` and `EXTRA_SKIP_UI` (permission SET_ALARM, normal). Alarms without am/pm are morning times.
- **Place reminders** (`core/Places.kt`, `location/Geofences.kt`): home/work set in Settings → Places ("I'm here"). One geofence per place and direction with waiting reminders (150 m), none otherwise; re-registered after restart. Needs fine + background location ("Allow all the time"), asked on first use. Each reminder fires once, with a Call button for "call …".
- **Contact birthdays** (`ContactBirthdays` in `core/Places.kt`, `ContactBirthdaySync`): on by default, works once contacts are allowed (also used for calls). Entries get the id `contact-bday-<contactId>`, are updated when a date changes and removed when it disappears from contacts or the setting is turned off. Your own birthday entries are never touched, and duplicates (same day, same first name) are skipped. Synced when the app opens, at most every 6 hours.

---

## Android Auto

Car App Library (`androidx.car.app:app`), category **IOT** (Android Auto has no calendar/productivity category; IOT allows the List and Message templates used here). Templates only: `TodayScreen` (ListTemplate, rows from `CarPlan.rows`, list size from `ConstraintManager`), `EntryScreen` (MessageTemplate: Navigate via `CarContext.ACTION_NAVIGATE` + `geo:0,0?q=`, Call via `ACTION_CALL`/`ACTION_DIAL` + `tel:`, Done), `VoiceScreen` (MessageTemplate).

- **Car voice** is `core/CarVoice.kt` (pure, `CarVoiceTest`): one turn in, a `CarTurn` out (speech, open question `CarAsk`, `CarAction`). It reuses the phone's parsers (Assistant, Calling, Messaging, Lists, Clock) in the same order as `MainViewModel.onUtterance`. Texts are always read back and sent only on a clear yes (`Messaging.isSendYes`) or Send. Weather, news, alarms and place reminders answer "use the phone".
- **Template quota** (5 templates per task): each voice turn replaces the voice screen (pop + push), and a turn goes loading → result (a refresh), so a conversation never grows the stack. Answers to questions are listened for on the same template.
- **Microphone:** `CarListener` streams `CarAudioRecord` (16 kHz mono PCM) into `SpeechRecognizer` through `EXTRA_AUDIO_SOURCE` (Android 13+, Car API 5+). If the speech service can't use it, it listens once with the phone's microphone. Audio focus: exclusive while listening, may-duck while speaking (`CarAudio`).
- **Spoken reminders:** `ReminderReceiver` calls `CarLink.sayReminder`, which speaks through `CarReadService` (`ACTION_SPEAK`) only when Android Auto is connected (Vektor's car session is open, or the `androidx.car.app.connection` provider says projecting), *Read reminders aloud* is on and quiet mode isn't. `CarPlan.spokenReminder` gives only the time when details are hidden.
- **Car notifications:** reminders carry a `CarAppExtender` (same hidden wording as the lock screen when asked).
- **Timers in the car** are Vektor's own one-shot alarm (`Reminders.scheduleCarTimer`): the Clock app can't be opened from the car.
- **Privacy:** `CarLink.hidesDetails` = Hide details on lock screen or App lock. Release builds accept only Google's Android Auto hosts (`hosts_allowlist_sample`); debug builds accept any host (Desktop Head Unit).
- **Testing without a car:** Google's Desktop Head Unit (DHU) from the Android SDK, with Android Auto's developer settings → Start head unit server. Sideloaded builds need Android Auto developer settings → Unknown sources (steps in the README).
- Settings keys: `autoScreen`, `autoSpeak` (SmartPrefs, backed up).

## How reminders work

- One exact alarm per entry for its **next** reminder; when it fires, the notification is posted and the following occurrence is armed.
- Late alarms (Doze) catch up: `core/ReminderCatchUp.missedDates` lists dates whose alerts fell due between the fired trigger and now (max 12 h old, max 3 days); each is posted once. `Prefs.alarmWatermark` (device-only) records the latest fired trigger / reschedule; on BOOT_COMPLETED `Reminders.catchUpAfterRestart` posts what fell due while the phone was off.
- `Prefs.alarmClockTiming` (Settings → Reminders → Never late, off): entry and snooze alarms use `setAlarmClock` (never deferred in Doze; shows the alarm icon). Otherwise `setExactAndAllowWhileIdle` (USE_EXACT_ALARM).
- "Hide details on lock screen": the notification itself carries only the `Privacy.*Text` wording (not just the publicVersion), because Android shows the publicVersion only when the phone's own setting hides sensitive content.
- High-importance "Reminders" channel: sound + vibration, shown on the lock and cover screens, with **Done** and **Snooze 10 min**. Your sound, vibration and Do-Not-Disturb settings still apply.
- Restored after a restart, app update, time or time-zone change, and whenever you open the app.


---

## Notes
- The app's internal id stays `com.tempo.planner` (the old name Tempo) so updates install over the existing app and keep its data. Code packages and the `.tempo` backup extension also keep the old name.
- Releases are tagged `build-N`; Android checks `versionCode` in `app/build.gradle.kts`, so raise it with every release.
- The cloud sandbox used for development cannot download from Google Maven, so Android builds run only in GitHub Actions. Actions artifacts can't be downloaded there either; layout screenshots for the branch `claude/project-thread-wsglk5` are pushed to the `layout-shots` branch by `.github/workflows/layout-shots.yml` (it can also be started by hand for any branch).

## Tile motion

`core/TileMotion.kt` decides which motion a Deck tile shows (weather scene for this hour, Next countdown in its last hour, timer ring, birthday gift / cake / confetti, the note typing in once). Every tile also moves when idle: a light sweep on Next, a stopwatch on Timer, a basket on Shopping, a ring with an orbiting dot or a drawn tick on Promises; small badges sit in the label row (`badgeCenter`) so they never cover text; `TileMotionTest` covers it. `ui/TileMotionUi.kt` draws it. One clock (`ProvideTileClock`, `LocalTileClock`) runs at 30 fps only while the activity is resumed, the Settings switch *Animated tiles* is on and Android's animator scale is not 0 ("Remove animations"); otherwise tiles draw a still frame. Scenes read the clock in the draw phase only (`Tile(scene = …)` uses `drawBehind`), so frames do not recompose the tiles. Paparazzi shot `weather_scenes` shows every scene.
