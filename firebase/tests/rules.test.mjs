import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test, { beforeEach } from "node:test";
import { fileURLToPath } from "node:url";

const rootDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..", "..");
const projectId = "demo-unifix-campus";
const databaseNamespace = `${projectId}-default-rtdb`;
const baseUrl = "http://127.0.0.1:9000";
const now = 1766320000000;

const users = {
  admin_1: { uid: "admin_1", name: "Campus Admin", email: "admin@unifix.edu", role: "admin", isActive: true, createdAt: now, updatedAt: now },
  staff_1: { uid: "staff_1", name: "Maintenance Staff", email: "staff@unifix.edu", role: "staff", department: "Electrical", isActive: true, createdAt: now, updatedAt: now },
  staff_2: { uid: "staff_2", name: "Second Staff", email: "staff2@unifix.edu", role: "staff", department: "Facilities", isActive: true, createdAt: now, updatedAt: now },
  student_1: { uid: "student_1", name: "Student One", email: "s1@unifix.edu", role: "student", isActive: true, createdAt: now, updatedAt: now },
  student_2: { uid: "student_2", name: "Student Two", email: "s2@unifix.edu", role: "student", isActive: true, createdAt: now, updatedAt: now },
  inactive_1: { uid: "inactive_1", name: "Inactive User", email: "inactive@unifix.edu", role: "student", isActive: false, createdAt: now, updatedAt: now },
  inactive_admin: { uid: "inactive_admin", name: "Inactive Admin", email: "inactive-admin@unifix.edu", role: "admin", isActive: false, createdAt: now, updatedAt: now },
};

function urlFor(pathname, { uid, owner, body } = {}) {
  const query = new URLSearchParams({ ns: databaseNamespace });
  if (uid) {
    const issuedAt = Math.floor(Date.now() / 1000);
    const header = Buffer.from(JSON.stringify({ alg: "none", typ: "JWT" })).toString("base64url");
    const payload = Buffer.from(JSON.stringify({
      iss: `https://securetoken.google.com/${projectId}`,
      aud: projectId,
      iat: issuedAt,
      exp: issuedAt + 3600,
      auth_time: issuedAt,
      sub: uid,
      user_id: uid,
      email: body?.email ?? users[uid]?.email,
      firebase: { sign_in_provider: "custom", identities: {} },
    })).toString("base64url");
    query.set("auth", `${header}.${payload}.`);
  }
  const resource = pathname ? `/${pathname}.json` : "/.json";
  return `${baseUrl}${resource}?${query.toString()}`;
}

async function request(method, pathname, { uid, owner, body } = {}) {
  const response = await fetch(urlFor(pathname, { uid, owner, body }), {
    method,
    headers: {
      ...(body === undefined ? {} : { "content-type": "application/json" }),
      ...(owner ? { authorization: "Bearer owner" } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { status: response.status, data };
}

async function expectAllowed(method, pathname, options) {
  const result = await request(method, pathname, options);
  assert.ok(result.status >= 200 && result.status < 300, `${method} ${pathname} denied (${result.status}): ${JSON.stringify(result.data)}`);
  return result.data;
}

async function expectDenied(method, pathname, options) {
  const result = await request(method, pathname, options);
  assert.ok(result.status < 200 || result.status >= 300, `${method} ${pathname} unexpectedly allowed (${result.status}): ${JSON.stringify(result.data)}`);
}

function complaint(overrides = {}) {
  return {
    complaintId: "c1",
    complaintReference: "UNF-2026-0001",
    studentId: "student_1",
    studentName: "Student One",
    title: "Broken ceiling fan",
    description: "The ceiling fan near row two is not working.",
    categoryId: "cat_electrical",
    locationId: "loc_block_a_101",
    priority: "high",
    status: "submitted",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function history(updateId, updatedBy, previousStatus, newStatus, createdAt, notes = "Status updated.") {
  return { updateId, complaintId: "c1", updatedBy, previousStatus, newStatus, notes, createdAt };
}

function notification(id, type, createdAt, recordId = "c1") {
  return {
    notificationId: id,
    title: "Complaint update",
    message: "Your complaint has been updated.",
    type,
    relatedRecordId: recordId,
    isRead: false,
    createdAt,
  };
}

function atomicCreate(overrides = {}) {
  const record = complaint(overrides);
  return {
    "complaints/c1": record,
    "complaintRefs/UNF-2026-0001": { complaintId: "c1" },
    "complaintCommits/c1": { updateId: "u1", notificationId: "n1", updatedAt: now },
    "complaintUpdates/c1/u1": history("u1", "student_1", "", "submitted", now, "Complaint submitted."),
    "studentComplaints/student_1/c1": true,
    "notifications/student_1/n1": notification("n1", "complaint_submitted", now),
  };
}

async function createComplaint() {
  await expectAllowed("PATCH", "", { uid: "student_1", body: atomicCreate() });
}

async function atomicStatusUpdate({
  uid,
  oldStatus,
  newStatus,
  updateId,
  notificationId,
  createdAt,
  complaintUpdates,
  staffUpdate,
  staffIndexUpdates = {},
  studentId = "student_1",
}) {
  const next = {
    ...complaintUpdates,
    status: newStatus,
    updatedAt: createdAt,
  };
  const updates = {
    [`complaints/${next.complaintId}`]: next,
    [`complaintUpdates/${next.complaintId}/${updateId}`]: history(
      updateId,
      uid,
      oldStatus,
      newStatus,
      createdAt,
    ),
    [`studentComplaints/${studentId}/${next.complaintId}`]: true,
    [`notifications/${studentId}/${notificationId}`]: notification(
      notificationId,
      notificationType(newStatus),
      createdAt,
      next.complaintId,
    ),
    [`complaintCommits/${next.complaintId}`]: {
      updateId,
      notificationId,
      updatedAt: createdAt,
    },
    ...staffIndexUpdates,
  };
  if (staffUpdate) {
    updates[`staffAssignments/${staffUpdate.uid}/${next.complaintId}`] = true;
  }
  return request("PATCH", "", { uid, body: updates });
}

function notificationType(status) {
  const types = {
    submitted: "complaint_submitted",
    under_review: "complaint_under_review",
    assigned: "complaint_assigned",
    in_progress: "work_started",
    resolved: "complaint_resolved",
    closed: "complaint_closed",
    rejected: "complaint_rejected",
  };
  return types[status];
}

beforeEach(async () => {
  const seed = JSON.parse(fs.readFileSync(path.join(rootDir, "firebase/seed/emulator-seed.json"), "utf8"));
  seed.users = users;
  await expectAllowed("PUT", "", { owner: true, body: seed });
});

test("unauthenticated access and account enumeration are denied", async () => {
  await expectDenied("GET", "users/student_1");
  await expectDenied("GET", "categories");
  await expectDenied("PUT", "categories/cat_hack", { body: { name: "Unauthorized" } });
  await expectDenied("GET", "users/student_2", { uid: "student_1" });
});

test("self-registration permits only an active student and protects profile fields", async () => {
  const profile = {
    uid: "student_new",
    name: "New Student",
    email: "new@unifix.edu",
    phone: "1234567890",
    role: "student",
    department: "Engineering",
    rollNumber: "R-101",
    academicYear: "2026",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
  await expectDenied("PUT", "users/student_new", { uid: "student_new", body: { ...profile, role: "admin" } });
  await expectDenied("PUT", "users/student_new", { uid: "student_new", body: { ...profile, role: "staff" } });
  await expectDenied("PUT", "users/student_new", { uid: "student_new", body: { ...profile, isActive: false } });
  await expectDenied("PUT", "users/student_new", { uid: "student_new", body: { ...profile, password: "secret" } });
  await expectDenied("PUT", "users/staff_created", {
    uid: "student_1",
    body: { ...profile, uid: "staff_created", email: "staff-created@unifix.edu", role: "staff" },
  });
  await expectDenied("PUT", "users/admin_created", {
    uid: "admin_1",
    body: { ...profile, uid: "admin_created", email: "admin-created@unifix.edu", role: "admin" },
  });
  await expectDenied("PUT", "users/admin_created", {
    uid: "student_1",
    body: { ...profile, uid: "admin_created", email: "admin-created@unifix.edu", role: "admin" },
  });
  const staffProfile = {
    ...profile,
    uid: "staff_created",
    email: "staff-created@unifix.edu",
    role: "staff",
    phone: "5551234567",
    specialization: "Electrical",
  };
  await expectAllowed("PUT", "users/staff_created", { uid: "admin_1", body: staffProfile });
  await expectDenied("PUT", "users/staff_inactive_admin", {
    uid: "inactive_admin",
    body: { ...staffProfile, uid: "staff_inactive_admin", email: "inactive-staff@unifix.edu" },
  });
  await expectDenied("PATCH", "users/staff_created", { uid: "admin_1", body: { role: "admin" } });
  await expectAllowed("PATCH", "users/staff_created", {
    uid: "admin_1",
    body: { isActive: false, updatedAt: now + 1 },
  });
  await expectDenied("PATCH", "users/staff_created", {
    uid: "staff_created",
    body: { isActive: true, updatedAt: now + 2 },
  });
  assert.equal(await expectAllowed("GET", "users/student_new", { uid: "student_new" }), null);
  await expectAllowed("PUT", "users/student_new", { uid: "student_new", body: profile });
  await expectAllowed("PATCH", "users/student_1", {
    uid: "student_1",
    body: { name: "Updated Student", phone: "5551234567", department: "Science", updatedAt: now + 1 },
  });
  await expectDenied("PATCH", "users/student_1", { uid: "student_1", body: { role: "admin" } });
  await expectDenied("PATCH", "users/student_1", { uid: "student_1", body: { isActive: false } });
  await expectDenied("PATCH", "users/student_1", { uid: "student_1", body: { email: "other@unifix.edu" } });
  await expectDenied("GET", "categories", { uid: "inactive_1" });
  await expectAllowed("GET", "users/inactive_1", { uid: "inactive_1" });
  await expectDenied("GET", "users/student_2", { uid: "inactive_1" });
});

test("complaint creation is text-only, uniquely referenced, and atomic", async () => {
  await expectAllowed("PATCH", "", { uid: "student_1", body: atomicCreate() });
  await expectDenied("PUT", "complaints/c2", { uid: "student_1", body: complaint({ complaintId: "c2" }) });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c2": complaint({ complaintId: "c2" }),
      "complaintRefs/UNF-2026-0001": { complaintId: "c2" },
      "complaintCommits/c2": { updateId: "u1", notificationId: "n2", updatedAt: now },
      "complaintUpdates/c2/u1": { ...history("u1", "student_1", "", "submitted", now), complaintId: "c2" },
      "studentComplaints/student_1/c2": true,
      "notifications/student_1/n2": notification("n2", "complaint_submitted", now, "c2"),
    },
  });
  const invalidPhoto = atomicCreate({ description: "data:image/png;base64,should-not-be-saved" });
  await expectDenied("PATCH", "", { uid: "student_1", body: invalidPhoto });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c3": complaint({ complaintId: "c3", photoStoragePath: "uploads/c3.jpg" }),
      "complaintRefs/UNF-2026-0003": { complaintId: "c3" },
      "complaintUpdates/c3/u1": { ...history("u1", "student_1", "", "submitted", now), complaintId: "c3" },
      "studentComplaints/student_1/c3": true,
      "notifications/student_1/n3": notification("n3", "complaint_submitted", now, "c3"),
    },
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c4": complaint({ complaintId: "c4" }),
      "complaintRefs/UNF-2026-0004": { complaintId: "c4" },
      "complaintCommits/c4": { updateId: "u1", notificationId: "n4", updatedAt: now },
    },
  });
});

test("complaint transitions require atomic history, private indexes, notification, and valid role", async () => {
  await createComplaint();
  await expectAllowed("GET", "complaints/c1", { uid: "student_1" });
  await expectDenied("GET", "complaints/c1", { uid: "student_2" });
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: { "complaints/c1": complaint({ status: "under_review", reviewedAt: now + 1, updatedAt: now + 1 }) },
  });

  const underReview = {
    ...complaint({ status: "under_review", reviewedAt: now + 1, updatedAt: now + 1 }),
  };
  const reviewResult = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "submitted",
    newStatus: "under_review",
    updateId: "u2",
    notificationId: "n2",
    createdAt: now + 1,
    complaintUpdates: underReview,
  });
  assert.ok(reviewResult.status >= 200 && reviewResult.status < 300, JSON.stringify(reviewResult));

  const assigned = {
    ...underReview,
    status: "assigned",
    verifiedAt: now + 2,
    verifiedBy: "admin_1",
    assignedStaffId: "staff_1",
    assignedStaffName: "Maintenance Staff",
    assignedAt: now + 2,
    updatedAt: now + 2,
  };
  const assignmentResult = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "under_review",
    newStatus: "assigned",
    updateId: "u3",
    notificationId: "n3",
    createdAt: now + 2,
    complaintUpdates: assigned,
    staffUpdate: { uid: "staff_1" },
  });
  assert.ok(assignmentResult.status >= 200 && assignmentResult.status < 300, JSON.stringify(assignmentResult));
  await expectDenied("GET", "complaints/c1", { uid: "student_2" });
  await expectDenied("GET", "staffAssignments/staff_1", { uid: "student_1" });

  const reassigned = {
    ...assigned,
    assignedStaffId: "staff_2",
    assignedStaffName: "Second Staff",
    assignedAt: now + 3,
    updatedAt: now + 3,
  };
  const reassignResult = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "assigned",
    newStatus: "assigned",
    updateId: "u4",
    notificationId: "n4",
    createdAt: now + 3,
    complaintUpdates: reassigned,
    staffUpdate: { uid: "staff_2" },
    staffIndexUpdates: { "staffAssignments/staff_1/c1": null },
  });
  assert.ok(reassignResult.status >= 200 && reassignResult.status < 300, JSON.stringify(reassignResult));
  assert.equal(await expectAllowed("GET", "staffAssignments/staff_1/c1", { uid: "staff_1" }), null);
  await expectAllowed("GET", "staffAssignments/staff_2/c1", { uid: "staff_2" });

  const inProgress = { ...reassigned, status: "in_progress", acceptedAt: now + 4, updatedAt: now + 4 };
  const startResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "assigned",
    newStatus: "in_progress",
    updateId: "u5",
    notificationId: "n5",
    createdAt: now + 4,
    complaintUpdates: inProgress,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(startResult.status >= 200 && startResult.status < 300, JSON.stringify(startResult));

  const resolved = {
    ...inProgress,
    status: "resolved",
    resolutionNotes: "Replaced the faulty ceiling fan capacitor.",
    resolvedAt: now + 5,
    updatedAt: now + 5,
  };
  const resolveResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "resolved",
    updateId: "u6",
    notificationId: "n6",
    createdAt: now + 5,
    complaintUpdates: resolved,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(resolveResult.status >= 200 && resolveResult.status < 300, JSON.stringify(resolveResult));
  const closed = { ...resolved, status: "closed", closedAt: now + 6, updatedAt: now + 6 };
  const closeResult = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "resolved",
    newStatus: "closed",
    updateId: "u7",
    notificationId: "n7",
    createdAt: now + 6,
    complaintUpdates: closed,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(closeResult.status >= 200 && closeResult.status < 300, JSON.stringify(closeResult));

  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: { "complaints/c1": { ...closed, status: "submitted", updatedAt: now + 6 } },
  });
});

test("profile and timeline records preserve their schema and private access", async () => {
  await createComplaint();
  await expectDenied("PUT", "complaintUpdates/c1/u1", {
    uid: "student_1",
    body: history("u1", "student_1", "", "submitted", now, "Edited history."),
  });
  await expectDenied("GET", "complaintUpdates/c1", { uid: "student_2" });
  await expectDenied("PUT", "studentComplaints/student_2/c1", { uid: "student_2", body: true });
  await expectDenied("PUT", "staffAssignments/staff_1/c1", { uid: "staff_1", body: true });
});

test("Lost & Found uses text records and private claim evidence", async () => {
  const lost = {
    itemId: "lost_1",
    reporterId: "student_1",
    name: "Blue calculator",
    nameNormalized: "blue calculator",
    itemCategory: "Electronics",
    description: "Blue scientific calculator with initials R S on the back.",
    locationId: "loc_library_hall",
    lostAt: now,
    status: "open",
    createdAt: now,
  };
  await expectAllowed("PUT", "lostItems/lost_1", { uid: "student_1", body: lost });
  await expectDenied("PUT", "lostItems/lost_2", {
    uid: "student_1",
    body: { ...lost, itemId: "lost_2", photoStoragePath: "lost_2/photo.jpg" },
  });
  const found = {
    itemId: "found_1",
    reporterId: "student_1",
    name: "Blue calculator",
    nameNormalized: "blue calculator",
    itemCategory: "Electronics",
    description: "Blue scientific calculator found in the reading hall.",
    locationId: "loc_library_hall",
    foundAt: now,
    status: "open",
    createdAt: now,
  };
  await expectAllowed("PUT", "foundItems/found_1", { uid: "student_1", body: found });

  const match = {
    matchId: "lost_1_found_1",
    lostItemId: "lost_1",
    foundItemId: "found_1",
    status: "possible",
    createdAt: now,
    updatedAt: now,
  };
  await expectAllowed("PUT", "itemMatches/lost_1_found_1", { uid: "admin_1", body: match });
  await expectAllowed("PUT", "itemMatches/lost_1_found_1", {
    uid: "admin_1",
    body: { ...match, status: "under_review", updatedAt: now + 1 },
  });
  await expectDenied("PUT", "itemMatches/lost_1_found_1", {
    uid: "admin_1",
    body: { ...match, status: "returned", updatedAt: now + 2 },
  });

  const claim = {
    matchId: "lost_1_found_1",
    evidence: "The serial number ends in 4281 and the initials are on the battery cover.",
    status: "pending",
    createdAt: now,
  };
  await expectAllowed("PUT", "claims/found_1/student_2", { uid: "student_2", body: claim });
  await expectAllowed("GET", "claims/found_1/student_2", { uid: "student_2" });
  await expectDenied("GET", "claims/found_1/student_2", { uid: "student_1" });
  await expectAllowed("GET", "claims/found_1/student_2", { uid: "admin_1" });
  await expectDenied("PUT", "claims/found_1/student_2", { uid: "student_2", body: { ...claim, status: "approved" } });
});
