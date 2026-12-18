# PINPOINT
## Team
- Joshua Abalo: Lead developer ([@joshxaaaaaa](https://github.com/his-username))
- Geres Maria Gutierrez: Contributor

**A Web-Based Citizen Reporting and Public Hazard Mapping System for Smart Community Safety and Accountability**

INTE 201 Final Project · BSIT 2-2 · Polytechnic University of the Philippines – San Pedro Campus

PINPOINT lets residents drop geotagged pins on a public map to report physical hazards (damaged sidewalks, broken streetlights, potholes, blocked drainage). Moderators verify each report, barangay captains and city offices fix them and send a photo as proof, and the public can track how many days each one has gone unresolved.

**Three kinds of account:** *residents* report hazards; *officials* (the 27 barangay captains and the city offices) work on the reports tagged or assigned to them; the *admin* verifies reports, assigns officials and checks their proof before a report counts as resolved.

**Tech stack:** Java (back end, web server, REST API, database) · HTML · CSS · JavaScript (front end). No frameworks and no external libraries; it runs on the plain JDK.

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
│   ├── db/                          Database.java (storage), DemoSeeder.java, OfficialDirectory.java (official accounts)
│   └── util/Json.java               JSON reader/writer
├── web/                             front end served by the Java server
│   ├── index.html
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
- **Registration:** username + email + street + barangay (chosen from the 27 San Pedro barangays) + 8–12 character password, with a live character counter and show/hide. The username is 3–20 letters, numbers, dots or underscores, unique, and cannot contain *admin*, *moderator* or *pinpoint*. Duplicates return *"Account already exists"* / *"That username is already taken"*. A new account is not signed in automatically: the *Created Account* screen sends the user back to Start to log in.
- **Error messages name the field:** *"Please enter your report title."*, *"Please enter a valid street."* (text made only of symbols is refused), *"Please choose a hazard type."*, *"Please enter the correct verification code."*, *"Please enter a hazard, location, or report ID before searching."*
- **Language:** English screens are fully English and Filipino screens fully Filipino. The language picked on Start carries into registration and login. Inbox messages and timeline updates are shown in the reader's current language; what people typed (titles, descriptions, comments, reasons) is shown as written.
- **Password recovery:** 6-digit code, sent by email when SMTP is configured, expires in 10 minutes, 5 tries, single use; resetting ends all sessions.
- **Four pin colours:** 🔴 red = *Long unresolved* (not fixed **8 days or more** after it was reported; `aging.long.unresolved.days`), 🟠 orange = *Unresolved* (verified, nobody working on it yet, under 8 days), 🟡 yellow = *In progress* (an official is working on it or has sent proof, at any age), 🟢 green = *Resolved* (the admin approved the official's proof). Aging starts when a report is first submitted and stops when it is resolved. The map legend, the "Your area at a glance" counts and the chips all use these four.
- **Report process (Admin Mode › Reports):** *Pending → Verified → In progress → Resolved* or *Not resolved*, plus *Not admitted* and *Deleted*, each with its own tab, count and next action:
  1. **Pending:** the admin verifies (photo + image checks) or rejects with a reason.
  2. **Verified:** published on the map and feed. If the resident tagged nobody, the captain of the report's barangay is tagged automatically and told in their inbox.
  3. **In progress:** the admin assigns one or more officials (*Assign & start*), or a tagged official taps *Start work*. The pin turns yellow and the reporter is notified.
  4. The official fixes the hazard and **uploads a photo as proof** with a note on what was done. The admin gets an inbox message, and the report is listed first under In progress with *Proof sent*.
  5. **Resolved:** the admin compares the report photo with the proof, ticks three checks (same place, clearly fixed, clear photo) and approves. The report turns green, the official is credited on the leaderboard, and the reporter and the official are notified.
  6. **Not resolved:** the admin declines the proof with a reason, or reopens a resolved report whose hazard came back. The official and the reporter see the reason, and the official can send a new photo.
  7. **Delete** is available at every stage (soft delete, with a reason).
- **Officials' screens:** officials have their own navigation (*Tasks, Home, Leaderboard, Feed, Account*) and no Drop Pin. *Your tasks* has tabs *To do, Working on it, For review, Not resolved, Resolved* with counts, and opens on the first tab that needs them. Each task shows the report, its photo, the state, *Start work* and *Upload proof*, and the history of proofs with the admin's answers. Proof photos stay private (official and admin only) until they are approved; then they appear on the report as **Before / After**.
- **Tagging the barangay captain:** on Drop Pin, once the pin fills in the barangay (or the resident picks it), that barangay's captain is tagged automatically with a note *"Captain · X is tagged for Brgy. X, based on your pin"*. Changing the barangay swaps the captain; the resident can remove the tag or add city offices and other captains. The tag picker lists the suggested captain first, then city offices and all captains, with a filter.
- **Resolved issues in the feed:** a report moves back to the top of the feed when it is resolved, with the *Before / After* photos and *"Resolved by … · date"*.
- **View-only map for admins and officials:** they see the same four-colour map, legend and feed but cannot drop pins (the server refuses it too). Admins can moderate the feed straight from each card (*Edit*, *Remove from feed*).
- **Verification:** new and edited reports are *Pending* and hidden from the public until an admin approves them. A report can only be verified with a photo, after the admin ticks all four image checks and the submitter is eligible (not suspended, fewer than 3 rejections). There is no "verify without the photo": a report whose photo fails the checks is rejected with a reason. The owner is notified either way.
- **Deletion is a soft delete:** the report disappears from the map and feed but stays in the database with status *Deleted*, and the owner's inbox is updated.
- **Admin Mode has three modules**, each its own page: **Reports** (the process above, with a dashboard of pending, proof to review, verified but not started, in progress, resolved and not resolved / long unresolved; search by report ID, hazard, place or username; **Export CSV** with stage, tagged officials and who resolved it; cells that look like spreadsheet formulas are neutralised), **User management** (All, Residents, Officials, Blocked; officials show their open and resolved tasks; block or unblock), and the **Activity log** (every admin action with the admin, the report or account and the reason, filtered by Reports, Resolution, Users or Leaderboard).
- **Duplicates:** a new pin of the same hazard type within 60 m of an open report (pending, or verified and not yet resolved, from the last 60 days) asks *"Already reported here?"* and lists it, so the resident can react or comment instead or submit anyway. Someone else's report still in review is mentioned without its details. The same resident sending the same pin again within 10 minutes is refused. On review, the admin sees *Possible duplicates* and can *Reject as a duplicate* with the reason filled in.
- **Feed filters:** *Recent* (default) keeps new and urgent reports on top; *Most reacted*; *Needs attention* lists the open reports with the fewest reactions and comments first; *Long unresolved*. Feed, Inbox and Admin Mode have a **Refresh** button and **pull to refresh** on touch screens; the map has a refresh button and a **legend** explaining the pin colours.
- **Clear errors:** a description must be readable words (keyboard mashing such as *"hdodgdgdhdhjshskshsjshdhdk"* is refused with an example of a good one). Photos are checked for type, size, whether they open and a 200 × 200 minimum. Location errors say whether permission is off, the lookup timed out or location is unavailable. When the connection or the server fails, the form keeps what was typed and shows **Try again**; lists that cannot load show the reason and **Try again**.
- **Drafts:** Drop Pin keeps an unsent report (pin, street, barangay, description, hazard type, tagged offices) on the device and restores it next time, with *Discard draft*. The photo is not kept and must be added again.
- **Drop Pin:** the pin comes first: tap the map (with zoom buttons) or use the device location, and the **street and barangay fill in automatically** from OpenStreetMap; the resident can still correct them. Then description, hazard type (Pothole, Flooding, Broken streetlight, Garbage, Open manhole, Broken sidewalk, or **Other** with the hazard typed in), optional tagged officials, and a required photo. The title is the hazard type, or the typed hazard for *Other*.
- **Report detail** has one back button at the bottom that names where it returns to (Feed, Map, My Reports, Inbox, Search, Leaderboard).
- **Exit** on the Start screen ends on a *"You can close this tab"* screen. **Emergency hotlines** dial on phones; on a computer, clicking a number copies it.
- **Leaderboard:** credits the official whose proof the admin approved; Top 10 per Day/Week/Month. Rank 1 is labelled *Community leader*, the rest *Community responder*. Tapping an official lists their resolved and pending tagged reports. **Admins moderate it:** on an official's page they can hide them from the public board with a reason (for example while credits are under review) and show them again; hidden officials are listed for admins under *Hidden from the board*, and both actions go to the Activity log.
- **Your area at a glance** counts the public reports in the selected barangay (the barangay is read from each report's location text).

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
| `service.radius.km` | 6 | Distance from the map centre beyond which the map shows "Outside service area" |
| `reports.max.per.day` | 10 | Per-account submission limit |
| `seed.demo` | true | Create sample data on first run |
| `mail.smtp.host` / `mail.smtp.port` | empty / 587 | SMTP server for recovery codes (465 = SSL, 587 = STARTTLS). Empty host = codes go to the console and `data/outbox.log` |
| `mail.smtp.username` / `mail.smtp.password` / `mail.from` | empty | SMTP login and sender address. Keep this file private once a password is in it |
| `geocode.enabled` | true | Fill in street and barangay from the pin (Drop Pin) |
| `geocode.url` | Nominatim reverse URL | Reverse-geocoding service (Nominatim-compatible) |
| `geocode.contact` | empty | Operator website or email added to the lookup's User-Agent, as Nominatim's policy asks |

---

## 6. Known limitations and next steps

- **Database:** data is stored in `data/pinpoint-db.json` (saved after every change, crash-safe). This suits a pilot area. To move to MySQL, re-implement the methods in `db/Database.java` with JDBC (and add the MySQL Connector/J jar); services and the API do not need to change.
- **Address auto-fill** uses OpenStreetMap's public Nominatim service (needs internet; light use only, 1 lookup per second, cached). Where OpenStreetMap has no street or barangay for a spot, the resident types it. Outside San Pedro, only the street is filled and a note asks the resident to check the pin. A larger rollout should run its own Nominatim or use a paid geocoder (`geocode.url`).
- **Map tiles** come from OpenStreetMap and need internet. Offline, the map shows a plain street grid and all pins still work. Public OSM tiles are for light use; a larger rollout should use its own tile provider.
- **Addresses** are not converted to coordinates (that needs an external geocoding service). The home map uses the barangay named in the user's address as its default filter.
- **Screen sizes:** phones from 320 px wide; tablets (768 px+) get a wider canvas and two-column report lists; desktops (1024 px+) get a side navigation rail with the map filling the rest. The Figma file has no tablet or desktop design, so these layouts extend the mobile design.
- **Email** needs SMTP settings (see §1); without them, recovery codes go to the console/outbox.
- **Barangay lists** are fixed to the 27 barangays of San Pedro, Laguna (`service/Places.java`).
- **Sessions** are kept in memory, so restarting the server logs everyone out.
