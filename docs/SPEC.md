# Reevz Habitz — Product Spec

> Source of truth for what the app does. Written by the app's owner; kept verbatim. If an
> implementation question isn't answered here, ask rather than guess.

I am creating a Habit Tracking application. This application will basically help me build habits everyday. It will help me keep track of which habits I completed for the day and which ones I didn't. The app is going to be as minimal as possible. It will only have features which I actually need and no other bloat. 

App Name: `Reevz Habitz`
App Icon: Fist raised up (Signaling Victory).
The Phone in use: `Nothing Phone 2a`

The application will have 7 main screens:
1) `Home`
2) `Menu`
3) `Add Habit`
4) `Remove Habit`
5) `Edit Habit`
6) `Statistics`
7) `Settings`

The entire app will have a header at the top whose contents will change depending on which screen is shown. The header is not very thick, it should be thin and simple.

---
## Home 

The header will just show the current date on the left most side (like '03 October') and the right most side will have two icons. A sort icon and a menu icon (when user clicks it, it will open the `Menu` screen).

Below the header, all the habits will be displayed as a stack of horizontal cards, one after the other with no gaps between the cards. There will be just thin grey lines separating the cards. It should just look like a simple stack. Those cards will have a left edge with an icon on it. Those left edges will also have different colors (the color and icon for each habit is assigned by user in the `Add Habit` section of the app).  The icons will always be pure white against the color of the edge.

After the left edge, the name of the task is displayed. It will have the same font color as the color of the left edge.

> **Changed 2026-12-24:** a habit's colour is its **category's** (see Menu Screen → Categories), so the colours show which habits belong together. The icon is still the habit's own.

On the right side of each card, there will be a checkbox. When user clicks on it, it means that the habit has been completed for today. The habits displayed on the Home screen are only habits that have to performed for TODAY (the current day shown on the header). 

When user clicks on the checkbox of a habit card, then that tick mark will appear on the checkbox and the habit name will appear crossed out. Then that card will appear at the bottom of all the habits.

In short, all the habits that are yet to be complete will be shown at the top and the completed habits will just float to the bottom (after the checkbox is ticked and the habit name is crossed out).

If the name of the habit is too long then it should wrap appropriately (it should not overlap with the checkbox).

The complete habits will be crossed out at the bottom of the screen and their checkboxes will have a tick mark. If the user clicks on the tick mark then a dialog box must open asking if the user wants to mark that habit as 'Not done' for today. If user clicks 'Confirm' then that habit will be active again and will appear along with the active undone habits.

The habits are sorted alphabetically by default. When user clicks on the 'Sort' icon on the header then that habits will be sorted in different ways. I want the sort icon button to toggle between these 3:
1. Alphabetical arrangement
2. Newest to Oldest
3. Oldest to Newest

Every time I click on the sort button, it should toggle between these 3. If the habits are currently arranged as 'Newest to Oldest' and then I click on the sort button, then the arrangement will become 'Oldest to Newest'. If I click on the sort button again it will become 'Alphabetical' and if I click again it will become 'Newest to Oldest' again and so on.

> **Replaced on 2026-11-10 by Menu → Habit Order:** the sort icon is gone from Home's header, and Home shows the habits in the order set there (see Menu Screen → Habit Order).

Since the habits shown on the Home screen are only of the current day, their status gets reset after 12:00 am when the new day begins.

The habits must appear every single day in their 'undone' status (unticked).

### All done for the day

After all the habits are ticked for a day, the user should feel good for completing them. When the user ticks the last habit of the day, a star pops up for a moment (a big gold star in the centre of the screen that pops, grows a little and fades out, with a firmer haptic) and then disappears. The star only appears when the user ticks the last habit for the day.

After the star appears, a green card stays pinned at the bottom of the screen that says 'Everything is complete. Fantastic!' The green card must only exist while all habits for the day are done: if the user unticks any habit, it goes away.

### Minimal completion

Sometimes I may not be able to fully complete a habit due to a lack of time or a busy schedule. So each habit has an option of minimal completion: if I can't juggle a football for 12 minutes, I will try to do it for at least 2 minutes; if I can't read 10 pages of a book, I will go for 2 pages.

- Long-pressing a habit on the Home screen opens a small menu with only one item: 'Minimal completion', with the habit's minimal version written under it and how many are left this month.
- Clicking it crosses the habit out like a normal tick and it sinks to the bottom with the done habits. Its checkbox shows a dash instead of a tick, so it is clear it was done minimally. Unticking works the same as for any done habit (it asks first).
- Each habit gets only **4 minimal completions per month**, so I don't always do the minimal version. They reset on the 1st of the next month. Unticking a minimal completion gives it back.
- When it can't be used, the menu item is greyed out and says why: already done today, all 4 used this month (and when more come), or the habit has no minimal version yet.
- Finishing the day with minimal completions still counts as finishing the day (star and green card).
- In Statistics, minimal completions don't break the streak (they add to it like a full day), but they don't count as a full completion (see Statistics).

> **Added 2026-12-12 — categories** (see Menu Screen → Categories): when the held habit is in a category, the menu shows that category at the top (its icon and name, in its colour), with the menu items under it. A habit with no category shows no heading.

---
## Menu Screen

The user will arrive at the menu screen when they click on the Menu icon on the header of the Home screen. The Menu screen looks like the Main Menu page of a video game. It will show seven buttons on the screen. All arranged like a stack. This time the stack will have gaps between the buttons. These are the seven buttons:

1. `Add Habit`
2. `Remove Habit`
3. `Edit Habit`
4. `Habit Order`
5. `Statistics`
6. `Settings`
7. `Timer`

> **Added 2026-12-12:** an eighth button, `Categories`, right after `Habit Order` (see Categories below).

The header of the menu screen will just have a arrow on the left most side that when clicked will return the user back to the Home screen. Put breadcrumb next to the arrow so that user knows where they have navigated (it will look like `Home > Menu`).

### Timer

A generic timer for allocating time to a task before doing it, so there is no need to switch to the Clock app. It looks and works like the timer in Google's Clock app:

- Every time the user creates is saved as a card, so the same time never has to be typed again. The Timer screen shows the saved timers as cards in a two-column grid, shortest first, with a `+` button to create a new one. With none saved yet, the number pad shows straight away.
- Creating: set the time on a number pad (`1`–`9`, `00`, `0`, backspace). Digits fill `00h 00m 00s` from the right, so typing 5, 3, 0 reads `00h 05m 30s`. A play button appears once a time is typed; pressing it saves the time as a card and starts it.
- Tapping a card opens that timer full screen (`Home > Menu > Timer > 25:00`): its full ring and time, a play button to start it, and a bin to delete it.
- Running, a ring counts down around the time left, with pause/resume, `+1:00` and Reset. Reset (and Stop, once it has rung) brings the timer back to its full time, ready to start again. The running timer's card shows its time left.
- One timer runs at a time. Starting another while one is running or paused asks first, then replaces it.
- It keeps running when the user leaves the app or the screen turns off, with a notification showing the countdown (Pause/Resume, `+1:00`). Tapping the notification opens that timer.
- When time is up it rings with the phone's alarm sound and vibrates until stopped, even with the app closed or the phone locked. The 'Time's up' alert offers Stop and `+1:00`.
- If the screen is off or the phone is locked when it rings, the screen wakes up to a full-screen 'Time's up' page over the lock screen (Stop, `+1:00`), like the Clock app. It shows only the timer and does not unlock the phone.

The header shows the breadcrumb `Home > Menu > Timer`, then `> New` on the number pad or `> 25:00` on a timer's page.

### Habit Order

I want to be able to perform my habits in a certain order whenever possible. So instead of sorting the Home screen A–Z or by oldest/newest, the order is set here (`Home > Menu > Habit Order`):

- All the active habits and their descriptions are displayed as cards, with each one's position number on the right-hand side of the card, so the positions are clear even with many habits.
- Hold a habit and drag it up or down to move it; the list scrolls when it is dragged near the top or bottom.
- 'Save' at the bottom right stores the order and returns to the Menu. The habits then appear in this order on the Home screen. Leaving without saving asks first.
- This only affects the order on the Home screen, nothing else. Completed habits still sink to the bottom of Home (in this order too). A newly added habit goes at the top.
- The sort icon on Home's header is gone. Edit Habit, Remove Habit and Statistics keep the order they had (the sort last picked).

### Categories

I want each habit to come under a category, for example 15 push-ups → Muscle Building, walking for 12 minutes → Cardio, reading → General Knowledge, watching a Karpathy video → General Tech Knowledge, researching improvements in systems → Company Tech Knowledge (`Home > Menu > Categories`):

- A category has a **name, a colour and an icon** (picked like a habit's) and looks like a habit card. Names are unique (ignoring capitals) and capitalised like habit names.
- Each habit is in **at most one** category; a habit can be in none, and a category can have no habits.
- The Categories screen lists every category (A to Z) with how many habits are in it, and 'New category' at the bottom right.
- New category, and a category's own page (tap it): name, the habits in it (tick them, like Remove Habit's cards; a habit already in another category says so, and ticking it moves it here), colour and icon. 'Create' / 'Save' at the bottom right; leaving a category's page with unsaved changes asks first.
- A category's page has 'Delete' at the bottom left. It asks first; its habits stay, with no category, and keep all their stats.
- A habit's category can also be picked in Add Habit and Edit Habit (an optional 'Category' field).
- In Statistics, each category with any history has its own page (see Statistics).

> **Changed 2026-12-24 — habits take their category's colour.** Every habit is now in **exactly one** category, and is shown in that category's colour everywhere (Home, the lists, Statistics); a habit no longer has a colour of its own to pick.
>
> - **One colour per category:** no two categories share a colour (in the colour grid, colours other categories use are greyed out), so a colour always tells the category. A category's colour and icon can still be changed on its page; changing the colour recolours its habits.
> - **Unticking** one of a category's own habits on its page asks which other category it moves to (with no other category, it says to make one first). Ticking a habit from another category still moves it here.
> - **Delete** works only on an empty category: with habits still in it, it says to move them to another category first. Removed habits (stats kept) left in it keep its colour.
> - In Add Habit and Edit Habit, **Category** is required (see those screens).
> - Habits from before this change that have no category (removed ones, or one whose category was deleted on a device not yet updated) show the colour they had; an active one's next edit asks for a category.

---
## Add Habit Screen

After user clicks on the `Add Habit` button in the Menu they will be taken to this screen. This `Add Habit` screen is where user is able to create a habit. Any habit created in this section will show up on the Home screen as a card. The user can only create one habit in this screen.

The screen will look like a form with just Five inputs to be taken from the user:
1. Habit Name - Text Field (After user types the name of the habit, it should automatically capitalize the first letter of every word).
2. Description - A description of the habit that will be plain text field
3. Color - The habit will be assigned a color. There must be many good colors to choose from. This color will be the one displayed as the color of the left edge of the habit card on the home screen. And it will also be the color of the habit name displayed on the card.
4. Icon - The habit will be assigned an icon. This icon will be the one displayed on the left edge of the habit on the home screen.
5. Start From - The date when the habit will start showing in the home screen. By default, it shows the next day (tomorrow). User cannot select any past dates. This will be a calendar date selection (Date Picker).

> **Added 2026-12-07:** a sixth input, **Minimal version**, right under Description: what the minimal completion of the habit is (e.g. '2 pages' for 'Read 10 pages'; see Home → Minimal completion). It is required, like every other input.

> **Added 2026-12-12:** a **Category** field (a drop-down of the categories, or 'No category'), above Colour. It is the one optional input. With no categories yet it is greyed out and says to make them in Menu → Categories.

> **Changed 2026-12-24:** **no Color input** — the habit takes its category's colour. **Category** is required (no 'No category'); it says "The habit takes its colour.", and the icons preview on that colour once one is picked. With no categories yet it is greyed out and says to make one in Menu → Categories first, and the habit can't be created.

At the bottom right of this screen will be a button labelled 'Create.' When it is clicked, the habit will get created and will be shown in the Home screen on the 'Start From' date (It is like scheduling). After clicking on the 'Create' button, the user will be redirected to the Menu screen. If they want to create another habit, they must click on the `Add Habit` button and repeat the process.

### Advanced options

Some habits only occur on certain days of the week (like only Monday, or Tuesday and Friday). While adding a habit, a small advanced options icon sits at the bottom left of the screen, beside 'Create'. Clicking it opens a new page (`Home > Menu > Add Habit > Advanced`); the back button returns to the Add Habit page exactly as it was left, mid-creation. This page holds customisations of individual habits that most habits never need, so future ones go here too without cluttering the form.

- **Repeat on**: seven day circles, one per day of the week. By default every day is on, so the habit appears every single day. Turning days off makes the habit appear on Home only on the days left on. At least one day is needed. When not every day is on, the chosen days show next to the icon (e.g. 'Tue, Fri').
- ~~The days are chosen when the habit is created and can't be changed later in Edit Habit, so its statistics never shift.~~ Changed 2026-12-23: see below.
- In Statistics, the days a habit isn't set to appear on are grey circles (like future days) and count for nothing: they aren't in X/Y and don't break a streak.

> **Changed 2026-12-23 — days can change, and can be days of the month.** Asked for in these words:
> "I want to be able to edit a habit so that it only occurs on certain days of the week. Currently, this can only be done through 'Add habit'. But I want to be able to do this for an existing habit too. For example, if I decide to do pushups every monday and thursday instead of everyday. Also, keep an option where I am able to choose the days of a month where I must do that habit (I don't need it now but it will be useful later)."
>
> - **Edit Habit has Advanced options too**, the same icon at the bottom left of the editor (`… > Edit Habit > Edit > Advanced`), showing the habit's days. Going back returns to the editor as it was left; Save saves the new days with everything else. Leaving the editor with unsaved changes asks first, from the Advanced page as well.
> - **Repeat on** has a toggle: **Days of the week** (the seven circles, as before) or **Days of the month** (the numbers 1 to 31). A habit uses one or the other, not both (owner's choice). Either way at least one day is needed; the chosen days show next to the icon (e.g. 'Mon, Thu' or 'Monthly: 1st, 15th').
> - **The past keeps its days** (owner's choice): a change counts **from today on** (owner's choice), or from tomorrow if the habit is already ticked today, so that tick still counts. Every earlier day keeps the days the habit had then, so its statistics don't shift: a Monday that was due before the change is still due in its history. The Advanced page in Edit says so.
> - **A month without the day skips it** (owner's choice): a habit on the 31st is not due in a month with 30 days, and nothing is due in its place. The page says so when such a day is picked.
> - Home and Statistics go by the days in force on each day. Category statistics follow their habits' days. The days (and the earlier ones) sync like the rest of a habit.

---
## Remove Habit

After user clicks on the `Remove Habit` button in the Menu Screen they will be taken to this screen. This `Remove Habit` screen is where user is able to delete an existing habit. All the habits will be shown to the user just as how it is shown on the Home screen, but with one difference. Here, the user can select multiple habits to delete. The habit cards in this UI will look similar to the cards in the Home Screen along with the checkbox. The only difference here is that the habit cards will also mention the description of each habit on the card. Even the left edge and icon will remain the same. The user can use the checkboxes to select multiple cards. After selecting one or more cards the user will click on the 'Remove Habit(s)' button on the bottom right of the screen. When that button is clicked, a confirmation dialog box will appear. In the confirmation dialog box, there will be a toggle button. The toggle asks if the stats for the deleted habits must be kept or not. This toggle button will be on by default (stats are kept by default). The header for this screen will just have a 'back' button that will take user back to the menu page.

---
## Edit Habit

After user clicks on the `Edit Habit` button in the Menu they will be taken to this screen. This `Edit Habit` screen is where user is able to Edit an existing habit. Any edit made in this section will show up on the Home screen. All the habits will be shown to the user just as how it is shown in the `Remove Habit` screen except for the checkboxes. User can choose a particular habit and edit any of the details related to it. So when they click on a habit they will go to another screen and be able to edit the following for that particular habit:
1. Habit Name
2. Habit Description
3. Color
4. Icon

> **Added 2026-12-23:** the days the habit is due on, in **Advanced options** (see Add Habit Screen → Advanced options). A change counts from today on; earlier days keep the days they had.

> **Added 2026-12-07:** the **Minimal version** (see Home → Minimal completion) can be edited here too. It is required: habits created before minimal completion existed have none, and their first edit asks for one. Until they have one, their Home menu says to add it here.

> **Added 2026-12-12:** the habit's **Category** can be changed here too (or set to 'No category'). Its history goes with it: a category's statistics always cover the habits in it now, with their whole history.

> **Changed 2026-12-24:** **no Color** here either: moving a habit to another category gives it that category's colour. **Category** is required, as in Add Habit: there is no 'No category', and a habit without one needs one picked before it can be saved.

There will be a 'Save' button on the bottom right. When user clicks it, they will be taken back to the Edit habit screen where all the habits are listed (they can edit another habit if they want).  

When a particular habit is being edited, the header will have a back button in case user wishes to discard any changes made to go back to the screen with all the habits displayed. When that back button is clicked after a change is made then a confirmation dialog box will warn user that the changes will be discarded.

---
## Statistics

After user clicks on the `Statistics` button in the Menu they will be taken to this screen. This `Statistics` screen is where user is able to see statistics for an existing habit or for a habit that has already been deleted. 
 All the habits will be shown to the user just as how it is shown in the `Remove Habit` screen except without the checkboxes (same UI as the `Edit Habit` page). All the deleted habits will also be shown to the user at the bottom (treated as a separate section). User can choose a particular habit and be able to see the statistics related to it. So when they click on, say habit A, they will go to another screen. In this screen, the UI looks like a calendar and user can see everything month-wise only. By default, the current month will be open. Each day will be shown as a circle. 

You must follow this:
1. The days where habit A has been completed = Green circle
2. The days where habit A has not been done = Red circle
3. The future days = greyed out circle
4. The past days before the habit got created = Also red circle
5. Current day must have a yellow ring around the circle to show that it is the current day and it will also follow the same color scheme as the other days (red circle if undone and green if done)

Even deleted habits must follow the same scheme but in their case, when user clicks on them it will first open the month where the user deleted the habit (instead of the current month). Even the year must be shown in this calendar UI even though only month-wise navigation is possible.

Above the calendar UI there will be a thin strip right below the header. This strip will be an accordion (collapsed by default) that will show four statistics related to habit A when expanded:
1. How many days have been completed expressed as the total number of days that the habit had to be carried out. For example, 50/65 would mean that out of the 65 days that I was  supposed to do the habit, I did 50.
2. The current completion streak, example '5 days'
3. The longest completion streak, example '130 days'

Obviously the streak for a habit breaks when one day is missed. Just like Snapchat or Duolingo.

> **Added 2026-12-07 — minimal completions** (see Home → Minimal completion): a day done minimally is a **green ring** (a hollow green circle) in the calendar. It keeps the streak going and adds one to it like a full day, but it doesn't count as a full completion: the 'Days done' X/Y counts only full completions (the minimal day is still one of the Y days due). The strip has a line, 'Done minimally', with how many days were done minimally.

> **Added 2026-12-12 — categories** (see Menu Screen → Categories): the list starts with a **Categories** section (each category with any history, and how many habits its stats cover), then the habits under a **Habits** heading, then Deleted. A category's page looks like a habit's:
> - The strip: **Habit-days done** X/Y (its habits' own numbers added up: a habit-day is one habit due on one day), **Habit-days done minimally**, and the **current and longest streak** of days on which *every* habit in it that was due got done (minimal completions count as done). A day when none of its habits was due neither adds to a streak nor breaks it; today counts once everything is done, and until then doesn't break the streak.
> - The calendar: **green** when every habit due that day was done, a **green ring** when all were done but some only minimally, **amber** when some were done, **red** when none were, and **grey** when none was due (or the day is still to come). Today has the yellow ring.
> - It covers the habits in the category now, with their whole history, removed ones (stats kept) included up to their removal.

> **Changed 2026-12-13:** so the list isn't cluttered with both, a **Habits / Categories toggle** at the top of Statistics switches between the habit list (with its Deleted section) and the category list. It is on **Habits** by default, every time Statistics is opened from the Menu; coming back from a habit's or category's page keeps whichever side was showing.

---
## Settings

After user clicks on the `Settings` button in the Menu they will be taken to this screen. This `Settings` screen is where user is able to see configure the settings related to the application. The section will contain the theme toggle of the app. There will be 4 themes: light, dark, vs code dark and tokyo night dark. The tokyo night theme should be reminiscent of the tokyo night (dark) theme of vs code. The vs code dark will be reminiscent of the vs code default dark theme.

Aside from the theme toggle, the settings section will also have an option called 'Clear deleted stats'. On clicking it, it will inform user that the stats of deleted habits will be cleared completely. User will then confirm after the warning and all the statistics associated with previous (now deleted) habits will be deleted from the Database.

The settings section will only have these 2 buttons for now.

> **Added 2026-12-14 — cloud backup and sync.** Asked for in these words:
> "I want you to add Neon DB cloud sync to this app. You must do it exactly as how it is done with this app: C:\Users\reeva\AndroidStudioProjects\ReevzActz". Neon project: **the same one as Reevz Actz** (owner's choice), so one account works for both apps.
>
> Between Theme and Data, Settings has a **Cloud backup** section, as in Reevz Actz. Signed out, "Back up and sync" has a **Sign in** button that opens a sign-in dialog (email and password, or "Create an account"); signed in, it shows the email, how syncing is going ("Synced at 1:43 PM", "Syncing…", "Offline. Changes sync when you're back online.") and **Sign out**. The app works exactly the same signed out — nothing leaves the phone until you sign in.
> - *What syncs:* habits (everything about them: name, description, minimal version, colour, icon, start date, weekdays or days of the month and the days they had before, place in Habit Order, category, removed with stats kept), ticks (full and minimal, and unticking) and categories. Not the theme, the old list sort or the timers — they are per device.
> - *Signing in* sends everything on the phone up to the account and brings the account's habits down, so two phones signing into one account end up with both sets. *Signing out* keeps everything on the phone.
> - *When:* a moment after each change; when the app comes on screen; and every minute while it's on screen, to bring in another device's changes. Changes made offline wait and go up later. No background sync while the app is closed (as in Reevz Actz).
> - *Conflicts (my default; not asked):* the last change to reach the cloud wins, per habit, tick or category, and a change here that hasn't gone up yet is kept over the cloud's older one. **Except deletions:** a habit removed without its stats, a cleared deleted habit, or a deleted category stays deleted everywhere, even if another device edited it meanwhile.
>
> So Settings now has three things: the theme, Cloud backup, and Clear deleted stats.

---
## Desktop app

> **Added 2026-12-14.** Asked for in these words: "C:\Users\reeva\OneDrive\Desktop\reevz_habitz_desktop now make the desktop app for reevz habitz. Just like how reevz actz had. Put the shortcut in my desktop: C:\Users\reeva\OneDrive\Desktop. Make sure the syncing works"
>
> Built like Reevz Actz's desktop app: a small local app in `C:\Users\reeva\OneDrive\Desktop\reevz_habitz_desktop`, opened from the "Reevz Habitz" shortcut on the desktop, in a window of its own. It has every screen of this app that syncs — Home (tick, hold or right-click for a minimal completion), Add / Remove / Edit Habit, Habit Order, Categories, Statistics and Settings — with the same rules, and syncs with the phone through the same account. **No Timer** (owner's choice: timers are per device and don't sync). Its theme is its own, like the phone's.
