# UniFix System Architecture

## Overview

UniFix has native Android and web admin clients backed by one Firebase project. It uses Authentication, Realtime Database, and Hosting, with local Auth/Database/Hosting emulators where needed.

```mermaid
flowchart TB
    AND["Android app\nJava + XML"]
    WEB["Admin web\nReact + TypeScript"]
    AUTH["Firebase Authentication"]
    RTDB["Firebase Realtime Database\nDeny-by-default rules"]
    HOST["Web hosting\nadmin-web/dist"]
    NETLIFY["Netlify Functions\nFirebase Admin SDK"]
    EMU["Local Emulator Suite\nAuth + Database + Hosting"]
    AND --> AUTH
    AND --> RTDB
    WEB --> AUTH
    WEB --> RTDB
    WEB --> NETLIFY
    AND --> NETLIFY
    NETLIFY --> AUTH
    NETLIFY --> RTDB
    HOST -. serves .-> WEB
    EMU -. local development .-> AUTH
    EMU -. local development .-> RTDB
```

**Explicit exclusions:** Firebase Storage, Cloud Firestore, Firebase Cloud Functions, and alternate file-storage providers. The optional admin web QR sign-in uses Netlify Functions only to issue a short-lived Firebase custom token; the Firebase Admin SDK credentials stay in Netlify's server environment. Photos are compressed JPEGs encoded as Base64 under per-record `images/` and `imageThumbs/` RTDB paths, written atomically with their complaint or Lost & Found record. Rules deny reads at those collection parents and authorize each photo by ownership, assignment, role, and category privacy.

## Technology

| Layer | Implementation |
| --- | --- |
| Android | Java, XML, AndroidX, View Binding, Material components, Navigation foundation |
| Web | React, Vite, strict TypeScript, Tailwind CSS v4, React Router |
| Firebase web packages | Scoped `@firebase/app`, `@firebase/auth`, `@firebase/database` modules |
| Database | Firebase Realtime Database JSON tree and security rules |
| Hosting | Firebase Hosting, static output `admin-web/dist`, SPA fallback |
| Admin QR sign-in | Netlify Functions + server-only Firebase Admin SDK; no credentials in the browser or RTDB |
| Local tests | Firebase Auth and Realtime Database emulators; rule tests use the RTDB emulator REST API |

## Complaint lifecycle

```mermaid
stateDiagram-v2
    [*] --> submitted
    submitted --> under_review : Admin reviews
    under_review --> assigned : Admin verifies and assigns active staff
    under_review --> rejected : Admin rejects with reason
    assigned --> assigned : Admin reassigns staff
    in_progress --> assigned : Admin reassigns staff; acceptance cleared
    assigned --> in_progress : Assigned staff accepts and starts
    in_progress --> in_progress : Staff posts progress notes
    in_progress --> resolved : Staff provides mandatory resolution notes
    resolved --> closed : Admin closes
```

The rule set validates who can make each transition. Complaint updates are append-only text entries. Each update uses one atomic multi-location write for the complaint, history, boolean indexes, student notification, and commit pointer.

## Database consistency and access patterns

- Student lists query `studentComplaints/{uid}`; students read only their own complaint details, history, and notifications.
- Staff lists query `staffAssignments/{staffUid}`; staff can read and update only work assigned to their UID.
- Staff screens attach complaint listeners only for IDs in their assignment index and detach them when an assignment is removed or the screen exits. Acceptance writes `acceptedAt` and `updatedAt` only; work start, progress, and resolution writes update the complaint, append-only history, student index, notification, and commit pointer atomically.
- Staff detail rendering excludes student name, UID, and academic fields. Progress entries are append-only (10–500 characters); resolution notes are 20–1,000 characters.
- Admin reads are role- and active-account-gated.
- Cross-node complaint changes use atomic RTDB multi-location updates. `complaintRefs/{reference}` is a create-only mapping that guarantees reference uniqueness; the legacy sequence counter is not used.
- `complaintCommits/{complaintId}` records the latest history and notification IDs. This secured pointer is needed because RTDB rules cannot count arbitrary dynamic child additions, and it lets rules reject stale writes without introducing a paid backend.
- Use server timestamps, the declared `.indexOn` fields, limited queries, and listener cleanup.
- Android photo selection uses `TakePicture` with FileProvider or the system Photo Picker; EXIF orientation, resizing, JPEG compression, and thumbnail generation run off the main thread. The UI loads full images only from detail/match views and loads thumbnails for visible Lost & Found rows.
- `claims/{foundItemId}/{claimantUid}` stores text evidence privately. Only the claimant and an active admin can read it.
- Android and the Admin Web profile page store the signed-in user's compressed profile photo separately under `profileImages/{uid}`; clients cannot read another user's photo.
- Android Lost & Found uses distinct report, success, browse, My Reports, details, matches, claim, and verification-request destinations. Browse and student-owned report queries are bounded; active catalog changes are observed for filters and forms.
- Student match and request lists start from `userMatches/{uid}` and then read only the referenced `itemMatches` and the claimant's own `claims` paths. Students never create or decide matches. The UI shows an honest empty state until admin-provided match data exists; end-to-end admin matching is not claimed.
- Students may claim any open Found item not reported by themselves; a match is optional. Creation atomically writes the private claim and `myClaims/{uid}/{foundItemId}` index, and the UI confirms success only after the server write. An existing claim is not overwritten. While status is `more_evidence`, the claimant may update only `additionalEvidence`; students never write claim decisions, return state, or winner fields.
- Root rules are deny-by-default. Authentication alone does not grant application access: user profiles must be active and have an approved role.
- The Android admin dashboard shares one live read of the complaints collection to derive counts and its recent/review/assignment lists. This keeps those dashboard views consistent but loads the whole collection into the client; it is an explicit scale limit. The separate admin complaint list and detail screens attach their own listeners while open.
- Admin actions write `auditLogs` records atomically with the related update where applicable. These are client-written and not tamper-proof against a privileged administrator.

## Firebase initialization

Android initialization is centralized in `FirebaseServices`; Auth and RTDB use the existing registered Android app (`com.unifix`) and supplied RTDB URL. Web initialization is centralized in `admin-web/src/config/firebase.ts`; local settings are read from ignored environment configuration. Both clients target `unifix-da87c`. The downloaded `google-services.json` is preserved and not manually edited.

No live rules deployment, Hosting deployment, new Firebase project, app registration, or billing change is part of this phase.

## Source organization

```text
android-app/app/src/main/java/com/unifix/
  activities/ adapters/ constants/ fragments/ models/
  repositories/ services/ ui/ utils/ validation/
admin-web/src/
  components/ config/ constants/ hooks/ layouts/ pages/
  services/ styles/ types/ utils/
firebase/
  database.rules.json seed/ tests/
```

Android student reports include compressed photos in the same atomic writes as their metadata. Found reports require a photo; Lost reports may omit it. Student item categories are read live from `itemCategories`, and admins manage complaint categories, item categories, and campus locations in Android.

Local build, lint, unit-test, and emulator results are recorded in `TEST_REPORT.md`; manual role-based UI checks require authorized test accounts.
