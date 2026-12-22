# UniFix Realtime Database Schema

**Database:** Firebase Realtime Database only. No Cloud Firestore or Firebase Storage.

## Conventions and security

- Auth user IDs key `users/{uid}`. Timestamps are server-generated epoch milliseconds.
- Root `.read` and `.write` are `false`; rules enforce identity, active account, role, ownership, assignment, field types, and lifecycle transitions.
- No passwords, images, binary data, or Base64 content are stored in RTDB.
- Status changes are atomic multi-location updates. If a stale write is rejected, the client asks the user to refresh.
- Realtime Database rules are not filters; query only paths and indexes allowed by the deployed rules.

## Paths

`users/{uid}`, `categories/{categoryId}`, `locations/{locationId}`, `complaints/{complaintId}`, `complaintRefs/{reference}`, `complaintCommits/{complaintId}`, `complaintUpdates/{complaintId}/{updateId}`, `studentComplaints/{studentUid}/{complaintId}`, `staffAssignments/{staffUid}/{complaintId}`, `notifications/{uid}/{notificationId}`, `feedback/{complaintId}`, `lostItems/{itemId}`, `foundItems/{itemId}`, `itemMatches/{matchId}`, `userMatches/{uid}/{matchId}`, `claims/{foundItemId}/{claimantUid}`, `claimWinners/{foundItemId}`, `auditLogs/{logId}`, and `settings/`.

## Users

`users/{uid}` fields: `uid`, `name`, `email`, `phone`, `role`, `department`, `rollNumber`, `academicYear`, `specialization`, `isActive`, `createdAt`, and `updatedAt`. Core identity, role, active state, and timestamps are required; contact and academic fields may be absent. Passwords are never stored. Self-registration is limited to the authenticated email, an active student profile, and the matching UID. Self-edits are limited to name, phone, and department. Admin and staff profiles are provisioned manually through Firebase Console.

## Complaints and history

`complaints/{complaintId}` fields, matching Android `Complaint` and TypeScript `Complaint` exactly:

`complaintId`, `complaintReference`, `studentId`, `studentName`, `title`, `description`, `categoryId`, `locationId`, `priority`, `status`, `assignedStaffId`, `assignedStaffName`, `createdAt`, `updatedAt`, `reviewedAt`, `verifiedAt`, `verifiedBy`, `assignedAt`, `acceptedAt`, `resolvedAt`, `closedAt`, `rejectedAt`, `rejectedBy`, `rejectionReason`, and `resolutionNotes`.

Priority is `low|medium|high`. Status is `submitted|under_review|assigned|in_progress|resolved|closed|rejected`. The only transitions are:

- New → `submitted`: student owner.
- `submitted` → `under_review`: admin.
- `under_review` → `rejected`: admin; reason required.
- `under_review` → `assigned`: admin; verified timestamp and active staff required.
- `assigned` → `assigned` or `in_progress` → `assigned`: admin reassignment; acceptance is cleared and the staff index moves.
- `assigned` → `in_progress`: assigned staff; acceptance timestamp required.
- `in_progress` → `resolved`: assigned staff; resolution notes required.
- `resolved` → `closed`: admin.

No reopening or other statuses are allowed. `complaintUpdates/{complaintId}/{updateId}` contains exactly `updateId`, `complaintId`, `updatedBy`, `previousStatus`, `newStatus`, `notes`, and `createdAt`; entries are append-only and text-only.

`complaintRefs/{reference}` is a create-only `{ complaintId }` reference mapping that guarantees unique display references. `complaintCommits/{complaintId}` stores the latest `{ updateId, notificationId, updatedAt }` pointers. This small secured path is necessary because RTDB rules cannot count arbitrary dynamic child additions; the pointer lets rules ensure the complaint, history, and student notification are committed together and rejects stale status updates.

`studentComplaints/{studentUid}/{complaintId}` and `staffAssignments/{staffUid}/{complaintId}` contain boolean `true`. Reassignment removes the old staff entry and creates the new entry atomically. `notifications/{uid}/{notificationId}` contains `notificationId`, `title`, `message`, `type`, `relatedRecordId`, `isRead`, and `createdAt`.

`feedback/{complaintId}` contains `complaintId`, `studentId`, integer `rating` from 1–5, optional `comment`, and `createdAt`; only the complaint owner may create feedback after closure.

## Categories, locations, and indexes

- `categories/{categoryId}`: `categoryId`, `name`, optional `description`, `isActive`, `createdAt`, `updatedAt`.
- `locations/{locationId}`: `locationId`, `building`, optional `floor`, `room`, `description`, `isActive`, `createdAt`, `updatedAt`.
- `.indexOn` is defined for all supported ordered queries, including user role/activity/email/department, complaint status/owner/assignment/category/location/priority/time/reference, timeline time/status, notification read/time, Lost & Found reporter/category/location/status/time, matches, feedback, and audit records.
- Boolean `studentComplaints` and `staffAssignments` indexes are scoped by UID and are not ordered by child fields.

## Lost & Found

`lostItems/{itemId}` contains `itemId`, `reporterId`, `name`, `nameNormalized`, `itemCategory`, `description`, `locationId`, `lostAt`, `status`, and `createdAt`. `foundItems/{itemId}` uses the same fields with `foundAt`. Item status is `open|matched|returned`.

`itemMatches/{matchId}` uses `matchId` formatted as `{lostItemId}_{foundItemId}`, `lostItemId`, `foundItemId`, `status`, `createdAt`, and `updatedAt`. Supported statuses are `possible|under_review|verified|rejected|returned`. Matching is rule-based on name, category, location, date proximity, and description keywords.

`userMatches/{uid}/{matchId}` is a boolean index. Private `claims/{foundItemId}/{claimantUid}` holds `matchId`, text `evidence`, `status`, optional `rejectionReason`, and `createdAt`; only the claimant and an active admin may read it. `claimWinners/{foundItemId}` is an admin-created claimant UID and cannot be changed by clients.

## Administration and photo-free policy

`auditLogs/{logId}` is append-only for active admins. `settings/appConfig` contains the reference prefix and Lost & Found match threshold; the legacy complaint sequence counter has been removed.

Firebase Storage and photograph upload were removed to preserve the Spark-plan architecture. Never store Base64 images or binary files in RTDB. Photograph upload is future scope and requires explicit architecture approval.
