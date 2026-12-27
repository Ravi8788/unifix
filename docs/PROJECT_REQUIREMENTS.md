# UniFix Project Requirements

This document summarizes the goals of the original `synopsis final .pdf` and the approved implementation decisions.

## Original synopsis goals

UniFix is a campus issue reporting and resolution system with student, administrator, and maintenance-staff roles; complaint routing and status tracking; and Lost & Found reporting and matching. It uses a native Android application and an admin-only web panel.

## Architecture and policy

- Android: Java, XML, Material 3, one application for students, admins, and staff.
- Web: React, Vite, TypeScript, Tailwind CSS, administrator access only.
- Backend: Firebase Authentication (Email/Password), Realtime Database, Hosting, and local emulators.
- Billing: Firebase Spark only. No Firebase Storage, Cloud Firestore, Cloud Functions requiring billing, FCM, SMS, paid services, or alternate file storage.
- Photos: one required JPEG photo per complaint and found report; lost reports may include one. Use Android camera/gallery pickers, resize to a 1,024px longest side, compress to about 150 KB (reject above 200 KB), and store Base64 under `images/` in Realtime Database. Never put image data in public records. Firebase Storage remains excluded.
- Preserve the existing package `com.unifix`, Gradle configuration, theme, components, layouts, and Firebase configuration. Android and web use project `unifix-da87c`.
- No deployment or billing change without explicit approval.
- Admin Web may offer a second QR sign-in using short-lived Netlify Functions and Firebase Admin custom tokens; Android approval requires a current active-admin Firebase session. Tokens, passwords, ID tokens, and refresh tokens are never placed in RTDB or QR content.

## Roles and identity

- **Student:** authenticated self-registration, complaint reporting/tracking, notifications, feedback, and Lost & Found reports with optional Lost photos and required Found photos.
- **Administrator:** review, reject, assign/reassign, and close complaints; manage campus data and Lost & Found.
- **Maintenance staff:** see assigned work, accept/start work, submit text progress notes, and resolve work with mandatory notes.
- Passwords are managed only by Firebase Authentication. User profiles use `uid`, `name`, `email`, optional `phone`, `role`, optional academic/contact fields, `isActive`, `createdAt`, and `updatedAt`.
- Public registration always creates an active student. Admin/staff accounts are created in Firebase Console Authentication, then provisioned manually under `users/{uid}` in Realtime Database.

## Complaints and database

Realtime Database is the only application database. The approved paths and security rules are described in [`DATABASE_SCHEMA.md`](DATABASE_SCHEMA.md).

Complaint fields are exactly: `complaintId`, `complaintReference`, `studentId`, `studentName`, `title`, `description`, `categoryId`, `locationId`, `priority`, `status`, `assignedStaffId`, `assignedStaffName`, `createdAt`, `updatedAt`, `reviewedAt`, `verifiedAt`, `verifiedBy`, `assignedAt`, `acceptedAt`, `resolvedAt`, `closedAt`, `rejectedAt`, `rejectedBy`, `rejectionReason`, and `resolutionNotes`.

Priorities are `low`, `medium`, `high`. Status values are `submitted`, `under_review`, `assigned`, `in_progress`, `resolved`, `closed`, and `rejected`. The only transitions are student creation to `submitted`; admin `submitted` to `under_review`, `under_review` to `rejected` with a reason or to `assigned` with verification and active staff; admin reassignment from `assigned` or `in_progress` to `assigned`; assigned staff `assigned` to `in_progress` and `in_progress` to `resolved` with mandatory resolution notes; and admin `resolved` to `closed`. No reopening is allowed.

`complaintUpdates` is append-only text history. Every complaint state change is atomic across complaint data, history, student/staff boolean indexes, a student notification, a unique reference mapping, and the secured commit pointer. Server timestamps and current-data checks reject stale writes.

## Lost & Found

Lost and Found reports use separate student screens, active `itemCategories` and `locations`, public descriptions, event date/time, and the existing stable `itemCategory` field. One compressed Base64 photo is required for Found and optional for Lost; photo data is stored separately from reports. Browse and My Reports use bounded queries, and details load full photos only when opened. Legacy reports retain their original category IDs/names.

Students only read matches referenced by `userMatches/{uid}` and `itemMatches`; they do not create or decide matches. With no admin-provided match data, the app shows a true empty state and does not claim matching works end-to-end. A student may make one private text-evidence claim for any open Found item not reported by them; no match is required. The claim and `myClaims/{uid}/{foundItemId}` index are written atomically, and duplicate claims are not overwritten. A claimant may update only `additionalEvidence` while the claim status is `more_evidence`; claim evidence is visible only to its claimant and active admins. Identity-card and wallet photos remain private to their reporter and admins.

## Security and operations

- RTDB rules deny access at the root and enforce authenticated identity, active state, role, ownership, assignment, field validation, and permitted transitions.
- Users can edit only their name, phone, and department; role, active state, email, and other protected fields are not self-editable.
- Use indexed scoped queries, atomic multi-location updates, server timestamps, and listener cleanup. Do not enable database disk persistence.
- Production resources remain unchanged until explicitly approved. Spark constraints are not grounds for weakening security.

## Phase boundary

The Android student Lost & Found reporting, browse, details, matches, claim, and request screens are implemented without starting additional admin, staff, or web phases. Further project phases remain future scope and require approval. The broader project still requires authorized interactive account testing before relying on live behavior. Do not deploy rules, submit test data to production, or begin another project phase without approval.
