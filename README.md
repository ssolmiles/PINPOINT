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

| Role | Email | Password |
|---|---|---|
| Admin (moderator) | `admin@pinpoint.local` | `Admin1234!` |
| Demo resident | `alex.rivera@example.com` | `Pinpoint1!` |
| Demo resident | `sam.cruz@example.com` | `Pinpoint1!` |

Change the admin password in `config/pinpoint.properties` **before** the first run of a real pilot. Set `seed.demo=false` to start with an empty map. Delete the `data/` folder to reset everything.

### Password recovery codes

There is no email server in the JDK, so recovery codes are printed in the server window and saved to `data/outbox.log`. For a live pilot, change `Mailer.send()` to use an SMTP or email API.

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
| Core: Admin image moderation | "Verify without the photo" in `AdminService.decide()` | `views/admin.js` |
| Core: News Link Integration | `InteractionService.addNews()` | news section in `views/report.js` |

### Key rules implemented

- **Log in errors** use the proposal's exact wording: *"Please create an account"* (unknown email) and *"Please enter your correct password"*. After 5 wrong passwords, the account is locked for 15 minutes.
- **Registration:** email + address + 8–12 character password; duplicates return *"Account already exists"*; empty fields return *"Please enter an input"*. A new account is not signed in automatically: the *Created Account* screen sends the user back to Start to log in.
- **Password recovery:** 6-digit code, expires in 10 minutes, 5 tries, single use; resetting ends all sessions.
- **Hazard colours:** red = *Long unresolved* (open 7+ days, configurable), amber = *In progress* (open < 7 days or marked in progress), green = *Resolved*. Aging starts when a report is first submitted and stops when it is resolved.
- **Verification:** new and edited reports are *Pending* and hidden from the public until an admin approves them. Approval first checks the submitter's eligibility (not suspended, fewer than 3 rejections). Rejection requires a reason. The owner is notified either way.
- **Deletion is a soft delete:** the report disappears from the map and feed but stays in the database with status *Deleted*, and the owner's inbox is updated.
- **Drop Pin:** location text plus a pin placed on a map sheet (or the device location), description, hazard type (Lubak, Baha, Sirang poste, Basura, Open manhole, Sirang sidewalk), optional tagged officials, and a required photo. The title defaults to the hazard type.
- **Leaderboard:** credits the official/office chosen when a report is marked *Resolved* (by default the first tagged official); Top 10 per Day/Week/Month. Rank 1 is labelled *Community leader*, the rest *Community responder*. Tapping an official lists their resolved and pending tagged reports.
- **Your area at a glance** counts the public reports in the selected barangay (the barangay is read from each report's location text).

---

## 4. Privacy & security measures

- Passwords hashed with PBKDF2-HMAC-SHA256 (120,000 iterations, random salt).
- Session cookie is `HttpOnly` + `SameSite=Lax`; state-changing requests must be JSON (blocks cross-site form posts).
- Users' emails and addresses are never shown publicly; residents appear as *"Kapitbahay · Landayan"* (neighbour · barangay) and admins as *"PINPOINT Moderator"*.
- Photos: only real JPG/PNG (checked by file signature), max 10 MB; **JPEG metadata such as GPS location is stripped on upload**. Pending photos are only visible to the owner and admins. Admins can publish a report with its photo removed.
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

---

## 6. Known limitations and next steps

- **Database:** data is stored in `data/pinpoint-db.json` (saved after every change, crash-safe). This suits a pilot area. To move to MySQL, re-implement the methods in `db/Database.java` with JDBC (and add the MySQL Connector/J jar); services and the API do not need to change.
- **Map tiles** come from OpenStreetMap and need internet. Offline, the map shows a plain street grid and all pins still work. Public OSM tiles are for light use; a larger rollout should use its own tile provider.
- **Addresses** are not converted to coordinates (that needs an external geocoding service). The home map uses the barangay named in the user's address as its default filter.
- **Desktop layout:** the Figma file has no desktop design, so wide screens show the mobile column centred.
- **Email:** recovery codes go to the console/outbox (see §1).
- **Sessions** are kept in memory, so restarting the server logs everyone out.
