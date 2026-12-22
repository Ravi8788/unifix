# UniFix System Architecture

## Overview

UniFix has native Android and web admin clients backed by one Firebase project. It uses Authentication, Realtime Database, and Hosting, with local Auth/Database/Hosting emulators where needed.

```mermaid
flowchart TB
    AND["Android app\nJava + XML"]
    WEB["Admin web\nReact + TypeScript"]
    AUTH["Firebase Authentication"]
    RTDB["Firebase Realtime Database\nDeny-by-default rules"]
    HOST["Firebase Hosting\nadmin-web/dist"]
    EMU["Local Emulator Suite\nAuth + Database + Hosting"]
    AND --> AUTH
    AND --> RTDB
    WEB --> AUTH
    WEB --> RTDB
    HOST -. serves .-> WEB
    EMU -. local development .-> AUTH
    EMU -. local development .-> RTDB
```

**Explicit exclusions:** Firebase Storage, Cloud Firestore, Cloud Functions requiring billing, paid services, and alternate file-storage providers. No image or binary data is stored in RTDB; photograph upload is future scope.

## Technology

| Layer | Implementation |
| --- | --- |
| Android | Java, XML, AndroidX, View Binding, Material components, Navigation foundation |
| Web | React, Vite, strict TypeScript, Tailwind CSS v4, React Router |
| Firebase web packages | Scoped `@firebase/app`, `@firebase/auth`, `@firebase/database` modules |
| Database | Firebase Realtime Database JSON tree and security rules |
| Hosting | Firebase Hosting, static output `admin-web/dist`, SPA fallback |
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
- Admin reads are role- and active-account-gated.
- Cross-node complaint changes use atomic RTDB multi-location updates. `complaintRefs/{reference}` is a create-only mapping that guarantees reference uniqueness; the legacy sequence counter is not used.
- `complaintCommits/{complaintId}` records the latest history and notification IDs. This secured pointer is needed because RTDB rules cannot count arbitrary dynamic child additions, and it lets rules reject stale writes without introducing a paid backend.
- Use server timestamps, the declared `.indexOn` fields, limited queries, and listener cleanup.
- `claims/{foundItemId}/{claimantUid}` stores text evidence privately. Only the claimant and an active admin can read it.
- Root rules are deny-by-default. Authentication alone does not grant application access: user profiles must be active and have an approved role.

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

Phase 4 implements Android student registration/login, splash session/profile checks, role routing, profile editing, and web active-admin authentication. Local Android/web builds and Auth/RTDB emulator checks pass. Live role-flow UI checks remain pending test accounts and an attached Android device. Complaint, reporting, Lost & Found, and full role dashboards remain later-phase workflows.
