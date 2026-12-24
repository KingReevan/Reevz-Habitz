# Reevz Habitz

## What this project is

Reevz Habitz is a **personal Android habit tracker** for my own phone.

**The product spec is [`docs/SPEC.md`](docs/SPEC.md) — read it before working on any feature.** It
is the source of truth for screens and behaviour. Do not invent features beyond it; where it is
silent or ambiguous, ask. The phased build order, open decisions and data model are in
[`docs/PLAN.md`](docs/PLAN.md); keep its status table and decision answers up to date.

It is a personal app — not a multi-user SaaS product. Treat that as a design constraint, not a
temporary phase. Its sibling project, Reevz Mealz (`..\ReevzMealz`), uses the same stack and
conventions and is a good reference for how things are done here.

## Stack

- Kotlin + Jetpack Compose
- Material 3
- Room for local persistence (KSP for its code generation)
- MVVM: `ViewModel` + `StateFlow`, each ViewModel exposing a `Factory` built with
  `viewModelFactory { initializer { ... } }`. No DI framework — DAOs come from
  `HabitDatabase.getInstance(application)`.
- Android-first, local-first / offline-first

## Core principles

- Keep the app simple and fast to use.
- **Do not introduce a backend, authentication, cloud database, analytics, or AI** unless I
  explicitly ask for it. The one I asked for (2026-12-14): Neon Auth + the Neon Data API for
  cloud backup and sync, done as in Reevz Actz — see "Neon" below. Nothing else.
- Prefer local storage and offline functionality.
- Prefer Android/Jetpack libraries when they are appropriate.
- Keep the architecture understandable rather than over-engineered.
- Do not build abstractions for hypothetical future requirements. Solve the problem in front of you.

## Working rules

- Make small, focused changes. Do not modify unrelated files.
- Preserve existing functionality when implementing new features.
- **Before making an architectural change, explain the reason first.**
- **Before adding a dependency, explain why it is needed** and why an existing library or the
  standard library is not enough.
- Run the appropriate build/tests after significant changes.
- **Never claim a feature works without verifying it.** If verification did not run, or failed, say
  so plainly and show the output.
- Do not silently change project-wide configuration (Gradle files, version catalog,
  `gradle.properties`, manifest, theme). If a config change is genuinely required, call it out and
  explain it.

### Feature workflow

1. Inspect the existing implementation.
2. Explain the proposed approach briefly.
3. Make the smallest reasonable change.
4. Build/test the project.
5. Report what changed and whether verification succeeded.

## Build and verify

Windows / PowerShell (primary shell here):

```
.\gradlew.bat assembleDebug          # compile the app
.\gradlew.bat testDebugUnitTest      # host unit tests
.\gradlew.bat lint                   # Android lint
```

Instrumented tests (`connectedDebugAndroidTest`) need a running emulator or device; don't assume one
is attached. They are:
- `HabitDatabaseTest` — DAO queries against an in-memory database.
- `MigrationTest` — builds v1 – v6 database files (SQL copied from `1.json` – `6.json`) and
  opens them through the app's real migrations, checking every habit, tick, category and setting
  survives, Home's order stays put, every old tick stays a full one, every habit starts in no
  category, (v6) every habit and category gets its own random uuid with nothing marked
  unsynced, and (v7) every habit keeps its weekdays, with no days of the month and no earlier
  schedules, and what was waiting to sync still is. Extend it with each new schema version.
- `CloudSyncTest` — the sync engine (`sync/CloudSync`) against an in-memory database and a fake
  cloud that follows Neon's rules (upsert, server-stamped `updated_at`, delete wins): sign-in
  sends everything and brings the account's down, changes both ways, unticks, deletions,
  conflicts, references to rows not pulled yet, offline, expired tokens, sign out.
- `TimesUpActivityTest` — the "Time's up" page shown over the lock screen when a timer rings.
- `AppFlowsTest` — end-to-end flows through the real Activity and **the real database, which it
  wipes before every test** (after signing the app out of the cloud, so it never syncs): Home ticking/order, minimal completion (hold → menu, dash,
  4-a-month limit, old habits without a minimal version), categories (create / edit / delete,
  unique names and colours, unticking asks where it goes, only an empty one deletes, the hold-menu
  heading, the required Category field and the habit taking its colour, a category's stats), navigation, Add (validation, capitalisation,
  double tap, weekdays, days of the month), Remove (keep / delete stats), Edit (save, discard, double tap, changing
  its days — Home follows, past stats stay, no "Discard changes?" coming back from Advanced), Statistics (sections,
  numbers), Habit Order (move by drag and by accessibility action, save, discard), Settings
  (theme, clear deleted stats, the cloud sign-in dialog — never actually signing in), Timer (keypad, pause/resume, ringing, opening
  from its notification), and state surviving rotation. Emulator only.

Add a flow test here when adding or changing a user-facing flow.

## Git

- Keep commits small and logically focused.
- Do not commit generated build artifacts, `local.properties`, IDE-specific files, or secrets.
- Do not rewrite Git history unless explicitly requested.
- **Do not push to GitHub unless explicitly requested.**

## UI guidelines

- Design primarily for a **phone**.
- Optimize for quick **one-handed** interaction — common actions reachable with a thumb.
- Prioritize clarity and ease of use over visual complexity.
- Avoid unnecessary screens and navigation. Fewer taps to log a habit is the goal.
- Use Jetpack Compose and Material 3.
- Support **light and dark themes** through `ReevzHabitzTheme`; use colour *roles*, never
  hardcoded colours.
- Use accessible touch targets (48dp minimum) and readable typography.
- Navigation is the hand-rolled back stack in `ui/navigation/`, not a navigation library
  (decision T2 in `docs/PLAN.md`).

## Data guidelines

- Habit data is stored **locally** in Room (`reevz-habitz.db`).
- Once persistent data exists on the phone, schema changes **must** use proper Room migrations. Do
  not rely on `fallbackToDestructiveMigration`.
- Room schemas are exported to `app/schemas/` and **are committed** — they are the baseline every
  future migration is written against. Schema changes mean bumping `@Database(version = ...)` and
  adding a migration.
- Additive schema changes (new table, new nullable column) should use `@AutoMigration`.
  Non-additive changes need a manual `Migration`.
- Room migrations can only be tested with instrumented tests (`MigrationTestHelper`), so they need
  a device. Say plainly when a migration has not been exercised on one.
- **`connectedAndroidTest` uninstalls the app when it finishes, which deletes the database.** Back
  up the phone's database first
  (`adb exec-out run-as com.reevan.reevzhabitz cat databases/reevz-habitz.db`) and restore it after.
- **No Android backups, by the owner's choice.** `allowBackup="false"`, and
  `data_extraction_rules.xml` / `backup_rules.xml` exclude every domain from cloud backup *and*
  device-to-device transfer. Don't re-enable either without asking. The app's own cloud copy
  (Neon, below) is the only way habit data leaves the phone, and only once signed in.
- **Editing a habit must never change its statistics.** Edit only rewrites name, description,
  minimal version, category and icon via `HabitDao.update` (an in-place SQL UPDATE); id, start date, creation time
  and completions stay put. A change of days (`HabitDao.changeSchedule`, or `updateWithSchedule`
  with the rest) counts from today — tomorrow if ticked today — and moves the old schedule into
  `pastSchedules` up to the day before, so every earlier day keeps the days it had. Never save habits with `OnConflictStrategy.REPLACE` — SQLite does it
  as delete + insert, and the delete cascades through `completions`. Pinned by
  `HabitDatabaseTest.editingAHabit_keepsItsHistoryAndScheduleIntact` and
  `AppFlowsTest.editingAHabit_leavesItsStatisticsExactlyAsTheyWere`.
- Do not delete or reset user data as part of a normal feature implementation. Treat logged habit
  history as valuable and non-recoverable.
- **Every write a screen makes must count a change for the cloud** (`dirty = dirty + 1` in the
  same statement), and a delete for good must leave an `erased_rows` / `erased_completions` row in
  the same transaction — or the change never syncs. `HabitDatabaseTest`'s
  `everyWriteFromAScreen_countsAChangeForTheCloud…` pins today's writes; add new ones to it.
  Writes that come *from* the cloud go through `SyncDao` and don't count.

## Current project state

All eight phases of `docs/PLAN.md` are done: every screen in `docs/SPEC.md` is built and on the phone. Single Gradle module `:app`, package `com.reevan.reevzhabitz`.
Target device is a **Nothing Phone (2a) on Android 15 (API 35)**, adb serial `00050146M001006`; `minSdk 26` / `targetSdk 37`.

- `data/` — Room schema v7: `habits` (soft delete via `deletedOn`; `days` = the weekdays it is
  due on, a 7-bit mask via `data/Weekdays`, Monday = 1 … Sunday = 64, default 127 = every day;
  v7's `monthDays` = the days of the month instead (mask, the 1st = 1 … the 31st = 2^30; empty =
  by weekdays — one or the other, and `days` is every day while it has them) and
  `pastSchedules` = its earlier schedules with the day each ended (text, `data/Schedule`'s
  `PastSchedule.encode`, the same in the cloud); `data/Schedule` (`Schedule`, `HabitSchedule`,
  `Habit.isDueOn`) is the one place that says whether a habit is due on a day, pinned by
  `ScheduleTest`; `homePosition` = its place on Home, from Habit Order; `minimalDescription` = its minimal
  version, "" on habits from before v4; `categoryId` = its category, null for none — since
  2026-12-24 every active habit is in one, and **a habit shows its category's colour**:
  `Habit.shownColorKey` in `data/Category.kt`, pinned by `ShownColorTest`; its own `colorKey` is
  only the fallback for no category, set to the category's on Add and on the category's deletion),
  `categories` (name, colour key — unique, icon key; **no foreign key** from `habits.categoryId` on
  purpose — adding one would make Room rebuild `habits`, which `completions` cascades from —
  so `CategoryDao.delete` (only once it has no active habits) nulls its removed habits'
  `categoryId` itself, giving them its colour, and a dangling id reads as none),
  `completions` (one row per habit per day done, cascades on hard delete; `minimal` = done only
  minimally, at most `MINIMAL_PER_MONTH` (4) per habit per calendar month, enforced in
  `CompletionDao.markMinimal`), `app_settings`
  (theme); v6 adds for the cloud `uuid` (its id everywhere, unique) and `dirty` (changes not yet
  sent) on habits and categories, `dirty` on completions, and `erased_rows` /
  `erased_completions` (deletions and unticks waiting to go up). Dates are `LocalDate` stored as epoch days (`Converters`). DAOs hold only basic reads/writes; screen-specific queries
  are added by the phase that needs them.
- `util/TodayClock` — the single source of "today". Ticks at local midnight; MainActivity restarts
  it on every return to the foreground. Never call `LocalDate.now()` elsewhere — read
  `TodayClock.instance.today`.
- `ui/navigation/` — hand-rolled back stack (`Destination` sealed class, pure `push`/`pop`, saved
  as route strings). `Destination`'s companion lists must stay `by lazy` (see the comment there).
- `ui/common/AppHeader` — `DateHeader` (Home) and `BreadcrumbHeader` (every other screen).
- `ui/menu/MenuScreen` — the eight Menu buttons, styled as a game main menu.
- `ui/settings/SettingsScreen` — theme picker (radio rows with a swatch per theme), Cloud backup
  (sign in / status / sign out, `CloudSection.kt`) and Clear deleted stats.
- `ui/common/HabitCard` — the shared habit card (coloured edge + white icon, name in the habit
  colour, optional description, trailing slot) and `HabitCardDivider`. Every list of habits uses it.
  Its optional `onLongPress` covers the edge and text but never the trailing slot: a long press
  there would also fire the check section's tap on release.
- `ui/common/SameHeightCards` — the Statistics, Edit Habit and Remove Habit lists make every card
  (marked `Modifier.sameHeightCard()`) as tall as the tallest, so one- and two-line descriptions
  look alike. Not lazy — it needs the tallest card before placing any; scroll it with
  `verticalScroll`. Home has no descriptions and stays a `LazyColumn`.
- `ui/theme/` — four fixed themes (Light, Dark, VS Code Dark, Tokyo Night; default Dark), dynamic
  colour off. Material roles via `MaterialTheme.colorScheme`; app-only colours (card divider,
  Statistics done/missed/future/today ring) via `HabitzTheme.colors`. `HabitColors` (35) and
  `HabitIcons` (98) map stable string keys — the values stored in `habits.colorKey/iconKey` — to
  colours and drawables. Keys are never renamed or removed; a colour taken out of the picker
  moves to `HabitColors.retired` so habits using it still resolve. No habit colour may look like
  the ticked-habit grey (`doneHabit`) — `ThemeColorsTest` keeps them ΔE ≥ 12 apart in every theme. Each habit colour has a light-theme
  and a dark-theme shade; read it with `habitColor.current`. `ThemeColorsTest` enforces contrast for
  every theme and habit colour — run it after touching any colour.
- Home and Remove tick with `HabitCheckSection` (in `HabitCard.kt`): a full-height, separately
  shaded block at the card's right end, the whole block being the tap target. Use it for any
  card checkbox rather than a bare `Checkbox`. `partial` (done minimally) draws a dash — a
  tri-state checkbox, read out as "done minimally".
- Accessibility: Home and Remove check sections carry the habit name as their content description;
  headers and buttons use minimum (not fixed) heights so large system fonts don't clip.
- `MainActivity` holds the first frame until settings load (no flash of the wrong theme) and sets
  system bar icon colours from the app theme, not the phone's.
- `ui/addhabit/` — Add Habit. Form state lives in the screen (`rememberSaveable` /
  `rememberTextFieldState`), not the ViewModel: ViewModels are activity-scoped under the
  hand-rolled back stack, so per-visit state kept in one would reappear on the next visit.
  `AddHabitViewModel` only inserts. Create pops back to Menu.
- **Advanced options** (`ui/habitform/AdvancedOptions`, shared by Add and Edit): the tune icon at
  the bottom left of the form's bar opens `Destination.AddHabitOptions` / `EditHabitOptions(id)`
  (crumb "Advanced") — the place for per-habit settings most habits never need. Today it holds
  the days: a Days of the week / Days of the month toggle (`ScheduleChoice` keeps both pickers'
  days), seven day circles in the phone's week order (`ui/common/firstDayOfWeek`) or 1 – 31; at
  least one needed. Once picked, the days show beside the icon. The shell renders each form and
  its options page from **one** `when` branch, so the form's saved state (and scroll) lives on
  while the options page shows; keep them in one branch. In Edit, `InterceptLeaving`'s
  `letsThrough` lets the options page go back to its editor without "Discard changes?", and the
  page's footnote (`scheduleChangeNote`) says from when a change counts.
- `ui/habitform/` — form pieces shared with Phase 6's editor: `HabitNameField`, description field,
  `HabitIconPicker`, `HabitCategoryField`, and `HabitDraft` (validation + `toHabit`, which gives
  the habit its category's colour); `HabitColorPicker` is the categories' (taken colours greyed).
- **Habit name capitalisation is display-only** (`OutputTransformation`); `HabitDraft.toHabit`
  applies `capitalizeWords` when saving. Don't move it back into onValueChange or an
  InputTransformation — rewriting text the keyboard is composing desyncs it.
- `ui/home/` — Home: today's habits via `HabitDao.observeDueOn(today)` (active, started, due today
  by the schedule in force today — filtered in Kotlin with `Habit.isDueOn`, not in SQL — with a
  `done` flag for that day), ordered by `orderForHome` (to-do first, done
  last, each group in Habit Order's order, `ui/common/HomePositionOrder`). There is no sort button
  any more. Only the checkbox ticks; unticking asks first. A ticked habit is struck through and its
  edge, name and checkbox fade to the theme's `HabitzTheme.colors.doneHabit` grey (contrast pinned
  by `ThemeColorsTest`).
- Minimal completion (spec: Home → Minimal completion): holding a habit's card on Home opens a
  `DropdownMenu` with one item, "Minimal completion" (its minimal version under it, then how many
  of the month's 4 are left, or why it is greyed out). What the menu offers is the pure
  `minimalOption` (`ui/home/MinimalCompletion.kt`, pinned by `MinimalOptionTest`); the limit itself
  is enforced again in the database transaction, so a double tap can't exceed it. Home's query
  carries `minimal` and `minimalUsed` (this month's count) per habit. Unticking deletes the row,
  which gives the minimal completion back.
- Categories (spec: Menu Screen → Categories; `ui/categories/`): Menu > Categories lists them
  A to Z (`CategoriesScreen`, "New category" bottom right); `NewCategoryScreen` /
  `EditCategoryScreen` share one form — name (`HabitNameField` with a label), the active habits
  as tickable cards (a habit in another category says "In X"; ticking moves it), then
  `ColorAndIconFields` (colours other categories use greyed out). Rules are the pure
  `CategoryDraft` (pinned by `CategoryDraftTest`): name, colour and icon required, names unique
  ignoring case, **colours unique** (its habits show it), and every one of its own habits unticked
  needs a category to move to (`moves`). On Edit, unticking one of its own habits opens
  `MoveHabitDialog` (the other categories); Save sends the moves to `CategoryDao.save(…, moves)`.
  Edit has Save (real changes only), Delete bottom left (**only when empty**: with habits it says
  to move them first; `CategoryDao.delete` refuses too) and the "Discard changes?" `LeaveGuard`.
  Every write goes through `CategoryDao`'s transactions and touches only `habits.categoryId` (and,
  on delete, its removed habits' `colorKey`), never a habit's history. A habit's category is also
  picked in Add / Edit Habit (`HabitCategoryField`, **required**, no "No category"). Home's hold
  menu shows the habit's category at the top (`HomeUiState.categories`, `CategoryBadge`).
- Finishing the day (spec: Home → "All done for the day"): ticking the last habit pops a gold star
  (`HabitzTheme.colors.star`) with a firmer buzz; a green card (`colors.done`) stays pinned at the
  bottom while `isDayComplete`. Whether a *tick* finished the day is decided by the pure
  `DayCompletionWatcher` (pinned by `DayCompletionTest`) once the tick lands in the list, never at
  tap time — ticks arrive from the database a moment later and two quick taps can land together.
- `app_settings` is written with per-column UPDATEs (`setThemeMode`), never by
  rewriting the row, so two screens can't overwrite each other's preference.
- `sync/` — cloud backup and sync (spec: Settings, added 2026-12-14), copied from Reevz Actz.
  `CloudSync` (`ReevzHabitzApplication.cloud`): idle while signed out; a sync pushes the dirty
  rows (categories, habits, ticks, then unticks and deletions) and clears each only if unchanged
  since, then pulls each table changed since its stored cursor (the cloud's `updated_at`, with a
  10 s overlap) and applies it through `SyncDao`'s transactions — skipping any row with unsent
  changes here, so the last change to reach the cloud wins. **Deletions win:** habit and category
  pushes never send `deleted`; a deletion goes up as its own PATCH. A pulled row pointing at a
  category or habit not seen yet fetches it first (`CloudApi.find`). It runs 1.5 s after any
  change (it watches `SyncDao.observeUnsynced`, so screens don't call it), on coming on screen and
  every minute while on screen (MainActivity). `CloudTables` = the three tables' columns and JSON;
  `NeonCloud` = HTTP to Neon Auth and the Data API (`HttpURLConnection` + `org.json`, no library);
  `CloudStore` = the session cookie and cursors in private prefs (never the password or JWT);
  `CloudFormat` = the pure parsing, pinned by `CloudFormatTest`. Settings' "Cloud backup"
  section is `ui/settings/CloudSection.kt` + `CloudViewModel`.
- **Edit Habit and Edit Category write only their own fields** (`HabitDao.updateDetails`,
  `CategoryDao.updateDetails`), never the whole row, so a change pulled from another device while
  an editor is open isn't overwritten. Whole-row writes (`HabitDao.updateRow`) are for tests.
- Every Add Habit field is required (name, description, minimal version, category, icon) — there
  is no colour field, the habit takes its category's; nothing is preselected. Edit requires the
  minimal version and a category too, so an old habit's first edit asks for them.
  Start From defaults to tomorrow.
- "Today" also restarts on clock / time zone / date change broadcasts (`util/clockChanges`), because
  the midnight delay counts elapsed time and can't see the wall clock jump.
- `ui/removehabit/` — Remove Habit: every active habit (incl. not yet started) in the lists' sort
  (`app_settings.homeSort`, `ui/common/HabitOrder` — shared comparator), multi-select by checkbox, confirm dialog with
  "Keep stats" (on by default). `HabitDao.remove` soft-deletes (`deletedOn = today`) or hard-deletes
  (completions cascade). Returns to Menu.
- `ui/habitorder/` — Habit Order (Menu, right after Edit Habit; spec: Menu Screen → Habit Order): every
  active habit with its description, numbered on the right in Home's order. Long-press and drag a
  card (with auto-scroll at the edges); TalkBack gets "Move up" / "Move down" actions, which the
  tests use too. Save (`HabitDao.setHomeOrder`, places 0, 1, 2… — touches nothing else) returns to
  the Menu; leaving unsaved asks "Discard changes?" via `LeaveGuard`. **It changes Home's order
  only**: Edit, Remove and Statistics keep `app_settings.homeSort` — the sort last picked with
  Home's old sort button, which Habit Order replaced and which nothing can change any more. New
  habits go on top (`HabitDao.insertOnTop`). The drag rules are pure (`habitorder/Reorder.kt`,
  pinned by `ReorderTest`); the gesture sits on the unmoving viewport, not the card, because a
  card's own coordinates jump whenever it swaps or the list scrolls. The cards are equal height
  (`SameHeightCards`), so a touch's slot is its height over one slot.
- Settings → "Clear deleted stats" (`DeletedStatsViewModel`, `HabitDao.purgeDeleted`): hard-deletes
  every soft-deleted habit and its completions after a counted warning. This and Remove without
  stats are the only user-data deletes in the app.
- `ui/edithabit/` — Edit Habit: list (active incl. not started, the lists' sort, via the shared
  `ui/common/activeHabitsInListOrder`) → editor for name/description/minimal version/category/icon, and the
  days on its Advanced options page. Save is enabled only for a real, complete change
  (`HabitEdits.changes`, normalised like Add); a change of days saves through
  `HabitDao.updateWithSchedule`, in one transaction. Back with
  changes asks "Discard changes?". The editor is `key`ed by habit id in the shell.
- **One-shot actions (Create, Save, Remove) use `ui/common/Submission`.** The ViewModel owns a
  `SubmissionTracker` and marks a token done when its write finishes; the screen holds the token
  (`rememberSubmission`, saved across rotation) and leaves when it sees it done. Never pass a
  "done" callback into an activity-scoped ViewModel: after a rotation it lands on a dead
  composition, the screen never closes, and Create could insert twice. Call `rememberSubmission`
  before any early return in the screen.
- Forward navigation is `pushFrom(current, to)`: only the screen on top can open another, so two
  taps in one frame can't stack two screens.
- Remove with "Keep stats" soft-deletes only habits that have started; not-yet-started habits
  have no history and are deleted outright (`HabitDao.remove`).
- **Leaving a screen goes through `ui/navigation/LeaveGuard`.** System back, the header arrow and
  a tapped breadcrumb all call the shell's `leaveTo(target stack)`; the screen on top can hold it
  up with `InterceptLeaving` (the Edit Habit editor, to ask "Discard changes?") and later approve
  it, landing on exactly the tapped target. Screens finishing their own job (Create, Save,
  Remove, Statistics' "habit gone") use `finish(screen)` = `popIfCurrent`, never a blind pop, so
  a breadcrumb tapped mid-save is never overruled. Breadcrumb crumbs before the current one are
  buttons (`BreadcrumbHeader`, tagged `breadcrumbs` for tests); `popTo(index)` jumps to them.
- `ui/habitform/HabitFormLayout` — `HabitFormScaffold` (scrolling form + fixed bottom-right action)
  and `HabitDetailsFields` (name, description, minimal version, Add's start date via
  `afterDescription`, category, icon — the icon tiles preview on the category's colour), shared
  by Add and Edit; `ColorAndIconFields` is the
  categories' (a habit has no colour picker).
- `ui/statistics/` — Statistics list (started active habits, then a "Deleted" section) → one
  habit's screen: a collapsible strip (name; X/Y, current and longest streak) over a month calendar.
  **All rules live in the pure `HabitHistory`** (day colours, numbers, paging range) and are pinned
  by `HabitHistoryTest` — change rules there, not in the UI. In short: due from Start From on the
  days of the schedule in force on each day (`HabitSchedule`; other days grey, `NOT_SCHEDULED`,
  counting for nothing and never breaking a streak; a month without a habit's day of the month
  skips it); a day done minimally is `MINIMAL` (a hollow green ring), adds to the streak but not to
  X in X/Y (counted on its own as "Done minimally"); earlier due days red but uncounted; today/deletion day count only once ticked (streak survives
  an unticked today); after deletion grey. Opens on the current month (deletion month if deleted);
  pages from the creation month. Day numbers pick black/white by best contrast.
  A Habits / Categories toggle (segmented button) tops the list and shows one or the other,
  Habits by default. The side showing lives on the back stack: Categories is its own
  `Destination.StatisticsCategories`, swapped in with `replaceTop` (never pushed), so Back
  skips it, a category's page returns to it, and each visit from the Menu starts on Habits.
  Only categories with any history are listed; a category's page
  (`CategoryStatisticsScreen`) shares the strip, pager and day circles (`StatsParts.kt`) and its
  rules are the pure `CategoryHistory` (pinned by `CategoryHistoryTest`), built from its habits'
  own `HabitHistory`s: habit-days X/Y and minimal are their numbers added up; the streak counts
  days with every due habit done (minimal counts; nothing due skips; today counts only once all
  are done); days are green / green ring / amber (`HabitzColors.partial`, kept apart from the
  today ring by `ThemeColorsTest`) / red / grey. It covers the habits in it now, whole history.
- Timer (Menu > Timer, spec: Menu Screen → Timer) — Google Clock-style. Saved timers are cards
  (`TimerListScreen`, two-column grid, shortest first; empty → the number pad inline); + opens
  `Destination.NewTimer` (number pad), whose Start saves + starts and `replaceTop`s itself with
  `Destination.SavedTimer(duration)` (crumb "25:00": ready page with play + bin, or the countdown
  when it is the one going). One timer at a time: `TimerState.preset` says which saved timer is
  going (kept through pause/+1:00); starting another while one is underway asks first
  (`rememberTimerStarter`). **All rules are pure functions in `timer/TimerState.kt`** (states,
  preset, +1:00, saved-list order/encoding, keypad digits, display format), pinned by
  `TimerStateTest`; times are on the since-boot clock (`SystemClock.elapsedRealtime`), never wall
  time. `timer/TimerController` (app-wide singleton) is the only thing that changes the timer or
  the saved list: saved lengths live in the `saved_timers` SharedPreferences (a list of numbers,
  not habit data — deliberately not in Room); the running timer in `timer` (cleared by a reboot).
  It sets an exact alarm for the end (`TimerReceiver` settles it — a coroutine delay would
  stall while the phone sleeps), keeps the countdown notification in step, and starts/stops
  `TimerRingService` (foreground, `mediaPlayback`: alarm sound on the alarm volume + vibration until
  Stop; its "Time's up" notification is a full-screen intent: with the phone asleep or locked
  Android opens `ui/timer/TimesUpActivity`, which turns the screen on and shows over the lock
  screen — only the ringing timer, never habits, in its own task — and closes once it stops
  ringing; in use, the pop-up just stays up). Manifest holds
  the permissions for this (notifications, exact alarm, full-screen intent, foreground service,
  vibrate, wake lock). Notifications open the app via `TimerNotifications.openTimerIntent` →
  `MainActivity` → `ReevzHabitzApp(openTimerRequests)` → `timerBackStack(preset)` (the running
  timer's page). The countdown ticks with
  `withInfiniteAnimationFrameMillis` so Compose UI tests (which pause infinite animations) can idle;
  in tests the real alarm rings the timer. `AppFlowsTest` resets the timer, deletes saved
  timers and grants notifications before every test.
- Testing text input on the emulator: `adb shell input text` with a whole string types faster than
  the emulator keyboard keeps up with in a word-capitalising field and drops letters. Send one
  character per `input text` call to get human-pace typing.

Generated assets — edit the script, not the output:
- `tools/fetch_habit_icons.py` → `res/drawable/habit_*.xml` (Material Symbols, Apache 2.0; see
  `docs/THIRD_PARTY.md`). Add icons here *and* in `HabitIcons.kt`.
- `tools/make_icon.py` → the adaptive launcher icon layers (raised fist). minSdk 26 means no PNG
  mipmaps are needed.

**Schema v1 has been on the phone since 2026-10-03 and is frozen.** Every schema change from now
on is a version bump plus a migration (`@AutoMigration` where additive). Never edit v1 in place.
v2 (`habits.days`) and v3 (`habits.homePosition`; `SeedHomePositions` numbers habits in the
order Home showed) went onto the phone on 2026-11-10, v4 (`habits.minimalDescription`,
`completions.minimal`) on 2026-12-07, and v5 (`categories`, `habits.categoryId`) on 2026-12-12;
all are frozen the same way. v6 (cloud: `uuid`, `dirty`, `erased_*`; the hand-written
`MIGRATION_5_6`, additive — no table is rebuilt) went onto the phone on 2026-12-14 (every
habit, tick, category and setting checked identical afterwards) and is frozen too. v7
(`habits.monthDays`, `habits.pastSchedules`; `AutoMigration(6, 7)`, two columns with defaults)
went onto the phone on 2026-12-24 (every habit, tick, category and setting checked identical,
nothing marked unsynced) and is frozen too.
Before any `connectedAndroidTest` on the phone, back up its database (see Data guidelines) — the
test run uninstalls the app and deletes it. Run instrumented tests on the emulator only: **when
the phone is plugged in, set `ANDROID_SERIAL=emulator-5554` first**, or Gradle runs them on every
connected device, the phone included. Update the phone with `adb -s 00050146M001006 install -r`
(keeps data).

Emulator testing tips: run adb from Git Bash with `MSYS_NO_PATHCONV=1`, or device paths like
`/data/local/tmp` get rewritten to Windows paths. `adb root` + `adb shell date MMDDhhmmYY.ss` sets
the clock (turn `auto_time` back on afterwards).

A local emulator, `habitz_test` (Android 14, Pixel 7 profile), exists for verification while the
phone is not connected. Start it with
`emulator -avd habitz_test -no-window -gpu swiftshader_indirect`; it is slow (software GPU) and
its System UI may show a "not responding" dialog on first boot. To try the lock screen, `adb shell
locksettings set-pin 1234` — and `locksettings clear --old 1234` after: the device tests all fail
("No compose hierarchies found") while its lock screen is showing.

## Neon (cloud backup and sync — built 2026-12-14)

- **The same Neon project as Reevz Actz** (owner's choice; one account for both apps):
  `silent-queen-33954804` ("reevz-neon-project"), org `org-proud-grass-03287472`, branch
  `production`, database `neondb`. Linked with `neon link` (Neon CLI); the link is in `.neon`
  (git-ignored). Reevz Termz's `termz_*` tables live there too.
- `neon.ts` declares `auth: true, dataApi: true`, as Actz's; `package.json` (`@neon/config`,
  `@neon/env`) is for the CLI only, not the Android build. `node_modules/` is git-ignored.
- **Credentials are in `.env.local`** (`DATABASE_URL`, `DATABASE_URL_UNPOOLED`, …, from
  `neon env pull`), git-ignored. Never print, paste or commit them, and never build them into the
  APK. The app holds only the public endpoints (`NEON_AUTH_URL`, `NEON_DATA_API_URL` in
  `sync/NeonCloud.kt`), the same as Actz's: the Data API answers only a signed-in user's JWT,
  and RLS limits it to that user's rows.
- The cloud tables are `public.habits`, `public.habit_completions` and `public.habit_categories`
  — **`cloud/schema.sql` is their source of truth** (re-runnable): uuid ids (a tick's key is
  habit + day), `user_id` default `auth.user_id()`, `updated_at` set by a trigger
  (`private.habitz_touch`, the server's clock), RLS `<table>_own`, `authenticated` may
  SELECT/INSERT/UPDATE (no DELETE — removals are `deleted = true`), nothing for `anonymous`.
  `habits.category_id` has no foreign key, as on the phone. `habits.month_days` /
  `past_schedules` (v7, added 2026-12-23) hold the days of the month and the earlier schedules,
  in the phone's own encoding. Change the schema here and in
  `sync/CloudTables.kt` together, then `neon data-api refresh-schema`. Run SQL without printing
  credentials: read `DATABASE_URL_UNPOOLED` from `.env.local` inside a script (e.g. Node with
  `pg`); `psql` isn't installed.
- Neon Auth is shared with Actz: email + password, verification off, sign-up sends
  `Origin: http://localhost` (works because `neon neon-auth domain allow-localhost` is on — don't
  turn it off; both apps need it).
- Checked live on 2026-12-14 on the emulator with a throwaway account (then deleted with
  `neon neon-auth user delete <id>` and its rows): sign-up, everything on the phone → cloud,
  tick / untick / remove for good / delete a category → cloud (PATCH works on Android's
  `HttpURLConnection`), another device's rename / new habit in a new category / minimal tick /
  deletion → Home within seconds of coming on screen, a fresh install signing in (wrong password
  first) getting everything and nothing deleted, offline and back, sign out keeping the habits.
  Check the same way after changing sync, and clean up test accounts.
- **The desktop app** (`C:\Users\reeva\OneDrive\Desktop\reevz_habitz_desktop`, its own
  CLAUDE.md; spec: SPEC.md → Desktop app) syncs with this one through the same tables, with ports
  of `sync/` and of the pure rules (statistics, ordering, minimal completion, drafts). **A change
  to sync, the cloud tables or a shared rule must be made in both apps.** Its live tests
  (`npm run test:live`) and `node test/live/emulator.e2e.js` (this app on the emulator and the
  desktop's page, syncing both ways, then the two databases compared row by row) check them
  together.

## Toolchain notes (non-obvious — read before touching Gradle)

- **AGP 9.3.3**, Gradle 9.5.0, Kotlin 2.2.10, Compose BOM 2026.02.01, Room 2.8.4, KSP
  2.2.10-2.0.2.
- **There is no `org.jetbrains.kotlin.android` plugin.** AGP 9 compiles Kotlin itself. Only
  `com.android.application`, `org.jetbrains.kotlin.plugin.compose` and `com.google.devtools.ksp`
  are applied. Don't "fix" this by adding the Kotlin Android plugin.
- `minSdk` is 26 so `java.time` is available without desugaring (decision T1).
- `compileSdk` uses the AGP 9 block form: `compileSdk { version = release(37) }`.
- Release build type uses `optimization { enable = false }` — the AGP 9 replacement for
  `isMinifyEnabled` / `proguardFiles`. R8 is currently off.
- R8 keep rules live in `app/src/main/keepRules/rules.keep`, not `proguard-rules.pro`.
- Gradle **configuration cache is enabled**. Build logic that isn't configuration-cache-safe will
  fail the build.
- All dependencies and versions go through the version catalog at `gradle/libs.versions.toml` —
  never hardcode a version in `app/build.gradle.kts`.
- **`android.disallowKotlinSourceSets=false` in `gradle.properties` is load-bearing. Do not remove
  it.** KSP registers its generated sources through `kotlin.sourceSets`, which built-in Kotlin
  rejects by default (AGP issue #386221070).
- KSP must track the Kotlin version: Kotlin 2.2.10 pairs with KSP `2.2.10-2.0.2`.
- `compileOptions` targets **Java 17** while the Gradle daemon toolchain is Java 25. That is
  intentional — the daemon JVM is not the bytecode target. No `jvmTarget` / `jvmToolchain` block is
  needed.
