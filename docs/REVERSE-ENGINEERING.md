# PINPOINT: reverse-engineering and conversion notes

## 1. What the original system contained

The original `PINPOINT.zip` is a **Flutter (Dart) project** (`pubspec.yaml`, package name `myapp`, Dart SDK ^3.9.2) with Android and iOS shells.

| Item | Finding |
|---|---|
| Source | `lib/main.dart` + 25 files in `lib/screens/` (~11,900 lines of Dart) |
| Screens | 12 screens, each duplicated for **Light** and **Dark** mode (24 files), plus `PINPOINTReusableComponents.dart` (a design-system sheet) |
| Navigation | `main.dart` registers 25 named routes and always starts at `/Dark01Start` |
| Behaviour | None. Every button's `onTap` is `print('Pressed')`; text fields only store their value; there is no back end, database, validation or authentication |
| Images | Every icon, pin and the map background are `Image.network(...)` URLs on `storage.googleapis.com/tagjs-prod…` ending in `_expires_30_days.png`, so they **stop loading after 30 days** |
| Style | Generated design-to-code output: deeply nested `IntrinsicHeight`/`IntrinsicWidth` containers, fixed pixel margins, a fake phone status bar (`9:41`) |
| Design system | Inter font · 8 px spacing · semantic hazard colours · light + dark (from `PINPOINTReusableComponents.dart`) |

In short: the original is a **clickable-looking UI prototype**. The proposal describes the actual system. The conversion therefore (a) reproduces the screens' layout, text and colours faithfully in HTML/CSS, and (b) implements the behaviour from the proposal in Java and JavaScript.

## 2. Design tokens recovered from the Dart code

| Token | Light | Dark | Used for |
|---|---|---|---|
| Text | `#132E32` | `#ECF4F2` | headings, body |
| Muted text | `#5B7074` | `#A9BCBD` | secondary text, inactive nav |
| Primary | `#006B5F` | `#63D7BC` | brand, buttons, active nav |
| On primary | `#FFFFFF` | `#172D32` | button labels |
| Surface | `#FFFFFF` | `#172D32` | cards, inputs |
| Background | `#F7F8F8` | `#0E2024` | page |
| Primary soft | `#E6F2EF` | `#193D39` | hero, highlighted chips |
| Border | `#D6E1E1` | `#30494D` | inputs, dividers |
| Red (long unresolved / errors) | `#B93838` on `#FDEDED` | `#FF8F8F` on `#422C31` | error boxes, red pins |
| Amber (in progress / pending) | `#A65B0A` on `#FFF1DC` | `#F3BD72` on `#413626` | pending chips, warnings |
| Green (resolved) | `#187246` | `#79D5A1` | resolved pins and counts |

Radii: inputs/buttons 12 px, cards 16–20 px, hero 24 px, pills 19 px. Card shadow: `0 4px 18px rgba(0,30,30,.07)`. These are in `web/css/app.css`.

## 3. Screen-by-screen mapping

| Original Flutter screen (Light + Dark) | New route | File |
|---|---|---|
| `01Start` | `#/start` | `web/js/views/start.js` |
| `02LogIn` | `#/login` | `web/js/views/auth.js` |
| `07LogInAccountNotFound` | `#/login`, error *"Please create an account"* | `auth.js` + `AuthService.login()` |
| `08LogInIncorrectPassword` | `#/login`, error *"Please enter your correct password"* | `auth.js` + `AuthService.login()` |
| `03CreateAccount` | `#/register` | `auth.js` |
| `09CreateAccountEmptyFields` | `#/register`, error *"Please enter an input"* | `auth.js` + `AuthService.register()` |
| `10CreateAccountAccountExists` | `#/register`, error *"Account already exists"* | `auth.js` + `AuthService.register()` |
| `04HomeMap` | `#/map` | `web/js/views/home.js` + `web/js/map.js` |
| `05TargetReport` | `#/report/:id` (verified) | `web/js/views/report.js` |
| `06DropPin` | `#/drop` | `report.js` (`reportFormView`) |
| `11DropPinSubmitted` | `#/submitted/:id` | `report.js` (`submittedView`) |
| `12DropPinPendingReview` | `#/report/:id` (pending, owner view) | `report.js` |
| `PINPOINTReusableComponents` | CSS classes `.btn-*`, `.field-error`, `.status.*`, `.bottom-nav` | `web/css/app.css` |
| Dark variants | Same routes; `data-theme="dark"` switches CSS variables | `app.css`, Settings → Appearance |

The 24 separate Flutter files become **one screen per route** with light/dark handled by CSS variables, and the four error-state screens become **real validation results** returned by the Java server.

## 4. Screens added from the proposal (not in the Flutter export)

| Proposal module | Route |
|---|---|
| Password Recovery (A) | `#/forgot` (email → 6-digit code → new password) |
| Exit (A) | `#/exit` |
| Verified Reports Feed (D) | `#/feed` |
| Search (E) | `#/search?q=` |
| Accountability Leaderboard (F) | `#/leaderboard?period=day\|week\|month` |
| Inbox / My Reports / Settings (G) | `#/account`, `#/account/reports`, `#/account/settings` |
| Verification Protocol (H) | `#/admin` (admin only) |
| Edit report (I) | `#/report/:id/edit` |

## 5. Decisions made during conversion

- **No external libraries.** The Java server uses the JDK's built-in `com.sun.net.httpserver`; JSON, the map and all UI are hand-written so the project builds with only `javac`.
- **Icons and images** are inline SVG, replacing the expiring network PNGs.
- **Map:** a small slippy-map component (`map.js`) using OpenStreetMap tiles, with an offline street-grid fallback. The original map was a static picture of Portland street names; the pilot area is now configurable (default: San Pedro, Laguna).
- **Drop Pin form** gained *Hazard type* and *Short title* fields (the original detail screen shows a category, `SIDEWALK`, and a title, *Damaged sidewalk*, that the original form had no way to collect), plus a map picker for the exact coordinates.
- **Phone mockup chrome** (`9:41` status bar, home indicator bar) was removed; the layout is mobile-first and centres on wider screens.
- **"Not for emergencies"** was a `TextField` in the export (a design-tool artefact); it is now a static notice.
- **Language setting** (proposal G) offers English and Filipino and updates the UI instantly.
- **Colour code for amber:** the legend in the original reads *In progress*; reports younger than the long-unresolved threshold and reports an admin marks *In progress* are both amber.

## 6. Verification performed

- End-to-end API test of 87 checks: every validation message above, login lockout, recovery code flow (wrong code, right code, single use, sessions ended), report create/edit/delete visibility rules, admin approve/reject/eligibility/suspension, photo privacy (pending photos hidden, removed photos no longer served), reactions/comments/news links with profanity and URL checks, search with "No Results Found" and recent searches, leaderboard periods, inbox notifications, settings, path traversal and non-JSON request blocking. All passed.
- JPEG upload with EXIF GPS data: metadata removed and image still valid.
- Browser walkthrough of every screen in light and dark mode at phone size (390 × 844) with no JavaScript errors.
- Java source compiles on JDK 17 and JDK 21.
