# Vektor: personal voice scheduler for the Galaxy Z Flip6

Version 0.10.0 · Kotlin + Jetpack Compose · Android 8.0+ (made for Android 14–16 / One UI 6.1–8)

Vektor (called Tempo until v0.2) is a private, voice-first planner. You talk to it in English or Greek, it writes the appointment or task, reminds you on time and reads your day back to you. It keeps its **own schedule on the phone** (no Google, Outlook or Samsung Calendar sync, no account) and is built for one person's daily use, not for sale.

The app's internal id stays `com.tempo.planner`, so every new version installs over the old one and keeps your data.

<p>
  <img src="docs/screenshots/deck.png" alt="Home screen: the Deck with live tiles" width="240">
  <img src="docs/screenshots/cover.png" alt="Cover screen: next move, weather, timer and mic" width="300">
</p>
<p>
  <img src="docs/screenshots/repeat.png" alt="Changing a repeating entry: just this one, this and following, or all of them" width="200">
  <img src="docs/screenshots/promise.png" alt="New promise form" width="200">
  <img src="docs/screenshots/alert-sounds.png" alt="Settings: a sound for each kind of alert" width="200">
</p>
<p>
  <img src="docs/screenshots/deck-greek.png" alt="The Deck with the app language set to Greek" width="240">
  <img src="docs/screenshots/language.png" alt="Settings: app language and listening language" width="240">
  <img src="docs/screenshots/settings.png" alt="Settings: phone status and six groups" width="240">
  <img src="docs/screenshots/add.png" alt="Add: appointment, task, promise, birthday, shopping item or note" width="240">
</p>
<p>
  <img src="docs/screenshots/welcome.png" alt="Welcome card on a new install, with commands to try" width="240">
  <img src="docs/screenshots/whats-new.png" alt="What's new card after an update" width="240">
  <img src="docs/screenshots/wide.png" alt="The Deck in two columns on a foldable's inner screen" width="420">
</p>

---

## Install and update

Every change that reaches the `main` branch is built automatically by GitHub Actions and published as a **Release**.

1. On the phone, open **github.com/minatob139-cell/tempo-app/releases** and take the newest *Vektor (build N)*.
2. Tap **app-release.apk**, then **Install**. The first time, Android asks you to allow "Install unknown apps" for your browser or My Files.
3. To update later, do the same with the newer release. It installs over the current app; your schedule and settings stay.

Updates install over each other only because every release is signed with the same permanent key. Never uninstall to "fix" an update: uninstalling deletes the schedule. Make a backup first (Settings → Privacy & backup).

### New in 0.10.0
- **Android Auto:** Vektor on the car's screen: today's list, the mic for voice commands (calls, texts, lists, adding and moving appointments) and reminders read aloud through the car speakers. Needs a one-time setup, see [In the car](#in-the-car-android-auto).
- **Big screens:** on a foldable's inner screen (such as a Galaxy Z Fold) or a tablet, the home screen shows two columns and Settings keeps its menu beside the open page. On the Flip6 nothing changes.
- **Welcome cards:** on a new install, four short cards show what Vektor can do, each with commands to try (tap one to hear it). Swipe through or tap **Skip**.
- **What's new:** after an update, one card lists what changed, the first time you open the app. It never shows again for that version.
- **Settings → What Vektor can do** and **What's new** open them again any time (also under Voice & language).

### New in 0.9.0
- **Settings is a short menu:** a green line says the phone is set up for reminders (or what needs fixing), then six groups, each on its own page: Voice & language, Home screen, Reminders & sounds, Morning & evening, Modes & places, Privacy & backup.
- **+ Add** next to the mic: choose Appointment, Task / reminder, Promise, Birthday / date, Shopping item or Note and fill it in by hand. Typing a sentence still works.
- **A calmer home screen:** tiles with nothing to show step aside (no timer running, nothing to buy, no notes or promises) and come back by themselves. **Call** on Next up only appears when the person is in your contacts.
- **Weather:** a **↻** button on the tile refreshes it at once, the tile shows the weather right now, and it updates every hour while the app is open (never in the background).
- **Choose your news:** topics (Top stories, Economy, Business, Sport), from Greece, the World or both, and 3, 5 or 8 headlines. Greek outlets in Greek; each voice reads the headlines in its own language.
- **Voice finishes by itself:** Vektor stops listening about 2 seconds after you stop talking, so no second tap on the mic is needed.

### New in 0.8.0
- **"How was my day?"** / «Πώς πήγε η μέρα μου;» (also "Recap my day", "What did I do today?", «Απολογισμός της ημέρας»): Vektor tells you the appointments you had, what you finished, what is still open (promises too), what's left tonight and tomorrow's first appointment. If tasks are open it asks whether to move them to tomorrow, with **Undo**. It only reads what is on the phone.
- **The morning brief is voice-only:** the home-screen tile is gone. Say "Brief me" / «Ενημέρωση» any time; **Later** on the notification still brings it back in 30 minutes.
- **Understands more ways of saying things,** in English and Greek, with or without accents: "Tell Maria I'm running late" / «Πες στη Μαρία ότι αργώ»; "Push the dentist back an hour" / «Μετέφερε τον οδοντίατρο μία ώρα αργότερα»; "Skip the vitamins tomorrow" / «Ακύρωσε τις βιταμίνες μόνο για αύριο» (only that day); "I did the bank call" / «Έγινε το τηλεφώνημα»; «Σβήσε το γάλα από τη λίστα»; "every weekend" / «κάθε Σαββατοκύριακο»; "quarter to 7 pm", "on the 15th", «σε ένα τέταρτο»; «Ξυπνητήρι για τις 6:45»; «Θα κάνει κρύο αύριο;».

### New in 0.7.0
- **App language** (Settings → Voice & language): every screen, button, notification and the widget in **English** or **Ελληνικά**, or following the phone's language. Separate from the **Listening language**, so you can read Vektor in Greek and talk to it in English, or the other way round.
- **Morning brief replay:** say "Brief me" / «Ενημέρωση» any time to hear it again. **Later** on the notification brings it back in 30 minutes.

### New in 0.6.4
- **Messages are SMS only.** WhatsApp and Viber drafts are gone, so a message's number and text can never reach a chat app's web page.
- **Late reminders catch up.** If Android holds an alert back while the phone sleeps, anything that fell due in the meantime is still shown instead of skipped. After the phone was switched off, reminders that fell due while it was off (up to 12 hours back) are shown when it starts again.
- **Never late** (Settings → Reminders & sounds, off): reminders are set like alarm-clock alarms, which Android never holds back. The phone shows an alarm icon while one is waiting.
- **Hide details on lock screen** now hides the title, place and notes whatever the phone's own lock-screen setting is.

### New in 0.6.3
- **Reminder text** shows the right "starts in" time on the night the clocks change, on the phone and the cover screen.
- **Restore:** if the settings can't be saved, Vektor says so and finishes the restore the next time it opens.
- **End of the day:** the "Move all to tomorrow" notification goes away at midnight; an old one tapped the next day moves nothing and opens the review instead.

### New in 0.6.2
- **Reminders** stay on time across the summer/winter clock change.
- **End of the day:** "move everything to tomorrow" never moves promises, the notification moves only what it listed, and there is **Undo**.
- **Text messages:** Vektor says **Sent** only once Android confirms it, and explains a failure.
- **Restore** replaces everything from the backup (lists, notes and places too) and finishes even if the phone switches off midway.
- **Place reminders** show whether they are active, with **Try again** if not.
- **Releases** are checked to carry Vektor's permanent signature before they are published.
- Clearer privacy note on speech recognition.

### New in 0.6.1
- **Deck:** every tile now has its own small animation, also on a quiet day. The newest note types itself in once, then stays still, and the Notes tile shows your two newest notes.

### New in 0.6.0
- **Repeating entries:** cancelling, moving, editing or deleting one asks *just this one, this and the following, or all of them*, by voice, swipe or in the form.
- **Promises:** a **+ New promise** button and form on the Promises screen.
- **Alert sounds:** a different sound for each kind of alert (Settings → Reminders & sounds).
- **Deck:** the Weather tile shows the temperature for the current hour and refreshes every 2 hours; tiles have quiet animations (can be turned off).
- **Timers:** clear a timer from the Timer tile (✕) or say "cancel the timer".
- **Messages:** answering "yes" / «ναι» to *Send it?* now sends reliably by voice.
- **Settings:** permission rows (contacts, places, car, phone setup) no longer squeeze the Allow button.

---

## First-run setup on the Flip6 (2 minutes)

1. Open Vektor → **Allow notifications**.
2. Tap the orange mic → **Allow microphone**.
3. The line at the top of **Settings** should say **Phone is set up** (green). If it is amber, tap it, then tap **Fix** / **Allow** on anything amber. **Battery: unrestricted** matters most on Samsung; also add Vektor under **Settings → Battery → Background usage limits → Never sleeping apps**.
4. **Speech:** Vektor uses the phone's speech service (see *Privacy and safety*). For Greek: **Google app → Settings → Voice → Languages** → add Ελληνικά. Offline speech packs for English and Greek make it faster.
5. **Greek voice for read-backs:** Settings → **Voice & language** → *Get voices* → install the Ελληνικά voice data, come back and pick it.
6. Test it: Settings → the phone-setup line at the top → **Test a real reminder → In 10 s**, then lock the phone.

### Cover screen
- **Widget:** Settings → Cover screen → Widgets → Vektor. If it is not listed, add it on the home screen (long-press → Widgets → Vektor). It shows the next appointment, today's count and a mic button.
- **Whole app on the cover:** Galaxy Store → Good Lock → MultiStar → *I ♡ Galaxy Foldable* → Launcher Widget → add Vektor; then Settings → Cover screen → Widgets → MultiStar → Launcher. Folded, Vektor opens in its compact layout: Next up card, then **Type · mic · Today** along the bottom.
- If the automatic layout ever picks wrong, use **Settings → Home screen → Layout → Cover style / Full**.

---

## What it does

### Look: "Ceramic Night"
Matte black, warm off-white text and one safety-orange signal colour, used only for what matters now: the mic, today, the next event and your selections. The Day view has a slim **day strip** from 06:00 to midnight: done entries dim, the next one orange, later ones white, with an orange line at the current time. Under it: how many appointments are left, **Promises due** (today and tomorrow) and, with News on, the top headline.

### Talk to it (English and Greek)
- **Forgot how to say something?** Say "help" / «βοήθεια», or open **Settings → Voice & language → Voice commands**: every command, grouped, in English or Greek. Tap an example to hear it; questions have **Ask** to try them at once.
- **Tell it:** "Call with Visa next Tuesday at 3 pm, remind me 30 minutes before", "Add a task to follow up with the partner on Friday", «Θύμισέ μου αύριο στις 9 να καλέσω τον πελάτη».
- **Ask it:** "What's next?", "What do I have tomorrow?", "Am I free tomorrow at 3?", «Τι έχω αύριο;», "What's the news?", «Τι νέα;».
- **Call people:** "Call Maria", «Πάρε τον Νίκο τηλέφωνο». Vektor finds them in your contacts in Greek or English (Nikos finds Νίκος and the other way round, Νίκο / της Μαρίας too) and dials. If two people fit, it asks which one. "Remind me to call Nikos at 5" gives a reminder with a **Call** button. The first time, Android asks to let Vektor read contacts and make calls; say no to calls and it opens the dialler with the number ready instead. Contacts stay on the phone.
- **Send messages:** "Text Maria that I'm running late", "Tell Maria I'm running late", «Στείλε μήνυμα στη Μαρία ότι αργώ», «Πες στη Μαρία ότι αργώ». Vektor reads the message back and sends it only after you say yes («ναι», "yes please", «μάλιστα») or tap **Send**. SMS goes out from the phone straight away (the first time Android asks; say no and Messages opens ready to send). Vektor shows **Sending…** and says **Sent** only once Android confirms it; if it fails (no signal, airplane mode) it says why. On a dual-SIM phone with no SIM chosen for texts, Messages opens so you can pick one. Messages go out as SMS only.
- **Weather:** "What's the weather tomorrow?", "Do I need an umbrella?", «Τι καιρό θα κάνει αύριο;», «Θα βρέξει;». The first time, Android asks for your rough location.
- **Lists and notes:** "Add milk and eggs to the shopping list", "Read me my shopping list", "Remove milk from the shopping list", «Βάλε γάλα στη λίστα για ψώνια». Any list you name works ("add passport to my packing list"). Notes: "Note: Nikos' new number is …", «Σημείωση: …», "Read me my notes". Tap the **list button** at the top of the main screen to see, add or delete by hand.
- **Timers and alarms:** "Timer 10 minutes", "Wake me up at 7", «Χρονόμετρο 10 λεπτά», «Ξύπνα με στις 7». They go to the phone's Clock app, so they ring even if Vektor is closed. An alarm time without am/pm is in the morning ("wake me at 7" = 07:00). If you stop a timer in the Clock app, clear it from Vektor with the **✕** on the Timer tile or say "cancel the timer" / «ακύρωσε το χρονόμετρο» (Vektor also opens the Clock app's timers).
- **Place reminders:** "Remind me to call mum when I get home", "When I leave work, remind me to buy bread", «Θύμισέ μου να πάρω τη μαμά όταν φτάσω σπίτι». Set home and work once in **Settings → Modes & places** (tap **I'm here** while you're there). The first time, choose **Allow all the time** for location, so the phone can tell when you arrive or leave even with Vektor closed. Each reminder shows once; "call …" ones get a **Call** button. In **Lists & notes → Places** each reminder shows whether it is only saved or also **active** (the phone accepted it); if not, it says why (for example Location is off) with **Try again**.
- **Change things:** "Cancel the call with Visa", "Move the call with Visa to 5 pm", "Mark the partner follow-up as done". Every change has **Undo**. For a repeating entry Vektor asks **"Just this one, this and the following, or all of them?"** («Μόνο αυτό, αυτό και τα επόμενα, ή όλα;»). Answer by voice or tap, or say it straight away: "Cancel the gym, just this once", "Cancel the vitamins from now on", «Ακύρωσε το γυμναστήριο για πάντα».
- **Talks back** and asks follow-up questions out loud when something is unclear ("Which Tuesday?", "Morning or evening?").
- **Auto-save** (Settings → Voice & language): a command with a clear date and time is saved at once, with Undo.
- **Voice picker** (Settings → Voice & language): choose the English and the Greek voice from the phone's own free voices, with speed, pitch and preview.
- **App language** (Settings → Voice & language): show every screen, button, notification and the widget in **English** or **Ελληνικά**, or follow the phone's language. This is separate from the **Listening language** (the language you speak; Vektor answers out loud in that language), so you can read Vektor in Greek and talk to it in English, or the other way round. On Android 13 and later it also appears in the phone's Settings → Apps → Vektor → Language.

### Home screen: the Deck
Vektor opens on a grid of live tiles: **Next up** (with **Running late**, **Directions** and, when the person is in your contacts, **Call**), **Weather** (the temperature now and today's range, with **↻** to refresh at once; updated every hour while the app is open), a running **Timer** (or 5 / 10 / 15 min to start one), **Today** with its day strip, your **Shopping list** (tick things off in the shop), **Promises**, the next **Birthday** and your two newest **Notes**. Each tile has a quiet motion, even on a quiet day (the sky on Weather, a stopwatch or draining ring on Timer, a gift or cake before a birthday, your newest note typing in); turn it off in Settings → Home screen → *Animated tiles*. Tap a tile to open it; the calendar button at the top opens Day / Week / Month. At the bottom, tap **+** to add something by hand, "Ask or tell Vektor…" to type a sentence, or the mic to talk.
- **+ Add:** choose **Appointment**, **Task / reminder**, **Promise**, **Birthday / date**, **Shopping item** or **Note**, and fill it in yourself. Each opens a form set up for that kind (an appointment gets the next free hour and your default reminder; a birthday repeats every year). Typing a sentence still works from the same sheet.
- **Only what matters today:** tiles with nothing to show step aside (no timer running, nothing to buy, no notes or open promises, no birthday soon) and come back by themselves. Turn it off in Settings → Home screen → *Hide empty tiles*.
- **Running late** writes to the person in the appointment ("Lunch with Eleni", «Συνάντηση με τον Παπαδόπουλο»), read back first as always; with nobody named, Messages opens with the text ready and you pick who.
- **Choose your tiles:** Settings → Home screen: tick to show or hide, arrows to reorder. Turn the Deck off there to open on Day / Week / Month as before.
- **Cover screen:** folded, the first three tiles that fit plus a big mic.

### Settings
A short menu: a line at the top says whether the phone is set up for reminders (green) or what needs fixing (amber), then six groups that each open their own page: **Voice & language**, **Home screen**, **Reminders & sounds**, **Morning & evening** (briefing, news, weather, end-of-day wrap), **Modes & places** (quiet, car, home and work, birthdays) and **Privacy & backup**. Longer explanations, such as what the weather and news features send, sit behind a small ⓘ line: tap it to read. At the bottom, **What Vektor can do** shows the welcome cards again and **What's new** lists recent updates.

### Your day
- **Day / Week / Month** views. The Week view shows each day as one row with a mini day strip.
- **Swipe:** a long swipe right = done. A short swipe left shows Done, Tomorrow and Delete (a long swipe left deletes). Undo is always offered. Deleting or editing a repeat asks which ones: just this one, this and the following, or all.
- **Quick add:** tap Add and type it like you'd say it ("Lunch with Eleni tomorrow 13:30"); tap chips to fix the day, time or reminder.
- Busy days stay short: lists show the first few items and a **Show N more** button; today starts at the first appointment that has not finished.
- **Repeats:** daily, chosen weekdays, monthly ("every first Monday", "on the 5th of every month").
- **Several reminders** per appointment, plus an optional **"Starting now"** notification for every appointment (Settings → Reminders & sounds, on by default).
- Reminders fire on time with sound and vibration, also on the cover screen, with **Done** and **Snooze 10 min**. They survive restarts, updates and time-zone changes. If Android delays one while the phone sleeps, the alerts that fell due meanwhile are still shown; turn on **Never late** (Settings → Reminders) for alarm-clock timing.

### Morning game plan
At the time you choose, a notification with today's plan. Tap **Read aloud** (or say "What's my game plan?", "Brief me", «Ενημέρωσέ με») and Vektor speaks a short plan: how many meetings, the big one, your free hours, tasks, and promises due today or tomorrow. With **Weather in the briefing** on (Settings → Morning & evening → Weather), it starts with today's weather and tells you when to take an umbrella ("Light rain from about 18:00, so take an umbrella"); the notification shows it too. With **News in the briefing** on, headlines follow: you choose the **topics** (Top stories, Economy, Business, Sport), **from** where (Greece, World or both) and **how many** (3, 5 or 8) in Settings → Morning & evening. The Greek voice reads Greek headlines and the English voice English ones (see *Privacy and safety*). Say "more news" / «κι άλλα» for more.

Missed it? Say "Brief me" / «Ενημέρωση» at any time of day to hear the whole brief (weather, plan and headlines). **Later** on the notification brings it back in 30 minutes (unless you have heard it in the meantime).

### Promises
Say "I promised Maria the numbers by Thursday", "I owe the client a proposal by Monday" or «Υποσχέθηκα στη Μαρία τα νούμερα μέχρι την Πέμπτη». Vektor saves a promise due that day and reminds you the day before and on the day; with no deadline it asks "By when?". Ask "What did I promise (Maria)?" / «Τι υποσχέθηκα;», or tap **Promises** at the top of the main screen. To add one by hand, tap **+ New promise** there: what you promised, to whom (optional), the due day and the reminder time. Tap a promise to edit it in the same form.

### End of the day
At 19:00 (Settings → Morning & evening, on) a "What's still open?" notification lists unfinished tasks, with **Move all to tomorrow** or **Review**. Vektor reads the list and asks whether to move them; you can answer by voice. Promises keep their deadline and are never moved in bulk. The notification button moves only the tasks it listed, and the confirmation has **Undo**. Any time: "what's still open", "move everything to tomorrow", «τι έμεινε». For the whole day in one go, say "How was my day?" / «Πώς πήγε η μέρα μου;».

### Alert sounds (Settings → Reminders & sounds)
Each kind of alert can have its own sound, so you know what it is without looking: **Reminders**, **Starting now**, **Promises**, **Birthdays and dates**, **Place reminders**, **Morning briefing** and **End-of-day wrap**. Tap one to choose the phone's default, one of 7 Vektor sounds (Pulse, Signal, Beacon, Chime, Glass, Ember, Orbit), any notification sound on the phone, or Silent. Tapping a sound plays it; **▶** next to each alert plays the current one. Out of the box Starting now, Promises, Birthdays, Place reminders and the wrap each have a different Vektor sound; reminders and the briefing keep the phone's sound. Quiet mode still silences reminders. Vibration and importance stay in Android's notification settings (button at the bottom of the card).

### Smart modes
- **Cover screen "next move":** folded, Vektor shows the next appointment with a live countdown. The widget counts down too (within 24 hours).
- **Quiet mode** (off): reminders arrive silently while another appointment is on and/or at night (default 22:00–07:00).
- **Car mode** (off): pick your car from paired Bluetooth devices. When the phone connects, a notification offers to read the day's plan through the car, at most once every 2 hours.

### In the car (Android Auto)
When the phone uses Android Auto, Vektor appears on the car's screen (wide or narrow screens alike; Android Auto lays it out for the car):
- **Today:** the rest of today's appointments, then open tasks. Tap one to hear it, with **Navigate** (opens your maps app) when it has a place, **Call** for "Call Nikos" items, or **Done**. **Read** reads the whole day.
- **Mic:** talk as on the phone: "What's next?", "Add lunch with Maria tomorrow at 1", "Move the dentist to Friday", "Cancel the 5 o'clock", "Call Nikos", "Text Maria that I'm running late" (always read back; sent only after "yes" or **Send**), "Add milk to the shopping list", "Set a timer for 10 minutes". Say "help" for the list. Weather, news, alarms and place reminders stay on the phone.
- **Reminders read aloud** through the car speakers when they're due (Settings → Modes & places → Android Auto; quiet mode still applies). In the car, timers are Vektor's own and are said when they end.
- **Privacy:** with *Hide details on lock screen* or *App lock* on, the car list and spoken reminders give only the time ("Appointment at 15:00"); tap an item to hear it. Only Android Auto itself can open Vektor's car screen. Nothing new goes online.
- Car screens only allow simple, fixed layouts while driving, so there's no Deck, typing or scrolling notes there.

**One-time setup** (Vektor isn't from the Play Store, so Android Auto needs to be told to show it):
1. On the phone, open **Settings → Connected devices → Android Auto**.
2. Scroll to the bottom and tap **Version** about 10 times, until it asks *Allow development settings?* Tap **OK**.
3. Tap the **⋮** menu (top right) → **Developer settings**, and tick **Unknown sources**.
4. Connect to the car. If Vektor isn't on the car screen, open Android Auto on the phone → **Customise launcher** and switch Vektor on.
5. The first time you tap the mic in the car, allow the microphone on the phone if it asks.

### Birthdays and personal dates
"Maria's birthday is on 12 March" / «Τα γενέθλια της Μαρίας είναι στις 12 Μαρτίου» repeats every year, with an early reminder 3 days before (Settings; "remind me a week before" changes it). Ask "Whose birthday is coming up?" / «Ποιος έχει γενέθλια;».

**Birthdays from your contacts** are added by themselves (Settings → Modes & places → Birthdays, on) once Vektor may read your contacts. They stay in step: a changed date is updated, a deleted one goes away. Birthdays you added yourself are never touched or doubled.

### Backup and privacy (Settings → Privacy & backup)
- **Back up now:** pick a password (8+ characters) and where to save (Google Drive, Downloads, ...). One encrypted `.tempo` file with every appointment, task, list, note, place reminder and setting.
- **Restore:** pick the file, type the password. It replaces what is on the phone (schedule, lists, notes, place reminders and settings, as one set) and re-arms all reminders. Phone-only settings such as the app lock stay as they are. If the phone switches off mid-restore, or the settings can't be saved, Vektor finishes it the next time it opens. A wrong password changes nothing.
- **Monthly backup reminder** (on).
- **Lock with fingerprint or face** (off): asks when you open Vektor; PIN works too. Reminders and the widget keep working while locked.
- **Hide details on lock screen** (off): notifications, the cover screen and the widget show only "Appointment at 15:00", never the title, place or notes, whatever the phone's own lock-screen setting is. Open Vektor to see the details.

---

## Made for the Flip6
Checked on the tall main screen and the small cover screen, with display zoom in and out, large font sizes, landscape and long Greek titles. On the cover screen the Type, mic and Today buttons always fit. Half-folded (Flex mode), the mic and the bottom bar sit on the lower half, within thumb reach.

**Bigger screens:** on a foldable's inner screen or a tablet (at least 600 dp wide and 480 dp tall), the Deck uses two columns (Next up and Today on the left, the small tiles on the right), Settings keeps its menu on the left with the open page beside it, and the calendar, Promises, Lists and Voice commands stay at a comfortable reading width. The Flip6, folded or open, in portrait or landscape, keeps exactly its own layout.

---

## Privacy and safety
- Your schedule lives **only on the phone**, separate from other calendars. Nothing is uploaded (Google's automatic phone backup is switched off for Vektor too), there is no account, and there are no ads or trackers. Uninstalling deletes it, so make a backup first.
- **Voice:** your schedule stays on the phone, but turning speech into text is done by the phone's speech service (on the Flip6 usually Google's), which may send the audio to its provider under that provider's privacy terms. With the offline speech packs for English and Greek installed, recognition usually stays on the phone. Typing never sends audio anywhere. Read-backs use the phone's own text-to-speech.
- **Vektor goes online for two things only**, both over secure HTTPS connections, with no account, cookies or ads:
  - the morning **headlines** (while *News in the briefing* is on): public headline titles, downloaded only from the outlets of the topics and region you chose, from a fixed list (for example ERT, Kathimerini, Naftemporiki, BBC, Financial Times, CNBC, The Guardian, DW). Settings lists the outlets in use. Nothing about you is sent; only titles and links are kept.
  - the **weather** (while *Weather in the briefing* is on, or when you ask): a forecast from Open-Meteo, a free weather service. Only a rough position (about 10 km) is sent.
  Turn both off and Vektor never goes online.
- **Place reminders** use the phone's own location service to notice arriving or leaving. Your position never leaves the phone, and it's only watched while a place reminder is waiting.
- **Android Auto:** the car screen shows what's on the phone and sends nothing anywhere. Car voice uses the same speech service as the phone (the car's microphone, or the phone's if the car's can't be used).
- Lists, notes, timers and alarms stay on the phone (timers and alarms live in the phone's Clock app).
- Backups are encrypted with your password; without it nobody can open them.
- **First install:** the planner, reminders and voice work with Contacts, Phone, SMS and Location all denied. Each is asked only the first time you use the feature that needs it (calls, texts, weather, place reminders), and you can say no.
- Permissions: notifications, microphone, exact alarms, internet (headlines and weather), contacts (calls, messages and birthdays), phone and SMS (only when you call or text), location (rough for the weather; "all the time" only for place reminders), alarms (handing timers to the Clock app), and Bluetooth only if you turn on Car mode.

---

Technical notes (building, releases, signing, code layout, tests): [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).
