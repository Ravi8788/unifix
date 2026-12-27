# UniFix Environment Setup

## Verified Windows toolchain

| Component | Verified value |
| --- | --- |
| JDK / `javac` | Eclipse Temurin `17.0.21.1` |
| `JAVA_HOME` | `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot` |
| `ANDROID_HOME` | `C:\Users\ravir\AppData\Local\Android\Sdk` |
| Platform-Tools | ADB `1.0.41`, package `37.0.3-16887417` |
| SDK platform / Build-Tools | `android-37.0` / `36.0.0` |
| Node.js / npm | `v24.18.0` / `11.16.0` |
| Git / Firebase CLI | `2.55.0.windows.3` / `15.30.2` |

JDK 26 may be present on `PATH`. Do not use it for Android Gradle builds; set JDK 17 explicitly. No system-wide changes are required.

### Android Studio Gradle JDK

If Studio reports that `jlink.exe` is missing under a VS Code extension path such as
`...\redhat.java-...\jre\25...\bin`, Gradle is configured to use that incomplete extension
runtime. Select the installed JDK 17 for the project instead:

1. Open **File > Settings > Build, Execution, Deployment > Build Tools > Gradle**.
2. Set **Gradle JDK** to **Add JDK** / **Download JDK** > **Add JDK** (wording depends on Studio version).
3. Select `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`.
4. Click **Apply**, **OK**, and sync the project.

Verify that this file exists:
`C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot\bin\jlink.exe`.
Do not select the VS Code extension's JRE or JDK 26 for Android Gradle. This setting is
per-IDE/project and does not require changing system-wide environment variables.

## Android

The existing Gradle configuration uses Groovy, AGP `9.5.3`, Gradle `9.6.0`, compile/target SDK 37, and minimum SDK 24. Android Gradle uses JDK 17:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\android-app\gradlew.bat -p .\android-app --version
.\android-app\gradlew.bat -p .\android-app assembleDebug
.\android-app\gradlew.bat -p .\android-app lintDebug
.\android-app\gradlew.bat -p .\android-app testDebugUnitTest
```

`android-app/local.properties` points to the installed SDK and is ignored by Git. The downloaded `android-app/app/google-services.json` registers `com.unifix`, matching `applicationId`; preserve it and do not manually edit or commit it.

## Web

From `admin-web/`, install the lockfile and run checks:

```powershell
npm ci
npm run typecheck
npm run lint
npm run build
```

Firebase modules are scoped to App, Auth, and Realtime Database. Hosting uses the built `admin-web/dist` output.

### Netlify preview hosting

The repository-root `netlify.toml` builds from `admin-web/`, publishes `dist/`, and rewrites client-side routes to `index.html`. Set these build environment variables in Netlify's site settings; use the existing Firebase project's web app values and do not commit them:

- `VITE_FIREBASE_API_KEY`
- `VITE_FIREBASE_AUTH_DOMAIN`
- `VITE_FIREBASE_DATABASE_URL`
- `VITE_FIREBASE_PROJECT_ID`
- `VITE_FIREBASE_MESSAGING_SENDER_ID`
- `VITE_FIREBASE_APP_ID`
- `VITE_USE_FIREBASE_EMULATORS=false`

After Netlify assigns the site hostname, add that hostname under Firebase Authentication's authorized domains. No Firebase Hosting deployment is configured or triggered.

Firebase web configuration is public client configuration and is embedded in the browser bundle. `netlify.toml` omits only those six `VITE_FIREBASE_*` config-variable names from Netlify's secret-value scan; secret scanning remains enabled for all other values. Do not mark passwords, service-account credentials, or private keys as public or add them to this allowlist.

### Optional admin QR sign-in on Netlify

The repository config builds from `admin-web/`, publishes `dist/`, and bundles functions from `admin-web/netlify/functions/` on Node.js 22. The web client calls same-origin `/.netlify/functions/qr-session-*` endpoints. Before a Netlify deploy, set these values in the Netlify site dashboard (Production and any preview contexts that will be used):

- `FIREBASE_DATABASE_URL`: the existing project's exact Realtime Database URL.
- `FIREBASE_SERVICE_ACCOUNT`: service-account JSON, entered only in Netlify's server environment as the user-provided secret. Do not add it to `.env`, a source file, a `VITE_` variable, or chat.

The functions reject QR approvals unless the Firebase ID token belongs to an active `admin` profile. The RTDB rules deny client read/write access to the function-only session and rate-limit paths. Review and publish the local `firebase/database.rules.json` changes yourself before enabling QR login against a live database; no rules or hosting deployment has been run from this workspace.

After Netlify assigns the site's HTTPS hostname, set `qrLoginFunctionsBaseUrl=https://<site-host>/.netlify/functions` in the ignored `android-app/local.properties`, then rebuild/install the Android app. The property is local and must not be committed. Deploy the site through Netlify so its configured functions directory is included; the Vite production bundle alone does not include the functions. No Netlify deployment or live token exchange has been tested.

## Firebase

The Firebase project `unifix-da87c` and Android app registration already exist. Email/Password Authentication is enabled per user confirmation. Android and web use the same project and Realtime Database; do not create another project/app or add Firestore.

The web app reads the project configuration and exact RTDB URL from ignored local environment settings. `admin-web/.env.example` documents the required variable names; never commit `.env.local`, `.firebaserc`, service account files, or downloaded Firebase configuration.

For a local web session against the Auth and Realtime Database emulators, set `VITE_USE_FIREBASE_EMULATORS=true` in the dev server environment and use demo-only Firebase config values for `demo-unifix-campus`. This switch is ignored by production builds and the default remains `false`. Emulator connections use `127.0.0.1:9099` and `127.0.0.1:9000`; never point emulator testing at production data.

### Console setup

1. In **Build > Authentication > Sign-in method**, confirm Email/Password remains enabled.
2. In **Build > Realtime Database**, use the existing database if present. If creating it, select an appropriate region and start in **locked mode**. Do not use public test rules.
3. Keep the Firebase project on Spark. Do not enable Blaze or billing.
4. Firebase Storage is intentionally not configured or used. Approved photos are compressed Base64 values in protected Realtime Database image paths.
5. Review and explicitly approve any live rules or Hosting deployment. No deployment is automatic.

### Provision administrator and staff accounts

Public registration creates student profiles only. To provision a privileged account:

1. In the existing `unifix-da87c` project, open **Authentication > Users > Add user** and create the account with its email and an initial password.
2. Copy the generated UID. In **Realtime Database > Data**, manually create `users/{uid}` with `uid`, `name`, `email`, `role`, `isActive`, `createdAt`, and `updatedAt`; add `phone`, `department`, `rollNumber`, `academicYear`, and `specialization` when applicable. Set `uid` to the exact Auth UID, `email` to the Authentication email, `role` to `admin` or `staff`, and `isActive` to `true`. Use the current epoch time in milliseconds for both timestamps.

Never put passwords in Realtime Database. App clients cannot create privileged profiles or change their role/active state.

### Local emulator rule tests

The root `firebase.json` configures Auth, Realtime Database, and Hosting emulators only. The rule tests use a demo project and the RTDB emulator REST interface:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-26.0.2.1'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
firebase emulators:exec --only auth,database --project demo-unifix-campus "npm --prefix firebase run test:rules"
```

The Firebase CLI emulator runtime may need Java 21 or newer; use that JDK only for Firebase CLI. Continue to use JDK 17 explicitly for Android Gradle.

The Android and web SDKs do not enable Realtime Database disk persistence. Android profile listeners are removed on screen exit and logout; logout also clears the in-memory session and pending writes.
