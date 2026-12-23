# PINPOINT
## Team

- Project Manager: Olivarez, Mary Joy C.
- Developer: Abalo, Joshua
- Developer: Gutierrez, Geres Maria
- Quality Assurance (QA): Martinez, Marithe C. 
- Quality Assurance (QA): Ramos, Jared James T. 
- Product Owner: Hoyos, Dominique Angel M.
- UI/UX Designer: Daguplo, Erica


**A Web-Based Citizen Reporting and Public Hazard Mapping System for Smart Community Safety and Accountability**

INTE 201 Final Project · BSIT 2-2 · Polytechnic University of the Philippines – San Pedro Campus

PINPOINT lets residents drop geotagged pins on a public map to report physical hazards (damaged sidewalks, broken streetlights, potholes, blocked drainage). Moderators verify each report, barangay captains and city offices fix them and send a photo as proof, and the public can track how many days each one has gone unresolved.

**Three kinds of account:** *residents* report hazards; *officials* (the 27 barangay captains and the city offices) work on the reports tagged or assigned to them; the *admin* verifies reports, assigns officials and checks their proof before a report counts as resolved.

**Tech stack:** Java 17 (back end, web server, REST API) · **MySQL 8** (database, through MySQL Connector/J) or a JSON file for quick local runs · HTML · CSS · JavaScript (front end) · OpenStreetMap (map tiles, address lookup, barangay outlines). No frameworks; the only library is the MySQL driver in `lib/`.

**Design:** the interface follows the PINPOINT Figma file screen for screen: *Mobile Responsive (Light Mode)* is the default theme and *Mobile Responsive (Dark Mode)* is the dark theme (Settings › Appearance: Light, Dark or System). The app is a single mobile column (390–430 px) and is centred on wider screens.

---

## 1. Run it

**Requirement:** Java JDK 17 or newer (`java -version` and `javac -version` should both work).

| System | Steps |
|---|---|
| Windows | Double-click **`run.bat`** (or run it from Command Prompt). |
| macOS / Linux | `./run.sh` |
| Any IDE | Open the folder (or `pom.xml`), set the run configuration's main class to `com.pinpoint.PinpointApp` and the working directory to the project folder. |

Then open **http://localhost:8080** in a browser. Stop the server with **Ctrl+C**.

### Database: JSON file or MySQL

Out of the box PINPOINT keeps its data in `data/pinpoint-db.json`, so it runs with nothing else installed. To use **MySQL 8** instead:

1. Create the database and its account. Run `db/mysql/setup.sql` once as the MySQL root user, from MySQL Workbench or the command line:
   ```
   "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p < db\mysql\setup.sql
   ```
   It creates the `pinpoint` database and a `pinpoint` user that can only use that database.
2. In `config/pinpoint.properties` set `db.type=mysql`. `db.password` already matches the password in `setup.sql` (a local test password: change both before a real pilot, or set the `PINPOINT_DB_PASSWORD` environment variable instead).
3. Start PINPOINT with `run.bat` / `run.sh` (they put `lib/mysql-connector-j-9.7.0.jar` on the classpath). The log says `[db] Storage: MySQL …`.

On the first start PINPOINT creates its tables and **copies the existing `data/pinpoint-db.json` into MySQL** (the log lists how many accounts and reports it imported). From then on every change is saved to MySQL in one transaction, and only the rows that changed are written.

**Tables** (`db/mysql/schema.sql`): `users`, `officials`, `reports`, `report_officials` (which officials are tagged on each report), `comments`, `reactions`, `notifications`, `audit_log` and `pp_meta` (next ids). Each table has readable columns (email, role, report code, status, place, coordinates, dates…) for queries in Workbench, plus a `doc` JSON column with the whole record. Times are stored as epoch milliseconds (UTC). Uploaded photos stay in `data/uploads/`.

### Accounts created on first run

Every account below is created automatically the first time the server starts (and added to an existing database on the next start). These are **test credentials for a local or classroom demo**.

| Role | Shown as | Email | Password |
|---|---|---|---|
| Admin (moderator) | *PINPOINT Moderator* | `admin@pinpoint.local` | `Admin1234!` |
| Demo resident | `alex_rivera` | `alex.rivera@example.com` | `Pinpoint1!` |
| Demo resident | `sam.cruz` | `sam.cruz@example.com` | `Pinpoint1!` |

**Officials (31 accounts, all with the password `Official1!`).** Each of the 27 barangays has a barangay captain account, and four city offices have one each. Officials log in on the same Log In screen and land on **Your tasks**.

| Kind | Shown as | Email |
|---|---|---|
| City office | Mayor · San Pedro | `mayor@pinpoint.local` |
| City office | City Engineering Office | `engineering@pinpoint.local` |
| City office | City Environment Office | `environment@pinpoint.local` |
| City office | City Disaster Risk Office | `cdrrmo@pinpoint.local` |
| Barangay captain | Captain · Bagong Silang | `captain.bagongsilang@pinpoint.local` |
| Barangay captain | Captain · Calendola | `captain.calendola@pinpoint.local` |
| Barangay captain | Captain · Chrysanthemum | `captain.chrysanthemum@pinpoint.local` |
| Barangay captain | Captain · Cuyab | `captain.cuyab@pinpoint.local` |
| Barangay captain | Captain · Estrella | `captain.estrella@pinpoint.local` |
| Barangay captain | Captain · Fatima | `captain.fatima@pinpoint.local` |
| Barangay captain | Captain · G.S.I.S. | `captain.gsis@pinpoint.local` |
| Barangay captain | Captain · Landayan | `captain.landayan@pinpoint.local` |
| Barangay captain | Captain · Langgam | `captain.langgam@pinpoint.local` |
| Barangay captain | Captain · Laram | `captain.laram@pinpoint.local` |
| Barangay captain | Captain · Magsaysay | `captain.magsaysay@pinpoint.local` |
| Barangay captain | Captain · Maharlika | `captain.maharlika@pinpoint.local` |
| Barangay captain | Captain · Narra | `captain.narra@pinpoint.local` |
| Barangay captain | Captain · Nueva | `captain.nueva@pinpoint.local` |
| Barangay captain | Captain · Pacita 1 | `captain.pacita1@pinpoint.local` |
| Barangay captain | Captain · Pacita 2 | `captain.pacita2@pinpoint.local` |
| Barangay captain | Captain · Poblacion | `captain.poblacion@pinpoint.local` |
| Barangay captain | Captain · Riverside | `captain.riverside@pinpoint.local` |
| Barangay captain | Captain · Rosario | `captain.rosario@pinpoint.local` |
| Barangay captain | Captain · Sampaguita Village | `captain.sampaguitavillage@pinpoint.local` |
| Barangay captain | Captain · San Antonio | `captain.sanantonio@pinpoint.local` |
| Barangay captain | Captain · San Lorenzo Ruiz | `captain.sanlorenzoruiz@pinpoint.local` |
| Barangay captain | Captain · San Roque | `captain.sanroque@pinpoint.local` |
| Barangay captain | Captain · San Vicente | `captain.sanvicente@pinpoint.local` |
| Barangay captain | Captain · Santo Niño | `captain.santonino@pinpoint.local` |
| Barangay captain | Captain · United Bayanihan | `captain.unitedbayanihan@pinpoint.local` |
| Barangay captain | Captain · United Better Living | `captain.unitedbetterliving@pinpoint.local` |

Good accounts to try the whole flow with the demo data: **`captain.pacita1@pinpoint.local`** has a proof waiting for the admin, **`captain.pacita2@pinpoint.local`** has a new task to start, and **`captain.poblacion@pinpoint.local`** has a proof the admin sent back.

Every sample report has a drawn picture captioned *Sample illustration*; resolved samples also have an *after repair* illustration as the official's proof.

> **Before a real pilot,** change `admin.password` and `official.password` in `config/pinpoint.properties` *before the first run*, then have each official set their own password with *Forgot password* on the Log In screen. Set `seed.demo=false` to start with an empty map. Delete the `data/` folder to reset everything.

### Password recovery codes

Fill in the `mail.*` keys in `config/pinpoint.properties` to send codes by email over SMTP (for Gmail: turn on 2-Step Verification, create an App Password, and use `smtp.gmail.com`, port 587). If the email cannot be sent, the user sees *"We could not send the email right now"* and no code is kept.

Without mail settings (the default), codes are printed in the server window and saved to `data/outbox.log`, and the Forgot Password screen says so.

---

## 2. Project structure

```
PINPOINT/
├── run.bat / run.sh                 build + start
├── config/
│   ├── pinpoint.properties          port, map centre, aging threshold, admin account …
│   └── profanity-words.txt          editable English + Filipino word list
├── src/main/java/com/pinpoint/
│   ├── PinpointApp.java             entry point (starts the web server)
│   ├── config/AppConfig.java
│   ├── http/                        Router, Request, sessions, static files
│   ├── api/                         Api.java (all endpoints) + Views.java (JSON output)
│   ├── service/                     business rules, one class per module (OfficialService: officials' tasks and proof)
│   ├── model/                       User, Report, Comment, Reaction, Notification, Official …
│   ├── db/                          Database.java (in-memory data), Store.java + JsonFileStore.java / MySqlStore.java (storage), DemoSeeder.java, OfficialDirectory.java
│   └── util/Json.java               JSON reader/writer
├── db/mysql/                        setup.sql (database + account, run once as root), schema.sql (tables)
├── lib/                             mysql-connector-j-9.7.0.jar (MySQL driver)
├── web/                             front end served by the Java server
│   ├── index.html
│   ├── assets/san-pedro-barangays.json  outlines of the 27 barangays (OpenStreetMap)
│   ├── css/app.css                  design tokens and components from the Figma screens (light + dark)
│   └── js/
│       ├── app.js                   router
│       ├── core.js  i18n.js  icons.js  map.js
│       └── views/                   one file per group of screens
├── docs/REVERSE-ENGINEERING.md      analysis of the original system and how it was converted
└── data/                            created at runtime: database file, uploaded photos, outbox
```

---

## 3. Proposal modules → where they live

| Module (proposal §V.3) | Back end (Java) | Front end (JS) |
|---|---|---|
| A. Access & Account Management: Start, Log In, Registration, Password Recovery, Log Out | `AuthService`, `SessionStore`, `PasswordHasher` | `views/start.js`, `views/auth.js` |
| B. Interactive Homepage: map, barangay filter, "Your area at a glance", emergency hotlines | `/api/map/pins`, `Places` (San Pedro barangays) | `views/home.js`, `map.js` |
| C. Drop Pin & Reporting System | `ReportService.create()`, `ImageStore`, `Validator` | `views/report.js` (`reportFormView`) |
| D. Verified Reports Feed: react, comment, view updates | `InteractionService`, `/api/feed` | `views/feed.js`, `views/report.js` |
| E. Search & Discovery: validation, No Results Found, recent searches | `ReportService.search()` | `views/feed.js` (`searchView`) |
| F. Accountability Leaderboard: Top 10, badges, Day/Week/Month | `LeaderboardService` | `views/leaderboard.js` |
| G. User Account Dashboard: Inbox, My Reports, Settings (language, appearance), Log Out | `NotificationService`, `/api/account/*` | `views/account.js` |
| H. Verification Protocol: eligibility check, image checks, reject with reason, block submissions, notify | `AdminService.eligibility()`, `decide()` | `views/admin.js` |
| H. Report process after verification: assign officials, check proof, resolved / not resolved | `AdminService.assign()`, `reviewProof()`, `markNotResolved()` | `views/admin.js` (`assignView`, `proofReviewView`, `notResolvedView`) |
| Officials: tasks, start work, upload proof | `OfficialService`, `/api/official/*` | `views/official.js` |
| Admin modules: Reports, User management, Activity log | `AdminService.summary()`, `users()`, `activity()` | `views/admin.js` (`adminView`, `usersView`, `activityView`) |
| I. Modification & Data Handling: owner/admin only, edit → pending, admin edit/status, soft delete | `ReportService.update()`, `delete()`, `AdminService.edit()`, `remove()` | `views/report.js`, `views/admin.js` |
| J. PINPOINT Database | `db/Database.java` | — |
| Core: Public Accountability Tracker (aging counter) | `service/Hazard.java` | day counter and timeline in `views/report.js` |
| Core: Profanity filter | `ProfanityFilter` + `config/profanity-words.txt` | — |
| Core: Admin image moderation | photo + image checks required in `AdminService.decide()` | `views/admin.js` |
| Core: News Link Integration | `InteractionService.addNews()` | news section in `views/report.js` |

### Key rules implemented

- **Log in errors** use the proposal's exact wording: *"Please create an account"* (unknown email) and *"Please enter your correct password"*. After 5 wrong passwords, the account is locked for 15 minutes.
- **Registration:** display name + username + email + street + barangay (chosen from the 27 San Pedro barangays) + password of **at least 8 characters with an uppercase letter, a lowercase letter, a number and a symbol** (`! @ # $ % & * _ - + /`), with a live checklist that ticks each rule as it is met, and show/hide. The same rule applies to password resets. The **display name** (for example *Sara Cruz*) is what people see on reports, comments, notifications and the profile; it is 2–40 letters and spaces (dots, hyphens and apostrophes allowed, ñ and accents fine), must read as a name and cannot pose as the moderator. Residents can change it in *Settings › Profile* (logged in the Activity log). The **username** is the separate, unique @handle shown next to it: 3–20 letters, numbers, dots or underscores, and cannot contain *admin*, *moderator* or *pinpoint*. The **street** must look like an address: a house, block or lot number or a street word (*St, Ave, Rd, Purok, Subd, Village, Phase, Blk, Lot…*) plus a street name, in readable words, with no barangay or city in it (those come from the list); random letters such as *"ightyi"* are refused with an example of a good address. Duplicates return *"Account already exists"* / *"That username is already taken"*. A new account is not signed in automatically: the *Created Account* screen sends the user back to Start to log in.
- **Error messages name the field:** *"Please enter your report title."*, *"Please enter a valid street."* (text made only of symbols is refused), *"Please choose a hazard type."*, *"Please enter the correct verification code."*, *"Please enter a hazard, location, or report ID before searching."*
- **Language:** English screens are fully English and Filipino screens fully Filipino. The language picked on Start carries into registration and login. Inbox messages and timeline updates are shown in the reader's current language; what people typed (titles, descriptions, comments, reasons) is shown as written.
- **Password recovery:** 6-digit code, sent by email when SMTP is configured, expires in 10 minutes, 5 tries, single use; resetting ends all sessions.
- **Four pin colours:** 🔴 red = *Long unresolved* (not fixed **8 days or more** after it was reported; `aging.long.unresolved.days`), 🟠 orange = *Unresolved* (verified, nobody working on it yet, under 8 days), 🟡 yellow = *In progress* (an official is working on it or has sent proof, at any age), 🟢 green = *Resolved* (the admin approved the official's proof). Aging starts when a report is first submitted and stops when it is resolved. The map legend, the "Your area at a glance" counts and the chips all use these four.
- **Report process (Admin Mode › Reports):** *Pending → Verified → In progress → Resolved* or *Not resolved*, plus *Not admitted* and *Deleted*, each with its own tab, count and next action:
  1. **Pending:** the admin verifies (photo + image checks) or rejects with a reason.
  2. **Verified:** published on the map and feed. If the resident tagged nobody, the captain of the report's barangay is tagged automatically and told in their inbox.
  3. **In progress:** the admin assigns one or more officials (*Assign & start*), or a tagged official taps *Start work*. The pin turns yellow and the reporter is notified. **From here on the assigned officials are locked**: the admin cannot reassign them and the resident cannot change the tags.
  4. The official fixes the hazard and **uploads a photo as proof** with a note on what was done. The admin gets an inbox message, and the report is listed first under In progress with *Proof sent*.
  5. **Resolved:** the admin compares the report photo with the proof, ticks three checks (same place, clearly fixed, clear photo) and approves. The report turns green, the official is credited on the leaderboard, and the reporter and the official are notified.
  6. **Not resolved:** the admin declines the proof with a reason, or reopens a resolved report whose hazard came back. The official and the reporter see the reason, and the official can send a new photo.
  7. **Delete** is available at every stage (soft delete, with a reason).
- **Officials' screens:** officials have their own navigation (*Tasks, Home, Leaderboard, Feed, Account*) and no Drop Pin. *Your tasks* has tabs *To do, Working on it, For review, Not resolved, Resolved* with counts, and opens on the first tab that needs them. Each task shows the report, its photo, the state, *Start work* and *Upload proof*, and the history of proofs with the admin's answers. Proof photos stay private (official and admin only) until they are approved; then they appear on the report as **Before / After**.
- **Tagging the barangay captain:** on Drop Pin, once the pin fills in the barangay (or the resident picks it), that barangay's captain is tagged automatically with a note *"Captain · X is tagged for Brgy. X, based on your pin"*. Changing the barangay swaps the captain; the resident can remove the tag or add city offices and other captains. The tag picker lists the suggested captain first, then city offices and all captains, with a filter.
- **Resolved issues in the feed:** a report moves back to the top of the feed when it is resolved, with the *Before / After* photos and *"Resolved by … · date"*.
- **View-only map for admins and officials:** they see the same four-colour map, legend and feed but cannot drop pins (the server refuses it too). Admins can remove a report from the feed straight from its card.
- **Only the resident edits their report.** The admin cannot change what a resident wrote (there is no admin edit screen or API); they verify, reject, assign or delete. The resident can edit until work starts: once a report is *In progress* or *Resolved* it is locked, and after verification the tagged officials stay. Each edit sends the report back to review and tells the admin and the tagged officials.
- **Verification:** new and edited reports are *Pending* and hidden from the public until an admin approves them. A report can only be verified with a photo, after the admin ticks all four image checks and the submitter is eligible (not suspended, fewer than 3 rejections). There is no "verify without the photo": a report whose photo fails the checks is rejected with a reason. The owner is notified either way.
- **Deletion is a soft delete:** the report disappears from the map and feed but stays in the database with status *Deleted*, and the owner's inbox is updated.
- **Admin Mode has three modules**, each its own page: **Reports** (the process above, with a dashboard of pending, proof to review, verified but not started, in progress, resolved and not resolved / long unresolved; search by report ID, hazard, place or username; **Export CSV** with stage, tagged officials and who resolved it; cells that look like spreadsheet formulas are neutralised), **User management** (All, Residents, Officials, Blocked; officials show their open and resolved tasks; block or unblock), and the **Activity log** (the audit trail of **every role**: residents' sign-ups, sign-ins, reports, edits, comments and deletions; officials' *Start work* and proof; and every admin action, each with who did it, their role, the report or account and the reason. Tabs for Everyone, Admin, Officials and Residents with counts, plus filters for Reports, Resolution, Comments, Users, Sign-ins and Leaderboard. Each account in User management has an *Activity* link to its own trail). The Reports tab also has **All reports**, and the same *Filter & sort* as the feed.
- **Duplicates:** a new pin of the same hazard type within 60 m of an open report (pending, or verified and not yet resolved, from the last 60 days) asks *"Already reported here?"* and lists it, so the resident can react or comment instead or submit anyway. Someone else's report still in review is mentioned without its details. The same resident sending the same pin again within 10 minutes is refused. On review, the admin sees *Possible duplicates* and can *Reject as a duplicate* with the reason filled in.
- **Feed and admin filters (Filter & sort):** grouped into **Days** (*Longest days*, *Shortest days* open), **Status** (*All*, *Unresolved*, *Long unresolved*, *In progress*, *Resolved*), **Popularity** (*Most comments*, *Most views*, *Most reacted*) and **Date reported** (from / to). Newest first is the default. Chosen filters show as chips that clear one at a time, and the choice stays in the address so Back and Refresh keep it.
- **Each role sees the others' actions:** a new or edited report notifies the admins; comments and edits on a tagged report notify those officials; *Start work* and proof notify the admins; the reporter hears about every stage. The Account tab's dot updates every 30 seconds without reloading. Feed, Inbox and Admin Mode have a **Refresh** button and **pull to refresh** on touch screens; the map has a refresh button and a **legend** explaining the pin colours.
- **Clear errors:** a description must be readable words (keyboard mashing such as *"hdodgdgdhdhjshskshsjshdhdk"* is refused with an example of a good one). Photos are checked for type, size, whether they open and a 200 × 200 minimum. Location errors say whether permission is off, the lookup timed out or location is unavailable. When the connection or the server fails, the form keeps what was typed and shows **Try again**; lists that cannot load show the reason and **Try again**.
- **Drafts:** Drop Pin keeps an unsent report (pin, street, barangay, description, hazard type, tagged offices) on the device and restores it next time, with *Discard draft*. The photo is not kept and must be added again.
- **Drop Pin:** the pin comes first: tap the map (with zoom buttons) or use the device location, and the **street and barangay fill in automatically**; the resident can still correct them. **The barangay comes from the outlines of the 27 barangays** (`web/assets/san-pedro-barangays.json`, from OpenStreetMap), so it is right even where OpenStreetMap's address search is not: the placement map draws the barangay's outline and names it as soon as the pin lands, opens on the barangay already chosen, and warns when the pin is outside San Pedro or outside the chosen barangay. The server checks the same thing and refuses a pin outside San Pedro (*OUTSIDE_AREA*) or in another barangay than the one chosen (*BARANGAY_MISMATCH*, naming the right one). Then description, hazard type (Pothole, Flooding, Broken streetlight, Garbage, Open manhole, Broken sidewalk, or **Other** with the hazard typed in), optional tagged officials, and a required photo. The title is the hazard type, or the typed hazard for *Other*.
- **Report detail** has one back button at the bottom that names where it returns to (Feed, Map, My Reports, Inbox, Search, Leaderboard).
- **Exit** on the Start screen ends on a *"You can close this tab"* screen. **Emergency hotlines** dial on phones; on a computer, clicking a number copies it.
- **Leaderboard:** four boards, each a **Top 10**: **Resolved** (officials whose proof the admin approved), **Unresolved** (verified reports nobody has started), **In progress**, and **Long unresolved** (open 8 days or more). Periods are Today, This week, This month, All time, or **Dates** (any from–to range; Resolved counts by the date a report was resolved, the other boards by the date it was reported). The open boards show each official's count, oldest and average days. Rank 1 is labelled *Community leader*, the rest *Community responder*. Tapping an official lists their resolved and pending tagged reports. **Admins moderate it:** on an official's page they can hide them from the public board with a reason (for example while credits are under review) and show them again; hidden officials are listed for admins under *Hidden from the board*, and both actions go to the Activity log.
- **Your area at a glance** counts the public reports in the selected barangay (the barangay is read from each report's location text). Choosing a barangay moves the map there and outlines it.
- **Home screen layout:** on phones the greeting, search and chips sit in a compact header and the *glance* card folds to one line (tap to open), so the map stays visible, including on iPhones with a notch. On computers the greeting, a centred search bar and the actions are spread across the top, with the glance card at the bottom right.

---

## 4. Privacy & security measures

- Passwords hashed with PBKDF2-HMAC-SHA256 (120,000 iterations, random salt).
- Session cookie is `HttpOnly` + `SameSite=Lax`; state-changing requests must be JSON (blocks cross-site form posts).
- Users' emails and addresses are never shown publicly; residents appear by their username and admins as *"PINPOINT Moderator"*.
- Photos: only real JPG/PNG (checked by file signature), max 10 MB; **JPEG metadata such as GPS location is stripped on upload**. Pending photos are only visible to the owner and admins. Proof photos are only visible to the official who sent them and admins until approved. A photo that shows faces, plates or personal data is grounds for rejection.
- Roles are checked on the server for every request: only residents can drop pins, only the tagged or assigned official can work on a task, and only admins can verify, assign, approve proof or moderate. A blocked official cannot act on tasks.
- **Address lookup** sends only the pin's coordinates to OpenStreetMap (through the PINPOINT server, so the resident's browser and identity are not exposed). The privacy text in the User Agreement says so.
- **Outgoing TLS** (address lookup, SMTP) checks certificates and host names. On Windows it also trusts the certificates Windows trusts, so it works behind antivirus HTTPS scanning (such as Avast), which re-signs connections with a root that only Windows knows.
- Profanity filter catches simple disguises (`g4go`, `p u t a n g i n a`).
- All user text is escaped before display; Content-Security-Policy and other security headers are set; static file serving blocks path traversal; `config/` and `data/` are never served.

---

## 5. Configuration (`config/pinpoint.properties`)

| Key | Default | Meaning |
|---|---|---|
| `server.port` | 8080 | Web server port (or set the `PORT` environment variable) |
| `map.center.lat` / `map.center.lng` | 14.3580 / 121.0480 | Approximate point in San Pedro, Laguna. **Replace with the exact pilot campus or barangay.** |
| `map.zoom` | 15 | Starting zoom |
| `aging.long.unresolved.days` | 8 | Days after which an open report turns red (*Long unresolved*); before that it is orange |
| `admin.password` | `Admin1234!` | Password of the admin account created on first run |
| `official.password` | `Official1!` | Password of the 31 official accounts created on first run. **Change it before a real pilot.** |
| `service.radius.km` | 6 | Fallback service area, used only if the barangay outlines file is missing (normally the outlines decide what is inside San Pedro) |
| `reports.max.per.day` | 10 | Per-account submission limit |
| `seed.demo` | true | Create sample data on first run |
| `mail.smtp.host` / `mail.smtp.port` | empty / 587 | SMTP server for recovery codes (465 = SSL, 587 = STARTTLS). Empty host = codes go to the console and `data/outbox.log` |
| `mail.smtp.username` / `mail.smtp.password` / `mail.from` | empty | SMTP login and sender address. Keep this file private once a password is in it |
| `geocode.enabled` | true | Fill in street and barangay from the pin (Drop Pin) |
| `geocode.url` | Nominatim reverse URL | Reverse-geocoding service (Nominatim-compatible) |
| `geocode.contact` | empty | Operator website or email added to the lookup's User-Agent, as Nominatim's policy asks |
| `db.type` | json | `json` = `data/pinpoint-db.json`; `mysql` = MySQL 8 (see §1) |
| `db.url` | `jdbc:mysql://localhost:3306/pinpoint?…` | MySQL connection |
| `db.user` / `db.password` | pinpoint / (from setup.sql) | MySQL account; `PINPOINT_DB_PASSWORD` overrides the password |

---

## 6. Known limitations and next steps

- **Database:** MySQL 8 (`db.type=mysql`) or the JSON file (default). Either way the whole database is also held in memory and saved after every change, which suits a city pilot (tens of thousands of reports). One PINPOINT server should use a database at a time. The audit trail keeps the latest 20,000 entries.
- **Barangay outlines** come from OpenStreetMap (© OpenStreetMap contributors, ODbL). Maharlika and San Lorenzo Ruiz have no outline in OpenStreetMap, so a pin counts as theirs within about 300 m of their centre; the border between Pacita 1 and Pacita 2 is drawn as a straight line where OpenStreetMap leaves a gap. Where two outlines overlap in OpenStreetMap, the smaller barangay wins. Check the outlines with the city's official map before a real pilot.
- **Address auto-fill** uses OpenStreetMap's public Nominatim service (needs internet; light use only, 1 lookup per second, cached). Where OpenStreetMap has no street or barangay for a spot, the resident types it. Outside San Pedro, only the street is filled and a note asks the resident to check the pin. A larger rollout should run its own Nominatim or use a paid geocoder (`geocode.url`).
- **Map tiles** come from OpenStreetMap and need internet. Offline, the map shows a plain street grid and all pins still work. Public OSM tiles are for light use; a larger rollout should use its own tile provider.
- **Addresses** are not converted to coordinates (that needs an external geocoding service). The home map uses the barangay named in the user's address as its default filter.
- **Screen sizes:** phones from 320 px wide; tablets (768 px+) get a wider canvas and two-column report lists; desktops (1024 px+) get a side navigation rail with the map filling the rest. The Figma file has no tablet or desktop design, so these layouts extend the mobile design.
- **Email** needs SMTP settings (see §1); without them, recovery codes go to the console/outbox.
- **Barangay lists** are fixed to the 27 barangays of San Pedro, Laguna (`service/Places.java`).
- **Sessions** are kept in memory, so restarting the server logs everyone out.
