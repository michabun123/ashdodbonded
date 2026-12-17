# ashdod-bonded — cargo terminal system

> Started as an exact copy of **sclad** (the digital tally report, build v17). Address: https://ashdodbonded.mnjlabs.com.
> sclad keeps running unchanged for demos; everything new happens here. The Java package is still `com.mnjlabs.sclad`,
> so fixes can be merged from sclad. AWS resources, DNS and scripts: [`deploy/aws/README.md`](deploy/aws/README.md).

A digital version of the paper **TALLY REPORT (IMPORT / EXPORT)** used at the bonded cargo warehouse
(the scanned form is `C:\Downlodas\CV\20261205_130124.jpg`). Warehouse staff fill the form on screen,
the app adds up the counts as they type, keeps every report in PostgreSQL, and locks a report when the
tally is closed.

* **Sheet Tally + Tally Report:** one container, two linked documents instead of two papers. Loading the Sheet Tally fills the
  report; counting on either one moves the other. See [Sheet Tally](#sheet-tally).
* **3 languages:** Hebrew (main, right-to-left), English and Russian — switch with the flag button; the choice is remembered.
  Server error messages come back in the same language.
* **PWA:** installable on Android, iPhone and desktop; opens full screen and shows saved reports without network.
* **Sign-in:** every user has an account (admin or tally clerk); each report records who created and changed it.
  An **eye button** shows / hides the password while typing (sign-in and "add user"); it always goes back to hidden after sign-in or sign-out.
* **One layout for phone, tablet and desktop** (same screens and buttons everywhere, see [Responsive layout](#responsive-layout)).
* **Automatic tally:** package type from a list (CASE / PAL / CAGE), type the real number of packages of each load (loads may differ: 32, 34, 29),
  a line with more than 10 loads continues in a new row of ten, pallets = loads, start/end time, names and dates fill in by themselves.
* **Export & share:** download the report as **PDF** or **Word (DOCX)** in the screen language (Hebrew right-to-left),
  send it by **WhatsApp** (phones attach the PDF through the share sheet) or **e-mail** — see [Send by e-mail](#send-by-e-mail).
* **Printed like the paper form:** PDF and Word are always **A4 portrait** with the layout of the paper TALLY REPORT
  (15 lines, 10 count columns, 7 remarks on one page) — see [Printed form](#printed-form-a4-portrait).
* **Report file (ייצוא / ייבוא):** export a report with its photos to a `.json` file and import it as a new draft —
  see [Export / import a report file](#export--import-a-report-file).
* **Light / dark theme:** 🌙 / ☀️ in the top bar and on the sign-in card; follows the device until the user chooses.
* **Floating table header:** column titles, line numbers and the totals row stay visible while the table scrolls.
* **Save on the device (שמירה במכשיר):** keep a report only on this phone / computer and send or export it later;
  with no network, **Save** keeps the report on the device automatically and sends it when the connection is back.
  See [Saved on the device](#saved-on-the-device).
* **E-mail address book (אנשי קשר למייל):** the admin keeps addresses such as the secretary or the office; the
  send dialog ticks the default ones, more addresses can be typed.
* **Live summary:** container, direction and totals (packages, loads, pallets, lines) at the top of the form.
* **Admin section (ניהול)** — admins only; opened from the **ניהול** button at the top of the report list (or the 👤 menu). Tabs with icons for **employees** (עובדים: name, phone, several job roles each, active),
  **job roles** (תפקידים: name, icon, which report field they fill), **package types** (סוגי אריזה: code, name, icon) and **app users**. Add, change and delete everything without a new release.
* **People pickers:** מנהל עבודה, שם מחסנאי, מלגזן/ים, פועלים are chip fields — pick employees of the matching role
  (e.g. only forklift drivers for מלגזנים), or type any free-text name (contractors, visitors). Remove with ×, change any time.
* **Damage photos (תמונות נזק):** take a picture with the phone camera (📷 on each remarks line, or "צילום" / "מהגלריה"),
  shrunk on the phone to ≤1600 px JPEG, stored with the report and printed on a photo page in the **PDF and Word** export.
* **Calculator:** 🧮 in the top bar; works with the keyboard; **"הכנסה לשדה"** puts the result into the last field you tapped
  (count cell, pallets) and the totals update.
* **Live:** **https://ashdodbonded.mnjlabs.com** (AWS ECS Fargate, see `deploy/aws/README.md`).
* **System overview documents (for managers / presentations):** [`docs/presentation/Tally-Report-System-Overview-HE.pdf`](docs/presentation/Tally-Report-System-Overview-HE.pdf)
  (Hebrew) and [`…-EN.pdf`](docs/presentation/Tally-Report-System-Overview-EN.pdf) (English) — purpose, architecture, 24 real
  screens, business value, feature status. See [System overview documents](#system-overview-documents).

## Tech stack

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Validation, Actuator) |
| Database | PostgreSQL 16, Flyway migrations (H2 in PostgreSQL mode for the `local` profile and tests) |
| API docs | springdoc-openapi (Swagger UI) |
| UI | Material Design 3 (hand-written CSS tokens, Material Symbols, Heebo font), **React 19 + TypeScript** in its own project [`ashdod-bonded-web`](../ashdod-bonded-web/README.md); its build is served as static files by Spring Boot |
| Export | OpenPDF 2.0.3 (PDF, right-to-left), Apache POI 5.5.1 (Word DOCX), DejaVu Sans font (jasperreports-fonts 6.20.6), Spring Mail (optional SMTP) |
| Security | Spring Security — session cookie login, BCrypt passwords, CSRF cookie, roles ADMIN / CLERK |
| Reading sheets | Claude (`claude-opus-5-5`) through the official Anthropic Java SDK 3.22 — Anthropic API or Amazon Bedrock; off by default |
| Languages | `ashdod-bonded-web/src/i18n/*.json` (UI: he / en / ru), `messages_*.properties` (server errors + validation) |
| PWA | `manifest.webmanifest`, `sw.js` service worker, icons in `static/icons/` |
| Packaging | Docker (layered jar, non-root), Docker Compose, Kubernetes manifests |

## Paper form → digital form

| Paper | Field / behaviour |
|---|---|
| דף __/__ | `pageNumber` / `pageCount` |
| IMPORT / EXPORT | `direction` (segmented button) |
| אוניה, מנהל עבודה, מס' מכולה, שם מחסנאי, גודל מכולה, לקוח, מלגזן/ים, סגר 1, סגר 2, פועלים, מצהר, גוש, תאריך פריקה | header fields (`vesselName`, `workManager`, `containerNumber`*, `storekeeperName`, `containerSize`, `customer`, `forkliftOperators`, `seal1`, `seal2`, `workers`, `manifest`, `gush`, `unloadingDate`) |
| Table rows 1‑15: סוג אריזה, סימנים ומספרים, כמות אריזה 1‑10, סה"כ, משטחי מסוף/כלובים | `lines[]` — `packageType`, `marks`, `counts[10]`, computed `total`, `pallets` |
| סה"כ under the table | computed `totalPackages`, `totalPallets` |
| סידורי / הערות נזק / הערות כמות | `remarks[]` — `lineNo`, `damageRemark`, `quantityRemark` |
| שעת התחלה, שעת סיום, חתימה | `startTime`, `endTime`, `signature` |
| בוצע ניקיון, הוסרו מדבקות חומ"ס, משקל, מיון — כן/לא | `cleaningDone`, `hazmatLabelsRemoved`, `weighed`, `sorted` (yes/no buttons) |
| סגירת טאלי: שם, תאריך | `closedByName`, `closedDate` + the **Close tally** action |

\* required.

## Project structure

```
sclad/
├── pom.xml
├── Dockerfile, docker-compose.yml, k8s/deployment.yaml
├── src/main/java/com/mnjlabs/sclad/
│   ├── ScladApplication.java
│   ├── controller/TallyReportController.java, DirectoryController (employees / roles / package types),
│   │             PhotoController (damage photos), UserController, SettingsController
│   ├── service/TallyReportService.java          business rules, close/lock
│   │           EmployeeService, JobRoleService, PackageTypeService, PhotoService (check + shrink images)
│   │           SheetTallyService (load a sheet + pre-filled report, demo, original papers)
│   ├── repository/TallyReportRepository.java
│   ├── domain/   TallyReport, TallyLine, TallyRemark, Direction, ReportStatus,
│   │             Employee, JobRole, ReportField, PackageType, TallyPhoto
│   ├── dto/request|response/                    Java records
│   ├── mapper/TallyReportMapper.java
│   ├── export/   ReportDocumentBuilder → PdfReportExporter (OpenPDF) / DocxReportExporter (Apache POI),
│   │             ReportExportService, ExportFormat
│   ├── mail/     ReportMailService, MailTransport → SesMailTransport (SES API) / SmtpMailTransport, MailConfig
│   ├── config/   LocaleConfig (he default, en, ru), PwaConfig (manifest MIME, no-cache)
│   ├── reader/   SheetReader (interface), ClaudeSheetReader, SheetReaderConfig (off / api / bedrock)
│   └── exception/                               translated ProblemDetail errors
├── src/main/resources/
│   ├── application.yml, application-local.yml
│   ├── messages.properties, messages_he|en|ru.properties
│   ├── db/migration/V1…V16 (V16 = common damages in en/ru; V15 = common damages; V4 = employees, job roles, package types, photos; V5 = e-mail address book; V6 = CTN; V7 = CRADLE; V8 = package type names in en/ru; V9 = quantity per load removed; V10 = sheet tally; V11 = longer document types; V12 = note and approval of a line; V13 = problem of a line; V14 = labels, partially done, office address)
│   ├── demo/    the 2 sample pages, their data, known-sheets.txt
│   └── static/  **generated** by `npm run build` in ashdod-bonded-web — never edit by hand
├── src/test/java/...                            unit + full-stack tests
└── docs/presentation/                           system overview PDFs (he / en), their generator and screenshots
```

## Architecture

Controller → Service → Repository, DTOs (records) at the boundary, constructor injection, SLF4J logging.

* **Status flow:** `DRAFT` → `CLOSED`. A report without a sheet tally has **Complete** (green, read-only) and **Rollback** (`/{id}/reopen`, `CLOSED` → `DRAFT`, nothing else changes); a closed sheet tally stays final, because the office received it. Closing needs start/end time, the closing name and at least one line;
  after that `PUT` and `DELETE` return **409**.
* **Totals are computed**, never stored: row total = sum of the 10 count columns; grand totals are summed in the response.
* **Lines are merged by line number** on update (update in place / delete / insert) so the `(report_id, line_no)`
  unique key holds — Hibernate flushes inserts before deletes, so clear‑and‑re‑add would break it.
* **Optimistic locking** (`@Version`) — two people saving the same report get a 409 instead of a silent overwrite.
* The 10 count columns are `c1..c10` in the table and a `counts` list in the API.

### Sheet Tally

The **SHEET TALLY** is the paper that declares what is inside the container; the **TALLY REPORT** is what was counted.

| Part | What it does |
|---|---|
| Load page ("Load Sheet Tally" in the side list) | The **2 sample pages are already chosen**, on computer and phone (they can also be saved to the device). Own files replace them: up to 10 at once, **photos, PDF, Excel, Word, CSV or text**. "Read and fill in" fills the container and the items; the clerk checks, corrects and creates both documents. Typing or **pasting rows from Excel** works without files. The container number's check digit (ISO 6346) is verified while typing. |
| First fill of the report | container no., manifest, vessel / voyage, size, seal 1, customer = main forwarder, unloading date = today, and one line per item with its marks. Start time stays empty until the first count. The package type stays empty: the sheet says only `GC` (general cargo), the clerk picks the real one. |
| Cards | One card per item: icon by goods, consignee, counted / declared, progress bar, kg, m³. **+1** and **All counted** work on the card itself; every count can be undone. **All counted** opens the green popup at once (labels, then approve); Every item waiting for approval has **Rollback**: it returns to the state before it became complete (e.g. 7 / 9, also "closed with condition" if it was); on another device, where that state is not known, the last load is removed. **Rollback approval / closing** opens any approved or conditionally closed item again, at any time before the tally is closed; the count and the labels stay. Red = not started, yellow = in progress **or waiting for approval**, green = completed, purple = more than declared, orange = a problem was recorded, light yellow = partially done; completed cards are light green as a whole and cards with a problem light orange; each state also has its own icon and word. Tap a state above the cards to filter. |
| Item popup | quantity per load, loads counted (tap to remove), package type, damage text + photo (both go to the report's remarks), all details, the item's own barcode, previous / next item. |
| Bottom | items, packages declared, counted, left, kg, m³ and the sheet's **barcode** (Code 128, same coding as on the paper, scannable from the screen). |
| History | one box per container number with both documents and the progress. |

**One count, not two.** Item N of the sheet is line N of the report and the counted quantity is stored **only** in the report
line (`tally_line.counts`). The cards read and write the same form fields as the report, so the documents cannot disagree and
there is no synchronisation code. Counts save by themselves after half a second; without network they stay on the device and
are sent later (the same outbox as the report). Closing warns when counted and declared differ.

Limits: 15 items per sheet (the report form has 15 lines); a loaded sheet cannot be edited yet (delete and load again); two
people counting the same container at the same moment: the last save wins.

#### Reading the files

`POST /api/v1/sheets/readings` takes all files at once and answers immediately; the page asks for the result every 1.2 s.
Why not one long request: the load balancer closes a connection after 60 s and a reading may take longer.

1. **Known papers.** When the SHA-256 of the original files is listed in `demo/known-sheets.txt`, the data a person already
   checked is returned and no outside service is called. The two sample pages, and the original photos they were made
   from, are in that list: they are **not read by AI**.
2. **Everything else** goes to Claude with a fixed JSON schema, when `SHEET_READER` is `api` or `bedrock`. Unreadable values
   stay empty; nothing is saved until the clerk has checked it. With `off` the page says so and the data is typed or pasted.

Photos and PDF are sent as they are; Excel, Word, CSV and text are sent as text. File types are recognised by content, not
by name. **Privacy:** with `api` or `bedrock` the customer's papers are sent to that service. Results live in memory for 15
minutes and only for the person who asked; after a restart the files are simply read again.

### Which item is this? (photo)

**Try to recognize** on the Sheet Tally sends one photo of the goods or their label, together with the items of that sheet, to Claude
(`POST /api/v1/sheets/{sheetId}/recognitions`, `ItemRecognitionService`). The answer is up to 3 items with a confidence and a reason;
the person chooses one and its window opens. It is **only a suggestion**: nothing is counted.

- The button is shown when `SHEET_READER` is `api` or `bedrock`; the model is `SHEET_READER_MODEL`, at low effort.
- One request instead of a background job: 25 s per try and one retry stay below the 60 s of the load balancer.
- Line numbers that are not on the sheet, and repeated ones, are dropped. Text on the photo is treated as data, never as instructions.
- **Privacy and cost:** every photo is one paid call to that service. The app does not store the photo.

A **double tap** on a card opens its line in the Tally Report; one tap opens the item window.

### A problem with an item

Missing, less, more or damaged: **Report a problem** (on the card, in the item window, in the approval popup and next to the note
of the report line) opens a window with the difference between counted and declared, a **note** (required), and photos: take one with
the camera or choose pictures from the device. After saving, the card and the report line are light orange. While the problem is open
the item cannot be approved, even if the count is right; **Problem solved** returns it to what its count says, and a complete item
is offered for approval again. The note and the photos stay, and both are printed in PDF / Word. Stored in `tally_line.issue`,
the note in `tally_line.note`, the photos as photos of that line.

### Approving an item

An approved item is light green in the report table and on its card. An item that is not started has a red line number and a red hourglass badge
in the report table; the sign disappears with the first load.

**Labels (madbekot) come first.** The approval button works only after "Print labels": the count is in cartons, but the labels are **per pallet**:
**as many labels as pallets, always**. 3 PAL, cases, cages, cradles or drums are 3 labels, entered at once or one by one; cartons share a pallet, so
35 cartons as 15 + 15 + 5 are 3 labels. The loads only decide whether the item is complete or can only be closed with a condition. The label window shows
the number of pallets and it can be corrected there; a number set by hand wins and is written into the report.
A label shows the goods, its number (2 / 3), the pallet with its content ("Pallet 2 · 15 Carton") and a barcode. This is a **simulation**: the barcodes are random and not stored,
nothing goes to a printer, at most 200 labels are drawn. `tally_line.labels_printed` keeps the count for which labels were
printed; another count, package type or number of pallets needs new labels and a new approval.

### Close with condition

When less than declared is all there is, **Close with condition** (card, item window, total of the report line) opens the same window in
light yellow: labels and a note that says why; the button stays locked until both are there. The item stays light yellow with the remark
"Contact the work manager" (and the manager's name when the report has it), also in the PDF / Word remarks, and counts as finished
(`tally_line.partial_done`). An item with nothing counted cannot be finished this way; report a problem instead.

### Closing the tally and sending it to the office

When the last item is finished (approved or closed with a condition) a popup offers a note and **Save and send to the office**: the report is
closed and e-mailed as PDF, the note is the text of the e-mail (`tally_report.closing_note`). If only the e-mail fails, the tally
stays closed and "Send again" repeats the e-mail. "Close without sending" closes only. An item with an open problem is not finished,
so the popup waits until the problem is solved; the normal "Close tally" button still works.
The address is in **Admin > E-mail contacts > E-mail of the office** (ADMIN), table `app_setting`, at first `ablcl@ashdod-bonded.co.il`.


When the count of an item reaches the declared quantity, a popup asks the employee to approve it (green button) or to go on
("Not yet"). The item is **completed** (green) only after the approval; until then it waits, with an Approve button on its card,
in its window and in the total of its report line. `tally_line.approved`, `approved_by`, `approved_at` keep who approved and when.
The server accepts an approval only while the count equals the declared quantity and no problem is open (`TallyReportService.settleApprovals`), so
changing the count removes it. Closing a tally warns about items that are not approved. Items counted before V12 were approved by the migration.

### Automatic tally

| What | How |
|---|---|
| Package type | Drop-down of the **active** package types from the `package_type` table (managed in ניהול → סוגי אריזה; seeded CASE ארגז, CTN קרטון (V6), PAL משטח, CAGE כלוב, CRADLE עריסה (V7); the **📚 Package types guide** button above the lines (and the ? in the column title) opens a picture guide of CTN, CASE, PAL and CRADLE for new employees; names follow the screen language — admins set the English / Russian names in ניהול → סוגי אריזה), shown as `CODE · name`. First type is pre-selected; choosing a type with its own default quantity (e.g. DRUM = 6) sets the line's quantity per load. Unknown codes are rejected (422); a deactivated type stays valid on old reports. |
| Counting | Type the number of packages of each load into its own column; every load may have a different number. The **+** button opens a window: package type, how many packages this load has, **Add**. The number goes into the next free cell and can be undone. |
| Columns | 10, like the paper. When all ten of a line are filled, **this line** gets a second row of ten and the lines below move down; up to 40 loads (4 rows). Stored as `counts` = `"15,15,,12"`. |
| Notes | A free note per item (`tally_line.note`, 500 characters), typed in the table or in the item window, shown on the item card. In PDF / Word it is printed in the quantity remark of the same line, because the paper form has no column for it. |
| Pallets / cages | = number of loads on the line, until typed by hand. |
| Totals | Row total, grand total, total pallets and loads update live. |
| New report | page 1/1, unloading date = today, storekeeper = signed-in user, start time = now (server, Israel time). |
| Close tally | end time = now, closing name + signature = signed-in user, closing date = today — only what is still empty. |
| People | מנהל עבודה / שם מחסנאי take one name, מלגזן/ים / פועלים several. Suggestions = active employees whose job role has that `reportField`; typing also finds the others. Saved as plain text (`"אבי כהן, משה לוי"`), so a report never changes when an employee is renamed or deleted later. |
| New employee from the field | A typed name that is not an employee yet can be kept for this report only, or added to the employees with the role of that field ("Add … to the employees" in the list, or the green person button on the name). Every signed-in user may do this; changing, switching off and deleting employees stays with the admin. |
| Damage remarks | The damage field in the report and in the item window offers the **common damages** (`common_damage`, managed in ניהול → נזקים נפוצים). A choice is added to the text, several are separated by commas. Any free text is allowed; "Add … to the common damages" keeps it for the next time (every signed-in user). The list is kept in Hebrew, English and Russian and is offered in the language of the screen; without a translation the main text is offered. The chosen remark becomes plain text in that language, so it looks the same on the screen, in the PDF and in Word. |
| Photos | Everywhere a photo can be taken it can also be uploaded: container, item, problem, recognition, every remark row and the photo section. |
| Photos | Up to `MAX_PHOTOS` (30) per report, JPEG/PNG, ≤8 MB upload; the server re-checks the file type by its bytes and shrinks anything over 2560 px. Closed reports are read-only (409). |
| Night shifts | End time may be earlier than start time (past midnight). |

### Export and sharing

```
TallyReportResponse ──► ReportDocumentBuilder ──► ReportDocument (translated, format-neutral)
                         (messages_*.properties)        ├──► PdfReportExporter  (OpenPDF, A4 portrait)
                                                        └──► DocxReportExporter (Apache POI, A4 portrait)
```

* One neutral `ReportDocument` feeds both exporters, so PDF and Word always show the same content and labels.
* Language = the request's `Accept-Language` (the UI sends its current language).
* **Hebrew PDF:** tables run right-to-left (`RUN_DIRECTION_RTL`); Latin-only values such as `40' HC` or seal numbers
  keep left-to-right order; column widths are mirrored because OpenPDF lays them out left-to-right.
* **Font:** DejaVu Sans from the `jasperreports-fonts` jar (free licence) covers Hebrew, Cyrillic and Latin and is embedded.
* **Word:** paragraphs/tables marked `w:bidi` / `w:bidiVisual` / `w:rtl`, sizes also set for complex scripts (`w:szCs`),
  font Arial; the file stays editable.
* Layout follows the paper form: header grid, at least 10 count columns and 8 numbered lines, totals, remarks, closing.
* **4 export buttons always visible** on the bottom bar — **PDF**, **Word**, **WhatsApp**, **E-mail** (colour-coded; on phones they fill one row above Save). The report is saved first and a button is disabled while its file is generated:

| Action | Phone | Desktop |
|---|---|---|
| Download PDF / Word | downloads | downloads |
| E-mail | share sheet with the PDF attached (Gmail, Outlook…) | PDF downloads + mail client opens with subject and summary |
| WhatsApp | share sheet with the PDF attached | PDF downloads + WhatsApp Web opens with the summary text |

If the server has SMTP configured (`SPRING_MAIL_HOST` + `MAIL_FROM`), "E-mail" opens a dialog and the server sends
the PDF or Word file itself.

### Printed form (A4 portrait)

`ReportDocumentBuilder` turns a report into a neutral `ReportDocument`; both exporters print that, so PDF and Word stay equal.

* Order of the paper form: TALLY REPORT, IMPORT / EXPORT (the direction of the report is bold and underlined), company,
  header box, 15 lines × 10 count columns, totals, 7 remarks, closing fields.
* The numbered tables run left to right in every language, as on the Hebrew paper; the field boxes follow the language.
* **More than 10 loads on a line:** the line takes several rows ("lanes") of ten in the same table, e.g. 22 loads = 10 + 10 + 2.
  Line number, type and marks are merged over the lanes; the last lane shows the line total and the pallets.
  Same for every package type. Rows get lower when needed, so about 25 rows still fit on one page.
* Photos are printed two per row on pages after the form.

### Export / import a report file

Done in the browser (`exportReportFile` / `importReportFile` in `actions.ts`) through the normal API: the server validates an imported report and its photos exactly
like typed ones, and photos go up one by one, so the request size limit does not apply to the whole file.

```json
{ "format": "sclad-tally-report", "version": 1, "exportedAt": "…", "source": { "id": 12, "status": "CLOSED", "createdBy": "…" },
  "report": { "direction": "IMPORT", "containerNumber": "…", "lines": [ … ], "remarks": [ … ] },
  "photos": [ { "lineNo": 1, "caption": "…", "data": "data:image/jpeg;base64,…" } ] }
```

An import always creates a **new draft**: it never overwrites a report, and a closed report comes back as a draft.
It needs a network connection. The file holds names and photos and is not encrypted.

### Saved on the device

| What | How |
|---|---|
| **שמירה במכשיר** button | Keeps the form (JSON, no photos) in `localStorage` key `sclad.outbox.<username>`. Shown at the top of the report list under **שמורים במכשיר** with the chip **במכשיר**. Nothing reaches the server until the user presses **שמירה**, exports / shares the report, or taps ☁ on the item. |
| No network on **Save** | The report is kept on the device automatically (chip **ממתין לשליחה**) and sent as soon as the browser is online again (`online` event, and after every sign-in). |
| Opening the app with no network | The last signed-in user (`sclad.me`) is used; the form, people lists, package types and address book come from the device cache; reports already seen come from the service-worker cache. |
| Export with no network | PDF / Word / WhatsApp / e-mail need the server: the report is saved on the device and the snackbar offers **Print / PDF** (the browser's "Save as PDF" of the screen, which works offline). |
| Device copy of a server report | Keeps the server id, so sending it updates that report (`PUT`). A closed or meanwhile-changed report gives an error chip **שגיאה** (hover shows why); the copy stays until it is sent or deleted. |
| Sign-out | Warns when reports are still only on the device; they stay and are sent at that user's next sign-in. |

### Send by e-mail

The ✉ button saves the report, then opens a dialog: the report, the **address book** (default addresses ticked),
"other addresses" (comma separated), a message and PDF / Word.

| Server mail | What happens |
|---|---|
| On (`MAIL_FROM` set and the transport ready, `mailEnabled:true`) | The server sends the file as an attachment to all chosen addresses (max 10), from `MAIL_FROM` with the name `MAIL_FROM_NAME`. |
| Off (`MAIL_FROM` empty) | **Phone:** the addresses are copied to the clipboard and the share sheet opens with the file attached — pick Gmail / Outlook and paste into "To". **Computer:** the file is downloaded and the mail app opens with the addresses, subject and text filled in — attach the file. |

The address book is managed in **ניהול → אנשי קשר למייל** (name, address, note, *selected by default*, active).

**How mail leaves the app** — `MAIL_TRANSPORT`:

| Value | Use | Credentials |
|---|---|---|
| `ses` (AWS) | Amazon SES v2 `SendEmail` with the full MIME message (`SesMailTransport`) | The ECS **task role** `ashdod-bonded-task-role` — inline policy `ses-send-tally` allows `ses:SendEmail`/`SendRawEmail` only on identity `ashdodbonded.mnjlabs.com` and only `From: tally@ashdodbonded.mnjlabs.com`. No SMTP user or password exists. |
| `smtp` (default) | Any SMTP server via Spring Mail (`SmtpMailTransport`), on only when `SPRING_MAIL_HOST` is set | `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` |

SES set-up (us-east-1, account already out of the sandbox): domain identity `ashdodbonded.mnjlabs.com` with Easy DKIM.
The three DKIM records are listed in [`deploy/aws/README.md`](deploy/aws/README.md); e-mail works once they are in the DNS.
Check: `aws sesv2 get-email-identity --email-identity ashdodbonded.mnjlabs.com --region us-east-1` → `VerifiedForSendingStatus: true`.

### Sign-in and roles

* `POST /api/auth/login` creates a session (cookie `JSESSIONID`, HttpOnly, Secure, SameSite=Lax, 12 h).
* CSRF: the server sets `XSRF-TOKEN`; the UI sends it back in `X-XSRF-TOKEN` on every change.
* **ADMIN** — everything + user management. **CLERK** — reports only.
* The first admin is created from `ADMIN_USERNAME` / `ADMIN_PASSWORD` when there are no users yet.
* App files are public (so the installed app can show the login screen); every `/api/**` call needs a session.
* On sign-out the service worker deletes cached reports from the device.

### Languages

* **UI:** every label has `data-i18n="key"`; `i18n.js` holds the three dictionaries. Switching language
  also switches page direction (`rtl` for Hebrew, `ltr` for English/Russian). Stored in `localStorage` (`sclad.lang`).
* **Server:** the UI sends `Accept-Language`. `LocaleConfig` accepts `he`, `en`, `ru` and falls back to Hebrew.
  Domain exceptions carry a message code (e.g. `error.close.timesRequired`); `GlobalExceptionHandler` translates it.
  Bean Validation messages are translated through the same `messages_*.properties`.
* User data (vessel names, marks...) is stored as typed — it is not translated.

### PWA

| Request | Strategy |
|---|---|
| `/assets/*` (name contains a content hash) | Pre-cached on install, cache first |
| Other app files (HTML, icons, flags) | Pre-cached on install, network first (4 s) |
| Page navigation | Network first, cached page when offline |
| `GET /api/**` | Network first, last saved copy when offline (read reports offline) |
| `POST/PUT/DELETE` | Network only — the app shows "offline, cannot save" |
| Google Fonts | Cache first |

* `VERSION` in `sw.js` is written by the frontend build; open apps show "A new version is available — Reload".
* `PwaConfig` serves the manifest as `application/manifest+json` and sends `Cache-Control: no-cache`
  for `/`, `/index.html`, `/sw.js` and the manifest.
* Service workers need **HTTPS** (or `localhost`) — production must be behind TLS.

## Responsive layout

One set of breakpoints in `ashdod-bonded-web/src/styles/material.css` (section "v4") and one in `store.ts` (`NARROW`), so phone, tablet and desktop
show the same screens, fields and buttons — only the arrangement changes:

| Device | Width | Report list | Form | Summary | Bottom bar |
|---|---|---|---|---|---|
| Phone | ≤ 640 px | Overlay drawer (☰), closed by default, dimmed backdrop | 1 column | 2 × 2 | Export buttons as a 4-up row above Save |
| Tablet | 641–1099 px | Overlay drawer (☰), closed by default, dimmed backdrop | 2–3 columns, full width | 4 in a row | One row |
| Desktop | ≥ 1100 px | Always visible beside the form | 4 columns | 4 in a row | One row |

* Tap the backdrop or press **Esc** to close the list; opening a report or "New report" closes it too.
* Rotating a tablet or resizing a window across 1100 px shows/hides the list automatically.

## System overview documents

Two professional PDFs describe the system for managers and as the source for a Hebrew presentation:

| File | Language | Pages |
|---|---|---|
| `docs/presentation/Tally-Report-System-Overview-HE.pdf` | Hebrew, right-to-left | 24 |
| `docs/presentation/Tally-Report-System-Overview-EN.pdf` | English | 25 |

Structure: 1. Project overview (purpose, problems, gap, solution, value) · 2. Architecture and logic (components diagram,
data model, business rules, roles & permissions, workflows) · 3. Walkthrough of 24 screens in user-journey order, each with
a real screenshot and explanation · 4. Business value · 5. Summary and proposed next steps · Appendix (feature status,
glossary, technical facts). Every feature is labelled **Working**, **Ready, needs configuration** or **Planned**.

The screenshots are real captures of this application (same build as production) with fictional demo data — never of the
production database.

**Rebuild** (Python 3 with Pillow and PyMuPDF; Chrome or Edge for printing):

```powershell
python docs/presentation/build.py          # HTML → both PDFs
```

**Re-capture screenshots** after UI changes: start a clean local instance on port 8081 with its own H2 file, seed it, capture,
and export:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.port=8081 --spring.datasource.url=jdbc:h2:file:./data-docs/sclad;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
python docs/presentation/tools/seed.py http://localhost:8081 he      # demo users + 5 reports (use en for English)
python docs/presentation/tools/export.py http://localhost:8081 he .  # real PDF/DOCX exports + page images
```

Screens are captured at 1440×900 (×2) and 390×844 (×3, phone) and cropped with `tools/crop.py`; images live in
`docs/presentation/img/he|en`. Text is in `content_he.py` / `content_en.py`, layout in `build.py` + `common.py`.

## API reference

Base path `/api/v1/tally-reports`. Swagger UI: `http://localhost:8080/swagger-ui.html`.

| Method | Path | Description |
|---|---|---|
| GET | `/?q=&page=&size=&sort=` | List/search (container, vessel, customer, manifest). Default sort `updatedAt,desc` |
| GET | `/{id}` | Full report |
| POST | `/` | Create (201 + `Location`) |
| PUT | `/{id}` | Replace (DRAFT only) |
| POST | `/{id}/close` | Close the tally (DRAFT only). Optional body `{"note": "..."}`, up to 1000 characters |
| DELETE | `/{id}` | Delete (DRAFT only, 204) |
| GET | `/{id}/export?format=pdf\|docx` | File download (`Content-Disposition: attachment; filename="tally-MSKU1234567-42.pdf"`), labels in `Accept-Language`. Unknown format → 422 `error.export.format` |
| POST | `/{id}/email` | `{"to":["manager@example.com"],"message":"optional","format":"pdf"}` → 202. 503 `error.mail.notConfigured` when SMTP is not set up, 502 `error.mail.failed` when the SMTP server refuses |
| POST | `/{id}/reopen` | Opens a completed report again → 200 with the report (`status: DRAFT`); 422 `error.reopen.sheet` for a report with a sheet tally |
| POST | `/{id}/send-to-office` | E-mails the PDF with the closing note to the office address; 202 |
| PUT | `/api/v1/settings/office-email` | `{"email": "office@example.com"}` (ADMIN); empty = off |

### Sheet Tally endpoints

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/sheets` | Load a sheet; creates it **and** its pre-filled report. 201, returns the report with `sheet` inside |
| POST | `/api/v1/sheets/demo` | Fresh copy of the sample container |
| GET | `/api/v1/sheets/{id}/documents` | Original papers (metadata) |
| POST | `/api/v1/sheets/{id}/documents` | Attach one (multipart `file`; photo, PDF, Excel, Word, CSV, text, checked by content; 8 MB; at most 10) |
| GET | `/api/v1/sheets/{id}/documents/{documentId}` | The file itself (photo / PDF open in the browser, the rest is downloaded) |
| GET | `/api/v1/sheets/samples/{1\|2}` | A page of the sample sheet |
| POST | `/api/v1/sheets/readings` | Read files: multipart `file` (1–10, 45 MB together), optional `sha256` per original file. 202 `{"id":"17d7…","status":"READING","sheet":null,"error":null}`; 422 unsupported file or reading is off |
| POST | `/api/v1/sheets/{sheetId}/recognitions` | Which item is on the photo: multipart `file` (JPEG / PNG, 8 MB). 200 `{"seen":"KIROSKAY","matches":[{"lineNo":2,"confidence":"HIGH","reason":"…"}]}`; 422 not a photo or reading is off, 502 service failed |
| GET | `/api/v1/sheets/readings/{id}` | `status` = `READING`, `DONE` (`sheet` has the same fields as `POST /api/v1/sheets`) or `FAILED` (`error`); 404 for other users and after 15 minutes |

```json
POST /api/v1/sheets
{ "containerNumber": "MSCU1234567", "containerLength": "40", "manifest": "268367", "vesselName": "MSC ATHENS", "voyage": "643",
  "declaredSeal": "HOL009275", "mainForwarder": "AVI-RAM", "barcode": "I26836706350710000100",
  "items": [ { "itemRef": "A-1", "marks": "ACME 1", "declared": 3, "packageCode": "GC", "weightKg": 73, "volumeM3": 5.28,
               "goods": "STC; FURNITURE", "consignee": "ACME" } ] }
```

The response is the normal report plus `"sheet": { "id": 1, …, "items": [ { "lineNo": 1, "declared": 3, "actual": 0, … } ] }`
(`null` for a report started by hand). Rows of the report list carry `"sheet": { "items": 7, "completedItems": 1, "declared": 27, "actual": 7 }`
(`completedItems` = complete **and** approved). Each entry of `lines` also has `"note": "stands at gate 4", "approved": true, "approvedBy": "anna", "approvedAt": "…", "issue": false, "labelsPrinted": 3, "partial": false`;
`note`, `approved`, `issue`, `labelsPrinted` and `partial` are sent back in `PUT /api/v1/tally-reports/{id}`, the other two are set by the server.

Other endpoints:

| Method | Path | Who | Description |
|---|---|---|---|
| POST | `/api/auth/login` | anyone | `{"username","password"}` → user; 401 when wrong |
| GET | `/api/auth/me` | anyone | 200 user / 204 not signed in |
| POST | `/api/auth/logout` | signed in | 204 |
| GET | `/api/v1/settings` | signed in | `{"packageTypes":[{"id":1,"code":"CASE","name":"ארגז","icon":"inventory_2","sortOrder":10,"active":true}, …],"minColumns":10,"maxColumns":40,"maxPhotos":30,"today":"2026-12-12","mailEnabled":false,"sheetReading":false}` (active package types only) |
| GET | `/api/v1/users` | ADMIN | list users |
| POST | `/api/v1/users` | ADMIN | `{"username":"moshe","fullName":"Moshe Cohen","role":"CLERK","password":"…8+ chars"}` → 201 |
| PUT | `/api/v1/users/{id}` | ADMIN | `{"fullName","role","enabled","password"(optional)}` |
| GET | `/api/v1/employees` | signed in | `[{"id":3,"fullName":"משה לוי","phone":"052-2223344","active":true,"roleIds":[3,4],"createdAt":"…"}]` |
| POST / PUT | `/api/v1/employees`, `/{id}` | ADMIN | `{"fullName":"משה לוי","phone":"052-2223344","roleIds":[3,4],"active":true}` → 201 / 200; 409 `error.employee.exists`, 404 unknown role |
| POST | `/api/v1/employees/from-report` | signed in | `{"fullName":"Igor Levin","reportField":"FORKLIFT_OPERATORS"}` → 201 with the employee. Adds a name typed in a report to the first active role of that field; a known employee gets the role in addition. 409 `error.employee.inactive` (switched off by the admin), 404 no role fills the field, 400 empty name |
| DELETE | `/api/v1/employees/{id}` | ADMIN | 204 (old reports keep the name as text) |
| GET | `/api/v1/job-roles` | signed in | `[{"id":3,"name":"מלגזן","icon":"forklift","reportField":"FORKLIFT_OPERATORS","sortOrder":30,"active":true,"employees":2}]` |
| POST / PUT / DELETE | `/api/v1/job-roles`, `/{id}` | ADMIN | `{"name":"טאליסט","icon":"fact_check","reportField":null,"sortOrder":50,"active":true}`; `reportField` ∈ `WORK_MANAGER, STOREKEEPER, FORKLIFT_OPERATORS, WORKERS` or null. Deleting a role removes it from employees |
| GET | `/api/v1/package-types` | signed in | all types incl. inactive: `[{"id":4,"code":"DRUM","name":"חבית","icon":"oil_barrel","sortOrder":40,"active":true}]` |
| POST / PUT / DELETE | `/api/v1/package-types`, `/{id}` | ADMIN | `{"code":"DRUM","name":"חבית","icon":"oil_barrel"}` — code is upper-cased and **cannot change** after create; DELETE → 409 `error.packageType.inUse` when report lines use it (make it inactive instead) |
| GET | `/api/v1/tally-reports/{id}/photos` | signed in | `[{"id":7,"lineNo":1,"caption":null,"contentType":"image/jpeg","sizeBytes":25336,"width":1600,"height":1200,"createdAt":"…","createdBy":"admin"}]` |
| POST | `/api/v1/tally-reports/{id}/photos` | signed in | `multipart/form-data`: `file` (JPEG/PNG), optional `lineNo` (remarks line), `caption` → 201 + `Location: …/photos/7/image`. 422 `error.photo.type` / `error.photo.tooMany`, 413 `error.photo.tooLarge`, 409 report closed |
| GET | `/api/v1/tally-reports/{id}/photos/{photoId}/image` | signed in | the image bytes (`Cache-Control: private, max-age=604800`) |
| DELETE | `/api/v1/tally-reports/{id}/photos/{photoId}` | signed in | 204 (DRAFT only) |
| GET | `/api/v1/mail-contacts` | signed in | `[{"id":1,"name":"רינה","email":"secretary@example.com","note":"מזכירות","defaultSelected":true,"sortOrder":10,"active":true}]` |
| POST / PUT | `/api/v1/mail-contacts`, `/{id}` | ADMIN | `{"name":"רינה","email":"secretary@example.com","note":"מזכירות","defaultSelected":true,"active":true}` → 201 / 200. The address is trimmed and lower-cased; 409 `error.mailContact.exists`, 400 invalid address |
| DELETE | `/api/v1/mail-contacts/{id}` | ADMIN | 204 |
| GET | `/api/v1/common-damages` | signed in | `[{"id":1,"text":"קרטון קרוע","textEn":"Torn carton","textRu":"Коробка порвана","sortOrder":10,"active":true}]` |
| POST / PUT | `/api/v1/common-damages`, `/{id}` | ADMIN | `{"text":"קרטון קרוע","textEn":"Torn carton","textRu":"Коробка порвана","sortOrder":10,"active":true}` → 201 / 200; translations may be left out; 409 `error.damage.exists` when another remark has one of the texts in any language |
| POST | `/api/v1/common-damages/from-report` | signed in | `{"text":"Bent corner","lang":"en"}` (`lang` may be left out: he, en, ru) → 201 with the remark; one known in any language is returned as it is, 409 `error.damage.inactive` when switched off, 422 when empty |
| DELETE | `/api/v1/common-damages/{id}` | ADMIN | 204 (reports keep the text) |

All `POST/PUT/DELETE` need the `X-XSRF-TOKEN` header.

Create request:

```json
{
  "direction": "IMPORT",
  "pageNumber": 1, "pageCount": 2,
  "vesselName": "MSC AURORA",
  "containerNumber": "MSKU1234567",
  "containerSize": "40'",
  "customer": "ACME",
  "seal1": "S-1",
  "unloadingDate": "2026-12-05",
  "startTime": "08:00",
  "lines": [
    { "lineNo": 1, "packageType": "CASE", "marks": "ACME/1-50", "counts": [15,15,15,12] }
  ],
  "remarks": [ { "lineNo": 1, "damageRemark": "2 קרטונים קרועים" } ]
}
```

Response (abridged):

```json
{
  "id": 1, "status": "DRAFT", "containerNumber": "MSKU1234567",
  "lines": [ { "lineNo": 1, "packageType": "CASE", "counts": [15,15,15,12], "total": 57, "loads": 4,
               "pallets": 4 } ],
  "totalPackages": 57, "totalPallets": 4, "createdBy": "moshe", "updatedBy": "moshe",
  "createdAt": "2026-12-06T12:40:00Z", "updatedAt": "2026-12-06T12:40:00Z"
}
```

Errors are RFC 7807 `ProblemDetail`, translated by `Accept-Language` (`he` default, `en`, `ru`):

```json
{ "status": 422, "code": "error.close.timesRequired",
  "detail": "Для закрытия отчёта укажите время начала и окончания" }
```


| Status | When |
|---|---|
| 400 | Bean validation — `errors` map by field |
| 404 | Unknown id or path (`error.notFound`) |
| 409 | Report closed, concurrent edit, duplicate employee / role / package code, package type in use |
| 413 | Photo over 8 MB |
| 422 | Business rule (end before start, duplicate line no., missing closing data) |

## Database schema

* `tally_report` — header + footer columns, `direction`, `status`, `version`, `created_at`, `updated_at`
* `tally_line` — `report_id` FK (cascade), `line_no` 1‑15 (unique per report), `package_type`, `marks`, `counts` (`"15,15,,12"`), `pallets`, `note`, `approved`, `approved_by`, `approved_at`, `issue`, `labels_printed`, `partial_done`
* `app_setting` — `name` PK, `setting_value`; `OFFICE_EMAIL` = where finished tallies are sent
* `app_user` — `username` (unique), `password_hash` (BCrypt), `full_name`, `role` (ADMIN/CLERK), `enabled`
* `tally_report.created_by` / `updated_by` — usernames
* Migrations: `V1` tables, `V2` users + audit, `V3` flexible counts (moves old `c1..c10` into `counts`)
* `tally_remark` — `report_id` FK (cascade), `line_no`, `damage_remark`, `quantity_remark`
* **V4:**
  * `job_role` — `name` (unique), `icon` (Material Symbol name), `report_field` (CHECK: WORK_MANAGER / STOREKEEPER / FORKLIFT_OPERATORS / WORKERS / null), `sort_order`, `active`
  * `employee` — `full_name`, `phone`, `active`, `created_at`; `employee_job_role` (many-to-many, cascade on both sides)
  * `package_type` — `code` (unique), `name`, `icon`, `sort_order`, `active`
  * `tally_photo` — `report_id` FK (cascade), `line_no`, `caption`, `content_type` (jpeg/png), `size_bytes`, `width`, `height`, `image_data` (BYTEA), `created_at`, `created_by`
  * people columns widened: `forklift_operators`, `workers` 500 chars; `work_manager`, `storekeeper_name` 200
* **V12:** `tally_line.note`, `approved`, `approved_by`, `approved_at`; lines that already had a count are set to approved
* **V13:** `tally_line.issue` — a problem was recorded for the item
* **V14:** `tally_line.labels_printed`, `partial_done`, `tally_report.closing_note`, table `app_setting`; items approved before stay approved
* **V11:** `sheet_document.content_type` 120 chars (Excel / Word type names are long)
* **V10:** `sheet_tally` (header of the sheet), `sheet_item` (`sheet_id` FK cascade, `line_no` unique per sheet, declared quantity, kg, m³, goods, consignee…), `sheet_document` (original papers, `file_data` BYTEA), `tally_report.sheet_id` (unique FK; deleting the report deletes the sheet and its papers)
* **V8:** `package_type.name_en`, `name_ru` (names on English / Russian screens; empty = Hebrew name), filled for CASE, CTN, PAL, CAGE, CRADLE, DRUM
* **V7:** adds package type `CRADLE` (עריסה) unless it already exists
* **V6:** adds package type `CTN` (קרטון) unless it already exists
* **V5:** `mail_contact` — `name`, `email` (unique), `note`, `default_selected`, `sort_order`, `active`
* **V16:** `common_damage` + `text_en`, `text_ru` (empty = `text`); the nine starting remarks are translated
* **V15:** `common_damage` — `text` (unique), `sort_order`, `active`; nine Hebrew remarks to start with. Reports keep plain text, not a link

## Environment variables

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/sclad` |
| `DB_USER` | `sclad` |
| `DB_PASSWORD` | `sclad` |
| `PORT` | `8080` |
| `ADMIN_USERNAME` | `admin` |
| `ADMIN_PASSWORD` | — (first admin is created only when set, min 8 chars; `local` profile: `admin1234`) |
| `COOKIE_SECURE` | `true` (set `false` for plain-http local runs) |
| `MAX_PHOTOS` | `30` (damage photos per report, 0‑200) |
| `COMPANY_NAME` | `Ashdod Bonded Cargo Terminals & Warehouses Ltd.` (company line of the printed form; an empty value hides it) |
| `TALLY_ZONE` | `Asia/Jerusalem` |
| `SHEET_READER` | `off` — or `api` (needs `ANTHROPIC_API_KEY`) or `bedrock` (AWS task role with permission to call the model) |
| `SHEET_READER_MODEL` | `claude-opus-5-5` |
| `ANTHROPIC_API_KEY` | — (a secret: keep it in AWS Secrets Manager, never in Git) |
| `MAIL_TRANSPORT` | `smtp` — or `ses` (Amazon SES API with the task role; used on AWS) |
| `MAIL_SES_REGION` | `us-east-1` |
| `MAIL_FROM_NAME` | `Tally Report` (AWS: `Tally Report \| דוח טאלי`) |
| `MAIL_REPLY_TO` | — (optional: where replies go; the sender address has no mailbox) |
| `SPRING_MAIL_HOST` | — (only for `MAIL_TRANSPORT=smtp`; e-mail is off without it) |
| `SPRING_MAIL_PORT` | `587` (STARTTLS) |
| `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | — (SMTP credentials, e.g. Amazon SES SMTP user) |
| `MAIL_FROM` | — (sender address; e-mail is off while empty. AWS: `tally@ashdodbonded.mnjlabs.com`) |

## Running locally

Without PostgreSQL (H2 file DB in `./data`):

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

With PostgreSQL:

```powershell
docker compose up -d postgres
mvn spring-boot:run
```

Open `http://localhost:8080` and sign in as `admin` / `admin1234` (local profile only). Tests: `mvn test` (service unit tests + full-stack API test on H2).

## Docker

```powershell
docker compose up --build
```

## Kubernetes

```powershell
docker build -t sclad:0.0.1 .
kubectl apply -f k8s/deployment.yaml
```

Change the password in the `sclad-db` Secret (or use your secret manager) before applying.

## AWS

Resources, DNS records, release and data-copy scripts: [`deploy/aws/README.md`](deploy/aws/README.md).
Release: `deploy/aws/deploy.sh`

## Troubleshooting

* **No "Try to recognize" button** — `SHEET_READER` is `off`. "The photo could not be compared": see the log line `Recognising an item of sheet … failed`.
* **"Automatic reading is off" for own papers** — set `SHEET_READER`. Bedrock answers `Operation not allowed` until Amazon enables the model for the account.

| Symptom | Fix |
|---|---|
| `Connection refused` on start | PostgreSQL isn't running — `docker compose up -d postgres`, or use the `local` profile |
| `Schema-validation: missing table` | Flyway didn't run — check `spring.flyway.enabled` and the DB user's rights |
| `error.sheet.documentType` (422) | The attached file is not really a JPEG, PNG or PDF (the content is checked, not the name) |
| 409 on save | Report is closed, or someone else saved it — reload |
| Hebrew shows as `???` | The client sent non‑UTF‑8 JSON (e.g. `curl` from Git Bash) — send UTF‑8 |
| `deploy.sh`: Jib `401 Unauthorized for registry-1.docker.io` | A stale Docker Hub login in Docker Desktop's credential store — the base image now comes from ECR Public (`pom.xml`), so no Docker Hub login is needed |
| `deploy.sh`: "text contents could not be decoded" | The AWS CLI on Windows reads `file://` JSON in the system code page — keep `task-definition.json` ASCII (Hebrew as `\u` escapes); `deploy.sh` writes it that way |
| E-mail still opens the mail app on AWS | `MAIL_FROM` is empty until the SES domain is verified (log line `E-mail: off (transport ses)`) |
| `E-mail failed` / 502 with SES | Domain not verified, or the From address is not `tally@ashdodbonded.mnjlabs.com` (the task-role policy allows only that address) |
| Phone shows the old layout / app broken after a release | Fixed in `v16` (see "Releases reaching installed phones"). Check: `curl -H "If-Modified-Since: Thu, 01 Jan 1970 00:00:01 GMT" -o /dev/null -w "%{http_code}" https://ashdodbonded.mnjlabs.com/` must print `200` |
| Package type still in Hebrew on an English / Russian screen | The type has no `name_en` / `name_ru` — fill them in ניהול → סוגי אריזה |
| Port 8080 busy | `$env:PORT=8081; mvn spring-boot:run` |
| Tablet still shows the list squeezed beside the form | Old cached page — the fix is in `sw.js` v8; reload once (or close and reopen the installed app) |
| App shows an old version | The service worker cached it — reload once more, or bump `VERSION` in `sw.js` |
| Downloaded file is named `=?UTF-8?Q?…?=` | Fixed in v7: the server sends a plain ASCII `filename`, and the page also reads `filename*`. Hard-refresh to get the new page |
| No "Install" button | Needs HTTPS (or localhost) and a supported browser; on iPhone use Share → Add to Home Screen |
| "Please sign in" on every call | Session expired (12 h) or cookies blocked — sign in again |
| 403 on save | Missing `X-XSRF-TOKEN` header (API clients) or a CLERK calling `/api/v1/users` |
| Nobody can sign in on a new database | `ADMIN_PASSWORD` was not set (min 8 chars) when the app first started — set it and restart |
| PDF/Word button does nothing | The report must have a container number (it is saved before export); check the snackbar message |
| E-mail opens the mail app instead of sending | Normal when the server has no SMTP (`mailEnabled:false`); set `SPRING_MAIL_HOST` + `MAIL_FROM` |
| `/api/...` returns `{"success":false,"message":"not found"}` via CloudFront | Another app's ALB rule matched first — the `X-Sclad-Origin` rule must have a lower priority number than `/api/*` (it is 2) |
| `Could not find or load main class ...plexus.classworlds...` | `MSYS_NO_PATHCONV=1` was exported in Git Bash — set it only for `aws` commands (as `deploy.sh` does) |
| Overview PDF shows mixed-up Hebrew/English words | Wrap Latin fragments in `<span dir="ltr">` in `content_he.py` and rebuild |
| `build.py` prints "No Chrome/Edge found" | Install Chrome or Edge, or open the generated `tally-report-system-*.html` and print to PDF |
| Forklift driver not in the מלגזן/ים suggestions | The employee needs the job role whose "report field" is מלגזן/ים (ניהול → עובדים → edit), or type the name in the report and choose "Add … to the employees" |
| "Package type X is used in N lines" on delete | Untick **active** instead — it disappears from the drop-down but old reports keep it |
| Photo upload says "only JPEG or PNG" | The phone sent HEIC that the browser could not read — in iPhone settings choose Camera → Formats → Most Compatible, or use "צילום" (the page converts to JPEG) |
| Photo upload 413 | File over 8 MB — the page shrinks photos first; this only happens through the API |
| "This is not a tally report file" on import | Only `.json` files made by **Export** (format `sclad-tally-report`, version 1) can be imported; PDF and Word files cannot |
| The printed form has more than one page | There are very many loads (more than about 25 rows of ten), there are photos, or long remarks need more height |
| Calculator "Insert" is greyed out | Tap a form field first (count cell, pallets…), then open the calculator; closed reports cannot be changed |
| New icons / admin menu missing after release | Old cached page — `sw.js` is now v10; reload once |
| Report stays under "שמורים במכשיר" with **שגיאה** | Hover / long-press the chip for the reason (e.g. the report was closed meanwhile). Open it, fix, and press **שמירה** — or delete the device copy |
| "Saved on device" reports of another user are not shown | They are kept per user; they appear (and are sent) when that user signs in on this device |
| E-mail button opens Gmail without the addresses | Server mail is not configured: the addresses are on the clipboard — paste them into "To". Setting `SPRING_MAIL_HOST` + `MAIL_FROM` makes the server send directly |
| Device copies disappeared | Clearing the browser / site data removes them — send them (☁) before clearing |
| Wrong language for server errors | The request must send `Accept-Language`; unknown languages fall back to Hebrew |

## Phone layout (≤ 640px)

* **Lines as cards** — the 900px tally table becomes one card per line: number + package type, marks + pallets,
  the count boxes (5 per row, 44px tall), then **Итого / סה"כ** with its formula
  (`4 × 15 + 12 = 72`) and the "+ load" button. Only the lines in use plus one empty line are shown. Remarks work the same way.
  The DOM is still the table, so counting, saving and exports are identical on every screen.
* **Live totals** — every tap, + or typed number recalculates the line total and the grand total; both flash on change,
  and the bottom bar shows the running total (all screens).
* **No iPhone zoom** — fields use 16px text on touch screens (Safari zooms into smaller fields and stays zoomed).
* **Bottom bar in one row** — total, PDF / Word / WhatsApp / e-mail, save on device, Save (icon only).

## Releases reaching installed phones

Three things keep the page and its scripts from the same release:

1. **Server — content ETags, no Last-Modified.** Jib dates every file in the image `1970-01-01`, so the browser's
   "modified since?" check always got **304** and phones kept an old `index.html` next to new scripts (the new
   script then failed on elements the old page lacks). `spring.web.resources.cache.use-last-modified=false` plus a
   `ShallowEtagHeaderFilter` on `/`, `/index.html`, `/sw.js`, `/manifest.webmanifest`, `/theme-init.js` (`PwaConfig`). `/assets/*` is cached for a year: a changed file gets a new name.
2. **Service worker** — installs with `cache: 'reload'` and serves the app files network first (4 s timeout, then the
   saved copy), so offline still works.
3. **Release check** — `BuildVersionTest` checks that page and service worker have the same release number, and that every
   script and style of the page exists and is kept for offline use.

**On every release** raise the main number in `ashdod-bonded-web/package.json` (`19.0.0` → `20.0.0`) and run `npm run build` there.
`deploy/aws/deploy.sh` runs the build by itself.

