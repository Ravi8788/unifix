# UniFix Development Progress

## Phase status

| Phase | Scope | Status |
| --- | --- | --- |
| Phase 1 | Environment, monorepo, launchable client shells, documentation, baseline builds | Completed |
| Phase 2 | Android and web design foundations and responsive previews | Completed |
| Phase 3 | Firebase Auth/RTDB configuration, text-only models/rules, emulator tests, and docs | Completed |
| Phase 4 | Android authentication/profile flows and web active-admin access | Implemented; live-account UI smoke test pending |
| Phases 5–12 | Student/admin/staff workflows, Lost & Found, reporting, integration, and deployment | Not started |

## Phase 3 decisions

- Android package `com.unifix` matches the existing Firebase Android registration. Android and web target project `unifix-da87c`.
- The existing Groovy Gradle configuration is retained, with Google Services plugin `4.6.0`, Firebase BoM `35.3.0`, and Auth/Realtime Database dependencies.
- Email/Password Authentication is enabled per user confirmation. No credentials were provided for a real sign-in test.
- Android and web target the existing project `unifix-da87c`; the downloaded `google-services.json` is preserved.
- Firebase Storage and image/photo upload functionality are removed; no paid services or alternative storage are introduced.
- The complaint schema uses the approved fields, priorities `low|medium|high`, existing status lifecycle, and text-only history.
- Lost & Found reporting and ownership verification are text-only; verification evidence has its own private RTDB path.
- Firebase rules and emulator tests are local preparations only; no production rules or Hosting deployment was performed.

## Completed Phase 3 foundation

- [x] Removed Firebase Storage/Firestore/Analytics dependencies, imports, emulator configuration, rules, upload UI, strings, and settings.
- [x] Confirmed `com.unifix` matches the existing Android Firebase registration.
- [x] Added matching exact-field Android and TypeScript complaint/history models and aligned the RTDB rules.
- [x] Added private, text-only Lost & Found ownership evidence and active-account/role/ownership checks.
- [x] Added Auth + RTDB emulator integration/security tests; all 8 passed.
- [x] Ran Firebase static validation (13 checks), Android build/lint/unit-test tasks with JDK 17, and web typecheck/lint/build.
- [x] Updated requirements, architecture, schema, design, progress, test, environment, and README documentation.

## Phase 4 implementation

- [x] Android splash/session checks, role routing, student registration, sign-in, password reset, and missing-profile recovery.
- [x] Android profile viewing/editing, active-account checks, listener cleanup, online write checks, and logout/session cleanup.
- [x] Web session restoration, active-admin-only routes, login, reset, unauthorized state, and logout.
- [x] Added friendly authentication/database errors and emulator coverage for student, provisioned admin, and provisioned staff profile access.
- [x] Android `assembleDebug`, `lintDebug`, and `testDebugUnitTest` passed with JDK 17; web typecheck, ESLint, and production build passed.
- [x] Firebase static validation passed 13/13 checks; Auth/RTDB emulator tests passed 8/8.
- [ ] Live Android and web sign-in with provisioned campus accounts remains unverified: no test credentials were supplied and no Android device is attached.

## Phase 1 and 2 foundations

- Android Java/XML project uses View Binding, AndroidX, Material components, ConstraintLayout, RecyclerView, and Navigation foundations.
- Web uses React, Vite, strict TypeScript, Tailwind CSS v4, React Router, Lucide icons, and ESLint.
- The original synopsis PDF is preserved.
- The design system and responsive web shell are documented in `DESIGN_SYSTEM.md`.

Do not start Phase 5 or deploy without approval. Complete the live-account UI smoke test when suitable test accounts and an Android device are available.

Future photograph uploads require a separate explicit architecture decision and must not be reintroduced by later phase work by default.
