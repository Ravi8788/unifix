# UniFix Development Progress

## Phase status

| Phase | Scope | Status |
| --- | --- | --- |
| Phase 1 | Environment, monorepo, launchable client shells, documentation, baseline builds | Completed |
| Phase 2 | Android and web design foundations and responsive previews | Completed |
| Phase 3 | Firebase Auth/RTDB configuration, models/rules, emulator tests, and docs | Completed |
| Phase 4 | Android authentication/profile flows and web active-admin access | Implemented; live role-account verification pending |
| Phase 5 | Student dashboard, complaint reporting, tracking, and profile | Implemented; UI smoke test pending |
| Phase 6 | Android admin dashboard, complaint operations, catalogs, and staff management | Implemented; UI smoke test pending |
| Phase 7 | Maintenance staff assigned-work dashboard, work flow, and history | Implemented; automated gates pass, interactive UI smoke pending |
| Phase 8 | Web admin dashboard, complaint table/details/workflow, management, and profile | Implemented; responsive build gates pass, live UI smoke pending |
| Phase 9 | Lost & Found reporting, browse, matches, claims, and requests | Post-match claim workflow implemented across Android, Admin Web, and local RTDB rules; static/build gates pass; emulator and interactive workflow tests remain blocked |
| Phase 10 | Notifications, closure, feedback, and reports | Implemented; automated notification/feedback tests pending final gate |
| Phase 11 | Integration and final verification | In progress; automated Android, Web, and Firebase gates pass; final phone confirmation remains blocked |
| Phase 12 | Deployment | Not started; no production deployment or rules publication performed |

## Phase 3 decisions

- Android package `com.unifix` matches the existing Firebase Android registration. Android and web target project `unifix-da87c`.
- The existing Groovy Gradle configuration is retained, with Google Services plugin `4.6.0`, Firebase BoM `35.3.0`, and Auth/Realtime Database dependencies.
- Email/Password Authentication is enabled per user confirmation. No credentials were provided for a real sign-in test.
- Android and web target the existing project `unifix-da87c`; the downloaded `google-services.json` is preserved.
- Firebase Storage remains excluded. Approved report photos are compressed Base64 values in dedicated RTDB image paths; no paid services or alternate storage are introduced.
- The complaint schema uses the approved fields, priorities `low|medium|high`, existing status lifecycle, and text-only history.
- Lost & Found reports may include photos (required for Found, optional for Lost); ownership evidence remains private text in its own RTDB path.
- Firebase rules and emulator tests are local preparations only; no production rules or Hosting deployment was performed.

## Completed Phase 3 foundation

- [x] Kept Firebase Storage/Firestore/Analytics dependencies and services excluded; report photos use local camera/gallery pickers and protected RTDB image paths.
- [x] Confirmed `com.unifix` matches the existing Android Firebase registration.
- [x] Added matching exact-field Android and TypeScript complaint/history models and aligned the RTDB rules.
- [x] Added private, text-only Lost & Found ownership evidence and active-account/role/ownership checks.
- [x] Added Auth + RTDB emulator integration/security tests; all 8 passed.
- [x] Ran Firebase static validation (13 checks), Android build/lint/unit-test tasks with JDK 17, and web typecheck/lint/build.
- [x] Updated requirements, architecture, schema, design, progress, test, environment, and README documentation.

## Catalog and photo update

- [x] Added admin management of complaint categories, Lost & Found item categories, and campus locations; defaults only insert missing records.
- [x] Added required complaint and Found photos, optional Lost photos, JPEG rotation/cropping/compression, atomic RTDB image writes, detail previews, and protected-category privacy.
- [x] Added RTDB rules and emulator coverage for catalog roles, photo ownership, atomic creation, private-category reads, and payload limits.
- [x] Final clean Android build, lint, unit tests, RTDB emulator tests, and connected-phone install/launch check completed; see `TEST_REPORT.md`.
- [ ] Publish the updated RTDB rules manually in Firebase Console after reviewing the diff; no production rules have been deployed.

## Phase 4 implementation

- [x] Android splash/session checks, role routing, student registration, sign-in, password reset, and missing-profile recovery.
- [x] Android profile viewing/editing, active-account checks, listener cleanup, online write checks, and logout/session cleanup.
- [x] Web session restoration, active-admin-only routes, login, reset, unauthorized state, and logout.
- [x] Added friendly authentication/database errors and emulator coverage for student, provisioned admin, and provisioned staff profile access.
- [x] Android `assembleDebug`, `lintDebug`, and `testDebugUnitTest` passed with JDK 17; web typecheck, ESLint, and production build passed.
- [x] Firebase static validation passed 13/13 checks; Auth/RTDB emulator tests passed 8/8.
- [ ] Live role-based Android sign-in and same-admin web sign-in remain unverified. An Android emulator is attached, but no role-by-role production account test was performed.

## Phase 5 student module

- [x] Student dashboard with data-driven complaint counts, recent complaints, report shortcut, Lost & Found shortcut, and notifications entry.
- [x] Complaint reporting with validation, stable retry key, unique reference reservation, and atomic complaint/history/index/notification write.
- [x] Student complaint list uses the student index with search and status/priority filters; details show live data and history timeline.
- [x] Student profile remains role-aware and edits only approved profile fields.
- [ ] Emulator screenshot shows bottom-navigation icons but not their labels; resolve this and run interactive submission, offline/retry, search, and cross-student-denial checks.

## Phase 6 Android admin

- [x] Admin dashboard and complaint queues share one complaints listener for counts and lists; this full-collection read is a scale limit.
- [x] Complaint search/details and review, verification, rejection, assignment/reassignment, resolution, and closure actions follow the approved transition rules.
- [x] Category/location management and staff listing, editing, workload, activation, and deactivation are implemented; the existing Add Staff flow is retained.
- [x] Admin actions write client-side audit logs; these logs are not tamper-proof against privileged admins.
- [ ] Run interactive UI smoke tests for concurrent assignment, invalid transitions, and role denial.

## Phase 7 maintenance staff

- [x] Staff dashboard counts newly assigned, accepted, in-progress, and resolved work; recent and high-priority cards use `staffAssignments/{uid}` only.
- [x] Assigned-work and history lists support reference/title search plus status and priority filters; history shows resolution dates and notes.
- [x] Staff-only complaint details omit student identity/academic fields and show assignment data, status, resolution notes, and append-only timeline entries.
- [x] Accept-once timestamps, start work, 10–500 character progress notes, and 20–1,000 character resolution notes use server-confirmed online writes with duplicate-submit protection.
- [x] Rules enforce assignment ownership, acceptance-once, note bounds, valid transitions, atomic status updates, and access removal after reassignment.
- [x] Android build, lint, and unit tests pass; Firebase static validation and Auth/RTDB emulator tests pass.
- [ ] Manual Android staff workflow and on-screen student/admin live-sync smoke tests remain unverified; no authorized test staff account was supplied.

## Phase 8 web admin panel

- [x] Protected responsive admin shell includes sidebar/mobile navigation, header profile menu, breadcrumbs, notifications, logout, and protected routes.
- [x] Live dashboard and complaint table use the same RTDB counts/status definitions as Android, with attention metrics, status/category charts, filters, pagination, cards, and loading/error/empty states.
- [x] Shared web complaint service performs the same review, verify, reject, assign/reassign, and close multi-location writes and audit-log records as Android.
- [x] Categories, locations, staff workload/details/edit/activate/deactivate, settings, and profile pages reuse existing rules and profile fields.
- [x] Lost & Found, feedback, reports, and settings placeholders except for built Settings/Profile/complaint/staff/catalog pages do not create fake records or statistics.
- [ ] Manual browser login and the full Android-to-web live workflow need authorized production accounts; emulator and local browser checks do not replace them.

## Phase 9 Lost & Found

- [x] Android Lost and Found reporting requires a photo for Found and accepts one for Lost; compressed image data and thumbnails are stored separately and atomically with the report.
- [x] Android student screens provide separate Lost/Found forms, report success, bounded Browse and My Reports, filters, public details, on-demand full photos, and category/location labels.
- [x] Matches are read only from `userMatches/{uid}` and referenced `itemMatches`; students do not create or decide matches. A genuine empty state is shown when matching data is absent.
- [x] A student can claim any open Found item not reported by them without a match; private claim plus `myClaims` index is written atomically, and duplicate claims are blocked.
- [x] The claim form can optionally link a claimant-owned Lost report; match-origin claims are linked to their matching Lost report, so its timeline can show the related verification stage.
- [x] Verification Requests merges the claimant's private index with legacy match records, shows status/rejection reason/admin request, and permits only `additionalEvidence` replies while status is `more_evidence`.
- [x] Match records display weighted score/reasons and hide rejected, returned, or unavailable items; dashboard match and pending-request counters now use live item/claim/request records.
- [x] Admin evidence requests append immutable per-claimant history; students can reply once per request, and admins can review all bounded request/response history. Legacy claim request/reply fields remain readable.
- Admin match creation is added in the Android Lost & Found admin batch below; students still only consume authorized match records.
- [x] Private claim evidence remains separate and readable only by claimants/admins; student screens never write claim decisions, return state, or claim winners.
- [x] RTDB rules enforce public text fields, future-date denial, student-owned lost/found reports, and admin-only match/claim outcome control.
- [x] Final Android clean build, lint, unit tests, Firebase static validation, and local Auth/RTDB emulator tests passed; the app installed and launched on the connected phone without a fatal launch log.
- [ ] Camera/gallery interaction, offline/retry behavior, private-photo denial, and match/claim UI flows still require interactive test accounts and manual device testing; no production data was submitted.

## Campus-wide Lost & Found expansion — Batch 1

- [x] Browse uses active-user, bounded realtime pages across campus Lost and Found reports; My Reports remains owner-scoped, returned reports are hidden by default, and the Returned filter can reveal them.
- [x] New reports store `LF-YYYY-XXXXXX` references; Found reports start with `custodyStatus: pending_handover`. Legacy reports remain readable without either added field.
- [x] Found cards/details distinguish Awaiting Handover from Received by Admin; Found-report success reads `settings/lostFound` and gives the configured handover location or campus-administrator fallback.
- [x] RTDB rules and emulator coverage allow active-student public item reads and settings reads, require valid new references/initial Found custody state, and keep settings writes admin-only. Rules were not published.
- [x] Android `assembleDebug` passed with JDK 17; Firebase static validation passed 13/13 and local Auth/RTDB emulator tests passed 15/15. The app installed and remained running on `RZCY717AXGB`.
- [ ] Visual/interactive checks of Browse paging, filters, settings display, report success, and claim/request UI remain unverified. Android/web admin workflows are not started.

## Campus-wide Lost & Found expansion — Batch 2

- [x] Claims no longer require a match; active students may claim another user's open Found item, with one claim per claimant and multiple claimants per item.
- [x] Claim creation and the claimant's `myClaims` index are atomic; claim evidence remains private, and students can update only `additionalEvidence` while `more_evidence` is active.
- [x] Verification Requests include no-match claims and legacy match-derived requests, show request/rejection details, and expose an additional-evidence reply only when requested.
- [x] Lost Report timelines use real report, match, and claim timestamps only; the next action reflects the latest linked claim without fabricating admin-only receipt/return times.
- [x] Firebase static validation passed 13/13; Auth/RTDB emulator tests passed 15/15, including no-match/multiple claims, inactive-user denial, parent-read denial, and additional-evidence limits.
- [x] Android `assembleDebug` passed using JDK 17; the APK installed with `adb install -r` and launched on `RZCY717AXGB` with no fatal exception in captured Logcat.
- [ ] Visual claim, request, duplicate, offline/retry, and back-navigation interactions remain unverified; rules remain unpublished.

## Campus-wide Lost & Found expansion — Batch 3: Android admin

- [x] Added admin Found-item lookup/details with reporter profile, custody status/history, receipt confirmation, and office-setting editing.
- [x] Added explainable matching candidates using category, normalized name, location, date ordering, a 14-day window, and shared name keywords; confirmation writes both reporter indexes.
- [x] Added private claim review with claimant/evidence/linked-report/other-claim context; reject requires a reason, evidence requests require text, and approval atomically reserves one winner only after receipt.
- [x] Added an atomic return workflow for the Found item, verified claimant, linked Lost report/match when present, custody record/history, and fixed-ID notifications.
- [x] Rules remain deny-by-default; active admins alone can write custody/history, match indexes, claim decisions/winner, returns, and office settings. Students cannot read custody/history or other claim evidence.
- [x] Firebase static validation passed 13/13; Auth/Realtime Database emulator suite passed 15/15 with receipt, duplicate receipt, private custody read, approval/winner, competing claimant denial, and return coverage.
- [x] Android `assembleDebug` passed using JDK 17; the final APK installed with `adb install -r` and `MainActivity` remained running on `RZCY717AXGB` with no fatal Logcat entries. An earlier interactive log contained nonfatal FirebaseDatabase view/tag warnings; their source was not identified.
- [ ] Admin screens/actions were not visually exercised; Android lint/unit tests were not part of this batch.
- [ ] Firebase rules remain unpublished. Web admin implementation is Batch 4 and has not started.

## Post-match ownership workflow — current implementation

- [x] Root cause identified: Match Details did not pass the linked Found report ID to the claim form, and the form accepted only `open` Found reports; the matching workflow marks matched reports `matched`, so an otherwise verified match had no claim action. Verification Requests stays empty until an eligible claim exists and an admin appends a request.
- [x] Student Match Details now loads linked report IDs, distinguishes match/claim/custody status, reports eligibility or the next action, supports a confirmed student-only dismissal, and uses fragment-lifecycle-safe completion callbacks for loading/error states.
- [x] Claim submission collects structured text evidence, validates and blocks duplicate submissions, and keeps existing Browse claims working. Student claim details include evidence, request/response history, stored timestamps, and status.
- [x] Android and Web admin claim review now include status filtering, linked report/match references, request history, photos, custody, approval reservation, rejection, and atomic return handling.
- [x] Local RTDB rules enforce linked Lost-report ownership for matched claims, private claimant evidence, active-admin decisions, single-winner reservation, return closure, and student-only match dismissal. Rules remain local and unpublished.
- [x] Android `assembleDebug`, `lintDebug`, and `testDebugUnitTest` passed with JDK 17; Admin Web typecheck, lint, 4 matching tests, and production build passed; Firebase static validation passed 14/14. The APK installed on connected device `RZCY717AXGB`.
- [x] Rules test fixtures now use two claimant-owned Lost reports and include reservation, completion, competing-claim rejection, and verification-request closure. JavaScript syntax validation passed.
- [ ] RTDB rules tests and claim/reject/two-admin/return E2E are **not verified**: no RTDB emulator is running, and Firebase CLI use is prohibited. No test-account credentials were supplied.
- [ ] Phone UI, Logcat after launch, dark mode, restart/back navigation, offline behavior, browser console, and real cross-interface sync are **not run**. The app was installed but not launched to avoid reading live records with an unconfirmed account.
- [ ] Do not publish rules, deploy Hosting, or exercise real records until separately authorized with test accounts.

## Campus-wide Lost & Found expansion — Batch 5: matching and verification history

- [x] Added aligned weighted match scoring and explainable reasons in Android and Admin Web; admin confirmation remains explicit, and students see only active, received-custody matches.
- [x] Corrected dashboard counters to count currently available matches and pending evidence requests rather than inferring requests from match statuses.
- [x] Added `verificationRequests/{claimantUid}/{requestId}` with admin-created immutable prompts, a single claimant response, per-user indexes, and owner/admin read access. Existing `adminRequest` and `additionalEvidence` remain compatible.
- [x] Android student screens list and answer unique requests; Android Admin and Admin Web show bounded request/response history and allow repeated follow-ups.
- [x] Android JDK 17 `testDebugUnitTest lintDebug assembleDebug` passed; Admin Web typecheck, lint, matching tests, and production build passed; Firebase static validation passed 14/14 and Auth/RTDB emulator tests passed 21/21 on `demo-unifix-campus`.
- [ ] Latest APK was not installed for interactive visual verification. Firebase rules are local only; no production rules, data, or Hosting deployment were changed.

## Campus-wide Lost & Found expansion — Batch 4: web admin

- [x] Replaced the placeholder Lost & Found web surface with Found Items, Matching, Claims, and Office Settings administration using the existing React layout and admin guard.
- [x] Added bounded RTDB readers, per-Found claim listeners, catalog/location labels, custody/reporter details, matching candidates, office settings, and atomic receipt/match/claim/return writes.
- [x] The web matching flow requires the same category, normalized name, location, and 14-day found-after-lost constraints as Android. Approval reserves one claim winner only after physical receipt and does not mark the item returned.
- [x] Evidence requests support repeated admin follow-ups through unique request history; each response is immutable, while fixed-ID notifications are safely refreshed for later requests.
- [x] Web strict typecheck, ESLint, and production build pass. Firebase static validation passes 13/13. No live project, rule publication, deployment, or emulator suite is claimed until the local emulator runtime is available.

## Phase 10 notifications, closure, feedback, and reports

- [x] Android notifications support mark-all-read and authorize record opening through the existing role-aware notification route.
- [x] Closed complaint screens show one-time 1–5 feedback for the owning student, with optional 500-character comments.
- [x] Admin Android/web feedback and report surfaces show raw counts, status/priority totals, feedback summaries, and Lost & Found totals.
- [x] Web notifications show unread badges and mark-all-read; protected notification recipients remain scoped to account ownership.
- [x] Rules cap feedback comments at 500 characters and deny forged standalone notifications; notification writes require a matching complaint commit and active authorized sender.
- [ ] Full notification and feedback live smoke tests remain pending authorized account data.

## Final verification — post Batch 4

- [x] Android `clean assembleDebug lintDebug testDebugUnitTest` passed with JDK 17.
- [x] Android unit tests passed 5/5; Android lint reported warnings only and no build-blocking error.
- [x] Web strict typecheck, ESLint, and production build passed.
- [x] Firebase static validation passed 13/13 and the local Auth/RTDB emulator suite passed 15/15.

## Admin authorization and Student/Lost & Found completion — current batch

- [x] Corrected the RTDB user rule so active admins can activate/deactivate student profiles while preserving immutable UID, email, role, and creation time; student self-edits still cannot change role or activation.
- [x] Added realtime student directories, search/status filters, profile details, and complaint/Lost & Found history to Admin Web and Android. Student status changes include an audit record and are reflected through RTDB listeners.
- [x] Added student activation rule coverage, retained inactive-account protections, and added a bounded authenticated history query using the existing indexed paths.
- [x] Added Lost Reports tabs in both admin clients; Android now supports reviewing existing possible matches and starting review, verifying, or dismissing them.
- [x] Tightened match creation so reports must still be open; fixed Android's repeated evidence-request action for claims already awaiting more evidence.
- [x] Added realtime Lost/Found/match listeners to Android Admin and collection-office instructions to the approved-claim details shown to students.
- [x] Emulator tests cover competing simultaneous claim approvals, exactly one winner, valid item return, and duplicate-return denial.
- [x] Added persistent light/dark selection to Admin Web and a persistent Light/Dark/Follow device setting in the Android Profile screen.
- [x] Changed web staff provisioning to atomically save the profile and creation audit entry without replacing the administrator's primary Auth session.
- [x] Final verification: Android `assembleDebug lintDebug testDebugUnitTest` passed under JDK 17 (5 unit tests); Web typecheck, lint, and production build passed; Firebase static validation passed 13/13 and Auth/RTDB emulator tests passed 19/19.
- [x] The final APK installed with `-r` on physical device `RZCY717AXGB` and `MainActivity` launched.
- [ ] Interactive Android/web UI behavior, live-account role checks, rule publication, and Hosting deployment remain manual and are not claimed; the latest APK build was not installed during this verification pass.

## Critical administrator authorization fix

- [x] Confirmed Android and web use the same `unifix-da87c` project and `unifix-da87c-default-rtdb` URL.
- [x] Added exact live `users/{uid}` preflight checks for active admin role and matching UID on web and Android catalog mutations.
- [x] Permission-denied messages no longer claim the account is inactive as an assumption; they identify the profile path, field, or rule mismatch.
- [x] Fixed item-category audit-log validation to allow `itemCategory` in atomic catalog activation/deactivation writes.
- [x] Added emulator coverage for atomic category and item-category activation with active-admin, inactive-admin, and student denial cases.
- [ ] The live Firebase Console rules must be published manually. No live project, rule deployment, or data write was performed.

## Complete admin portal pass

- [x] Web and Android share `unifix-da87c` and the same Realtime Database URL; active users require a Boolean `isActive` and `role=admin` for web access.
- [x] Web admin shell has grouped navigation, sidebar collapse, mobile drawer, protected routes, and distinct signed-out/profile/loading/inactive/denied/offline states.
- [x] Android admin bottom navigation includes Dashboard, Complaints, Lost & Found, Management, and Profile.
- [x] Complaint categories, Lost & Found item categories, and locations use live RTDB records; inactive records remain attached to existing reports.
- [x] Student and staff directories, catalog search, staff account creation, and student activation controls are connected to RTDB-backed profiles.
- [x] Complaint review, verification, rejection, assignment, reassignment reason, and closure workflows remain atomic with history, audit, notification, and staff-index updates.
- [x] Lost & Found web/Android custody, matching, claim, winner, and return workflows remain connected to the existing deny-by-default rules.
- [ ] Live account UI smoke tests, multi-admin competition tests, category/location live data checks, and visual checks at all requested widths remain manual.

## Admin catalog and complaint workflow verification

- [x] Reproduced the Fan deactivation failure on an emulator fixture with legacy catalog data missing `createdAt`. The failure came from a parent validation rule that required `createdAt` on every child update, not from an inactive admin profile.
- [x] Updated category, item-category, and location validation: newly created records still require numeric `createdAt`; existing timestamps cannot be changed; legacy records missing `createdAt` can be updated and deactivated.
- [x] Verified Fan deactivation/reactivation atomically updates `isActive`, `updatedAt`, and the admin audit record; historical complaint category IDs remain unchanged, inactive categories cannot be used for new complaints, and reactivated categories can.
- [x] Verified item-category and location create/edit/deactivate payloads, active-admin-only writes, student reads, audit records, and creation timestamp preservation in the RTDB emulator.
- [x] Added active/inactive catalog filters to both admin clients; Android admin catalog pages and complaint catalog filters now receive realtime catalog changes. Android student complaint selectors also stay synchronized and keep inactive entries out of new reports.
- [x] Kept complaint review, verification, rejection, assign/reassign, staff-index changes, timeline, notifications, audit, resolution, and closure on the existing atomic RTDB workflow; corrected web permission errors so `PERMISSION_DENIED` is not mislabeled as a stale record.
- [x] Firebase static checks passed 13/13; Auth/RTDB emulator suite passed 18/18; web typecheck, lint, production build, and Android JDK 17 clean build/lint/unit suite passed (5/5 unit tests, no lint findings).
- [ ] Live Firebase rules comparison/publication and authorized account/UI smoke tests remain unverified; no production rules or data were changed.

## Phase 1 and 2 foundations

- Android Java/XML project uses View Binding, AndroidX, Material components, ConstraintLayout, RecyclerView, and Navigation foundations.
- Web uses React, Vite, strict TypeScript, Tailwind CSS v4, React Router, Lucide icons, and ESLint.
- The original synopsis PDF is preserved.
- The design system and responsive web shell are documented in `DESIGN_SYSTEM.md`.

## Cross-platform UI consistency pass

- [x] Updated shared Android light/dark brand tokens and Material card theme; retained the official logo on Android authentication/splash and Web login/navigation/favicon surfaces.
- [x] Applied reusable semantic colors to Android complaint status/priority, Lost & Found status, workflow, and account-state badges.
- [x] Refreshed the Web palette, navigation, tables, form controls, status badges, cards, and page state styling without changing Firebase services or protected routes.
- [x] Refined the Web login to the specified 55/45 desktop split, single-line headline/description, responsive mobile header, and reduced-motion/dark-theme behavior.
- [x] Android `assembleDebug lintDebug testDebugUnitTest` passed with JDK 17 (6 unit tests); Web typecheck, ESLint, and production build passed.
- [x] Browser-checked Web login at 360, 768, 1024, 1366, and 1920px; updated APK installed and `MainActivity` launched on the connected phone without clearing app data.
- [ ] A full authenticated, page-by-page visual walkthrough of all Android screens and protected Web routes remains pending authorized test sessions. No production deployment or push was performed.

## Android profile photo and visual refresh

- [x] Added a gallery-based add/change photo option to the shared Student/Admin/Maintenance Staff profile screen, with a circular preview, initials fallback, and branded gradient profile header.
- [x] Profile photos are resized, EXIF-rotated, JPEG-compressed below 200 KiB, and stored separately at `profileImages/{uid}`. Realtime Database rules limit reads/writes to the matching active account; admin directory reads do not expose profile images.
- [x] Updated shared Android heading typography to the built-in rounded sans-serif family while retaining standard sans-serif for body copy.
- [x] Android build, lint, and unit tests passed using JDK 17; Firebase static validation passed 14/14 and the local Auth/RTDB emulator suite passed 21/21, including private profile-photo access and upload limits.
- [ ] A signed-in, interactive profile-photo selection/upload on the physical phone still needs an authorized account and image-picker interaction. Production Firebase rules were not deployed.

Complete role-based and visual UI smoke tests with authorized test accounts before relying on live account behavior. Do not deploy rules or Hosting without explicit approval. Photos are stored as compressed Base64 values in protected Realtime Database paths; do not move them to Firebase Storage.

## Phase 11 integration — latest verification

- [x] Android `assembleDebug lintDebug testDebugUnitTest` passed with JDK 17; 6 unit tests passed.
- [x] Web `npm run build` (including strict TypeScript checking) and `npm run lint` passed. Vite emitted a non-blocking large-bundle advisory.
- [x] Firebase static validation passed 14/14 checks; Auth/Realtime Database emulator suite passed 21/21 on the demo project.
- [x] Firebase emulators used the existing JDK 26 only in the emulator process because Firebase CLI requires Java 21 or newer; Android Gradle builds remain explicitly on JDK 17. No tools were installed and no system environment was changed.
- [ ] Final Profile-tab highlight and bottom-navigation label visibility remain unverified; device interaction stopped while the phone showed an active-call screen.
- [ ] Full visual walkthrough, live role-account checks, and cross-client live synchronization remain unverified. No production data, rules, app data, deployment, or push was changed.

## UniFix premium rebrand — latest status

- [x] Added the approved supplied logo and symbol assets, bundled Plus Jakarta Sans and Inter, and centralized Android light/dark palette, typography, spacing, shape, and semantic status tokens.
- [x] Applied the shared brand system to Android authentication, splash, dashboard and profile surfaces; shared toolbar, status, navigation and form resources; Web authentication, shell, dashboard, page headings, metric cards and status badges.
- [x] Preserved Firebase authentication, role/isActive checks, Realtime Database services/rules, existing photo compression/storage paths, and app dependencies.
- [x] Android build, lint and unit tests pass with JDK 17; Web typecheck, lint and production build pass.
- [x] Authenticated Web route smoke test covered Dashboard, complaint list/detail, staff, students, catalogs, locations, settings, profile, Lost & Found, feedback and reports. Desktop routes and 360px Lost & Found/Reports had no horizontal overflow.
- [x] Latest debug APK installed to connected device `RZCY717AXGB`; `MainActivity` remained foreground after the splash-to-AppCompat theme handoff fix, with no fatal log entries.
- [ ] Full Android page-by-page visual verification and Web interactive write actions were not exercised.
- [ ] No About screen or route exists in the current project. No deploy or push was performed.

## Maintenance Staff Android UI refresh

- [x] Rebuilt the Staff dashboard hierarchy with a shared edge-to-edge app bar, greeting, compact real-data assignment counts, and refreshed task cards.
- [x] Reworked assigned-work and history screens with search, status chips, a priority-filter bottom sheet, and clear filter state.
- [x] Reworked task details with summary/history cards and one status-appropriate primary action; update and resolution notes use a bottom sheet while preserving existing validation and RTDB mutations.
- [x] Updated the shared complaint card with an optional Staff-only Update action; other roles and history cards retain their previous actions.
- [x] JDK 17 Android `assembleDebug lintDebug testDebugUnitTest` passed. Device installation, interactive role flow, screenshots, and Logcat checks were not run because no Android device was connected.

## Admin Android UI redesign

- [x] Rebuilt the Admin dashboard hierarchy with a full-width shared app bar, real-data 2x2 summary cards, role destinations as quick actions, recent complaints, and review/assignment queues.
- [x] Reworked complaints around a searchable status-chip row, active filter chips, and a bottom sheet for priority, category, location, staff, and date filters; existing Firebase listeners and complaint-detail navigation remain in use.
- [x] Refreshed management navigation, student/staff directory search and status controls, catalog management, Lost & Found, feedback, and reports. Removed the obsolete “coming soon” panel for modules that already have routes.
- [x] Shared notification navigation is available from the refreshed Admin app bars; existing role checks, repository calls, data paths, and mutation flows are retained.
- [x] JDK 17 Android `assembleDebug lintDebug testDebugUnitTest` passed. Device installation, screenshots, and interactive visual verification were not run because no Android device was connected.

## Admin Web layout refresh — current batch

- [x] Reworked the live-data dashboard into a welcome panel, four equal complaint metrics, status/category analytics, recent activity, and a real review/claims attention area.
- [x] Unified the shared page heading, responsive shell transitions, 52px form controls, card surfaces, light/dark styling, dialog entry motion, and reduced-motion behavior without changing Firebase services or authorization.
- [x] Added a direct dashboard action to the existing Lost & Found Claims tab; it still uses the existing `/lost-found` route and RTDB listeners.
- [x] Web `npm run typecheck`, `npm run lint`, and production `npm run build` passed. Vite reports the existing advisory for the 686 kB minified JavaScript bundle.
- [x] Authenticated browser route checks rendered all 12 admin routes at 360px without horizontal overflow. Dashboard checks at 360/768/1024/1440px, dark theme contrast, complaint detail at 360px, Claims-tab navigation, and console errors were checked.
- [ ] Login/Forgot password/Unauthorized visual checks, admin write actions, dialogs, and full per-screen dark-mode walkthrough remain **NOT TESTED**. No Firebase writes, app-data clearing, deployment, or push occurred.

## Post-Web Android install and final check

- [x] Built the Android debug APK with JDK 17; `assembleDebug` succeeded.
- [x] Installed with `adb install -r` on the connected `SM_S931B` (`RZCY717AXGB`), preserving existing app data.
- [x] Launched `com.unifix/.activities.MainActivity`; the app process remained alive and no fatal app crash matched the captured Logcat sample.
- [x] Android `lintDebug` and `testDebugUnitTest` passed; 6 unit tests, 0 failures/errors.
- [ ] Physical-device screen-by-screen visual and role-flow checks remain **NOT TESTED**. No Firebase writes, app-data clearing, deployment, or push occurred.

## Android crash investigation — latest device check

- [x] Fixed the observed Lost & Found notification action-view null reference by using its dedicated menu and actual action item ID.
- [x] Fixed the complaint-detail priority badge lookup by preserving the included component's `priority_label` ID.
- [x] Bounded the startup Realtime Database profile read to 15 seconds; a timeout now presents the existing retryable profile-load error. Firebase paths, rules, and data were not changed.
- [x] JDK 17 `assembleDebug lintDebug testDebugUnitTest` passed; 6 unit tests passed with no failures or errors.
- [x] Reinstalled with `adb install -r` and preserved app data. Student Home, Lost & Found dashboard, complaint list, and an existing complaint detail were opened on `RZCY717AXGB`; expected view IDs appeared and no fatal exception was logged.
- [ ] Other Android screens, visual states, and full live Firebase authorization/synchronization remain **NOT TESTED**. Device startup and complaint reads succeeded, but this is not a full backend certification. No database writes, app-data clearing, deployment, or push occurred.

## Student UI smoke test and Profile tab synchronization

- [x] On the preceding installed build, opened Student Notifications and the complaint form; their view trees loaded without a crash. No notification was opened, no form was submitted, and the existing photo picker was not launched.
- [x] Reproduced the Profile screen retaining Home as the selected bottom tab. `MainActivity` now lets Material apply the checked state when synchronizing a destination-driven selection.
- [x] JDK 17 `assembleDebug lintDebug testDebugUnitTest` passed; 6 unit tests passed with no failures or errors. The updated APK was installed with `adb install -r`.
- [ ] Final on-device confirmation of the Profile highlight and bottom-nav label visibility is **NOT TESTED**. The phone switched to an active-call screen during the final check, so further interaction stopped. No database writes, app-data clearing, deployment, or push occurred.

## Complaint isolation, app artwork, and admin QR sign-in

- [x] Complaint receipt code was traced in Android and Web: it updates Lost & Found custody/history and intended notifications, not complaint paths. Student complaint lists are UID-indexed; added ownership/type validation and guards against callbacks from a stale signed-in account. No production records were read, so a specific malformed record/path and two-student live reproduction remain **NOT TESTED**.
- [x] Reused the existing `design/unifix-symbol.png` unchanged because the requested `design/unifix-icons/` directory is absent. Android launcher and Web Apple touch icon copies have the same SHA-256 as the source; full splash/login branding remains unchanged.
- [x] Added the optional Admin Web QR sign-in with Netlify Functions, in-memory browser secret, one-time custom-token exchange, active-admin verification, Android scanner/approval UI, explicit client-deny RTDB paths, and protocol tests. Tests cover session hashes, approval, reject, wrong code, expiry, reuse, student/inactive admin denial, and simultaneous poll exchange.
- [x] Android JDK 17 `assembleDebug lintDebug testDebugUnitTest` passed; 12 unit tests, 0 failures/errors. `javac` and full JDK `jlink` are present.
- [x] Web `npm run lint`, `npm test`, and `npm run build` passed; web tests include 4 matching tests and 8 QR/rules tests. Firebase static validation passed 14/14.
- [ ] Phone installation/scanner interaction and two-student/admin live complaint isolation are **NOT TESTED**; no phone was connected. Netlify function deployment, live Firebase token exchange, production rules publication, and production data inspection are **NOT TESTED**. Set the documented Netlify secrets and Android local URL yourself; no deployment, rule publication, or data changes were made.

## Admin Web profile photo parity

- [x] Added the Admin Web Profile photo preview and image picker using the existing private `profileImages/{uid}` Realtime Database path; saves only after image conversion and Firebase confirmation.
- [x] Web processing matches Android constraints: EXIF-aware decoding, JPEG output, maximum 512px dimension, and 200 KiB compressed limit. No rules or database schema changes were needed.
- [x] Web lint, strict typecheck, all 16 matching/QR/photo utility tests, and production build passed; Firebase static validation passed 14/14.
- [ ] Authenticated browser photo upload/readback remains **NOT TESTED**; no test admin credentials or live database writes were used. Vite reports a non-blocking 728 kB minified bundle advisory.

## Admin profile email and theme-ready Web logos

- [x] Admin profile and account-menu email now use the signed-in Firebase Auth email in memory; the field stays read-only and no profile email value is written to RTDB.
- [x] Replaced the Web sidebar/mobile and login logo assets with transparent-background variants. App launcher, favicon, and Apple touch icons remain unchanged.
- [ ] Authenticated profile email rendering and admin-page light/dark/system visual checks remain **NOT TESTED** without an authorized Web session.
