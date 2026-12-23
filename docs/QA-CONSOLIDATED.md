# PINPOINT – Consolidated QA findings

Sources:
- **[S]** Progress Tracker sheet, section *"Quality Assurance List by PM & PO – Connection of the Flowchart and System"*.
- **[MU]** Q.A Comments doc, tab *Mari's Comments (UI/UX)*.
- **[JU]** tab *Jared's Comments (UI/UX)*.
- **[MS]** tab *Mari's Comments (system)*.
- **[JS]** tab *Jared's Comments (system)* (summary table).

Rows marked *Working* with no note in the sheet need no change and are left out. Findings that point to the same problem are merged into one item.

| # | Item | Reported in | What was asked | Fix in the system |
|---|---|---|---|---|
| 1 | **Verification needs photo evidence** | S (Newsfeed), MS (Critical: "Verified even without photos") | No report becomes Verified without a clear photo. If the photo fails the checks, the admin rejects or deletes it. | Verify requires a photo and all four image checks; "Verify without the photo" is removed. Demo verified reports get photos. |
| 2 | **Hazard type open to any hazard** | S (Limited Hazard Type), MS, JU ("More Options"), JS | Keep the six choices, and let users type a hazard not on the list. | Add an **Other** chip that opens a "Type the hazard" field; the typed text becomes the report title. |
| 3 | **Location: dropdown and typing** | S (Specific Address & Validation, Location inside Drop Pin), MS | Registration address and Drop Pin location both need a dropdown option, keeping typing. | A **Barangay** dropdown (the 27 San Pedro barangays) next to a typed street field, on registration and Drop Pin. The saved text always names the barangay, so every screen shows the same one (also covers MU #3, report location consistency). |
| 4 | **Zoom on the Drop Pin map** | S (Pin Location Map) | The map for placing the pin is hard to use. | Zoom in / zoom out buttons on the placement map, plus "Use my current location". |
| 5 | **Citizen names** | S (Citizen Names), MS | Show the citizen's username from their account, not "Kapitbahay". | Add a **Username** field at registration (unique, 3–20 characters). Comments, feed and notifications show the username. Email and address stay private. |
| 6 | **Password is hard to create** | S (Create an Account), MS (account validation) | The strict 8–12 character rule is hard to meet blindly. | Keep the proposal's 8–12 rule, with a live counter and check under the field, plus show/hide. |
| 7 | **Recovery code never reaches a real email** | S (Forgot Password Code), MS | Codes sent to a real address never arrive. | Send the code through SMTP when `mail.smtp.*` is set in `config/pinpoint.properties` (e.g. a Gmail app password). Without it, the code still goes to the server window and `data/outbox.log`. |
| 8 | **Verification code error wording** | MU #2 | Wrong code shows a password message. | "Please enter the correct verification code." |
| 9 | **Search error wording** | MU #4 | "Please enter an input" is unclear. | "Please enter a hazard, location, or report ID before searching." |
| 10 | **Field-specific error messages** | MU #5 (Edit report "!!!"), MU suggestions, MS (wording) | Say which field is wrong. | Errors name the field, e.g. "Please enter a valid report title". Titles and descriptions must contain letters or numbers. |
| 11 | **Language consistency** | JU (×3: start toggle, switching mid-flow, photo text), JS (High), MS (wording) | English mode mixes Tagalog; the toggle seems to do nothing. | English is fully English and Filipino is fully Filipino. The choice on Start carries through login and registration. |
| 12 | **Pending status in dark mode** | MU #1 | Pending must look the same in dark mode. | Pending chip checked and styled in both themes. |
| 13 | **Leaderboard Top 10** | MS, JU ("Where is the leaderboard?") | Show up to 10 officials, not 3. | Demo data covers all 10 offices; the list always fills up to 10 when records exist. |
| 14 | **Duplicate back buttons on report detail** | JU, JS (Medium) | "Back" at the top and "Back to Map" at the bottom do the same thing. | One bottom button that names where it goes (Feed, Map, My Reports, Inbox). |
| 15 | **Back from a post goes to the wrong place; post #2 opens post #1** | JU, JS (Medium) | Back returns to the Feed; each post opens itself. | Already fixed in the rebuild; checked again. |
| 16 | **Intro / Exit / login flow** | JU, JS (Critical) | View Reports / Drop Pin skip login; Exit loops back to the intro. | Already gated by login (checked again). Exit now ends on a "You can close this tab" screen instead of the intro. |
| 17 | **Overlays and emergency hotlines** | JU, JS (High) | Bottom nav still clickable under a modal; hotline links show "Invalid URL" on a computer. | Modals block the page behind them and are announced as dialogs. On a phone, hotlines dial; on a computer, the number is copied with a confirmation. |
| 18 | **Header and dialog polish** | JU, JS (Low) | Logo beside "PINPOINT"; "Forgot Password?"; warning icon beside the dialog title; clearer spacing under the login title. | All four applied. |
| 19 | **Tablet and desktop layout** | MS, MU ("fit on different phone sizes") | Works on mobile only. | Responsive layout: phones (from 320 px), tablets (two columns, wider forms) and desktop (side navigation, map beside its panel). |
| 20 | **Code warnings (AdminService, Json)** | MS | Review the two IDE warnings; remove only if safe. | AdminService's unused fields removed. Of Json's three `@SuppressWarnings("unchecked")`, one was unnecessary and is removed; the other two hide real unchecked casts and stay. `javac -Xlint:all` reports no warnings. |

Also confirmed after each action: confirmation messages after submit, edit and delete (MU suggestions).

## Status after the fixes (checked in the browser on localhost)

All 20 items are implemented. Checked at 320, 390, 768 and 1280 px wide, in light and dark mode, in English and Filipino:

- Registration shows a field-specific message for each missing or invalid field (username, email, street, barangay, password), refuses reserved and taken usernames, and shows the live 8–12 counter.
- Drop Pin: Other reveals the typed-hazard field; street, hazard, hazard name and pin each give their own message; a report with a photo submits and shows "street, Brgy. X".
- Admin review shows no "verify without the photo"; Verify stays disabled until all image checks are ticked.
- Report detail shows one back button named after where the report was opened from.
- Leaderboard Week and Month list 10 offices.
- In Filipino mode no English interface text remains on Map, Feed, Search, Drop Pin, Leaderboard, Account, Inbox, My Reports or report detail. Inbox messages follow the reader's current language.
- No screen scrolls sideways at 320 px; tablet shows two report columns; desktop shows the side navigation and centred sheets.
- Dark mode: the Pending chip is outlined and no longer shares the Resolved chip's colour.

Found and fixed while testing:
- The map's zoom-out button hid behind the glance card on short phones; zoom now sits just above the card.
- JS and CSS were cached for 5 minutes, so an update could mix old and new code; they are now revalidated on every load (ETag, 304 when unchanged).

Not tested: real email delivery (needs SMTP credentials in `config/pinpoint.properties`), and the admin screen for an old report that has no photo (new reports always have one).


## Additional QA comments (16 December 2026)

The following changes were applied after the consolidated review above:

- Passwords still follow the existing 8–12 character limit, and now also require at least one number and one special character. The registration/reset field shows the strengthened rule.
- Password reset rejects the current password and the five most recently replaced passwords. Only salted password hashes are retained; plaintext passwords are never stored. Existing accounts migrate automatically when their password is first reset.
- Hazard categories now include Fire, Biological, Electrical, Road Signage (blocked/damaged/faded), Traffic Signal (not working), and Vehicle/Road Safety, in addition to the existing choices and Other.
- Repeated searches made from the Search screen replace the current search URL/history entry, so Back does not step through every successive query.

### Still requiring a proper product/security decision

- **Proof of residence / valid ID verification is not implemented.** The current registration flow has no private identity-document upload, secure retention/deletion policy, or moderator verification queue. Adding an ID upload without those controls would create unnecessary exposure of sensitive personal data. This needs an agreed verification policy and secure workflow before implementation.
- **Intro/exit flow:** existing routing already sends first-time visitors through the intro, remembers completion in browser local storage, and keeps protected map/report routes behind login. A refresh after onboarding intentionally returns a visitor to Start rather than replaying the intro. If the desired behavior is to replay the intro on every browser refresh, that is a different product decision.
- Real SMTP delivery remains dependent on credentials in `config/pinpoint.properties`; recovery codes are not displayed in the user interface.

## Updated additional QA comments (12-16-26) and Jared's notes of 16 December, evening

Source: the *Q.A Comments* doc, Mari's *UPDATED ADDITIONAL QA COMMENTS (12-16-26)* and Jared's notes *As of 16/12/2026 - 7:57pm*.

| # | Item | What was asked | Fix in the system |
|---|---|---|---|
| 21 | **Verified reports missing in Admin Mode** (MS #1, JS "Pending and Verification did not show up") | Every report must be in the right section. | The old "Reviewed" tab skipped demo reports and stopped at 30. Admin Mode now has one tab per status (Pending, Verified, Not admitted, Deleted) listing every report, with counts and search. Status changes move a report to the right tab at once. |
| 22 | **Admin features** (MS #2, "admin dashboard summary and activity history") | User moderation, process management, audit logs. | Dashboard summary; **Users** tab with each account's record and block/unblock; **Activity log** of every admin action with who, what, which report or account, and the reason. Stored in the database (`audit`). |
| 23 | **Feed filtering** (MS #3, JS "spotlight reports with little engagement") | Keep Recent as default; add Most reacted; give low-engagement reports a spotlight. | Filters: Recent (default), Most reacted, Needs attention (fewest reactions and comments first), Long unresolved. |
| 24 | **Refresh** (MS #4, JS) | Refresh button or pull to refresh, like Facebook. | Refresh button and pull to refresh on Feed, Inbox and Admin Mode; refresh button on the map. |
| 25 | **Duplicate reports** (MS #5, "prevent duplicate submissions") | Identify or handle repeated reports of the same incident. | Same hazard within 60 m of an open report: the resident is asked before submitting and shown the existing report. Repeat sends of the same pin within 10 minutes are refused. The admin review shows possible duplicates with a one-tap duplicate rejection. |
| 26 | **Notifications** (MS #6) | Updates when a report is verified, rejected or resolved. | Already in place; checked again (verified and rejected notices arrive in the Inbox in the reader's language). |
| 27 | **Image and location validation** (MS #7) | Proper messages for an invalid photo or no location permission. | Separate messages for wrong type, too large, unreadable file and too small a photo; location permission off, timeout, unavailable and unsupported each get their own message. |
| 28 | **Error messages with retry** (MS #8) | Clear message and a way to try again on failures. | Network and server failures show what happened and **Try again**, keeping the form; lists that fail to load show **Try again**. |
| 29 | **Description validation** (MS #9) | Refuse random characters such as "hdodgdgdhdhjshskshsjshdhdk" or "hdid74hdjd@/7/"$?hehe". | Readability check on the description (and on a typed "Other" hazard): long consonant runs, no vowels, repeated chunks, letters mixed with digits and heavy symbols. Works for English, Filipino and Taglish without a dictionary; the message gives an example. |
| 30 | **Map legend and severity** (recommended) | Explain the pin colours. | Legend sheet on the map: red, amber and green with the configured number of days. |
| 31 | **Report tracking timeline, notification center** (recommended) | — | Already in place (report timeline on the detail page; Inbox). |
| 32 | **Export records, drafts** (if time allows) | — | Admin **Export CSV**; Drop Pin **drafts** saved on the device. |

### Checked in the browser on localhost

At 320 px, 390 px and 1280 px, light and dark, English and Filipino:
- Admin Mode lists all 26 verified demo reports (previously missing), search finds reports by barangay and hazard, and residents get 403 on admin endpoints.
- Verifying and rejecting move the report between tabs, appear in the Activity log, and notify the reporter.
- A nearby report of the same hazard triggers *Already reported here?*; Cancel keeps the form, *Submit anyway* sends it and clears the draft; a repeat send within 10 minutes is refused. Another resident's pending report is shown without its ID or text.
- Gibberish descriptions are refused before the duplicate question; normal English, Filipino and Taglish descriptions pass.
- Photo type, unreadable file and too-small photo each show their own message; denied location permission shows its own message.
- With the connection cut, Feed shows *Try again* and recovers; a failed submit offers *Try again* and keeps what was typed.
- Pull to refresh and the Refresh buttons reload the Feed and the map; Export CSV produces one row per report.
- No page scrolls sideways at 320 px. Test reports were removed and the database restored afterwards.

### Not done

- **Saved/bookmarked reports, nearby hazard alerts and accessibility settings** (listed under "if there is time") are not implemented.
- **"Much better if we have a database"**: data is still the JSON file database (`data/pinpoint-db.json`, atomic writes). Moving to MySQL or SQLite needs a JDBC driver added to this dependency-free project; `Database.java` is the only class that would change. This needs a team decision.
- **Proof of residence with a valid ID** remains a policy decision, as noted above.

## Report process, officials and four pin colours (17 December 2026)

Request: put the admin's report process in order, split user management and the activity log into their own modules, make the map view-only for admins, let admins moderate the feed and leaderboard, create accounts for the 27 barangay captains and the other offices, give officials their own screens with proof upload checked by the admin, post resolved issues in the feed, use four pin colours with an 8-day threshold, and let residents tag the captain of the pinned barangay.

| # | Item | What was done |
|---|---|---|
| 33 | **Report process in order** | Admin Mode › Reports has one tab per stage in this order: *Pending → Verified → In progress → Resolved / Not resolved*, then *Not admitted* and *Deleted*. Each report shows the next action for its stage (Verify, Assign & start, Review proof, Mark not resolved, Reopen) plus Edit and Delete. After an action, the admin returns to the list they were working in. |
| 34 | **Separate modules** | Reports, **User management** (All, Residents, Officials, Blocked) and **Activity log** (filter by Reports, Resolution, Users, Leaderboard) are separate pages with their own tabs bar. |
| 35 | **Admin map is view-only** | Admins and officials have no Drop Pin in the navigation; opening Drop Pin sends them back with a note, and the server refuses a pin from either role. |
| 36 | **Moderate feed and leaderboard** | Feed cards show *Edit* and *Remove from feed* to admins. On an official's leaderboard page the admin can hide them with a reason and show them again; hidden officials are listed for admins only. Both are logged. |
| 37 | **Accounts for the 27 barangays and other offices** | 27 captain accounts (`captain.<barangay>@pinpoint.local`) and 4 city office accounts (Mayor, Engineering, Environment, CDRRMO), created on start and added to existing databases without duplicating officials. Password from `official.password` (`Official1!`). Listed in the README. |
| 38 | **Officials' own UI and proof upload** | Officials land on *Your tasks* (To do, Working on it, For review, Not resolved, Resolved). They can *Start work* and must **upload a photo as proof** with a note. A second proof cannot be sent while one is waiting. |
| 39 | **Admin verifies proof before Resolved** | *Review proof* shows the report photo next to the proof, three checks unlock *Approve and mark resolved*; *Not resolved · send back* needs a reason. Approving credits the official on the leaderboard; declining tells the official and the reporter why. |
| 40 | **Feed posts resolved issues** | Resolved reports move back to the top of the feed with **Before / After** photos and *"Resolved by … · date"*. |
| 41 | **Four pin colours, 8-day threshold** | Red *Long unresolved* (8 days or more), orange *Unresolved* (under 8 days, nobody working on it), yellow *In progress*, green *Resolved*. Map pins, legend, "Your area at a glance" (now four counts), chips and the intro screen all use them. |
| 42 | **Tag the barangay captain from the pin** | On Drop Pin, the captain of the barangay filled in from the pin (or chosen) is tagged automatically with a note; changing the barangay swaps the captain; the resident can remove it or add others. At verification, a report with no tag gets its barangay's captain. |

### Fixed along the way

- A street named after another barangay (for example *"Magsaysay St, Brgy. Pacita 1"*) was read as the wrong barangay, which would also tag the wrong captain. The barangay after "Brgy." now wins.
- A sheet (legend, tag picker) stayed open over the next page after the browser's Back button, leaving the page locked. Sheets now close when the page changes.
- In a scrolling tab row, the selected tab could start off-screen on phones; it is now scrolled into view.

### Checked

- API walk-through on fresh demo data: every role's permissions (resident, official, other official, admin), proof waiting / approve / decline, photo privacy (proof photo 404 for residents until approved), assign, not resolved, leaderboard hide/show, activity log, users filter, summary counts and inbox messages.
- In the browser at 320 px, 390 px and 1280 px, light and dark, English and Filipino: resident map and legend with four colours, before/after feed posts, captain auto-tag and swap on Drop Pin, an official starting work and sending proof, the admin declining and approving proof, User management, Activity log, view-only admin map, leaderboard hide/show. No page scrolls sideways at 320 px.
- The real `data/pinpoint-db.json` was migrated on start (31 officials, 31 official accounts, no dangling tags); a copy from before is in `data/pinpoint-db.pre-officials-2026-12-17.json`.

### Decisions to confirm

- **In progress is always yellow**, even after 8 days, because someone is working on it; only reports nobody is working on turn red. If the team wants old in-progress reports to turn red too, it is one line in `service/Hazard.java`.
- **Verification auto-tags the captain** when the resident tagged nobody, so every verified report has someone responsible.
- **Existing resolved reports** in the real database have no proof photo (they were resolved before proofs existed); they stay resolved.
- **Officials share one starting password.** Each should set their own with *Forgot password* before a real pilot; there is no change-password screen in Settings yet.

## Josh's tab (18 December 2026)

| # | Item | What changed |
|---|---|---|
| 43 | **Password rule** | At least 8 characters (64 at most) with an uppercase letter, a lowercase letter, a number and one of `! @ # $ % & * _ - + /`. Checked on the server for registration and resets, each rule with its own message (*PASSWORD_UPPER*, *PASSWORD_SPECIAL*…). The form shows a live checklist that ticks each rule. Existing accounts keep their passwords. |
| 44 | **Feed and admin filters** | One *Filter & sort* sheet for the feed and Admin Mode › Reports, grouped into **Days** (Longest, Shortest), **Status** (All, Unresolved, Long unresolved, In progress, Resolved), **Popularity** (Most comments, Most views, Most reacted; *Needs attention* was removed on 19 December) and **Date reported** (from/to). Chosen filters show as chips with *Clear all*; they stay in the address. Admin Mode gained an **All reports** tab. |
| 45 | **Leaderboard** | Four boards, each a **Top 10**: Resolved, **Unresolved**, **In progress**, **Long unresolved**. Periods Today / This week / This month / All time plus **Dates** (from–to, reversed dates refused). An official's own page uses the same range. |
| 46 | **Admin cannot edit residents' reports** | The admin edit screen and `PUT /api/admin/reports/{id}` are gone; the feed card keeps only *Remove from feed*. Only the owner edits, and only until work starts (*EDIT_LOCKED* once In progress or Resolved). |
| 47 | **Officials locked once In progress** | *Assign* on an In-progress report is refused (*ASSIGNMENT_LOCKED*), and after verification the resident's edit keeps the tagged officials. The edit form shows a locked row instead of the tag button. |
| 48 | **`backTo_tasks` shown as a key** | Added *Back to Tasks* / *Bumalik sa Tasks*. |
| 49 | **iPhone: home overlays cover the map** | Compact header (greeting and actions on one row, search, chips) and the *glance* card folds to one line on phones (remembered). Safe-area insets respected. |
| 50 | **Audit trail for every role** | The Activity log records residents (registered, signed in/out, password reset, report submitted/edited/deleted, commented, comment deleted), officials (start work, proof sent) and admins (every action). Tabs Everyone / Admin / Officials / Residents with counts, each row names the actor and role; User management links to each account's own trail. |
| 51 | **Actions reflected across roles** | New and edited reports notify the admins; edits, comments and deletions on a tagged report notify those officials; *Start work* and proof notify the admins; the Account dot refreshes every 30 seconds. |
| 52 | **Accurate mapping, barangay and pin** | The 27 barangay outlines from OpenStreetMap decide the barangay of a pin (instead of the address search, which named the wrong barangay in places). The placement map draws the outline and names the barangay as the pin lands, opens on the chosen barangay and warns when the pin is outside San Pedro or outside the chosen barangay. The server refuses both (*OUTSIDE_AREA*, *BARANGAY_MISMATCH* naming the right barangay). Demo pins were moved inside their barangays. Choosing a barangay on the home map moves there and outlines it. |
| 53 | **Home layout on mobile and desktop** | Phones: compact header and folded glance card, so most of the screen is map. Tablets: greeting on its own row, search and chips centred. Desktop (1024 px+): greeting left, **search centred**, actions right, chips under the search, glance card bottom right. |
| 54 | **MySQL database** | New storage layer: `db.type=mysql` saves to MySQL 8 through Connector/J (`lib/`), `json` keeps the file. Nine tables (`db/mysql/schema.sql`) with readable columns plus the full record as JSON; changed rows only, one transaction per save. The first start imports the JSON file. `db/mysql/setup.sql` creates the database and a `pinpoint` account limited to it. README *Tech stack* and §1 updated. |

### Checked

- API walk-through (JSON store, then MySQL): each password rule; admin edit route gone (405) and resident route refused (403); EDIT_LOCKED and ASSIGNMENT_LOCKED (409); officials kept on edit; pins in Laguna de Bay and in the wrong barangay refused; reverse lookup names the barangay from the outlines; admin and official inbox messages; all four leaderboards, date range, DATE_ORDER and INVALID_BOARD; All reports count; audit trail per role and per account, sign-out logged, residents refused (403). The previous round's walk-through still passes.
- MySQL 8.0.46 on a throwaway server: import of a 34-account, 25-report database (every table count matched the file), writes from the walk-through, a restart that reads back from MySQL, and one sign-in writing only 3 rows.
- In the browser: feed filters and chips at 390 px, admin filters and All reports at 1280 px, admin report page without Edit or Assign, leaderboard boards and Dates (reversed dates blocked), Activity log by role in English and Filipino, light and dark. No page scrolls sideways at 320 px.

### To do on your machine

- **MySQL:** run `db/mysql/setup.sql` as root (it asks for your root password), then set `db.type=mysql` in `config/pinpoint.properties` and start with `run.bat`. Your existing `data/pinpoint-db.json` is copied in on that first start; the file is left as it was.
- **Decide:** whether the Long unresolved board should also count In-progress reports older than 8 days (it now counts only reports nobody has started, matching the red pin).

## Mari (revision D) and the Needs attention filter (19 December 2026)

Mari's testing passed the Revision D items (MySQL, audit trails, filters, leaderboard, blocking, map layout, user–admin updates). Two fixes were asked for, plus one request from the team:

| # | Item | What changed |
|---|---|---|
| 55 | **Separate Display Name** | *Create Account* now asks for a **Display name** (e.g. *Sara Cruz*) above the **Username** (the @handle, e.g. *@sara_convicted*). They are stored separately. The display name appears with the @username on the Account page, comments, notifications (*"Sara Cruz commented on your report…"*), the admin's User management (searchable by name), report review and the Activity log. Residents can change it in **Settings › Profile**; the change is logged (*changed their display name*, with old → new). Rules: 2–40 letters and spaces, dots, hyphens and apostrophes allowed (*María Dela Cruz-Santos*, *O'Neil Ñ. Reyes*), readable (keyboard mashing refused), not posing as the moderator, profanity-checked. Admin and official accounts keep their office names. Accounts made before this show their username until they set a name; the two demo residents were named *Alex Rivera* and *Sam Cruz*. |
| 56 | **Address validation** | The street must contain a house, block or lot number or a street word (St, Ave, Rd, Purok, Sitio, Subd, Village, Phase, Blk, Lot, Kalye…), a street name, readable words and only letters, numbers and `. , # - / ' & ( )`. Typing the barangay or city in the street (*"ightyi, Brgy. Langgam"*) asks the resident to pick it from the list instead. Each case has its own clear message in English and Filipino, and the form shows an example (*12 Rizal St*, *Blk 3 Lot 5, Pacita Complex*). The readable-words check also now catches keyboard runs such as *asdf* or *qwerty* (descriptions included). |
| 57 | **Remove the Needs attention filter** | Removed from *Filter & sort* in the feed and Admin Mode. Old links with `?sort=attention` open in the default order (newest first). |

### Checked

- API: 9 display names (empty, one letter, digits, keyboard mashing, *Admin…*, accented and apostrophe names) and 13 streets (Mari's *"ightyi"*, with *Brgy.*, number only, name only, valid forms such as *Purok 4*, *Sampaguita Subd*, *Phase 2, Pacita Village*, and markup), each giving the expected result; the new account's profile, comment, owner's notification, rename in Settings (invalid then valid), officials refused, admin search and Activity log entry. The earlier walk-throughs (report process, Josh's tab) still pass.
- Browser: Create Account with Mari's address (error on the street field), then a valid one; Account page *Sara Cruz @sara_convicted*; Settings › Profile with an invalid then a valid name; comments with display name and @username; Filipino messages; User management on desktop.

### Note

- MySQL keeps the display name inside each user's `doc` record, so no database change is needed.

