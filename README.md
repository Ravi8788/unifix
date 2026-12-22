# UniFix

UniFix is a campus issue reporting and resolution project based on the original synopsis in [`synopsis final .pdf`](<./synopsis final .pdf>). The synopsis's campus complaints, maintenance, and Lost & Found goals are retained, with implementation decisions documented in [`docs/PROJECT_REQUIREMENTS.md`](docs/PROJECT_REQUIREMENTS.md).

## Approved architecture

- Native Android client: Java, XML, AndroidX, and Material components; application ID `com.unifix`.
- Admin web client: React, Vite, strict TypeScript, Tailwind CSS v4, and React Router.
- Firebase services: Authentication, Realtime Database, Hosting, and local emulators only.
- Firebase Spark plan: **no Firebase Storage, Cloud Firestore, paid services, Cloud Functions, or alternate file provider**.
- Complaint and Lost & Found records use text descriptions. Photograph upload is future scope and is not part of this implementation.
- Firebase Hosting serves `admin-web/dist`.

The existing Android registration and web configuration target the same project `unifix-da87c` and Realtime Database URL. The downloaded `google-services.json` is preserved; never commit it or ignored local environment files. Phase 4 uses Email/Password authentication, student-only public registration, and active-admin web access. Privileged profiles are provisioned manually; see [`docs/ENVIRONMENT_SETUP.md`](docs/ENVIRONMENT_SETUP.md). No live Firebase rules or Hosting deployment was performed.

## Repository

```text
android-app/     Native Java/XML Android application
admin-web/       React, Vite, TypeScript, and Tailwind admin shell
firebase/        Realtime Database rules, emulator seed, and tests
docs/            Requirements, architecture, schema, design, progress, and reports
shared/          Shared schema constants
synopsis final .pdf
```

## Run locally

### Android

Use JDK 17 explicitly for all Gradle commands:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\android-app\gradlew.bat -p .\android-app --version
.\android-app\gradlew.bat -p .\android-app assembleDebug
.\android-app\gradlew.bat -p .\android-app lintDebug
.\android-app\gradlew.bat -p .\android-app testDebugUnitTest
```

Android SDK location is stored in ignored `android-app/local.properties`; see [`docs/ENVIRONMENT_SETUP.md`](docs/ENVIRONMENT_SETUP.md).

### Web

```powershell
Set-Location .\admin-web
npm ci
npm run typecheck
npm run lint
npm run build
```

The Web SDK is imported by product (`@firebase/app`, `@firebase/auth`, and `@firebase/database`); the umbrella `firebase` package is intentionally excluded so unused Firebase products are not installed.

### Firebase rules and emulators

```powershell
node .\firebase\tests\validate-config.mjs
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-26.0.2.1'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
firebase emulators:exec --only auth,database --project demo-unifix-campus "npm --prefix firebase run test:rules"
```

JDK 26 is only for the installed Firebase CLI emulator runtime; Android Gradle builds must use JDK 17. Emulator tests use a `demo-` project and do not contact production. Never deploy rules or Hosting without explicit approval.

## Project documentation

- [`docs/PROJECT_REQUIREMENTS.md`](docs/PROJECT_REQUIREMENTS.md)
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- [`docs/DATABASE_SCHEMA.md`](docs/DATABASE_SCHEMA.md)
- [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md)
- [`docs/DEVELOPMENT_PROGRESS.md`](docs/DEVELOPMENT_PROGRESS.md)
- [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md)
- [`docs/ENVIRONMENT_SETUP.md`](docs/ENVIRONMENT_SETUP.md)

Phases 1–3 are complete. Phase 4 authentication, profile/session handling, role routing, and active-admin web access are implemented and pass local builds and emulator checks. Live Android role-flow and same-admin web sign-in remain unverified without provisioned test credentials and an attached Android device. Complaint and Lost & Found workflows remain deferred to later approved phases.
