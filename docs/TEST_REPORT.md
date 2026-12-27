# UniFix Test and Verification Report

## Campus-wide Lost & Found — Batch 1

| Check | Result |
| --- | --- |
| Android `assembleDebug` | **PASS** — Gradle build completed with JDK 17. |
| Firebase static configuration validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 15 tests, 0 failures on demo project `demo-unifix-campus`; includes active-student browse/settings reads, inactive-user denial, Found photo/custody requirements, and reference validation. |
| Physical device install and launch | **PASS** — installed with `adb install -r` on `RZCY717AXGB`; process remained alive and no fatal exception was found in the captured Logcat lines. |
| Visual/interactive Lost & Found review | **NOT RUN** — successful launch does not confirm the changed screens were manually exercised. |
| Android lint and unit tests | **NOT RUN** — this batch requested the Android compile and install only. |
| Rules publication/live data/web tests | **NOT RUN** — rules are local changes only; no live data or deployment was performed. |

The local changes add campus-wide realtime paging to Browse while keeping My Reports owner-scoped, add `LF-YYYY-XXXXXX` references and initial Found custody state, retain returned records while hiding them by default, and show handover plus configured office details after Found reports. Review and publish [database.rules.json](../firebase/database.rules.json) manually in Firebase Console.

## Previous student-module verification (before no-match claim changes)

| Check | Result |
| --- | --- |
| Android `clean assembleDebug lintDebug testDebugUnitTest` | **PASS** — Gradle 9.6.0 with JDK 17. `assembleDebug`, lint, and unit tests completed successfully; lint reported 81 warnings and no build-blocking errors. |
| Android unit tests | **PASS** — 5 tests, 0 failures. |
| Firebase static configuration validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 14 tests, 0 failures on demo project `demo-unifix-campus`; the earlier rules required a matching record for claim creation. |
| Physical device install and launch | **PASS** — `adb install -r` and launch on `RZCY717AXGB`; process remained alive and no fatal exception was present in the captured app Logcat. |
| On-screen visual/interaction review | **NOT RUN** — successful launch does not verify individual screen appearance or navigation. |
| Camera/gallery/cancel, rotated/large images, offline retry, catalog admin interactions, private-photo UI, match and claim UI flows | **NOT RUN** — require interactive device use and suitable authorized test accounts. |
| Live Firebase data or rule publication | **NOT RUN** — no live data was submitted and no rules were deployed. |
| Web typecheck, lint, production build | **NOT RUN for that student-module verification** — earlier project results are historical and were not repeated there. |

## Campus-wide Lost & Found — Batch 2: claims and tracking

| Check | Result |
| --- | --- |
| Android `assembleDebug` | **PASS** — built once with JDK 17. |
| Android lint and unit tests | **NOT RUN** — this batch requested one compile and device install; earlier full-suite results are historical. |
| Firebase static configuration validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 15 tests, 0 failures on demo project `demo-unifix-campus`; exercises no-match claims, claimant-owned Lost report links, cross-owner link denial, multiple claimants, duplicate/inactive-user denial, private reads, and `more_evidence`-only replies. |
| Physical device install and launch | **PASS** — `adb install -r` on `RZCY717AXGB`; process remained alive and no fatal exception appeared in captured Logcat. |
| Claim/request visual and interaction review | **NOT RUN** — installation and launch do not confirm individual screen behavior. |
| Live Firebase data or rule publication | **NOT RUN** — rules remain local; no production data was submitted. |
| Web typecheck, lint, production build | **NOT RUN** — this is the Android student claims batch. |

## Campus-wide Lost & Found — Batch 3: Android admin

| Check | Result |
| --- | --- |
| Android `assembleDebug` | **PASS** — final build completed with JDK 17. |
| Firebase static configuration validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 15 tests, 0 failures on demo project `demo-unifix-campus`; covers the custody receipt, duplicate receipt denial, private custody reads, atomic claim approval/winner, competing claimant denial, linked Lost report/match return, and duplicate return denial paths. |
| Physical device install and launch | **PASS** — final APK installed with `adb install -r` on `RZCY717AXGB`; `MainActivity` remained foreground with an active PID and no fatal error matched in process-scoped Logcat. An earlier interactive log contained nonfatal FirebaseDatabase “View does not exist but we have a tag” warnings; not attributed. |
| Visual/interactive Android admin review | **NOT RUN** — install/launch does not confirm the management screens or dialogs were exercised. |
| Android lint and unit tests | **NOT RUN** — not included in this batch's compile/install gate. |
| Web admin checks | **NOT RUN** — web admin is the next batch. |
| Live Firebase/rules publication | **NOT RUN** — rules are local changes only; no live data or deployment was performed. |

## Campus-wide Lost & Found — Batch 4: web admin

| Check | Result |
| --- | --- |
| Web strict TypeScript check | **PASS** — `npm run typecheck` completed. |
| Web ESLint | **PASS** — `npm run lint` completed. |
| Web production build | **PASS** — `npm run build` completed and wrote `admin-web/dist`; Vite reported only a bundle-size advisory. |
| Firebase static configuration validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 15 emulator tests passed on `demo-unifix-campus` with the emulator process temporarily using JDK 26; no live project or Android JDK selection changed. |
| Interactive web admin review | **NOT RUN** — no browser session or authorized admin account was used. |
| Live Firebase/rules publication | **NOT RUN** — no live project data, rules, or Hosting deployment was performed. |

The Batch 4 web page implements the existing admin guard and Lost & Found Found Items, Matching, Claims, and Office Settings workflows. Follow-up evidence requests now append unique verification-history records and refresh the fixed notification safely. Receipt, match, claim decision, winner, and return actions are server-confirmed atomic RTDB updates. Emulator and browser interactions remain manual or blocked until an emulator-compatible Java runtime is available.

## Security checks and deployment boundary

The local rule suite uses Auth and Realtime Database emulators only. The RTDB root remains deny-by-default. Students may create one claim against any open Found item they did not report, without requiring an `itemMatches` record; the claim and their `myClaims` index must be written atomically. Multiple students may claim one item, but duplicate claims by one student are denied. While a claim is `more_evidence`, its claimant may update only `additionalEvidence` and respond once to each matching pending verification request. Request prompts and prior responses are immutable. Claims remain unreadable at the parent node and private evidence is readable only by its claimant and active admins. Students cannot create matches, decide claims, or write return/winner outcomes.

The updated rules are in [`../firebase/database.rules.json`](../firebase/database.rules.json). Review and publish them manually in Firebase Console only when authorized. No Firebase CLI command targeted the live project; the emulator used `demo-unifix-campus`.

## Post-match ownership workflow — current verification

| Check | Result |
| --- | --- |
| Root-cause review | **PASS** — Match Details omitted the Found report ID when opening the claim flow, and the claim form required Found status `open`; a matched report therefore suppressed claiming even for an active Verified match. Verification Requests had no entries until a claim existed and an admin created a request. |
| Android `assembleDebug`, `lintDebug`, `testDebugUnitTest` | **PASS** — completed with JDK 17. Gradle reported deprecation warnings for future Gradle 10 compatibility. |
| Admin Web typecheck and lint | **PASS** — strict TypeScript and ESLint completed. |
| Admin Web matching tests | **PASS** — 4 tests, 0 failures. |
| Admin Web production build | **PASS** — Vite build completed; only the existing >500 kB bundle-size advisory was reported. |
| Firebase static config/rules validation | **PASS** — 14 checks, 0 failures, including deny-by-default and balanced rule expressions. |
| Rules test JavaScript syntax | **PASS** — `rules.test.mjs` and `auth-emulator.test.mjs` parse successfully. Fixtures were updated for separately owned claimant reports, reserved custody, claim completion, competing claim rejection, and open-request closure. |
| Firebase RTDB rules emulator suite | **BLOCKED** — no emulator was listening on port 9000. Starting it would require the prohibited Firebase CLI. The changed rule behavior has not been executed. |
| Connected phone install | **PASS** — updated debug APK installed on `RZCY717AXGB`. |
| Phone launch/Logcat or interactive workflow | **NOT RUN** — no test-account credentials were supplied; the app was not launched to avoid reading production records. |
| Claim → question → response → approve → collect → return | **NOT RUN** — no safe test-account/emulator environment was available. |
| Rejection, duplicate claim, simultaneous approval, unauthorized access, offline, restart/back, dark mode, cross-interface agreement | **NOT RUN** — require the same safe emulator/test-account setup and interactive verification. |
| Live records, rule publication, Hosting deployment | **NOT RUN** — no live record was read or modified, and no deployment or Firebase CLI was used. |

The implementation adds the missing match-to-claim linkage and lifecycle actions, while retaining the existing match algorithm and stored match status values. The corresponding local schema and rules are documented in [`../docs/DATABASE_SCHEMA.md`](../docs/DATABASE_SCHEMA.md); rule publication remains a manual, separately authorized action.

## Lost & Found matching and repeatable verification — latest verification

| Check | Result |
| --- | --- |
| Android JDK 17 `testDebugUnitTest lintDebug assembleDebug` | **PASS** — all tasks completed, including matcher tests. |
| Admin Web strict typecheck and ESLint | **PASS** — both completed. |
| Admin Web matching tests | **PASS** — 4 tests, 0 failures. |
| Admin Web production build | **PASS** — `admin-web/dist` generated; Vite reported only its >500 kB bundle advisory. |
| Firebase static validation | **PASS** — 14 checks, 0 failures, including schema and root deny-by-default paths. |
| Firebase Auth/RTDB emulator suite | **PASS** — 21 tests, 0 failures on demo project `demo-unifix-campus`; includes multiple evidence requests, one-time replies, owner/admin reads, immutable request text, and unauthorized-write denial. |
| Device/browser interactive verification | **NOT RUN** — latest APK build was not installed for a screen walkthrough; no browser session or authorized production account was used. |
| Production RTDB rules/data or Hosting deployment | **NOT RUN** — no live project was accessed or changed. |

Match scores/reasons and student/dashboard filtering are implemented in both Android and Admin Web. `verificationRequests/{claimantUid}/{requestId}` retains each admin prompt and one student response; old claim `adminRequest` and `additionalEvidence` fields remain supported for legacy data. Review the local schema/rule diff before any manual publication.

## Manual verification still needed

- On a physical test account, exercise Browse, My Reports, details, back navigation, match empty state, claim submission, duplicate claim handling, and request details.
- Test light/dark appearance, large text, small screens, offline/retry, photo picker cancellation, camera/gallery, and private-category photo access using test data and authorized accounts.
- Run web validation separately if web files change.

## Final verification — post Batch 4

| Check | Result |
| --- | --- |
| Android `clean assembleDebug lintDebug testDebugUnitTest` | **PASS** — Gradle build with JDK 17 completed successfully. |
| Android lint | **PASS** — lint completed with warnings only; no build-blocking lint errors. |
| Android unit tests | **PASS** — 5 tests, 0 failures, 0 errors. |
| Web typecheck, lint, and production build | **PASS** — strict TypeScript, ESLint, and Vite build completed. |
| Firebase static validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/RTDB emulator suite | **PASS** — 15 tests, 0 failures on `demo-unifix-campus`. |
| Connected-phone install | **PASS** — `adb -s RZCY717AXGB install -r` succeeded on the physical phone. |
| App launch/Logcat | **PASS** — `MainActivity` launched on `RZCY717AXGB`; no `com.unifix`, `AndroidRuntime`, or `FATAL` process message was found in the captured sample. |
| Interactive screen smoke test | **NOT RUN** — launch confirmation does not prove camera, claims, admin actions, navigation, or visual behavior. |
| Live Firebase/rules publication | **NOT RUN** — no live data or deployment was performed. |

## Critical administrator authorization fix

| Check | Result |
| --- | --- |
| Web authorization preflight | **PASS** — active role/UID/Boolean checks added before catalog, user, complaint, profile, Lost & Found, and settings writes. |
| Android catalog authorization preflight | **PASS** — category, item-category, and location mutations verify live active admin profile before update. |
| Atomic catalog rules | **PASS** — emulator test passed for category/item-category activation audit writes. |
| Emulator suite | **PASS** — 16 tests, 0 failures on `demo-unifix-campus`. |
| Web production build | **PASS** — strict typecheck, ESLint, and Vite build completed. |
| Android clean build/lint/unit suite | **PASS** — JDK 17, lint with warnings only, 5/5 unit tests. |
| Physical-device install/launch | **PASS** — `adb install -r` succeeded on `RZCY717AXGB`; no fatal launch log captured. |
| Live Firebase rule publication | **NOT RUN** — manual Firebase Console action required. |
| Live admin write smoke test | **NOT RUN** — authorized live account/data was not used. |

Canonical live-profile procedure:
- Authentication UID must equal `users/{uid}/uid`.
- `role` must be the String `admin` (lowercase).
- `isActive` must be Boolean `true`.
- Email at `users/{uid}/email` should match the authenticated account email.
- Do not set `active`, use custom roles, or promote accounts automatically.
- Compare local and deployed rules; only publish after Console review.

Manual Firebase Console check:
1. Open Realtime Database Rules for project `unifix-da87c`.
2. Confirm `users/{signed-in-admin-uid}/role` is the String `admin`, `isActive` is Boolean `true`, and `uid` is the exact authentication UID.
3. Publish the reviewed [database.rules.json](../firebase/database.rules.json).
4. Use one authorized admin account to retry deactivation and confirm the exact returned server result.

## Complete admin pass

| Check | Result |
| --- | --- |
| Web Batch 1–3 targeted typecheck | **PASS** — strict TypeScript completed after auth, catalog, student, and reassignment changes. |
| Web lint and production build | **PASS** — ESLint and Vite production build completed. |
| Android Batch 1–6 build/lint/unit suite | **PASS** — JDK 17 clean build, lint, and 5 unit tests passed. |
| Physical-device install/launch | **PASS** — `adb install -r` succeeded on `RZCY717AXGB`; `MainActivity` launched. |
| Local emulator rules suite | **PASS** — 15/15 tests passed on `demo-unifix-campus`. |
| Live role-account and visual smoke tests | **NOT RUN** — authorized live accounts and browser/device interaction were not supplied. |
| Firebase Console rule publication / Hosting deployment | **NOT RUN** — no live CLI, deployment, or live data action was performed. |

## Admin catalogs and complaint workflow — latest verification

| Check | Result |
| --- | --- |
| Fan category deactivation reproduction | **PASS** — emulator fixture used an existing-style Fan category missing `createdAt`; pre-fix atomic admin update was denied by parent validation. |
| Legacy catalog rule fix | **PASS** — new categories/item categories/locations still require numeric `createdAt`; existing values are immutable; records already missing `createdAt` can be updated and deactivated. |
| Fan deactivation/reactivation | **PASS** — active state and `updatedAt` changed with the matching audit record; historical complaint category reference stayed intact; inactive category was rejected for new complaint creation and accepted again after reactivation. Student/inactive-admin writes were denied. |
| Item-category and location operations | **PASS** — emulator exercised create, edit, deactivate, student reads, audit writes, timestamp preservation, and unauthorized-write denial. |
| Complaint workflow rules | **PASS** — existing emulator cases covered review, assignment, reassignment/index movement, staff acceptance/progress/resolution, rejection reason, history, notification, stale/unauthorized writes, and closure constraints. |
| Firebase static validation | **PASS** — 13/13 checks. |
| Firebase Auth/RTDB emulator suite | **PASS** — 18/18 on demo project `demo-unifix-campus`. |
| Android | **PASS** — `clean assembleDebug lintDebug testDebugUnitTest` with JDK 17; 5/5 unit tests and no lint findings. Install `-r` and launch confirmed on physical device `RZCY717AXGB` with an active process and no AndroidRuntime fatal output. |
| Web | **PASS** — strict typecheck, ESLint, and production build. Vite emitted only its bundle-size advisory. |
| Live Firebase rules/data | **NOT RUN** — local changes were not compared against or published to production; no live records were read or changed. |
| Interactive UI verification | **NOT RUN** — install/launch does not constitute exercising the category or complaint screens. |

The local rule diff must be reviewed before manual publication. In Firebase Console, open project `unifix-da87c` → Realtime Database → Rules, compare the deployed rules with `firebase/database.rules.json`, and publish only after approval. Do not use the live Firebase CLI or modify live administrator/category data as part of this verification.

## Admin/student/Lost & Found batch — final re-verification

| Check | Result |
| --- | --- |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — Gradle completed successfully using JDK 17. |
| Android unit tests | **PASS** — 5 tests, 0 failures, 0 errors. |
| Android lint | **PASS** — `lintDebug` completed successfully. |
| Android theme preference | **PASS** — Light/Dark/System selector compiles and persists through the Android appearance preference; visual interaction was not manually exercised. |
| Web typecheck, lint, and production build | **PASS** — all completed; Vite reported the existing large-chunk advisory. |
| Firebase static validation | **PASS** — 13 checks, 0 failures. |
| Firebase Auth/RTDB emulator suite | **PASS** — 19 tests, 0 failures on demo project `demo-unifix-campus`; includes category activation, student activation authorization, Lost & Found custody/claims, simultaneous competing approvals with one winner, valid return, and duplicate-return denial. |
| Android/web interactive smoke tests | **NOT RUN** — latest APK build was not installed for a new screen interaction pass; no browser session or authorized live account was used. |
| Live rules comparison/publication, live data, or Hosting deployment | **NOT RUN** — production remains untouched; deployment requires explicit approval. |

The emulator process was stopped after the test run. The local rules remain deny-by-default; review and publish them manually in Firebase Console only after comparing them with the deployed rules and obtaining approval.

## Latest admin integration verification

| Check | Result |
| --- | --- |
| JDK and Gradle | **PASS** — JDK/Javac 17.0.21; Gradle 9.6.0 launched with JDK 17. |
| Android build, lint, and unit tests | **PASS** — `assembleDebug lintDebug testDebugUnitTest`; 5/5 unit tests. |
| Android APK install | **PASS** — latest debug APK installed with `adb install -r` on `RZCY717AXGB`; app was not launched. |
| Android light-theme change | **BUILD PASS / DEVICE CHECK NOT RUN** — selecting an appearance now applies the selected AppCompat night mode directly to the current activity; visual device confirmation is still required. |
| Web typecheck and lint | **PASS** — `npm run typecheck` and `npm run lint`. |
| Web production build | **PASS** — `admin-web/dist` generated; Vite reported the existing >500 kB JavaScript chunk advisory. |
| Firebase static validation | **PASS** — 13/13 checks. |
| Auth and Realtime Database emulator suite | **PASS** — 20/20 tests on `demo-unifix-campus`, including admin/staff session preservation, admin-only writes, category activation/history, notifications, settings, complaints, and Lost & Found privacy/concurrency. |
| Web emulator browser checks | **PASS** — all 12 admin routes rendered without console errors; category create/deactivate/reactivate, settings save/audit, mark-all-read, and light/dark toggle were exercised against emulator data. |
| Dashboard claim metrics | **PASS** — both clients now read claim branches per Found item instead of requesting the intentionally denied `claims` root. |
| Android/web live cross-client synchronization | **NOT RUN** — no Android session was connected to the emulator; automatic RTDB listeners compile but were not verified across clients in one live session. |
| Physical-device app launch and admin workflows | **NOT RUN** — the installed APK uses the existing production Firebase configuration; it was intentionally not launched to avoid production reads or writes. |
| Production profile/rules comparison and deployment | **NOT RUN** — the administrator profile and deployed rules were not inspected, and no production data or rules were changed. A permission-denied dashboard observed on the pre-existing port-5173 server is not sufficient evidence to identify a production profile or rules defect. |

The confirmed local causes are distinct: legacy catalog records without `createdAt` were rejected by the old parent validation on updates, and dashboard metrics attempted a forbidden root-level claims read. The local rule and client fixes address those cases; they do not establish the cause of any production authorization failure. Review the deployed profile and rules in Firebase Console with an authorized administrator before publication.

## Android navigation and complaint catalogs — latest device check

| Check | Result |
| --- | --- |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — Gradle ran with JDK 17; build, lint, and unit-test tasks completed successfully. |
| Physical-device install and launch | **PASS** — updated APK installed on `RZCY717AXGB`; `MainActivity` remained foreground and no fatal AndroidRuntime exception was captured. |
| Lost & Found Possible Matches navigation | **PASS** — opened the no-argument destination on device and displayed its empty state without a crash. |
| Lost & Found Verification Requests navigation | **PASS** — opened the no-argument destination on device and displayed its empty state without a crash. |
| Complaint category dropdown | **PASS** — exposed dropdown displayed the existing Fan category and active complaint categories; a category selection was exercised without submitting a complaint. |
| Complaint location dropdown | **PASS** — exposed dropdown displayed active campus locations, including the locations previously added through Admin Web. No report was submitted. |
| Database writes or rules publication | **NOT RUN** — this was a read-only catalog/navigation check; no production records or Firebase rules were changed. |
| Light-theme visual check | **NOT RUN** — the device remained in its existing dark appearance during this smoke test. |

The Lost & Found shared section fragment now handles destinations without a Bundle and validates required detail identifiers. The report-success graph declares the `reference` argument passed by the report form. The complaint form now uses Material exposed-dropdown end icons for category, location, and priority controls. An existing location displayed as `1 · 2 ND FLOOR · 55`; it was left unchanged.

## Android theme-change crash — latest verification

| Check | Result |
| --- | --- |
| Crash reproduction | **CONFIRMED** — switching from Dark to Light recreated `MainActivity`; Navigation then failed to restore `nav_graph_student` because authentication had replaced the root graph at runtime. |
| Navigation fix | **PASS** — student, admin, and staff graphs are now included under the stable root graph; role changes navigate to those child graphs instead of replacing the root. Bottom navigation resolves the active child graph. |
| Theme application | **PASS** — theme mode is applied consistently through `AppCompatDelegate.setDefaultNightMode`; the selection dialog is dismissed before the recreation starts. |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — all tasks completed with JDK 17. |
| Dark → Light on `RZCY717AXGB` | **PASS** — app remained on Profile with an active process; Light appearance rendered and the selected mode persisted. |

## Android startup and page-crash investigation — latest verification

| Check | Result |
| --- | --- |
| Lost & Found notification crash | **FIXED / DEVICE PASS** — the dedicated Lost & Found menu and its real notification action ID are now used; the dashboard opened and exposed the expected action view. |
| Complaint detail priority crash | **FIXED / DEVICE PASS** — the included priority component keeps its `priority_label` ID; an existing complaint detail opened with priority and status views present. |
| Startup profile-read wait | **FIXED** — added a 15-second timeout that exposes the existing retryable profile-load message and ignores stale callbacks; Firebase paths, rules, and schema are unchanged. |
| Android build and lint | **PASS** — `assembleDebug lintDebug testDebugUnitTest` completed with JDK 17; `lintDebug` passed. |
| Android unit tests | **PASS** — 6 passed, 0 failures, 0 errors. |
| Physical-device install and navigation | **PASS** — updated APK installed using `adb install -r` on `RZCY717AXGB`, preserving app data; Student Home, Lost & Found dashboard, complaints list, and one complaint detail opened. |
| Current-process crash/Firebase diagnostics | **PASS for this smoke test** — no fatal exception, permission-denied, or Firebase Database diagnostic lines were captured during the checked navigation. |
| Firebase/backend certification | **NOT RUN** — successful startup and reads do not verify every listener, permission, or real-time cross-client path. No database writes or rules changes were made. |
| Other Android screens and visual states | **NOT TESTED** — this was a targeted crash smoke test, not a full screen-by-screen visual walkthrough. |
| App-data clearing, deployment, or push | **NOT RUN** — none were performed. |
| Light → Dark on `RZCY717AXGB` | **PASS** — app remained on Profile with an active process; Dark appearance rendered. No new fatal AndroidRuntime exception was found. |
| Fresh authenticated navigation | **PASS** — clearing only the Activity task returned through Splash to the authenticated student Home destination using the included role graph. |

## Android bottom-tab reselect — latest verification

| Check | Result |
| --- | --- |
| Home-tab failure reproduction | **CONFIRMED** — from Report a Problem, Home remained the selected tab; tapping it invoked an empty reselect listener and left the form open. |
| Reselect behavior | **PASS** — reselecting a tab now pops to that tab's root destination, with normal tab navigation as a fallback if the root is not on the back stack. |
| Physical-device smoke test | **PASS** — on `RZCY717AXGB`, opened Report a Problem, reselected Home, and returned to the student Home screen without a crash. |

## Student Profile tab synchronization — latest pass

| Check | Result |
| --- | --- |
| Profile tab mismatch | **REPRODUCED** — Profile content rendered while Home remained selected. |
| Selection synchronization fix | **IMPLEMENTED** — destination-driven selection now allows Material's navigation view to update its checked item without re-triggering navigation. |
| Android build, lint, and unit tests | **PASS** — `assembleDebug lintDebug testDebugUnitTest` completed with JDK 17; 6 tests passed, 0 failures/errors. |
| Latest APK install | **PASS** — installed with `adb install -r`; app data was preserved. |
| Notifications and complaint form | **PASS on preceding build for navigation smoke only** — both opened and exposed their expected controls; neither was rechecked after the tab patch. No notification state changed and no complaint was submitted. |
| Final Profile highlight and label visibility | **NOT TESTED** — the phone entered an active-call screen before post-fix visual confirmation; device interaction stopped. |
| Database writes, app-data clearing, deployment, or push | **NOT RUN** — none were performed. |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — all tasks completed with JDK 17. |

## Android sign-out — latest verification

| Check | Result |
| --- | --- |
| Sign-out failure reproduction | **CONFIRMED** — tapping Sign out emitted Firebase Auth sign-out events, but the app remained on Profile. The old handler toggled the RTDB connection and reset navigation to the same root graph; the active profile listener could also deliver a stale callback. |
| Sign-out flow fix | **IMPLEMENTED** — stop the profile listener before auth sign-out, remove other registered realtime listeners, clear the in-memory session, and navigate from the active role graph to Login. The RTDB connection is no longer taken offline/online during logout. |
| Stale profile callback guard | **IMPLEMENTED** — ignore profile snapshots once the authenticated Firebase user is absent or has changed. |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — all tasks completed using JDK 17. |
| Physical-device signed-out route | **PASS** — installed the updated APK on `RZCY717AXGB`; following the earlier reproduced sign-out, a fresh app launch displayed Login and the process remained active. |
| Authenticated post-fix button retest | **NOT RUN** — the reproduction signed out the available phone session; no credentials were used to sign back in. |

## Admin web login redesign — latest verification

| Check | Result |
| --- | --- |
| Web typecheck, ESLint, production build | **PASS** — all completed; Vite reported the existing large JavaScript chunk advisory. |
| Responsive layout | **PASS** — inspected at 360×800, 768×900, 1366×768, and 1920×1080. Left panel is hidden below 1024px; desktop proportions, 46px controls, and 420px form width are correct. No document overflow at these viewports after the fade-in. |
| Supplied UniFix logo | **PASS** — the provided artwork loads in the web login at all four viewports; Android login, splash, system splash, and launcher resources compile with the shared logo asset. |
| Login interactions | **PASS** — required and malformed-email inline validation, password visibility toggle, and `/forgot-password` route checked in browser. |
| Theme and motion | **PASS** — dark theme colors and reduced-motion setting inspected. |
| Existing Firebase sign-in, authorization, password reset, and deployment | **PRESERVED / NOT DEPLOYED** — no AuthContext, role/activation checks, route, or reset service was changed; no live sign-in or deployment was performed. |

## Cross-platform UI consistency pass — latest verification

| Check | Result |
| --- | --- |
| Android `assembleDebug lintDebug testDebugUnitTest` | **PASS** — Gradle ran with JDK 17; all three tasks completed. Unit tests: 6 passed, 0 failed. |
| Android device install and launch | **PASS** — updated APK installed with `adb install -r` on `RZCY717AXGB`; `com.unifix/.activities.MainActivity` remained foreground and no AndroidRuntime fatal error was captured. Existing app data was not cleared. |
| Web typecheck, ESLint, production build | **PASS** — all completed. Vite emitted its non-blocking >500 kB JavaScript chunk advisory. |
| Web login responsive layout | **PASS** — inspected at 360×800, 768×900, 1024×768, 1366×768, and 1920×1080. The story panel is hidden below 1024px; desktop split is 55/45; no horizontal or vertical page overflow was measured. |
| Web login interaction/accessibility checks | **PASS** — email/password autocomplete, 46px field controls and sign-in button, password show/hide, reduced-motion behavior, and dark theme rendering were checked in the local browser. |
| Android and protected web page-by-page runtime review | **NOT RUN** — the Android app was launched but its authenticated pages were not individually navigated. Protected web routes require an authorized admin session; only the public login page was visually inspected. |
| Firebase integration and deployment | **PRESERVED / NOT DEPLOYED** — UI changes did not alter Firebase authentication, role/isActive checks, database services, routes, or rules. No production sign-in, data mutation, or deployment was performed. |

Source coverage for this pass includes the shared Android palette/theme, authentication screens, student/admin/staff fragments, complaint and Lost & Found lists/details/workflows, account and catalog cards, and shared status/priority components; the Web admin shell, login, route pages, shared tables/forms/buttons/status/loading states, and theme tokens. The Android inventory contains 33 fragment classes. `ComingSoonFragment` and `FeaturePlaceholderFragment` remain previews, not implemented business screens. Source/build coverage is not a claim that every screen was visually exercised.

## Android profile photo — latest verification

| Check | Result |
| --- | --- |
| Android build, lint, and unit tests | **PASS** — `assembleDebug lintDebug testDebugUnitTest` with JDK 17; all 6 unit tests passed. |
| Updated APK installation | **PASS** — debug APK replaced the installed app on `RZCY717AXGB` without clearing app data. |
| App launch confirmation | **UNCONFIRMED** — Android accepted the start intent, but `MainActivity` was not foreground when checked. No fatal AndroidRuntime exception appeared in the captured logs; an interactive launch retry was not made. |
| Firebase static validation | **PASS** — 14/14 checks, including the dedicated owner-only profile image path. |
| Auth/Realtime Database emulator suite | **PASS** — 21/21 tests on `demo-unifix-campus`; profile image upload/read/replace/delete, cross-account/admin read denial, inactive-owner denial, invalid Base64, and size limit checked. |
| Profile screen image-picker interaction on device | **NOT RUN** — an authorized signed-in test account and a manual image selection are required. No production image or profile data was changed. |
| Firebase rules deployment | **NOT RUN** — `firebase/database.rules.json` is local only; production rules were not changed. |

## UniFix premium rebrand — final local verification

| Check | Result |
| --- | --- |
| Android Gradle version | **PASS** — Gradle 9.6.0 on Eclipse Temurin JDK 17.0.21. |
| Android `assembleDebug`, `lintDebug`, `testDebugUnitTest` | **PASS** — all tasks passed; 6 unit tests passed, 0 failures. A missing explicit parent in the night theme overlay was corrected before the successful run. |
| Web `npm run lint`, `npm run build` | **PASS** — build includes strict TypeScript checking; Vite reports a non-blocking 685 kB JavaScript chunk advisory. |
| Web route smoke test | **PASS** — authenticated Dashboard, complaints, complaint detail, maintenance staff, students, categories, item categories, locations, settings, profile, Lost & Found, feedback and reports rendered. No horizontal overflow was measured at desktop widths. |
| Web mobile checks | **PASS** — Lost & Found and Reports rendered at 360×800 without document overflow; complaint details rendered at 360px and 1366px without overflow. Earlier login checks covered 360, 768, 1024, 1366 and 1920px. |
| Android install and launch | **PASS** — latest APK installed to `RZCY717AXGB` without clearing app data; `MainActivity` stayed foreground and no fatal logs were captured after fixing the splash-to-AppCompat theme handoff. |
| Android page-by-page visual verification | **NOT RUN** — successful launch is not a claim that every Android screen was visually exercised. |
| Existing functionality and backend scope | **PRESERVED** — no Firebase rules/schema, auth/session logic, data services, photo handling, dependencies, or deployment configuration was changed for the rebrand. No writes or deployment were performed during browser checks. |
| About screen | **NOT APPLICABLE** — no About screen or route exists in the inspected source inventory. |

Web write actions (for example status changes, assignments, notifications and settings saves) were not submitted during visual verification. Live Firebase behavior was preserved but not comprehensively re-tested. The phone launch was verified, but a page-by-page screenshot walkthrough was not performed.

## Maintenance Staff Android UI refresh — local verification

| Check | Result |
| --- | --- |
| Android build | **PASS** — `assembleDebug` completed with JDK 17. |
| Android lint | **PASS** — `lintDebug` completed; warnings remain in the project lint report. |
| Android unit tests | **PASS** — `testDebugUnitTest` completed successfully. |
| Staff screen visual walkthrough | **NOT RUN** — no Android device was connected during this pass. |
| Install and Logcat | **NOT RUN** — no Android device was connected during this pass. |
| Firebase behavior | **PRESERVED / NOT LIVE-RETESTED** — Staff UI changes keep existing repositories, authorization checks, RTDB paths, and mutation flows; no Firebase rules or data were changed. |

## Admin Android UI redesign — local verification

| Check | Result |
| --- | --- |
| Android build | **PASS** — `assembleDebug` completed with JDK 17. |
| Android lint | **PASS** — `lintDebug` completed; warnings remain in the project lint report. |
| Android unit tests | **PASS** — `testDebugUnitTest` completed successfully. |
| Admin screens on device | **NOT RUN** — no Android device was connected during this pass. |
| Install and Logcat | **NOT RUN** — no Android device was connected during this pass. |
| Backend and navigation scope | **PRESERVED / NOT LIVE-RETESTED** — no Firebase rules, paths, or schema changed; existing role checks, listeners, and actions remain in their current flows. |

## Admin Web layout refresh — current batch

| Check | Result |
| --- | --- |
| Web strict typecheck | **PASS** — `npm run typecheck` completed as part of the production build. |
| Web lint | **PASS** — `npm run lint` completed. |
| Web production build | **PASS** — `npm run build` produced `admin-web/dist`; Vite reports a non-blocking 686.31 kB minified JavaScript chunk advisory. |
| Web automated tests | **NOT RUN** — `package.json` does not define a test script. |
| Responsive dashboard | **PASS** — browser checks at 360, 768, 1024, and 1440px reported no horizontal document or main-content overflow. |
| Admin route smoke checks | **PASS** — Dashboard, Complaints, Lost & Found, Feedback, Students, Maintenance Staff, Categories, Item Categories, Locations, Reports, Settings, and Profile rendered at 360px with no horizontal overflow. |
| Complaint detail and Claims navigation | **PASS** — a real local complaint detail rendered at 360px; the dashboard pending-claims action selected the existing Lost & Found Claims tab. No write actions were submitted. |
| Dark theme | **PASS / LIMITED** — dashboard theme toggle applied the dark background and readable title color; other routes were not individually inspected in dark mode. |
| Browser console | **PASS** — no console errors during the authenticated route smoke pass. |
| Android build/device checks | **NOT RUN IN THIS WEB BATCH** — the immediately preceding Android UI batch had passed JDK 17 build, lint, and unit tests; no Android files changed here. |
| Firebase/backend boundary | **PRESERVED** — no schema, rules, auth/session logic, listeners, or data services changed; no Firebase writes, deployment, or app-data clearing occurred. |
| Login, Forgot password, Unauthorized, dialogs, and mutation flows | **NOT TESTED** — browser remained authenticated; these states were not entered and no write operations were triggered. |

## Post-Web Android install and final check

| Check | Result |
| --- | --- |
| JDK and Android build | **PASS** — JDK 17.0.21 selected explicitly; `assembleDebug` succeeded. |
| Device and install | **PASS** — authorized `SM_S931B` (`RZCY717AXGB`) detected; `adb install -r` succeeded without clearing app data. |
| App launch | **PASS** — `com.unifix/.activities.MainActivity` is the top resumed activity and process PID is present. |
| Fatal Logcat check | **PASS** — 0 matching fatal/crash entries in the captured recent log sample. |
| Android lint | **PASS** — `lintDebug` completed. |
| Android unit tests | **PASS** — 6 tests, 0 failures, 0 errors. |
| Device screen walkthrough and role actions | **NOT RUN** — the app was installed and launched; no account sign-in or data-mutating workflow was exercised. |
| Firebase data/rules and deployment | **NOT RUN** — no Firebase writes or rule changes, deployment, app-data clearing, or push occurred. |

## Phase 11 integration — latest local verification

| Check | Result |
| --- | --- |
| Android build, lint, and unit tests | **PASS** — `assembleDebug lintDebug testDebugUnitTest` passed with JDK 17; 6 unit tests, 0 failures/errors. |
| Android install and app data | **PASS** — latest APK installed with `adb install -r`; existing app data was preserved. |
| Profile tab highlight and bottom-nav labels | **NOT TESTED** — final device interaction was stopped because the phone showed an active-call screen. |
| Web strict typecheck and production build | **PASS** — `npm run build` includes `tsc --noEmit`; Vite completed with a non-blocking large-bundle advisory. |
| Web lint | **PASS** — `npm run lint` completed successfully. |
| Firebase static validation | **PASS** — 14 checks, 0 failures. |
| Firebase Auth/Realtime Database emulator suite | **PASS** — 21 tests, 0 failures on demo project `demo-unifix-campus`. The existing JDK 26 was selected only for the emulator process because Firebase CLI requires Java 21 or newer; Android builds remain on JDK 17. |
| Web automated test script | **NOT AVAILABLE** — `admin-web/package.json` defines no test script. |
| Live Firebase, rules publication, deployment, app-data clearing, or push | **NOT RUN** — production and existing app data were left untouched. |

Phase 11 remains in progress pending the final phone UI check and any authorized live-account validation. Phase 12 deployment has not started.

## Complaint isolation, icon, and Admin QR login — current request

| Check | Result |
| --- | --- |
| Complaint receipt write-path review | **PASS** — Android and Web receipt handlers update Lost & Found/custody/history and intended notifications, not complaints or student complaint indexes. Existing list reads are UID-indexed; new ownership/type and stale-session guards are in place. |
| Actual cross-account complaint data reproduction and wrong-record paths | **NOT TESTED** — no production database access or records were used; no incorrect paths can be identified from local code alone. |
| Icon asset integrity | **PASS** — Android launcher and Web Apple touch icon files are byte-identical to the existing `design/unifix-symbol.png`; no redraw/crop was applied. |
| Android JDK 17 build, lint, unit tests | **PASS** — `assembleDebug lintDebug testDebugUnitTest`; full JDK `javac` and `jlink` verified; 12 tests, 0 failures/errors. |
| Web lint, typecheck, tests, production build | **PASS** — all commands passed; 4 matching tests and 8 QR/session-rules tests passed. Vite emitted the existing large-bundle advisory (722 kB minified JS). |
| Firebase static configuration/rules validation | **PASS** — 14 checks, 0 failures. QR sessions and rate-limit paths are locally explicitly denied to clients. |
| QR UI local browser smoke check | **PASS (limited)** — Email is initially selected and QR tab renders; without deployed Netlify Functions the local QR request correctly reports the service unavailable. |
| QR success/reject/expiry/reuse/wrong-code/unauthorized unit scenarios | **PASS (unit only)** — covered by injected fake Auth/RTDB tests, including student/inactive-admin denial and a single custom-token delivery under concurrent polling. |
| Netlify deployed function exchange and real Firebase role checks | **NOT TESTED** — no Netlify secrets/site URL are configured and no deployment was run. |
| Android phone install, scan, approval, app restart, Logcat | **NOT TESTED** — phone not connected; install deferred until user connects it. |
| Rules publication, production records, app-data clearing | **NOT RUN** — local rules only; no live data was read or changed. |

## Admin Web profile photo parity — current change

| Check | Result |
| --- | --- |
| Admin Profile page photo picker and preview | **PASS (build verified)** — added to the existing Admin-only profile route; reads the authenticated user's own image and updates the preview after Firebase confirms a save. |
| Storage path and policy | **PASS (static)** — uses the existing `profileImages/{uid}` schema and owner-only RTDB rules; no rules/schema changes, Storage, Firestore, or live records. |
| Image conversion | **PASS (unit coverage)** — JPEG output uses EXIF-aware decoding, maximum 512px dimensions, and a 200 KiB limit compatible with existing Android/profile rules. |
| Web lint, strict typecheck, tests, production build | **PASS** — 4 matching tests, 8 QR tests, and 4 image-dimension tests passed. Vite emitted a non-blocking 728 kB minified-bundle advisory. |
| Firebase static validation | **PASS** — 14 checks, 0 failures; existing owner-only profile-photo rules remain valid. |
| Authenticated browser upload/readback | **NOT TESTED** — no test admin account or live Firebase write was used. |

## Admin profile email and theme-ready Web logos — current change

| Check | Result |
| --- | --- |
| Admin profile and account-menu email source | **PASS (code/build)** — uses the current Firebase Auth user's email and remains read-only; no RTDB profile email is modified. |
| Web logo transparency | **PASS (asset)** — public sidebar/mobile and login logos contain transparent pixels; app icons, favicon, and Apple touch icon were not changed. |
| Authenticated profile and system/light/dark visual checks | **NOT TESTED** — no authorized Web session is available. |
