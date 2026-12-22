# UniFix Project Requirements

This document summarizes the goals of the original `synopsis final .pdf` and the approved implementation decisions.

## Original synopsis goals

UniFix is a campus issue reporting and resolution system with student, administrator, and maintenance-staff roles; complaint routing and status tracking; and Lost & Found reporting and matching. It uses a native Android application and an admin-only web panel.

## Architecture and policy

- Android: Java, XML, Material 3, one application for students, admins, and staff.
- Web: React, Vite, TypeScript, Tailwind CSS, administrator access only.
- Backend: Firebase Authentication (Email/Password), Realtime Database, Hosting, and local emulators.
- Billing: Firebase Spark only. No Firebase Storage, Cloud Firestore, Cloud Functions requiring billing, FCM, SMS, paid services, or alternate file storage.
- Images/files: no camera, gallery, upload, attachment, placeholder, Base64, or binary data. Photograph upload is future scope and requires explicit architecture approval.
- Preserve the existing package `com.unifix`, Gradle configuration, theme, components, layouts, and Firebase configuration. Android and web use project `unifix-da87c`.
- No deployment or billing change without explicit approval.

## Roles and identity

- **Student:** authenticated self-registration, complaint reporting/tracking, notifications, feedback, and text-only Lost & Found reports.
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

Lost/found reports use item name, category, detailed text, location, and lost/found time. Matching is rule-based on name, category, location, date proximity, and description keywords. Private ownership evidence is text-only under `claims/{foundItemId}/{claimantUid}`. Use vector icons, never item photographs.

## Security and operations

- RTDB rules deny access at the root and enforce authenticated identity, active state, role, ownership, assignment, field validation, and permitted transitions.
- Users can edit only their name, phone, and department; role, active state, email, and other protected fields are not self-editable.
- Use indexed scoped queries, atomic multi-location updates, server timestamps, and listener cleanup. Do not enable database disk persistence.
- Production resources remain unchanged until explicitly approved. Spark constraints are not grounds for weakening security.

## Phase boundary

Phases 1–3 establish project setup, design foundations, Firebase clients, schema, rules, and emulators. Phase 4 implements Android authentication, profile/session handling and role routing, plus active-admin web authentication. Business workflows remain later approved phases. Photograph upload remains future scope.
