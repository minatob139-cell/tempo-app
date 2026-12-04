# Tempo — personal voice scheduler for Galaxy Z Flip6

Version 0.1.0 · Kotlin + Jetpack Compose · Android 8.0+ (built for Android 14–16 / One UI 6.1.1–8)

Tempo keeps its **own local schedule** (no Google/Outlook/Samsung Calendar sync). It has two layouts over the same data:

| Unfolded (main screen) | Folded (cover screen) |
|## What's new in 0.2: the assistant

- **Talks back** (English/Greek): reads back what it understood, asks follow-up questions out loud and listens for your answer, no tapping needed.
- **Auto-save** (Settings → Assistant): a spoken date + time with nothing unclear is saved at once, with **Undo**.
- **Ask it:** "What's next?", "What do I have tomorrow?", "What's my week?", "Am I free tomorrow at 3?", «Τι έχω αύριο;»
- **Tell it:** "Cancel the call with Visa", "Move the call with Visa to 5 pm", "Mark the partner follow-up as done", «Μετέφερε την κλήση με τη Visa για την Πέμπτη». Every change has Undo. For a repeating entry it changes only the next occurrence.
- **Smarter repeats & reminders:** monthly ("every first Monday", "on the 5th of every month"), several reminders ("a day before and 30 minutes before"), your own task reminder time, and "only this one / all in series" when editing.
- **Morning briefing** at the time you choose; tap it and Tempo reads your day.
- **Dark premium design:** assistant orb, timeline, swipe right = done / left = delete, haptics, **Day / Week / Month** views.
- **Widget** (home screen, and cover screen where One UI allows): next appointment + a mic that opens Tempo listening.

Greek speech output needs a Greek text-to-speech voice: Settings → General management → Text-to-speech → Preferred engine → Install voice data → Ελληνικά.

---|---|
| Greeting + date, 3-week day strip, **Next up** card, timed **Schedule** in order, **Tasks** checklist, **Carried over** tasks with Today/Tomorrow/Pick chips, bottom bar with **Quick add**, big **mic**, **EN/ΕΛ** toggle | Date + EN/ΕΛ, compact **Next up** card, large **mic**, two big buttons: **Type** (manual quick add) and **Today · n** (list) |

Voice flow: tap mic → in-app listening panel (live transcript, no system pop-up, so it works folded) → **"Here's what I understood"** editable card → answer any question (e.g. *Which Tuesday?*) → **Save** → real Android alarm + notification.

---

## 1. Build and install

The Android SDK could not be downloaded in the environment where this was written, so **no APK is included**. Build it once on your computer (about 10 minutes, mostly downloads):

### Option A: Android Studio (easiest)
1. Install **Android Studio** (current stable) from developer.android.com/studio.
2. **File → Open** → select the `Tempo` folder. Let Gradle sync finish (it downloads the Android plugin and SDK 35). If Studio offers to upgrade the Android Gradle Plugin, you can accept.
3. On the phone: **Settings → About phone → Software information → tap "Build number" 7×** → back to Settings → **Developer options → USB debugging: on**. Connect USB and accept the prompt on the phone.
4. Pick the phone in the device menu and press **Run ▶**. Tempo installs and opens.

### Option B: APK file to copy to the phone
1. In Android Studio: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
   *(Command line: `./gradlew assembleDebug`; needs `sdk.dir` in `local.properties` or `ANDROID_HOME`.)*
2. File: `app/build/outputs/apk/debug/app-debug.apk`. Copy it to the phone (USB, Quick Share, Drive).
3. Open it in **My Files** → allow **Install unknown apps** for My Files → Install.

`./gradlew assembleRelease` makes a smaller, optimized APK (signed with the debug key so it installs the same way).

### Run the tests
`./gradlew test` (or right-click `app/src/test` → Run). 24 tests cover the English/Greek parser, clarifications, recurrence and reminder timing.

---

## 2. First-run setup on the Flip6 (2 minutes)

1. Open Tempo → **Allow notifications**.
2. Tap the mic → **Allow microphone**.
3. Tempo **⚙ Settings → Reminder readiness** should show all green. Tap **Fix** on anything amber:
   - **Battery: unrestricted** → allow. Also recommended on Samsung: **Settings → Battery → Background usage limits → Never sleeping apps → add Tempo**. (Samsung's battery saver is the #1 cause of late reminders.)
   - **Exact alarm timing** is granted automatically (`USE_EXACT_ALARM`).
4. **Speech:** Tempo uses the phone's speech service (Google). For Greek: **Google app → Settings → Voice → Languages** and add Ελληνικά; optionally download offline speech for English and Greek.

### Cover-screen access (Good Lock → MultiStar → Launcher Widget)
1. **Galaxy Store** → install **Good Lock** → open it → install **MultiStar** (on One UI 7+ there's also a *Get MultiStar* button in Settings → Advanced features → Labs).
2. **MultiStar → I ♡ Galaxy Foldable → Launcher Widget** → add **Tempo** to the list and enable the launcher widget.
3. **Settings → Cover screen → Widgets → MultiStar → Launcher** (turn it on; drag to order).
4. Folded: swipe to the Launcher widget → tap **Tempo**. It opens in the compact layout automatically.
5. Notifications on the cover/locked screen: **Settings → Notifications → Lock screen notifications → Show content**, and make sure cover-screen notifications are on.

> Reported on One UI 8 for Flip6: apps launched via MultiStar may open as a small pop-up window. Tempo's layout adapts to small windows; check MultiStar's full-screen / aspect-ratio options if it looks cramped. If automatic detection ever picks the wrong layout, use **Settings → Layout → Cover style / Full**.

---

## 3. The verification test (please run on your Flip6)

Do these in order and note pass/fail:

| # | Step | Expected |
|---|---|---|
| 1 | Unfolded: Settings → **Test a real reminder → In 10 s**, lock the phone | Notification with sound + vibration on the lock screen |
| 2 | Settings → **In 1 min**, **fold** the phone and lock | Notification appears on the **cover screen** |
| 3 | Folded: open Tempo from the MultiStar launcher | Compact layout: Next up, big mic, Type / Today |
| 4 | Folded: tap mic, say *"Remind me in 3 minutes to call the office"* | Live transcript, then the confirmation card **without unfolding** |
| 5 | Check fields (title "Call the office", time = now+3, reminder "At start") → **Save** | Snackbar "Saved · reminder …" |
| 6 | Lock the phone, keep it folded, wait | Notification on the cover screen at that time; **Done** / **Snooze 10 min** work |
| 7 | Say a Greek command (ΕΛ): *«Θύμισέ μου αύριο στις εννέα το πρωί να καλέσω τον πελάτη»* | Title "Καλέσω τον πελάτη", tomorrow 09:00 |
| 8 | Say *"…next Tuesday at 3 pm…"* | A **Which Tuesday?** question; Save stays disabled until you pick |
| 9 | Create a reminder 5 min ahead, then **reboot** the phone | It still fires (restored after restart) |
| 10 | Edit that entry's time / delete it | The reminder moves / disappears |

**If step 4 can't run folded** (some speech setups force a system dialog that asks you to unfold): use **Type** on the cover. The quick-add form has big date/time steppers, and typing a natural sentence then tapping **Read date & time from this text** gives the same result as voice. Tell me what you saw and on which One UI version (Settings → About phone → Software information) and I'll adjust.

---

## 4. What you can say

English and Greek are detected automatically from the words; the EN/ΕΛ toggle picks the speech recognizer.

- *Schedule a call with Visa next Tuesday at 3 p.m. and remind me 30 minutes before.*
- *Add a task to follow up with the partner this Friday.* → checklist task (no time)
- *Walk the dog every day at 6 pm* → daily, Personal
- *Gym every Monday and Thursday at 7 in the morning* → weekly on Mon + Thu
- *Lunch with the CFO at the Hilton on Monday at 1 pm* → location "Hilton"
- *Remind me in 20 minutes to check the contract* / *in 2 hours*
- *Board prep on 12 December at 17:30* · *dentist on 10/12 at 5:30 pm* (day/month)
- *Θύμισέ μου αύριο στις εννέα το πρωί να καλέσω τον πελάτη*
- *Κάθε Δευτέρα στις 10 και μισή σύσκεψη ομάδας στο γραφείο*
- *Ραντεβού με τον λογιστή στις 15 Δεκεμβρίου στις 4 το απόγευμα, θύμισέ μου μισή ώρα πριν*

**When it asks you:** "next <weekday>" (this week's or the following), a weekday that is today (today or in a week), and clock hours **5, 6 or 7** without am/pm or a part of day (*"walk the dog at 6"*). Other bare hours use a business-day reading: 8–11 = morning, 12–4 = afternoon, and the confirmation card always shows the chosen time so you can change it.

**Defaults:** timed entries get a 15-minute reminder (change in Settings); "remind me" with a time = reminder at that time; tasks have no reminder unless you pick "09:00 that day"; a time that already passed today with no date goes to tomorrow.

---

## 5. How reminders work

- One exact alarm per entry (`AlarmManager.setExactAndAllowWhileIdle`) for its **next** reminder; when it fires, the notification is posted and the following occurrence is armed (daily/weekly).
- High-importance channel "Reminders": sound + vibration, public on lock screen, category *reminder*; **Done** and **Snooze 10 min** actions. Your phone's sound/vibration/Do-Not-Disturb settings still apply.
- Restored after **reboot, app update, time or time-zone change**, and whenever you open the app.
- Editing an entry re-arms its alarm; deleting cancels it and clears its notification.
- Times are stored as local wall-clock times and follow the phone's current time zone.

## 5b. Morning headlines (the only thing Tempo does online)

With **Settings → News in the briefing** on (default), the morning briefing also brings **3 economy and 3 world headlines**, one per outlet so no single source dominates: BBC, Financial Times, CNBC, The Guardian, DW (economy) and BBC, Al Jazeera, DW, France 24, NPR (world). They appear as a second notification and in the briefing screen; tap one to read it in your browser. Tempo reads them after your schedule (switch: *Read headlines aloud*). You can also ask "What's the news?" / «Τι νέα;».

How it stays safe:
- **Only these feeds**, hardcoded in `core/News.kt` (`NewsSources`). Any other address, including after a redirect, is refused.
- **HTTPS only**: unencrypted traffic is blocked for the whole app (`res/xml/network_security_config.xml`), and only the phone's built-in certificates are trusted.
- **Text only**: just titles and https links are kept, markup is stripped. Feeds with DTD/ENTITY declarations are refused before parsing (blocks XML attacks). 1 MB, 40-item and 200-character limits.
- **Nothing about you is sent**: no account, cookies, trackers or ads; the request is identical for everyone. Your schedule never leaves the phone.
- **Never blocks the briefing**: 5–6 s timeouts and a 9 s overall limit; if the internet is down you get the briefing without news (or this morning's saved headlines).
- Turn the switch off and Tempo never goes online.

To check the feeds still work: `TEMPO_LIVE_FEEDS=1 ./gradlew testDebugUnitTest --tests '*LiveFeedsTest*'`.

## 6. Known limitations of v0.1

- **Not compiled here.** The core logic was compiled and tested (24/24), but the Android/Compose layer could not be built without the SDK. If Android Studio reports a compile error on first build, send me the message and I'll fix it.
- Voice needs a speech service (Google); with no network and no offline language pack, recognition fails. Quick add always works.
- Rescheduling a recurring entry moves the whole series (no single-occurrence exceptions yet). Weekly = specific weekdays; no monthly yet.
- Location is free text (no maps). The parser recognises "at the …", capitalised places ("in Thessaloniki") and Greek «στο/στη/στην …»; anything else can be typed in the card.
- Data lives only on the phone (`entries.json` in app storage, included in normal Android backup). Uninstalling deletes it.

## Backup & privacy (Settings → Backup & privacy)

- **Back up now:** choose a password (8+ characters), then where to save, e.g. Google Drive or Downloads (copy to your PC). The file `Tempo-backup-<date>.tempo` holds every appointment, task and setting, encrypted with AES-256-GCM using a key made from your password (PBKDF2-SHA256, 600,000 rounds, random salt). Without the password nobody can open it, and it can't be recovered if forgotten.
- **Restore:** pick the file, type the password, confirm. It replaces what's on the phone and re-arms all reminders. A wrong password says so; nothing changes.
- **Monthly backup reminder** (on): a one-line note in Tempo when the last backup is over 30 days old, at most once a week.
- **Lock with fingerprint or face** (off): asks on opening and after Tempo has been away for a minute. PIN/pattern works as a fallback, also on the cover screen. Reminders, Done/Snooze and the widget keep working while locked; the recent-apps preview is blanked.
- **Hide details on lock screen** (off): locked phone and cover screen show "Appointment at 15:00"; the widget shows "Next appointment" and the time, because the cover screen shows widgets while locked.

## Project layout

```
app/src/main/java/com/tempo/planner/
  core/        Model.kt (entries, recurrence, next reminder), VoiceParser.kt (EN/EL parser)
  data/        Repo.kt (JSON storage + settings)
  reminders/   Reminders.kt (alarms), Receivers.kt (fire / done / snooze / boot), Notifications.kt
  speech/      Dictation.kt (in-app SpeechRecognizer, Greek + English)
  ui/          MainActivity.kt, MainViewModel.kt, Screens.kt (main, cover, listening, settings),
               EntryForm.kt (confirm/edit), Components.kt, Theme.kt
app/src/test/  ParserTest.kt
```
