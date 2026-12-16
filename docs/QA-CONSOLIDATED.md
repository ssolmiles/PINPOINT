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
