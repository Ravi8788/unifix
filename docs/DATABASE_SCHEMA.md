# UniFix Realtime Database Schema

**Database:** Firebase Realtime Database only. No Cloud Firestore or Firebase Storage.

## Conventions and security

- Auth user IDs key `users/{uid}`. Timestamps are server-generated epoch milliseconds.
- Root `.read` and `.write` are `false`; rules enforce identity, active account, role, ownership, assignment, field types, and lifecycle transitions.
- No passwords are stored in RTDB. Compressed JPEG photos are Base64-encoded at dedicated image paths; image data is never embedded in complaint or Lost & Found records.
- Status changes are atomic multi-location updates. If a stale write is rejected, the client asks the user to refresh.
- Realtime Database rules are not filters; query only paths and indexes allowed by the deployed rules.

## Paths

`users/{uid}`, `profileImages/{uid}`, `categories/{categoryId}`, `itemCategories/{categoryId}`, `locations/{locationId}`, `complaints/{complaintId}`, `images/complaints/{complaintId}`, `imageThumbs/{lostItems|foundItems}/{itemId}`, `images/{lostItems|foundItems}/{itemId}`, `complaintRefs/{reference}`, `complaintCommits/{complaintId}`, `complaintUpdates/{complaintId}/{updateId}`, `studentComplaints/{studentUid}/{complaintId}`, `staffAssignments/{staffUid}/{complaintId}`, `notifications/{uid}/{notificationId}`, `feedback/{complaintId}`, `lostItems/{itemId}`, `foundItems/{itemId}`, `itemMatches/{matchId}`, `userMatches/{uid}/{matchId}`, `claims/{foundItemId}/{claimantUid}`, `verificationRequests/{claimantUid}/{requestId}`, `myClaims/{uid}/{foundItemId}`, `claimWinners/{foundItemId}`, `custody/{foundItemId}`, `custodyHistory/{foundItemId}/{eventId}`, `qrLoginSessions/{sessionId}`, `qrLoginRateLimits/{scope}/{ipHash}`, `auditLogs/{logId}`, and `settings/`.

## Users

`users/{uid}` fields: `uid`, `name`, `email`, `phone`, `role`, `department`, `rollNumber`, `academicYear`, `specialization`, `isActive`, `createdAt`, and `updatedAt`. Core identity, role, active state, and timestamps are required; contact and academic fields may be absent. Passwords are never stored. Self-registration is limited to the authenticated email, an active student profile, and the matching UID. Self-edits are limited to name, phone, and department; students cannot change their own role or activation. Active admins may change `isActive` for existing student and staff profiles without changing UID, email, role, or creation time; admin-profile activation is not client-editable. Create the fixed admin manually in Firebase Console. An active admin creates staff through a secondary Firebase Auth instance while the profile and audit record are committed using the admin's primary session; staff receives a password-reset email. Deactivation changes `isActive` and does not delete the Auth account.

`profileImages/{uid}` stores `{ ownerId, data, updatedAt }` separately from the directory. `data` is a JPEG resized to at most 512 × 512 pixels, compressed to 200 KiB or less, and Base64-encoded; Android and the Admin Web profile page use the same path and limits. Only the matching active account can read, replace, or delete its photo. Photos are not readable through the admin user-directory access rule.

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

No reopening or other statuses are allowed. Acceptance is a create-once `acceptedAt` plus `updatedAt` server-timestamp write while the complaint remains `assigned`; it does not change status or create a history entry. Staff progress notes append `in_progress` → `in_progress` history entries with 10–500 characters and never replace `resolutionNotes`. Resolution requires 20–1,000 characters.

`complaintUpdates/{complaintId}/{updateId}` contains exactly `updateId`, `complaintId`, `updatedBy`, `previousStatus`, `newStatus`, `notes`, and `createdAt`; entries are append-only and text-only.

`complaintRefs/{reference}` is a create-only `{ complaintId }` reference mapping that guarantees unique display references. New references use `UF-YYYY-` followed by six uppercase letters. `complaintCommits/{complaintId}` stores the latest `{ updateId, notificationId, updatedAt }` pointers. This small secured path is necessary because RTDB rules cannot count arbitrary dynamic child additions; the pointer lets rules ensure the complaint, history, and student notification are committed together and rejects stale status updates.

`studentComplaints/{studentUid}/{complaintId}` and `staffAssignments/{staffUid}/{complaintId}` contain boolean `true`. Reassignment removes the old staff entry and creates the new entry atomically. Staff reads use their assignment index and individual assigned complaint paths; no full complaint collection read is used. `notifications/{uid}/{notificationId}` contains `notificationId`, `title`, `message`, `type`, `relatedRecordId`, `isRead`, and `createdAt`.

`feedback/{complaintId}` contains `complaintId`, `studentId`, integer `rating` from 1–5, optional `comment`, and `createdAt`; only the complaint owner may create feedback after closure.

## Categories, locations, and indexes

- `categories/{categoryId}`: `categoryId`, `name`, optional `description`, `isActive`, `createdAt`, `updatedAt`.
- `itemCategories/{categoryId}`: same category fields; active users read, active admins write. Admin defaults add only missing names/IDs; existing entries are not overwritten or deleted. New Lost & Found reports store the stable catalog ID in the existing `itemCategory` field; legacy label values continue to render.
- `locations/{locationId}`: `locationId`, `building`, optional `floor`, `room`, `description`, `isActive`, `createdAt`, `updatedAt`.
- New catalog entries require numeric `createdAt` and `updatedAt`. Legacy entries may lack `createdAt`; authorized edits can preserve that omission or backfill it, while an existing numeric `createdAt` cannot be changed. Deactivation updates `isActive` and `updatedAt` with a create-only admin audit record in one multi-location update. Catalog nodes stay readable by active users; writes remain active-admin-only.
- Admin catalog lists and student report selectors subscribe to RTDB changes. New report selectors query active records; admin lists retain active and inactive records with status filters. Inactive catalog IDs remain valid for historical reports but are not valid for new complaint submissions.
- `.indexOn` is defined for all supported ordered queries, including user role/activity/email/department, complaint status/owner/assignment/category/location/priority/time/reference, timeline time/status, notification read/time, Lost & Found reporter/category/location/status/time, matches, feedback, and audit records.
- Boolean `studentComplaints` and `staffAssignments` indexes are scoped by UID and are not ordered by child fields.

## Lost & Found

`lostItems/{itemId}` contains `itemId`, `reference` (`LF-YYYY-XXXXXX`), `reporterId`, `name`, `nameNormalized`, `itemCategory`, `description`, `locationId`, `lostAt`, `status`, and `createdAt`. `foundItems/{itemId}` uses the same fields with `foundAt` and adds `custodyStatus` (`pending_handover|received|reserved|returned`). New Found reports start at `pending_handover`; admin receipt changes it to `received`, an atomic ownership approval changes it to `reserved`, and confirmed physical return changes it to `returned`. Item status remains `open|matched|returned`; a returned Lost report is presented as Resolved. The new reference and custody fields are optional when reading legacy records, so old reports remain available. New reports require a valid reference, and new Found reports also require the initial custody status. New records store the stable item-category ID in `itemCategory`; existing records retain their label and remain readable.

Active users can read the bounded campus-wide Lost and Found browse queries; the Android Browse screen uses realtime pages ordered by `createdAt`, while My Reports remains scoped by `reporterId`. Returned items are retained but hidden from Browse unless the Returned status filter is selected. `settings/lostFound` contains admin-editable `officeName`, `officeLocation`, `handoverInstructions`, and `collectionInstructions`; active students may read it. Found-report success always explains the physical handover requirement and falls back to asking the campus administrator when office details are unset or unavailable.

`itemMatches/{matchId}` uses `matchId` formatted as `{lostItemId}_{foundItemId}`, `lostItemId`, `foundItemId`, `status`, `createdAt`, and `updatedAt`. Supported statuses are `possible|under_review|verified|rejected|returned`. Active admins create candidates only when both reports are open and category, normalized name, location, and the 14-day found-after-lost window match; the UI presents the reasons and requires explicit confirmation. Both reporters receive `userMatches/{uid}/{matchId}` indexes. Admin clients can review, verify, or dismiss recorded matches. Students read only records relevant to their reports and cannot create or decide matches.

`userMatches/{uid}/{matchId}` is a boolean index used to discover only relevant match IDs. Admins create `true` entries; the student who owns the linked Lost report may change their own entry once from `true` to `false` to hide that suggestion without changing either report or its match history. Claim eligibility is server-rule enforced and never inferred from a match score or `verified` status alone.

Private `claims/{foundItemId}/{claimantUid}` holds the claimant's text-only structured ownership evidence, `status` (`pending|more_evidence|approved|rejected|completed`), `createdAt`, optional `matchId` and `lostItemId`, and stored decision timestamps `approvedAt`, `rejectedAt`, or `completedAt`. Browse claims remain available for open Found items. A claim attached to a match requires an active match, the student's own linked Lost report, and an item in received, unreserved custody; this permits reports already marked `matched` without changing matching or deduplication. The Found reporter cannot claim their own item. A claim and `myClaims/{uid}/{foundItemId}` boolean index are written atomically, and existing claims cannot be replaced. Only the claimant and an active admin may read a claim; there is no student read access on the `claims` parent.

Active admins append requests at `verificationRequests/{claimantUid}/{requestId}` with `requestId`, `foundItemId`, `claimantUid`, `message`, `status` (`pending|responded|closed`), `createdAt`, and `createdBy`. The claimant may read their own request history and answer each pending request once with text `response` and `respondedAt`. Repeated admin questions create distinct history records; rejection or completed return closes open requests with `closedAt`. Request messages and prior responses are immutable. Unanswered counters include only `pending` requests. The legacy `adminRequest` and `additionalEvidence` claim fields remain readable for existing claims; new requests and replies are mirrored to the latest legacy fields for compatibility.

Approval rechecks active-admin authority, claim eligibility, report ownership, receipt, and availability, then atomically creates the single `claimWinners/{foundItemId}` entry and sets public custody to `reserved`. The winner node is admin-readable only; students see reservation through the Found report, not another claimant's UID. Rejection requires a reason and leaves the item available to other claimants. Return requires the approved winner and atomically sets the Found report and custody to returned, the linked Lost report and match to their existing returned status, the winning claim to completed, competing active claims to rejected, and open verification requests to closed. Append-only request/response history and the reports are retained. Duplicate or competing returns are denied by custody, winner, and one-time history rules. Students cannot approve, request evidence, reserve, return, change a score, or read another student's evidence.

## Admin Web QR sign-in

`qrLoginSessions/{sessionId}` and `qrLoginRateLimits/{scope}/{ipHash}` are server-only Netlify Function records. RTDB client rules explicitly deny both reads and writes, including for authenticated admins. Sessions expire after two minutes and retain only a SHA-256 browser-secret hash, an HMAC of the two-digit match code, browser/time metadata, and the state (`pending|approved|claiming|rejected|expired|used`) with its decision metadata. The browser secret is returned only to the requesting browser and is held in memory; the QR contains only the random session ID. A custom token is returned once to the browser and is never persisted in RTDB. The function verifies Firebase ID tokens and the active admin profile before allowing an Android decision. The Admin SDK service-account JSON and database URL are Netlify server environment variables, never Vite variables or committed files.

Admins record `custody/{foundItemId}` fields `receivedAt`, `receivedBy`, `storageLocation`, `internalNotes`, `returnedAt`, `returnedBy`, `claimantUid`, and `returnNotes`. `custodyHistory/{foundItemId}/{eventId}` is admin-readable and create-only; the current fixed event IDs are `received` and `returned`. Receipt and return update the item, custody record/history, any linked Lost report or match, and relevant fixed-ID notifications atomically. Approval reserves one `claimWinners/{foundItemId}` value, so simultaneous admin approvals cannot assign two owners; duplicate item returns are denied by the one-time return history and custody state. Students can read public item reports but not custody or custody history. Legacy items missing `reference` or `custodyStatus` remain readable; a missing Found custody status is treated as awaiting handover for admin receipt.

## Photos and administration

- Each new complaint requires one photo; each new found report requires one; lost reports may omit it. Image records contain `{ ownerId, data, createdAt }`, where `data` is Base64 JPEG. Full images are capped at 200 KiB compressed, resized to at most 1,024px on the longest side; thumbnails are about 15 KiB.
- Complaint photos are written once in the same atomic update as the complaint, reference, history, indexes, and notification. Read access is limited to the owner, assigned staff, and active admins.
- Lost/found full images and thumbnails are written atomically with the item and each other. Active signed-in users can read ordinary item photos; Identity Cards and Wallets are visible only to the reporter and active admins. No `.read` grant exists on the `images` or `imageThumbs` parent nodes.
- RTDB rules validate ownership, matching new records, Base64 type/size, and write-once behavior. Firebase Storage remains unused; image data is intentionally stored in RTDB to stay on Spark.

`auditLogs/{logId}` records active-admin actions such as complaint decisions, staff/profile changes, and catalog edits. These client-written records are append-only under the rules but are not tamper-proof against a privileged administrator. `settings/appConfig` contains the complaint reference prefix and Lost & Found match threshold; `settings/lostFound` contains admin-editable `officeName`, `officeLocation`, `handoverInstructions`, and `collectionInstructions`, readable by active students. The legacy complaint sequence counter has been removed.
