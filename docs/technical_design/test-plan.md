# Test plan

**Status: Approved.** Approved by mjbvilhena on 2026-10-30. It does not approve a story, and it does not say any story is Done.

Template shape: `get_sdlc_template("test_plan")`, with the journey section in the shape of `get_sdlc_template("e2e_test_plan")`. Skill: `sdlc-test-planner`. Harness commit `398bbcb2eb81e687e7e8e72560c1b7e0de9e2604`.

This file plans tests. It does not add test code. `sdlc-test-writer` and `sdlc-e2e-scripter` execute it later, after implementation starts.

## Metadata

| Field | Value |
| --- | --- |
| Subject | v1 vault: E1–E9 and E11. E10 is out of scope. |
| Framework | A Gradle project is in the tree for the US-80 slice. `settings.gradle.kts` includes `:domain`, `:data`, `:ui`, and `:app`. Status-only update. mjbvilhena said on 2026-11-10 that this needs no approval. US-25 names local JVM tests plus Robolectric for the one Compose screen it requires. Domain tests are JVM tests with fake ports (`docs/layers/domain/LAYER.md`). Data tests cover search ranking and ciphertext packaging without a live Drive call (`docs/layers/data/LAYER.md`, US-25). CI is `.github/workflows/qa.yml`. Build and test runs the real Gradle tasks because `settings.gradle.kts` is in the tree. Build and test, Android lint, and Kotlin style still succeed when `settings.gradle` and `settings.gradle.kts` are absent. `CodeQL` fails on that path and produces no SARIF. |
| Related DoD | `feature`, `user story`, `ui change`, `security change`, `pr`. Those are implement and verify gates. This plan does not mark them Done. |

Definition of Done checks that were read, and what they still require after this plan:

| DoD | What this plan covers | What stays open until implementation |
| --- | --- | --- |
| `user story` | Each planned row names a Must scenario or says out of scope. | No story is Done. The US-80 release-manifest test is in the tree. That test does not mark a story Done. Status-only update. mjbvilhena said on 2026-11-10 that this needs no approval. |
| `feature` | Risk rows include a failure path where the story has one. | Must AC are not met in a build. The US-80 release-manifest allowlist is in the build and covered by unit tests. US-80 is not Done. Status-only update. mjbvilhena said on 2026-11-10 that this needs no approval. |
| `ui change` | Compose rows name accessible names, keyboard, reduced motion, and no color-only meaning. | The checklist runs on implemented screens. No conformance claim. |
| `security change` | Crypto, sync, and sensitive-item rows name the fail-closed result. | A security review of a diff is verify-time. |
| `pr` | The pull request that adds this file is docs. It does not claim the product is tested. | Review and green CI are the PR gate for that pull request. |

## Scope

- **In:** Unit and integration behavior for the domain, the data adapters, SQLCipher with FTS, Argon2id, the accepted ciphers, the Tink streaming containers in accepted ADR-0007, sync merge, tombstones, forgotten-installs, Compose checks named by US-25 and by the UX artefact, and the journeys in the end-to-end section.
- **Out:** A live Google Drive call (US-25). A production account. Load tests. A visual snapshot farm. E10. Choosing a cipher (already accepted in ADR-0006). Writing the US-57 spike result (that note is the spike's own deliverable, not this plan). Executable tests in this change.
- **Oracles:** A story Then, a MUST or NEVER in `docs/domain/vault/DOMAIN.md` or a `LAYER.md`, or a rule in an accepted ADR. A test that needs a behavior none of those state is not added.

### Runner

The US-80 unit test is `app/src/test/kotlin/com/mjbvilhena/lagoon/ReleaseManifestAllowlistTest.kt`. The app module test dependency is `junit:junit:4.13.2`. Status-only update. mjbvilhena said on 2026-11-10 that this needs no approval. This plan does not switch stacks and does not add Playwright, Cypress, or a browser runner. The app is Android.

| Level | Runner the stories already name | When |
| --- | --- | --- |
| Domain unit | JVM, fake ports | Use cases. No Android types. |
| Data integration | JVM, and an Android test only where Keystore, SQLCipher, or ML Kit cannot be faked | No live Drive. |
| SQLCipher and FTS | US-57: a small test app on an API 26 emulator and on an arm64 phone | Before search and encryption are built on that pair. |
| Compose | Robolectric, JVM (US-25) | At least one screen's main control. Further screens use the same runner. |
| Journey | JVM + Robolectric only, for J-1 through J-12 | No instrumented runner and no emulator runner for these journeys. Approved by mjbvilhena on 2026-10-30. |
| CI | `qa.yml`: Secret scan, Markdown lint, Workflow lint, Build and test, Android lint, Kotlin style, CodeQL | A failed assertion fails the job (US-25). |

### Tink

Streaming file, Drive, and zip containers use Tink `AES256_GCM_HKDF_1MB`. A full ciphertext segment is 1048576 bytes. Approved by mjbvilhena on 2026-10-30. The decision is accepted `docs/adr/ADR-0007-tink-streaming-aead.md`. Argon2id, the purpose HKDF, and SQLCipher 4 stay as accepted ADR-0001 and ADR-0006 state them. The Keystore wrap stays the ADR-0001 AES-256-GCM wrap and does not use this template.

### UX artefact

`docs/technical_design/ux-design.md` is approved. Approved by mjbvilhena on 2026-10-31. Rows that lock a sentence in that file fail if the string drifts from that file. A sentence in that file marked Proposed amendment is not approved. Those rows are re-pointed if mjbvilhena changes the sentence before he approves the amendment. They do not approve the sentence. Amendment approved by mjbvilhena on 2026-11-03.

## Risk-based coverage

Ordered by user and data risk. Status is planned. Nothing here is implemented.

A later status cell that says passing means a test in the tree passed that row. That word is a test result. It is not a new approval of this plan.

| ID | Behavior | Level | Risk if wrong | Status |
| --- | --- | --- | --- | --- |
| TP-01 | A new vault uses native Argon2id 0x13 inside the floor (memory 65536 KiB, iterations 3, parallelism 1, salt 16 bytes, output 32 bytes) and refuses a header outside the ceiling (memory 262144 KiB, iterations 10, parallelism 1, salt 16, output 32, version 0x13). The KDF does not run on a header outside the bounds. Parameters are not clamped. | unit | A second key, or a weaker vault | planned |
| TP-02 | A passphrase shorter than 12 or longer than 128 Unicode code points after NFC, or one on the bundled common-password list, is refused before the KDF. There is no strength meter. | unit | A known password reaches the KDF | passing |
| TP-03 | If the native allocator cannot obtain 65536 KiB, setup and re-create from Drive are refused. Memory, iterations, and parallelism are not lowered. `isLowRamDevice()` is not the oracle. The test injects the allocation failure. | unit | A weaker parameter set ships | planned |
| TP-04 | The derived key and the wrap blob stay off Drive and out of the zip. Drive file names and metadata have no title and no tag. A payload seeded with a sentinel does not contain `SQLite format 3`, and the zip sentinel is unreadable without the vault key. | integration | A copied Drive file or zip is plaintext | planned |
| TP-05 | Wrong passphrase changes nothing. The next attempt waits 2, then 4, 8, 16, then 32 seconds, including after process death. The KDF does not run during the wait. A correct passphrase resets the delay. There is no permanent lockout. The wait does not apply to an offline guess against a copied file. | unit | Online guessing is cheap, or a correct passphrase stays locked | passing |
| TP-06 | SQLCipher 4 receives the database subkey as `PRAGMA key = "x'<64 hex>'"`, not as a passphrase. HMAC stays on. `temp_store` is `MEMORY`. HKDF-SHA256 subkeys for database, files, records, and zip are distinct and are not stored. Magic is `LAGOON` plus NUL, version 1. The streaming body is TP-31, not a second app-built GCM nonce. | integration | Page encryption is a second passphrase, or a swapped header decrypts | passing |
| TP-07 | A tag failure on an in-bounds header is reported as a wrong passphrase and changes nothing. A header outside the Argon2 bounds does not run the KDF. A lower generation of the same install's records file does not replace the stored file. A zip import is not refused only because its counter is lower. | integration | Rollback or a tampered header opens the vault | planned |
| TP-08 | US-57: FTS5 with SQLCipher on a bundled SQLite, on an API 26 emulator and on an arm64 phone, writes pass or blocked, the error if blocked, and the APK size change. The note does not name a mode or a key size as the vault cipher. Search and encryption are not built on that pair until the note exists. If it is blocked, the spec's Room 2 FTS4 plus app-side ranking may be recorded and is not chosen by this plan. | integration | Search is built on an engine that cannot run | planned |
| TP-09 | Search covers title, body, extracted text, OCR text, tags, and the personal note. Weights are title 10, tags 5, personal note 3, body and extracted text 1, OCR text 1. A match, a miss, and that order are covered (US-25, US-50). Snapshot text is searchable and has no separate weight. | integration | The wrong item ranks first, or a field is invisible | passing |
| TP-10 | A locked sensitive item is absent from title, body, OCR, and note search, and from highlights. A tag word can return the neutral row. After one US-37 unlock in the session the title is shown. Backgrounding the app returns the neutral row. | unit | A locked title or snippet is on screen | planned |
| TP-11 | One-sided items are kept. Two edits of one id merge user fields by the later `userEditedAt`, tie-break the lower install id. Tags union unless a removal was recorded. Notes append. `updatedAt` does not decide trash. | integration | The other phone's item disappears | planned |
| TP-12 | In-trash state merges by the later `trashChangedAt`. An equal `trashChangedAt` uses the lower install id. On every phone the item is hidden from home, search, Upcoming, tag, inbox, and topic views, and its reminders are silenced. A user edit with `userEditedAt` later than `trashChangedAt` restores it. A system write does not. A tombstone is written only after 30 × 24 hours from `trashedAt`, not at the end of undo. | integration | A delete skips the 30-day window, or a restore is lost | planned |
| TP-13 | A late restore or a late user edit from the trash window, arriving after a tombstone, brings the item back when its timestamp is after that trash's `trashedAt` and before the earliest tombstone timestamp. Any other edit for a permanently deleted id is dropped. The phone that held that dropped user edit shows the in-app notice once. OCR, a preview, and other system writes do not show it. | integration | A finished delete comes back, or a real edit vanishes without the notice | planned |
| TP-14 | Forgotten-installs. This phone writes only its own file, reads it back, and only then deletes the other install's records file. A failed write or read-back deletes nothing. A failed listing or read keeps the local vault and does not upload. A successful read of every file with this id in none of them, or a listing with no such file, keeps the local vault and uploads. A missing records file alone does not wipe the local vault. A newer-key file is not a read failure. | integration | A lost listing wipes the phone, or a forgotten phone uploads the old vault | planned |
| TP-15 | The sync-paused notice. Three consecutive syncs that reach Drive and fail to read or list a forgotten-installs file show the sentence in `docs/technical_design/ux-design.md`. The first sync that reads every forgotten-installs file successfully clears it. An offline sync, when Drive is not reachable, does not increment the count and does not reset it. The notice is in-app, names no title, and is not a system notification. | integration | He is told sync is paused while offline, or he is not told after three real failures | planned |
| TP-16 | Forget this phone requires the US-37 unlock first. A cancelled unlock changes nothing. The list shows other installs only, with device name, model, and last check-in, and "will be forgotten at its next sync" while a delete is pending. This phone uploads its merged records file first. Offline, or a failed upload, writes nothing and deletes nothing. The passphrase does not change. The forgotten phone's own forgotten-installs file is not deleted. | integration | The phone he is holding is retired, or a silent phone is retired for him | planned |
| TP-17 | A returning forgotten phone asks for the passphrase before discarding local copies. Cancel or a wrong passphrase discards nothing and does not upload. On accept it rebuilds from Drive, drops unsynced local edits, rejoins with a new install id, and leaves the old id in the forgotten-installs file. The lost-edits notice and the orphan-file notice appear only when something was actually lost or deleted. Orphan cleanup deletes local files only. | integration | Local edits are destroyed without a prompt, or a forgotten phone keeps uploading the old id | planned |
| TP-18 | A normal passphrase change re-encrypts the phone and Drive without the 24-hour wait. A crash leaves each copy under exactly one passphrase. A forgotten-passphrase reset keeps Drive on the old passphrase for 24 hours after the marker is on Drive. The resetting phone does not upload during the wait. Another phone that holds the key can cancel. The notice has no passphrase and no item content. Items saved on the resetting phone during the wait are kept on cancel. | integration | Drive and the phone disagree about the passphrase, or a thief re-keys Drive immediately | planned |
| TP-19 | Preview and enrichment do not auto-fetch a token-looking URL or a skipped host. The fetch sends no cookies, no Referer, and no authorization. User-Agent is `LagoonPreview`. At most 5 redirects, 15 seconds, and 10 MiB decompressed. `http` is fetched as `https`. A sensitive item is not fetched. The home row does not draw the fog. "Fetch preview" attempts one fetch and still applies the host rules. | integration | A token or a private host is requested | planned |
| TP-20 | `MlKit.initialize` is not called before the US-07 acceptance. The manifest removes `MlKitInitProvider`. The dependency is `com.google.mlkit:text-recognition`. `com.google.android.gms:play-services-mlkit-text-recognition` is absent. Decline or an unanswered disclosure does not start ML Kit. Withdraw shows the disclosure again. There is no telemetry off switch. Firebase Analytics and Crashlytics are absent. | integration | Metrics start before he accepts, or the image is sent | planned |
| TP-21 | Topic calls use the xAI endpoint in ADR-0003, the default model grok-4.20-0309-non-reasoning, and the bearer token only in the header. A response whose `x-zero-data-retention` is not `true` is discarded and topics pause. A sensitive item, an image, and attachment bytes are not sent. The first-key prompt defaults to No. The monthly count is local and is not a cap. The key is not in the APK. | integration | Vault content or the key leaves in a way the ADR forbids | planned |
| TP-22 | Reminders use `setAndAllowWhileIdle` only. `SCHEDULE_EXACT_ALARM` and `USE_EXACT_ALARM` are not requested. A 09:00 reminder fires at 09:00 in the phone's current local zone. Only the install US-55 picks posts. A missed reminder fires once. A sensitive notification's public and private text are only "Lagoon reminder". An ordinary notification may show the title. | integration | A code or a sensitive title is on the lock screen, or two phones both notify | planned |
| TP-23 | The manifest allowlist is US-80. `CAMERA`, `WRITE_SETTINGS`, and exact-alarm permissions are absent. `allowBackup` is false and the vault is excluded from `dataExtractionRules`. A release build strips `Log`. Share intake rejects `file://` and Lagoon's own FileProvider URIs, and refuses one image over 20 MiB. | integration | A new permission or a plaintext backup ships | planned |
| TP-24 | US-81 sideload policy: the release signing story's published rule is the oracle. A test checks the policy file and the build type that policy names, once those files exist. This plan does not invent a second signing scheme. | integration | An unsigned or differently signed APK is treated as the release | planned |
| TP-25 | Repeat URL normalisation (scheme, `www`, trailing slash, fragment, `utm_*` and tracking parameters, host case) updates one item, unions tags, appends a dated note, and does not overwrite text. The snackbar is "Saved before, added to existing" with Undo and "Keep separate". Trashed matches are ignored when a live match exists. | integration | A second item, or a note he typed is overwritten | planned |
| TP-26 | Full-screen sets `screenBrightness` to `1.0f` on that window, does not request `WRITE_SETTINGS`, keeps the screen on until close, does not write a decoded image or a rendered page to disk, and does not open a PDF that needs a password. An owner-password-only PDF still opens. A sensitive item prompts before the view and uses `FLAG_SECURE`. | integration | Brightness is a system setting, or a password is stored | planned |
| TP-27 | Compose. The passphrase field is a password input with `IME_FLAG_NO_PERSONALIZED_LEARNING`, and that screen uses `FLAG_SECURE`. Settings is one screen and has no Back up now, no backup Restore, no last-backup time, and no "Check my passphrase". Theme defaults to System. Light accent `#0F766E`, dark accent `#2DD4BF`, on-accent text in dark mode black or `#003731`, and `#0F766E` is not a dark-surface color. Dynamic color is off until toggled, and the toggle is absent on API 30 and below. Animator scale 0 completes the action with no motion. US-25 finds Settings' main control by its accessible name. Approved by mjbvilhena on 2026-10-30. | Compose | A backup button appears, or the dark accent is unreadable | planned |
| TP-28 | Module graph, once Gradle exists: `:domain` has no Android dependency, `:ui` does not depend on `:data`, `:data` does not depend on `:ui`, `:app` is the only module that depends on both. The architecture test fails the build otherwise. | unit | A composable imports SQLCipher or Drive | planned |
| TP-29 | Zip reading rejects an absolute path, `..`, and a path that escapes the destination. It stops at 10000 entries, 2 GiB uncompressed in total, and a single entry whose uncompressed size is more than 100 times its compressed size. A stop leaves the vault unchanged. | integration | A zip replaces the vault or writes outside the destination | planned |
| TP-30 | A failed assertion fails CI (US-25). Kotlin style runs `ktlintCheck` or `detekt` once Gradle exists, as `qa.yml` already says. | CI | A red test is ignored | planned |
| TP-31 | File, attachment, derived-file, Drive records, and zip payloads use Tink `AES256_GCM_HKDF_1MB`. A full ciphertext segment is 1048576 bytes. The same associated data is required to decrypt. SQLCipher and the Keystore wrap do not use that template. Approved by mjbvilhena on 2026-10-30. Amendment approved by mjbvilhena on 2026-10-31. The Tink segment number stays strictly below 2^32 per stream, as ADR-0006's approved amendment states. Encrypting beyond that bound is refused. The check is cheap and needs no 4 PiB file, for example a unit test at the boundary on the segment counter or Tink's own guard. | integration | A platform GCM seal or a different segment size ships, or a segment number that is not strictly below 2^32 is written | passing |
| TP-32 | Clock warning. A sync that reads back a records file this phone uploaded on that sync compares this phone's clock with that file's Drive `modifiedTime`. The warning "This phone's clock does not match Drive." is shown when the absolute difference is 24 hours or more, and not when it is under 24 hours. A later comparison under 24 hours clears it. Another install's `modifiedTime` does not show it. No read-back on this sync leaves the warning as it was. Merge, `trashChangedAt`, and the tombstone do not change on either side of the threshold. The 24-hour figure is approved. Approved by mjbvilhena on 2026-11-03. | integration | A day of skew is silent, or the warning is treated as a merge guard | planned |

Amendment approved by mjbvilhena on 2026-11-03. TP-32 is added. The 24-hour threshold is approved. Approved by mjbvilhena on 2026-11-03. Citations for the existing rows, with no change to their behavior text:

- TP-01, TP-02, TP-03, and TP-05 cite ADR-0001, US-35, and specification Product rules (passphrase length, memory floor, no strength meter).
- TP-04 cites ADR-0001, ADR-0006, US-35, and US-36. US-36 stays Draft. It also cites T-24.
- TP-06 and TP-07 cite ADR-0001 and ADR-0006. TP-07 also cites T-20.
- TP-08 cites specification Product rules for the FTS5 spike. US-57 stays Draft.
- TP-09 cites US-15, US-50, and specification Product rules (the weights).
- TP-10 cites US-75. US-37 stays Draft.
- TP-11 cites ADR-0002 and specification Product rules (an item on only one side is kept). US-20 stays Draft.
- TP-12 and TP-13 cite ADR-0002 and US-66.
- TP-14, TP-15, TP-16, and TP-17 cite ADR-0002 and US-87. TP-15 also cites US-66.
- TP-18 cites ADR-0001 and US-86.
- TP-19 cites US-79 and specification Product rules (a token-looking URL is not auto-fetched).
- TP-20 cites US-31, ADR-0004, and specification Product rules (the disclosure). US-07 stays Draft.
- TP-21 cites ADR-0003, US-41, and US-75.
- TP-22 cites US-34, US-55, US-75, and specification Product rules (inexact alarms and "Lagoon reminder").
- TP-23 cites US-80 and US-35. The `file://` refusal is US-01, which stays Draft.
- TP-24 cites US-81.
- TP-25 cites US-49, ADR-0002, and specification Product rules (repeat URL).
- TP-26 cites US-85 and ADR-0005.
- TP-27 cites US-35, E5, and specification Product rules (accents and dynamic color). US-25, US-22, US-53, and US-30 stay Draft.
- TP-28 cites `docs/layers/domain/LAYER.md` and `docs/layers/data/LAYER.md` for the module graph.
- TP-29 cites ADR-0006 and T-21. US-21 and US-52 stay Draft.
- TP-30 cites `.github/workflows/qa.yml`. US-25 stays Draft.
- J-6 also cites specification Product rules and E5, the same sources as the Theme flow. US-22, US-53, US-30, and US-59 stay Draft.

Amendment approved by mjbvilhena on 2026-11-03. In TP-27 and in the Settings unhappy row, "no Restore" means no backup Restore. Trash, opened from Settings, still has Restore (US-66). There is no backup Restore in v1.

Happy paths are the success column of each row. Failure and empty paths are the risk column and the unhappy table. This change is not a bugfix, so there is no old-code regression row.

Draft stories are still the oracle for rows that cite them. A Draft story is not an approval. If mjbvilhena changes a Draft story, the row moves with it.

## Fixtures and doubles

- Items, tags, and installs are synthetic. No real personal data, no real OAuth token, no real topic API key, and no production Drive URL.
- Time comes from the domain `Clock` port. Tests set the instant and the zone. A 09:00 reminder is asserted in that zone, not on the runner's zone.
- Install ids and item ids are fixed in the fixture. The tie-break on a lower install id is asserted with two explicit ids.
- Argon2id tests may use the real native KDF for one known vector inside the floor. Delay tests do not wait wall-clock minutes. They inject the clock.
- The memory-floor test injects allocator failure. It does not depend on the CI machine being low-RAM.
- Drive is a fake `SyncPort`. It can fail a list, fail one forgotten-installs read, succeed every read, or report Drive unreachable. It must not be the live API.
- ML Kit is not initialized in the unit tests. The disclosure test asserts the initialize function was not called.
- SQLCipher tests use a temporary directory that is deleted at the end. `temp_store = MEMORY` is asserted from the connection, not from a file appearing.
- Compose tests use the strings in `docs/technical_design/ux-design.md`. They do not invent a second sentence.
- Amendment approved by mjbvilhena on 2026-11-03. The fake `SyncPort` can return `modifiedTime` on a file this phone just uploaded. Tests set that instant. They do not call live Drive. This is the clock for TP-32.
- Randomness: salt and nonce tests use a seeded `SecureRandom` stand-in where the test needs a known nonce, and a real `SecureRandom` only for the "two nonces differ" check.

## Unhappy paths

| Condition | Expected result | Row |
| --- | --- | --- |
| Passphrase of 11 code points, 129 code points, or a listed common password | Refused. KDF not run. | TP-02 |
| Header memory below 65536 KiB or above 262144 KiB | Refused. KDF not run. | TP-01 |
| Allocator cannot obtain 65536 KiB | No vault. Parameters unchanged. | TP-03 |
| Wrong passphrase | Nothing changes. Delay applies. | TP-05 |
| Tampered header inside the bounds | Reported as a wrong passphrase. | TP-07 |
| Forgotten-installs listing fails | Local vault kept. No upload. Count increases only if Drive was reached. | TP-14, TP-15 |
| Drive unreachable | Count unchanged. Banner unchanged. | TP-15 |
| Forget unlock cancelled | No write and no delete. | TP-16 |
| Returning phone, passphrase cancelled | Nothing discarded. No upload. | TP-17 |
| Token-looking URL | No fetch. Fog stays until he enables it. | TP-19 |
| OCR before acceptance | `MlKit.initialize` not called. | TP-20 |
| Topic response without `x-zero-data-retention: true` | Discarded. Topics paused. | TP-21 |
| Sensitive notification | Public and private text are "Lagoon reminder" only. | TP-22 |
| Image share over 20 MiB | Refused at intake. | TP-23 |
| Zip with `..` | Vault unchanged. | TP-29 |
| Empty vault on the home screen | "Nothing is saved yet." | TP-27 |
| Empty search | No rows. Not an error dialog. | TP-09 |
| Settings | No Back up now, no backup Restore, no last-backup time, and no "Check my passphrase". | TP-27 |
| Clock skew of 24 hours against this phone's read-back `modifiedTime` | "This phone's clock does not match Drive." Merge and trash rules unchanged. | TP-32 |
| Clock skew under 24 hours | The warning is absent, or it clears if it was showing. | TP-32 |

Amendment approved by mjbvilhena on 2026-11-03. The two clock rows above are part of TP-32. The 24-hour threshold is approved. Approved by mjbvilhena on 2026-11-03.

## Definition of ready for this plan

- [x] Framework and paths match the repo: JVM, Robolectric, `qa.yml`, and no runner the repo does not have.
- [x] No secrets or production URLs in this plan.
- [x] Not a bugfix, so there is no test-that-failed-on-old-code requirement.
- [x] Domain and layer constraints that affect setup are noted: fake ports, no live Drive, SQLCipher raw key, architecture test, and accepted ADR-0007 for the streaming containers.

## End-to-end test plan

Journeys below are the user-visible outcomes the stories require. `sdlc-e2e-scripter` executes them at verify time. This section does not contain a script.

### End-to-end metadata

| Field | Value |
| --- | --- |
| Journeys in scope | J-1 through J-12 |
| Runner | JVM + Robolectric only for J-1 through J-12. No instrumented runner and no emulator runner for these journeys. Approved by mjbvilhena on 2026-10-30. US-25 names that runner for its Compose screen and excludes an emulator from that story. US-27 screenshots and the US-57 spike are not these journeys. |
| Base URL source | None. There is no web app. The subject is the installed app on a local or CI device. |
| Layer constraints | UI consultant: Compose talks to domain use cases, not to Drive or SQLCipher. |

### J-1: Save a link and find it

- **Actor:** Miguel. Precondition: a vault exists, sync is not required, the item is ordinary.
- **Steps:** Share an `https` link that is not token-looking. See "Saved to Lagoon". Dismiss the quick-add row. Open the home list. Search a word from the title.
- **Assertions:** The row is newest. Search highlights the match. No network is required for the open.
- **Unhappy sibling:** Share the same URL again. The snackbar is "Saved before, added to existing". Undo restores the previous item.
- **Maps to:** US-01 (Draft), US-10 (Draft), US-15 Approved, US-28 (Draft), US-49 Approved.

### J-2: Skip a token-looking preview

- **Actor:** Miguel. Precondition: a saved link the US-79 rule classifies as token-looking.
- **Steps:** Open the item. Leave the prompt. Later choose "Fetch preview" only in the unhappy sibling.
- **Assertions:** No request was made. A foggy image is on the detail, not on the home row. The accessible name of the prompt is the sentence in the UX artefact.
- **Unhappy sibling:** Choose No. The fog stays. Then choose "Fetch preview" on a public `https` URL that is not token-looking and not a skipped host. One fetch runs.
- **Maps to:** US-79 Approved, US-11 (Draft).

### J-3: Open an image full screen

- **Actor:** Miguel. Precondition: an ordinary item with an image, airplane mode on.
- **Steps:** Tap the image once. Pinch. Close.
- **Assertions:** The view is full screen. The window brightness override is `1.0f`. The screen stays on while the view is open and that flag ends on close. It opens with no network.
- **Unhappy sibling:** The same tap on a sensitive item before unlock shows the US-37 prompt and, on cancel, no image.
- **Maps to:** US-85 Approved, US-75 Approved.

### J-4: Delete, undo, and restore from trash

- **Actor:** Miguel. Precondition: one ordinary item.
- **Steps:** Delete. Choose Undo. Delete again. Leave the snackbar. Open Settings, then Trash. Choose Restore.
- **Assertions:** Undo puts the item back on the home list. After the snackbar ends, the home list does not show it and Trash shows type, title, days left, and Restore. There is no Delete forever, Delete now, or Empty trash. Restore returns it to the home list.
- **Unhappy sibling:** A sensitive item in Trash shows "Sensitive" and no title until unlock.
- **Maps to:** US-13 (Approved), US-66 Approved, US-59 (Draft).

### J-5: Sensitive reminder

- **Actor:** Miguel. Precondition: a sensitive item with a reminder, notification permission granted.
- **Steps:** Let the inexact alarm fire with the phone locked, and again with notifications set to show all content. Tap the notification.
- **Assertions:** Public and private text are "Lagoon reminder". The title is absent. Lagoon opens. The item body appears only after a successful US-37 prompt.
- **Unhappy sibling:** Cancel the prompt. The body stays hidden.
- **Maps to:** US-34 Approved, US-75 Approved, US-37 (Draft), US-55 Approved.

### J-6: Theme, contrast, and reduced motion

- **Actor:** Miguel. Precondition: a fresh install.
- **Steps:** Open Settings. Read the theme. Choose Light. Choose Dark. Choose System. Set the animator duration scale to 0 and move from the home list to an item and back.
- **Assertions:** System is the default. Light uses `#0F766E`. Dark uses `#2DD4BF` with black or `#003731` on the accent. Dynamic color is off. The dynamic-color toggle is absent when the test device is API 30 or below. With the animator scale at 0 he reaches the item and returns without motion. Settings has one screen and none of the forbidden controls in TP-27.
- **Unhappy sibling:** None in the stories beyond the API 30 toggle absence.
- **Maps to:** US-22 (Draft), US-53 (Draft), US-30 (Draft), US-59 (Draft), E5.

### J-7: Sync paused, then cleared

- **Actor:** Miguel. Precondition: a fake Drive that this phone can reach, and a forgotten-installs read that fails.
- **Steps:** Run a sync that reaches Drive and fails the read, three times. Run a sync that does not reach Drive between them. Then run a sync that reads every forgotten-installs file.
- **Assertions:** The banner is absent after one and two reaching failures. It is present after the third, with the sentence in the UX artefact, on the home list and in Settings. The offline sync does not change the count. The successful read removes the banner. The local vault is still there.
- **Unhappy sibling:** A newer-key file is offered instead of a failed read. It does not increase the count. The phone asks for the new passphrase.
- **Maps to:** US-66 Approved, US-87 Approved, ADR-0002.

### J-8: Forget another phone

- **Actor:** Miguel, on a phone that holds the vault. Precondition: the fake Drive has one other install's records file.
- **Steps:** Open Settings. Choose "Forget this phone". Cancel the unlock. Start again, complete the unlock, and cancel the confirm. Start again, confirm that install.
- **Assertions:** A cancelled unlock and a cancelled confirm leave the other file in place. Confirm shows that install's device name, model, and last check-in. This install is not in the list. After success the other records file is gone and the passphrase is unchanged. If the delete fails after a successful read-back, the row says "will be forgotten at its next sync".
- **Unhappy sibling:** No other records file. After unlock, the sentence is "There is no other phone to forget."
- **Maps to:** US-87 Approved, US-59 (Draft).

### J-9: Set a passphrase and reject a weak one

- **Actor:** Miguel. Precondition: no vault yet. A share is waiting in memory.
- **Steps:** Enter an 11-character passphrase. Enter a passphrase on the bundled common list. Enter a 12-character passphrase that is not on the list and accept the warning.
- **Assertions:** The short passphrase and the listed passphrase show an error and do not create a vault. The share is still unstored. The accepted passphrase creates the vault and then stores the share. The field is a password field. There is no strength meter and no "Check my passphrase" on Settings.
- **Unhappy sibling:** Decline the warning. He is told nothing was saved. Nothing is on disk in plaintext.
- **Maps to:** US-35 Approved, ADR-0001.

The Robolectric test `j9SetsAPassphraseAndRejectsAWeakOne` passed. The deriver in that test is the port. Native Argon2id stays TP-01, and that row stays planned. This sentence is a test result. It is not a new approval of the journey.

### J-10: Text recognition waits for the disclosure

- **Actor:** Miguel. Precondition: an image item, acceptance not stored.
- **Steps:** Open the path that would run OCR. Decline. Open it again. Accept. Open Settings and withdraw. Open the OCR path again.
- **Assertions:** The disclosure contains the facts in the UX artefact. Decline does not call `MlKit.initialize`. Accept allows OCR and does not ask on the next image. Withdraw makes the next attempt show the disclosure again. Settings has no control that turns the metrics off inside the SDK.
- **Unhappy sibling:** Leave the dialog with neither button. OCR does not run.
- **Maps to:** US-07 (Draft), US-31 Approved, US-59 (Draft).

### J-11: Sign out keeps the phone

- **Actor:** Miguel. Precondition: signed in, one local item.
- **Steps:** Choose Sign out. Open the item.
- **Assertions:** The item is still on the phone. The Drive copy is still present in the fake. There is no third control named "disconnect but keep the Drive copy". The delete action is a different control.
- **Unhappy sibling:** Choose "Disconnect and delete Lagoon data from Drive" and cancel the US-37 prompt. The fake Drive copy remains.
- **Maps to:** US-78 Approved.

### J-12: Topics stay off a sensitive item

- **Actor:** Miguel. Precondition: topic switch on, an ordinary item and a sensitive item.
- **Steps:** Save both. Mark the ordinary item sensitive after it was sent. Choose "Get topics" on the sensitive item.
- **Assertions:** The sensitive item is not in the outgoing payload. After the later mark, the queued job is cancelled. The app says content already sent cannot be recalled. "Get topics" on a sensitive item does not send it.
- **Unhappy sibling:** Turn the Settings switch off and save an ordinary item. It is not sent until he chooses "Get topics" on that item.
- **Maps to:** US-41 Approved, US-75 Approved.

### J-13: Search the encrypted vault after an edit

Approved by mjbvilhena on 2026-11-28. He typed "Approved 1, 2, 3 and 6" at 09:54 GMT. Decision 6 includes this journey. It is passing. `EncryptedSearchDeviceTest` and `SearchScreenTest` covered these steps on 2026-12-05. The encrypted steps ran on an API 30 x86_64 AOSP ATD emulator with TCG. That emulator is not the API 26 google_apis image and not the samsung SM-S911B. The journeys-in-scope cell above still names J-1 through J-12. J-13 is an additional journey. It touches search on ciphertext.

- **Actor:** Miguel. Precondition: the vault key exists and the item is ordinary. The database is the encrypted vault.
- **Steps:** Open Search. Enter a word from the title. Edit the item so that word is removed, another word is added, and a third word stays. Search each of those words.
- **Assertions:** The first search highlights the title word. After the edit, the removed word does not find the item, the added word does, and the kept word still does. An empty query shows the home list and no error. A query that matches nothing says nothing matched.
- **Unhappy sibling:** A query that contains `"`, `-`, `*`, `AND`, or `NEAR` does not crash, and those tokens are plain words.
- **Maps to:** US-15 Approved, US-50 Approved, US-92 Approved. The sensitive search after the US-37 unlock stays US-75. US-37 stays Draft. `docs/technical_design/us-35-vault-key-plan.md`.

### Stability

- [x] Assertions use the accessible name or the visible string from the UX artefact, not a position in a list.
- [x] Waits follow the fake Drive and the `Clock` port. A journey does not sleep for the Argon2 delay or for 30 days. The clock moves.
- [x] Each journey gets its own vault directory. Journeys do not share a mutable vault.
- [x] Seeds are synthetic and named by the journey id.

### Data and secrets

- Fixtures carry no real token, no real passphrase of a person, and no real Drive file id.
- Screenshots of a journey are not committed with item bodies. US-27 screenshots are a different story and are not produced here.
- The topic client and Drive client in a journey are fakes. A third-party sandbox is not required.

### Environments

| Env | When to run | Forbidden |
| --- | --- | --- |
| Local JVM and Robolectric | J-1 through J-12. No instrumented or emulator journey runner in this plan. | Production data |
| API 26 emulator and an arm64 phone | US-57 only. Not a journey runner. | Using that run to pick a cipher |

### Out of scope

Visual snapshot farms, load tests, a live Drive tenant, Play Store review, and E10. US-81's human signing ceremony is not automated beyond the policy check in TP-24.

Amendment approved by mjbvilhena on 2026-11-06. TP-33 through TP-36 are approved additions. They do not change TP-23, TP-24, TP-28, or TP-30. US-25 stays Draft. The checks are not implemented.

Amendment approved by mjbvilhena on 2026-11-10. TP-33 fails a finding that has neither a CVSS v3 score nor a database severity. The named exception in that row stays one OSV id and that resolved version, with `Exception approved by mjbvilhena on` and a date. TP-34 does not name a CodeQL exception and its row is unchanged. These checks are not implemented. Status-only update. mjbvilhena said on 2026-11-10 that this needs no approval. US-88, US-89, US-90, and US-91 are approved. Approved on 2026-11-10 by Mikey's Dev Bot, Scout, Mikey's Household Assistant, Mikey's Leisure Assistant and Mikey's Assistant under Miguel's delegation of 2026-11-06. This is an artefact approval. Implementation is not Done. It covers no ruleset change and no vulnerability exception.

TP-33 through TP-36 are covered by `.github/workflows/qa.yml` and `ReleaseManifestAllowlistTest`. That is not a new test-plan approval. US-25 stays Draft. On 2026-11-10 at 18:02 GMT ruleset 25303010 requires nine checks: Secret scan, Markdown lint, Workflow lint, Build and test, Android lint, CodeQL, Kotlin style, Dependency scan, and Workflow security. This is a status reading. It is not an approval marker. No vulnerability exception line was added.

| ID | Behavior | Level | Risk if wrong | Status |
| --- | --- | --- | --- | --- |
| TP-33 | US-88. The scanner reads the resolved Gradle graph for `:app`, `:ui`, and `:data` `releaseRuntimeClasspath`, the `:domain` runtime classpath, and the buildscript classpath, including transitives. A CVSS v3 score of 7.0 or higher, or HIGH or CRITICAL when CVSS v3 is absent, fails the job. A finding with neither a CVSS v3 score nor a database severity fails the job. A named exception applies only to that OSV id and that resolved version when the line contains `Exception approved by mjbvilhena on` and a date. A resolver or service error fails the job. | CI | A transitive vulnerability is invisible, or an error is treated as clean | covered |
| TP-34 | US-89. The existing CodeQL job fails when SARIF has a `security`-tagged result at `security-severity` 7.0 or higher. A lower score, or a query that is not tagged `security`, does not fail it. A missing SARIF file, a failed assemble, or a failed upload fails the job. No baseline file hides current results. | CI | A high finding is reported and the check stays green | covered |
| TP-35 | US-90. Effective permissions are the job block, or the workflow block when the job does not replace it. Neither level set fails. `qa.yml` inheriting jobs are only `contents: read`. Its CodeQL job is `actions: read`, `contents: read`, `packages: read`, and `security-events: write`. `pages.yml` workflow permissions are `contents: read`, and Deploy mockups is `contents: read`, `pages: write`, and `id-token: write`, only when that file does not trigger on `pull_request` or `pull_request_target`. `gh-pages` `.github/workflows/dispatch-pages.yml`, when that file is checked, is `actions: write` and `contents: read` on push to `gh-pages` only. Any other permission fails. `pull_request_target` fails. A `run` step fails if its text contains a pull request title, body, or head ref, or `${{ github.event.inputs.wip_sha }}`. `wip_sha` may arrive through an environment variable and must be 40 hexadecimal characters before it is a ref. A remote `uses` tag or branch fails. A SHA passes only as the commit of a published release. The four SHAs in `pages.yml` match `checkout` `v6.1.0`, `configure-pages` `v6.0.0`, `upload-pages-artifact` `v5.0.0`, and `deploy-pages` `v5.0.1`. `qa.yml` tags do not. A file with no `uses` does not fail for that. The checker does not run the pull request. | CI | Pages deploy is rejected, or a tag or a wide token merges | covered |
| TP-36 | US-91. The release manifest read by the US-80 test also asserts `android:debuggable` is absent or false. It does not repeat the allowlist or the exported-component assertions. It does not call `apksigner`. | unit | A debuggable release APK is treated as the release file | covered |
| TP-37 | US-92. With the US-15 search index in the build, saving an edit re-indexes any indexed field, including the title, the body, a personal note, or a tag, and including a sensitive item. For an ordinary item, or for a sensitive item after the US-37 unlock, a word added by the edit finds the item. For an ordinary item, or for a sensitive item after the US-37 unlock, a word removed by the edit no longer finds it. For an ordinary item, or for a sensitive item after the US-37 unlock, a word kept by the edit still finds it. What a locked search shows stays US-75. The row says re-indexed. | integration | An edit is missing from search, or a removed word still matches | planned |
| TP-38 | US-93. Given the vault key exists, a kill after the confirmation ends finishes the delete on the next launch, and `trashedAt` and `trashChangedAt` are the instant the confirmation ended. A kill while the undo snackbar is still showing also finishes the delete on the next launch, and `trashedAt` and `trashChangedAt` are the instant the delete completes on that launch (ADR-0002, US-66). `inTrash` is set. `updatedAt` is set as for any trash write. `userEditedAt` is unchanged. The stored pending delete and the trash write are held only in storage US-35 already encrypts, with no plaintext copy and no new key purpose. The pending delete does not sync. | integration | A restart brings the item back, or the pending delete is plaintext or synced | passing |
| TP-39 | US-94. Undo before the confirmation ends puts each related record back on its own: search finds the item again, attachments are back, the reminder is rescheduled and fires once if it fell due in the window, topic links show again, the queued topic job returns exactly as it was and is not sent straight away, and pending suggestions are listed. | integration | Undo drops a search row, a reminder, a topic record, or an attachment | planned |

TP-37, TP-38, and TP-39 cover US-92, US-93, and US-94. They are not an amendment approval of this plan. US-92, US-93, and US-94 are approved. Approved on 2026-11-28 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant under Miguel's delegation of 2026-10-17. This is an artefact approval. Implementation is not Done. US-93's approval covers its non-security scope. Security criteria approved by mjbvilhena on 2026-11-28. That marker covers only the storage criterion.

TP-38 says passing. That status is not an amendment approval of this plan. A kill while the snackbar is still showing, and a kill after the confirmation instant is stored and before the trash write, both finish on the next open. `userEditedAt` stays. The pending row is the item id and that optional instant, inside the vault database. The HKDF purposes stay `database`, `files`, `records`, and `zip`. The pending row is not an item field and not a tombstone, so it is not handed to a sync writer. Draft US-18 is that writer and is not built. The search index row and the attachment row stay. No tombstone is written.

TP-39 stays planned. That status is not an amendment approval of this plan. The search-row part is covered: a pending delete stays out of search, Undo finds the item again by title and body, and a finished delete, including after process death, leaves search empty. The FTS5 row stays until the tombstone. Attachments, the reminder, topic links, the queued topic job, and pending suggestions are not in this increment.

Journeys stay JVM plus Robolectric. These rows are CI and one unit assertion. They do not add an emulator.

TP-40 through TP-47 are the US-35 vault key plan rows. Approved by mjbvilhena on 2026-11-28. He typed "Approved 1, 2, 3 and 6" at 09:54 GMT. Decision 6 is these rows and journey J-13. A status cell says passing only where a test really passed. TP-38, TP-41, TP-42, TP-43, TP-44, TP-45, TP-46, and TP-47 say passing. TP-40 stays planned. TP-37 stays planned because the search after the US-37 unlock did not run. TP-39 stays planned. TP-06 and TP-31 say passing. That status is not an amendment approval of the other rows. This block is not an amendment approval of TP-01 through TP-39. The plan is `docs/technical_design/us-35-vault-key-plan.md`.

| ID | Behavior | Level | Risk if wrong | Status |
| --- | --- | --- | --- | --- |
| TP-40 | US-35 key storage. The wrapping key is AES-256-GCM. The nonce comes from the Keystore. `isUserAuthenticationRequired` is false. On API 28+ the key is created with `setUnlockedDeviceRequired(false)`. `setInvalidatedByBiometricEnrollment` is not set. On API 31+ `KeyInfo.getSecurityLevel()` is StrongBox or TEE, and on API 26–30 `KeyInfo.isInsideSecureHardware()` is true, read on that wrapping key. A phone without that hardware level shows the ADR-0001 warning before any vault bytes are written. Decline deletes the software entry and writes no vault. Accept keeps a software-backed key. A hardware-backed key does not show the warning. A new biometric does not drop the key. The wrap blob stays on the phone. | integration | A user-auth key blocks sync, or a software key is created with no warning | planned |
| TP-41 | US-35 before the key exists. A waiting share stays in memory. Decline says nothing was saved. No plaintext vault file is written. The passphrase is not logged and is not written to disk. | integration | The first share is stored in the clear | passing |
| TP-42 | US-35 when the Keystore entry is missing. The same key is derived from the passphrase and the clear header. No key is read from off the phone. A header outside the Argon2 floor or ceiling does not run the KDF. A wrong passphrase changes nothing. | unit | A second key is minted, or a missing wrap deletes the vault | passing |
| TP-43 | US-35 and ADR-0008. Once the key exists, Room opens `net.zetetic:sqlcipher-android:4.6.1`. The database subkey is the ADR-0006 hex pragma. HMAC stays on. `temp_store` is `MEMORY`. A wrong key does not open the file. The file does not start with `SQLite format 3`. Room's bundled SQLite is not that file. In-memory rows are not copied. Key create encrypts an empty vault at generation 1. Room stays 2.7.2. | integration | The vault file is plaintext, or debug rows are treated as the vault | passing |
| TP-44 | US-35 derived files. A file this slice writes uses Tink `AES256_GCM_HKDF_1MB`. Logs and WorkManager input contain no passphrase and no vault key. Thumbnail, preview, snapshot, OCR, and WebView producers are not built by this row. | integration | A derived file sits on disk in the clear | passing |
| TP-45 | US-15 on the encrypted database. An ordinary item matches from title, body, personal note, tags, extracted text, the OCR column, or snapshot text. The matched word is highlighted in the snippet, and the snippet text is available to a screen reader. A query containing `"`, `-`, `*`, `AND`, or `NEAR` treats those tokens as plain words and does not crash. No match says nothing matched. An empty query follows the home-list rules and shows no error. Sensitive results stay US-75. | integration | A field is invisible, or a query operator crashes search | passing |
| TP-46 | US-50 on that database. At the same term frequency and the same field length, a title match ranks above a tag match, and a tag match ranks above a body match. An OCR-only match and a body-only match do not outrank each other on weight. A phrase ranks above the same words scattered. Recency orders a tie and does not beat a higher score. "cafe" and the prefix "caf" match "café" under `unicode61 remove_diacritics 2`. The same query twice returns the same order. | integration | The closer match is buried, or accent folding is dropped | passing |
| TP-47 | US-92. Saving an edit re-indexes the edited field from the new text inside the encrypted FTS5 table. There is no second plaintext index. For an ordinary item, an added word finds the item, a removed word no longer finds it because of that word, and a kept word still finds it. The sensitive search after the US-37 unlock stays unmet while US-37 is Draft. | integration | An edit is missing from search, or a plaintext index is written beside the vault | passing |

TP-48 is the US-95 hardware record. It is planned. It is not passing. It is not part of decision 6. This row is not an amendment approval of the test plan. US-95 is Approved. Approved on 2026-12-05 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant under Miguel's delegation of 2026-10-17. This is an artefact approval. Implementation is not Done. The median is NOT YET MEASURED.

| ID | Behavior | Level | Risk if wrong | Status |
| --- | --- | --- | --- | --- |
| TP-48 | US-95. `docs/technical_design/benchmarks/galaxy-s23-argon2id.md` records each native Argon2id hash time and the median from Miguel's Samsung Galaxy S23, with that phone's Android build fingerprint. The S23 is a high-end phone, so the measurement shows unlock time on real hardware and is not a low-end bound. The times come from that phone, not an emulator. Library load is excluded (the Test method section of the vault key plan). The library is `com.lambdapioneer.argon2kt:argon2kt:1.6.0` with the ADR-0001 parameters passed explicitly. The note ties the times to the build by both the commit SHA and the APK hash. It states `passed` when the median is strictly under 1000 ms and `not passed` otherwise. A median of 1000 ms or more is still recorded. The floor is not lowered. Recording the median is enough for US-35 Done, whatever the result, even if it is 1 second or more. Approved by mjbvilhena on 2026-12-05. Until a run exists the note says the median is NOT YET MEASURED and states no time. | hardware | An emulator time is treated as the Galaxy S23 record, the measurement is treated as a low-end bound, a time is invented, or the floor is lowered | planned |

## Anti-patterns

- A test that only asserts a mock was called, with no oracle from a story or an ADR.
- A coverage percentage as the goal.
- Playwright or a web URL for an Android app.
- A live Drive call inside US-25.
- Treating this plan, or a green docs pull request, as implementation Done.
- A streaming container that is not Tink `AES256_GCM_HKDF_1MB`, or a full ciphertext segment that is not 1048576 bytes.
- An instrumented or emulator runner for J-1 through J-12.

## Closed in this plan

Items 1 to 4 are no longer open questions. Approved by mjbvilhena on 2026-10-30.

1. **Journey runner.** J-1 through J-12 run on JVM + Robolectric only. No instrumented or emulator runner is planned for them.
2. **Tink.** Streaming AES-256-GCM uses Tink `AES256_GCM_HKDF_1MB`, as accepted ADR-0007. SQLCipher 4, Argon2id, the purpose HKDF, and the Keystore wrap stay as the accepted ADRs state them.
3. **GCM segment length.** 1 MB. A full ciphertext segment is 1048576 bytes.
4. **US-25 screen.** The named screen in this plan is Settings. Amendment approved by mjbvilhena on 2026-10-30. US-25 stays Draft.
5. **UX strings.** Journey assertions follow `docs/technical_design/ux-design.md`. That file is approved. Approved by mjbvilhena on 2026-10-31. An assertion that locks a Proposed amendment in that file changes if he changes the amendment before he approves it. The assertion does not approve the amendment. Amendment approved by mjbvilhena on 2026-11-03.
