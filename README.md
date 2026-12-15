# PINPOINT

**A Web-Based Citizen Reporting and Public Hazard Mapping System for Smart Community Safety and Accountability**

INTE 201 Final Project · BSIT 2-2 · Polytechnic University of the Philippines – San Pedro Campus

PINPOINT lets residents drop geotagged pins on a public map to report physical hazards (damaged sidewalks, broken streetlights, potholes, blocked drainage). Moderators verify each report, and the public can track how many days each one has gone unresolved.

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

| Role | Username | Email | Password |
|---|---|---|---|
| Admin (moderator) | shown as *PINPOINT Moderator* | `admin@pinpoint.local` | `Admin1234!` |
| Demo resident | `alex_rivera` | `alex.rivera@example.com` | `Pinpoint1!` |
| Demo resident | `sam.cruz` | `sam.cruz@example.com` | `Pinpoint1!` |

Every sample report has a drawn picture captioned *Sample illustration*, and all ten offices on the leaderboard have resolutions in the last two weeks, so Week and Month show a full Top 10.

Change the admin password in `config/pinpoint.properties` **before** the first run of a real pilot. Set `seed.demo=false` to start with an empty map. Delete the `data/` folder to reset everything.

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
│   ├── service/                     business rules, one class per module
│   ├── model/                       User, Report, Comment, Reaction, Notification, Official …
│   ├── db/                          Database.java (storage) + DemoSeeder.java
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
- **Hazard colours:** red = *Long unresolved* (open 7+ days, configurable), amber = *In progress* (open < 7 days or marked in progress), green = *Resolved*. Aging starts when a report is first submitted and stops when it is resolved.
- **Verification:** new and edited reports are *Pending* and hidden from the public until an admin approves them. A report can only be verified with a photo, after the admin ticks all four image checks and the submitter is eligible (not suspended, fewer than 3 rejections). There is no "verify without the photo": a report whose photo fails the checks is rejected with a reason. The owner is notified either way.
- **Deletion is a soft delete:** the report disappears from the map and feed but stays in the database with status *Deleted*, and the owner's inbox is updated.
- **Drop Pin:** the pin comes first: tap the map (with zoom buttons) or use the device location, and the **street and barangay fill in automatically** from OpenStreetMap; the resident can still correct them. Then description, hazard type (Pothole, Flooding, Broken streetlight, Garbage, Open manhole, Broken sidewalk, or **Other** with the hazard typed in), optional tagged officials, and a required photo. The title is the hazard type, or the typed hazard for *Other*.
- **Report detail** has one back button at the bottom that names where it returns to (Feed, Map, My Reports, Inbox, Search, Leaderboard).
- **Exit** on the Start screen ends on a *"You can close this tab"* screen. **Emergency hotlines** dial on phones; on a computer, clicking a number copies it.
- **Leaderboard:** credits the official/office chosen when a report is marked *Resolved* (by default the first tagged official); Top 10 per Day/Week/Month. Rank 1 is labelled *Community leader*, the rest *Community responder*. Tapping an official lists their resolved and pending tagged reports.
- **Your area at a glance** counts the public reports in the selected barangay (the barangay is read from each report's location text).

---

## 4. Privacy & security measures

- Passwords hashed with PBKDF2-HMAC-SHA256 (120,000 iterations, random salt).
- Session cookie is `HttpOnly` + `SameSite=Lax`; state-changing requests must be JSON (blocks cross-site form posts).
- Users' emails and addresses are never shown publicly; residents appear by their username and admins as *"PINPOINT Moderator"*.
- Photos: only real JPG/PNG (checked by file signature), max 10 MB; **JPEG metadata such as GPS location is stripped on upload**. Pending photos are only visible to the owner and admins. A photo that shows faces, plates or personal data is grounds for rejection.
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
| `aging.long.unresolved.days` | 7 | Days before a report turns red |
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
