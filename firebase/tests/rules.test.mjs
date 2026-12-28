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
  admin_2: { uid: "admin_2", name: "Second Admin", email: "admin2@unifix.edu", role: "admin", isActive: true, createdAt: now, updatedAt: now },
  staff_1: { uid: "staff_1", name: "Maintenance Staff", email: "staff@unifix.edu", role: "staff", department: "Electrical", isActive: true, createdAt: now, updatedAt: now },
  staff_2: { uid: "staff_2", name: "Second Staff", email: "staff2@unifix.edu", role: "staff", department: "Facilities", isActive: true, createdAt: now, updatedAt: now },
  inactive_staff: { uid: "inactive_staff", name: "Inactive Staff", email: "inactive-staff@unifix.edu", role: "staff", isActive: false, createdAt: now, updatedAt: now },
  student_1: { uid: "student_1", name: "Student One", email: "s1@unifix.edu", role: "student", isActive: true, createdAt: now, updatedAt: now },
  student_2: { uid: "student_2", name: "Student Two", email: "s2@unifix.edu", role: "student", isActive: true, createdAt: now, updatedAt: now },
  student_3: { uid: "student_3", name: "Student Three", email: "s3@unifix.edu", role: "student", isActive: true, createdAt: now, updatedAt: now },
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
    complaintReference: "UF-2026-ABCDEF",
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
    "complaintRefs/UF-2026-ABCDEF": { complaintId: "c1" },
    "complaintCommits/c1": { updateId: "u1", notificationId: "n1", updatedAt: now },
    "complaintUpdates/c1/u1": history("u1", "student_1", "", "submitted", now, "Complaint submitted."),
    "studentComplaints/student_1/c1": true,
    "notifications/student_1/n1": notification("n1", "complaint_submitted", now),
    "images/complaints/c1": {
      ownerId: "student_1",
      data: "aGVsbG8=",
      createdAt: now,
    },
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
  notes = "Status updated.",
  type = notificationType(newStatus),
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
      notes,
    ),
    [`studentComplaints/${studentId}/${next.complaintId}`]: true,
    [`notifications/${studentId}/${notificationId}`]: notification(
      notificationId,
      type,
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
  await expectDenied("PUT", "categories/cat_electrical", {
    uid: "staff_1",
    body: {
      categoryId: "cat_electrical",
      name: "Changed by staff",
      description: "",
      isActive: true,
      createdAt: now,
      updatedAt: now + 1,
    },
  });
  await expectDenied("PUT", "locations/loc_block_a_101", {
    uid: "student_1",
    body: {
      locationId: "loc_block_a_101",
      building: "Changed by student",
      floor: "",
      room: "",
      description: "",
      isActive: true,
      createdAt: now,
      updatedAt: now + 1,
    },
  });
  await expectDenied("GET", "users/student_2", { uid: "student_1" });
});

test("active users can read item categories but only active admins can write", async () => {
  const record = {
    categoryId: "cat_lf_electronics",
    name: "Electronics",
    description: "Electronics",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
  await expectAllowed("PUT", "itemCategories/cat_lf_electronics", {
    uid: "admin_1",
    body: record,
  });
  await expectAllowed("GET", "itemCategories", { uid: "student_1" });
  await expectDenied("PUT", "itemCategories/cat_lf_student", {
    uid: "student_1",
    body: { ...record, categoryId: "cat_lf_student", name: "Student category" },
  });
  await expectDenied("PUT", "itemCategories/cat_lf_inactive_admin", {
    uid: "inactive_admin",
    body: { ...record, categoryId: "cat_lf_inactive_admin" },
  });
  await expectDenied("GET", "itemCategories");
});

test("shared app settings save atomically with an admin audit record", async () => {
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "settings/appConfig/referencePrefix": "CAMP",
      "settings/appConfig/lostFoundMatchThreshold": 65,
      "settings/appConfig/campusName": "UniFix Campus",
      "settings/appConfig/campusAddress": "Main Road",
      "settings/appConfig/officeHours": "09:00-17:00",
      "settings/appConfig/updatedBy": "admin_1",
      "settings/appConfig/updatedAt": now + 1,
      "auditLogs/audit_settings": {
        logId: "audit_settings",
        actorId: "admin_1",
        actorRole: "admin",
        action: "settings_updated",
        entityType: "settings",
        entityId: "appConfig",
        summary: "Updated application settings.",
        createdAt: now + 1,
      },
    },
  });
  await expectAllowed("GET", "settings/appConfig", { uid: "student_1" });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: { "settings/appConfig/referencePrefix": "ST" },
  });
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: { "settings/appConfig/lostFoundMatchThreshold": 101 },
  });
});

test("admin catalog activation is atomic with an allowed audit log", async () => {
  const now = Date.now();
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "categories/cat_atomic": {
        categoryId: "cat_atomic",
        name: "Atomic Category",
        description: "Test",
        isActive: false,
        createdAt: now,
        updatedAt: now,
      },
      "auditLogs/log_category_atomic": {
        logId: "log_category_atomic",
        actorId: "admin_1",
        actorRole: "admin",
        action: "category_deactivated",
        entityType: "category",
        entityId: "cat_atomic",
        summary: "Atomic Category deactivated.",
        createdAt: now,
      },
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemCategories/cat_item_atomic": {
        categoryId: "cat_item_atomic",
        name: "Atomic Item Category",
        description: "Test",
        isActive: false,
        createdAt: now,
        updatedAt: now,
      },
      "auditLogs/log_item_category_atomic": {
        logId: "log_item_category_atomic",
        actorId: "admin_1",
        actorRole: "admin",
        action: "itemCategory_deactivated",
        entityType: "itemCategory",
        entityId: "cat_item_atomic",
        summary: "Atomic Item Category deactivated.",
        createdAt: now,
      },
    },
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "categories/cat_denied": {
        categoryId: "cat_denied",
        name: "Denied Category",
        isActive: false,
        createdAt: now,
        updatedAt: now,
      },
    },
  });
});

test("Fan category deactivation and reactivation preserve historical references", async () => {
  const fan = {
    categoryId: "cat_fan",
    name: "Fan",
    description: "Fan and electrical complaints",
    isActive: true,
    updatedAt: now,
  };
  await expectAllowed("PUT", "categories/cat_fan", { owner: true, body: fan });
  await expectAllowed("PUT", "complaints/legacy_fan_complaint", {
    owner: true,
    body: complaint({
      complaintId: "legacy_fan_complaint",
      categoryId: "cat_fan",
      title: "Ceiling fan is broken",
    }),
  });

  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "categories/cat_fan/isActive": false,
      "categories/cat_fan/updatedAt": now + 1,
      "auditLogs/log_fan_deactivated": {
        logId: "log_fan_deactivated",
        actorId: "admin_1",
        actorRole: "admin",
        action: "category_deactivated",
        entityType: "category",
        entityId: "cat_fan",
        summary: "Deactivated category: Fan",
        createdAt: now + 1,
      },
    },
  });
  const inactiveFan = await expectAllowed("GET", "categories/cat_fan", { uid: "student_1" });
  assert.equal(inactiveFan.isActive, false);
  assert.equal(inactiveFan.updatedAt, now + 1);
  assert.equal((await expectAllowed(
    "GET",
    "complaints/legacy_fan_complaint",
    { uid: "admin_1" },
  )).categoryId, "cat_fan");
  await expectAllowed("GET", "auditLogs/log_fan_deactivated", { uid: "admin_1" });
  await expectDenied("PUT", "categories/cat_fan/isActive", {
    uid: "student_1",
    body: true,
  });
  await expectDenied("PUT", "categories/cat_fan/isActive", {
    uid: "inactive_admin",
    body: true,
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: atomicCreate({ categoryId: "cat_fan" }),
  });

  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "categories/cat_fan/isActive": true,
      "categories/cat_fan/updatedAt": now + 2,
      "auditLogs/log_fan_activated": {
        logId: "log_fan_activated",
        actorId: "admin_1",
        actorRole: "admin",
        action: "category_activated",
        entityType: "category",
        entityId: "cat_fan",
        summary: "Activated category: Fan",
        createdAt: now + 2,
      },
    },
  });
  assert.equal(
    (await expectAllowed("GET", "categories/cat_fan", { uid: "student_1" })).isActive,
    true,
  );
  assert.equal(
    (await expectAllowed(
      "GET",
      "complaints/legacy_fan_complaint",
      { uid: "admin_1" },
    )).categoryId,
    "cat_fan",
  );
  await expectAllowed("PATCH", "", {
    uid: "student_1",
    body: atomicCreate({ categoryId: "cat_fan" }),
  });
});

test("item-category and location CRUD updates are admin-only and preserve creation timestamps", async () => {
  const itemCategory = {
    categoryId: "cat_lf_test",
    name: "Test Item",
    description: "Test item category",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
  const location = {
    locationId: "loc_test",
    building: "Test Building",
    floor: "1",
    room: "101",
    description: "Test campus location",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
  const auditEntry = (logId, entityType, entityId, action, createdAt) => ({
    logId,
    actorId: "admin_1",
    actorRole: "admin",
    action,
    entityType,
    entityId,
    summary: `Test ${action}`,
    createdAt,
  });

  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemCategories/cat_lf_test": itemCategory,
      "auditLogs/log_item_create": auditEntry(
        "log_item_create", "itemCategory", "cat_lf_test", "itemCategory_created", now),
      "locations/loc_test": location,
      "auditLogs/log_location_create": auditEntry(
        "log_location_create", "location", "loc_test", "location_created", now),
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemCategories/cat_lf_test/name": "Test Item Updated",
      "itemCategories/cat_lf_test/updatedAt": now + 1,
      "locations/loc_test/building": "Updated Building",
      "locations/loc_test/updatedAt": now + 1,
      "auditLogs/log_item_update": auditEntry(
        "log_item_update", "itemCategory", "cat_lf_test", "itemCategory_updated", now + 1),
      "auditLogs/log_location_update": auditEntry(
        "log_location_update", "location", "loc_test", "location_updated", now + 1),
    },
  });
  await expectDenied("PUT", "itemCategories/cat_lf_test/createdAt", {
    uid: "admin_1",
    body: now + 10,
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemCategories/cat_lf_test/isActive": false,
      "itemCategories/cat_lf_test/updatedAt": now + 2,
      "locations/loc_test/isActive": false,
      "locations/loc_test/updatedAt": now + 2,
      "auditLogs/log_item_deactivate": auditEntry(
        "log_item_deactivate", "itemCategory", "cat_lf_test", "itemCategory_deactivated", now + 2),
      "auditLogs/log_location_deactivate": auditEntry(
        "log_location_deactivate", "location", "loc_test", "location_deactivated", now + 2),
    },
  });
  assert.equal(
    (await expectAllowed("GET", "itemCategories/cat_lf_test", { uid: "student_1" })).isActive,
    false,
  );
  assert.equal(
    (await expectAllowed("GET", "locations/loc_test", { uid: "student_1" })).isActive,
    false,
  );
  assert.equal(
    (await expectAllowed("GET", "itemCategories/cat_lf_test", { uid: "admin_1" })).createdAt,
    now,
  );
  assert.equal(
    (await expectAllowed("GET", "locations/loc_test", { uid: "admin_1" })).createdAt,
    now,
  );
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "locations/loc_test/isActive": true,
      "locations/loc_test/updatedAt": now + 3,
    },
  });
});

test("complaint images are written atomically once and readable only by authorized users", async () => {
  const updates = atomicCreate();
  updates["images/complaints/c1"] = {
    ownerId: "student_1",
    data: "aGVsbG8=",
    createdAt: now,
  };
  await expectAllowed("PATCH", "", { uid: "student_1", body: updates });
  await expectAllowed("GET", "images/complaints/c1", { uid: "student_1" });
  await expectAllowed("GET", "images/complaints/c1", { uid: "admin_1" });
  await expectDenied("GET", "images/complaints/c1", { uid: "student_2" });
  await expectDenied("PUT", "images/complaints/c1", {
    uid: "student_1",
    body: { ownerId: "student_1", data: "bmV3", createdAt: now + 1 },
  });
  await expectDenied("GET", "images");
});

test("Lost & Found photos are atomic, private categories stay private, and Found needs a photo", async () => {
  const itemRecord = (itemId, itemCategory) => ({
    itemId,
    reference: "LF-2026-ABCDEF",
    reporterId: "student_1",
    name: itemId,
    nameNormalized: itemId,
    itemCategory,
    description: "A useful description for this item.",
    locationId: "loc_block_a_101",
    lostAt: now - 60_000,
    status: "open",
    createdAt: now,
  });
  const image = {
    ownerId: "student_1",
    data: "aGVsbG8=",
    createdAt: now,
  };
  const thumb = { ...image, data: "dA==" };
  await expectAllowed("PATCH", "", {
    uid: "student_1",
    body: {
      "lostItems/public_item": itemRecord("public_item", "cat_lf_electronics"),
      "images/lostItems/public_item": image,
      "imageThumbs/lostItems/public_item": thumb,
      "lostItems/private_item": itemRecord("private_item", "cat_lf_documents"),
      "images/lostItems/private_item": image,
      "imageThumbs/lostItems/private_item": thumb,
    },
  });
  await expectAllowed("GET", "images/lostItems/public_item", { uid: "student_2" });
  await expectAllowed("GET", "lostItems/private_item", { uid: "student_2" });
  await expectAllowed("GET", "imageThumbs/lostItems/public_item", { uid: "student_2" });
  await expectDenied("GET", "images/lostItems/private_item", { uid: "student_2" });
  await expectDenied("GET", "imageThumbs/lostItems/private_item", { uid: "student_2" });
  await expectAllowed("GET", "images/lostItems/private_item", { uid: "student_1" });
  await expectAllowed("GET", "images/lostItems/private_item", { uid: "admin_1" });
  await expectDenied("GET", "imageThumbs");
  await expectDenied("PUT", "images/lostItems/private_item", {
    uid: "student_1",
    body: image,
  });
  await expectDenied("PUT", "foundItems/found_without_photo", {
    uid: "student_1",
    body: {
      itemId: "found_without_photo",
      reference: "LF-2026-GHIJKL",
      reporterId: "student_1",
      name: "found_without_photo",
      nameNormalized: "found_without_photo",
      itemCategory: "cat_lf_electronics",
      description: "A useful description for this item.",
      locationId: "loc_block_a_101",
      foundAt: now - 60_000,
      custodyStatus: "pending_handover",
      status: "open",
      createdAt: now,
    },
  });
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

test("profile photos are private, bounded, and writable only by their active owner", async () => {
  const image = {
    ownerId: "student_1",
    data: "/9j/2Q==",
    updatedAt: now,
  };
  await expectAllowed("PUT", "profileImages/student_1", {
    uid: "student_1",
    body: image,
  });
  assert.deepEqual(
    await expectAllowed("GET", "profileImages/student_1", { uid: "student_1" }),
    image,
  );
  await expectDenied("GET", "profileImages/student_1", { uid: "student_2" });
  await expectDenied("GET", "profileImages/student_1", { uid: "admin_1" });
  await expectDenied("PUT", "profileImages/student_1", {
    uid: "student_2",
    body: image,
  });
  await expectDenied("PUT", "profileImages/student_1", {
    uid: "student_1",
    body: { ...image, ownerId: "student_2" },
  });
  await expectDenied("PUT", "profileImages/student_1", {
    uid: "student_1",
    body: { ...image, data: "not-base64!" },
  });
  await expectDenied("PUT", "profileImages/student_1", {
    uid: "student_1",
    body: { ...image, data: "A".repeat(280001) },
  });
  const replacement = { ...image, data: "/9j/3Q==", updatedAt: now + 1 };
  await expectAllowed("PUT", "profileImages/student_1", {
    uid: "student_1",
    body: replacement,
  });
  assert.deepEqual(
    await expectAllowed("GET", "profileImages/student_1", { uid: "student_1" }),
    replacement,
  );
  await expectDenied("PUT", "profileImages/inactive_1", {
    uid: "inactive_1",
    body: { ...image, ownerId: "inactive_1" },
  });
  await expectAllowed("DELETE", "profileImages/student_1", { uid: "student_1" });
});

test("active admins can toggle student access but students cannot toggle their own access", async () => {
  await expectAllowed("PATCH", "users/student_1", {
    uid: "admin_1",
    body: { isActive: false, updatedAt: now + 2 },
  });
  await expectAllowed("PATCH", "users/student_1", {
    uid: "admin_1",
    body: { isActive: true, updatedAt: now + 3 },
  });
  await expectDenied("PATCH", "users/admin_2", {
    uid: "admin_1",
    body: { isActive: false, updatedAt: now + 2 },
  });
  await expectDenied("PATCH", "users/inactive_1", {
    uid: "inactive_1",
    body: { name: "Still inactive", updatedAt: now + 2 },
  });
  await expectDenied("GET", "categories", { uid: "inactive_1" });
});

test("complaint metadata and required image are created atomically with a unique reference", async () => {
  await expectAllowed("PATCH", "", { uid: "student_1", body: atomicCreate() });
  await expectDenied("PUT", "complaints/c2", { uid: "student_1", body: complaint({ complaintId: "c2" }) });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c2": complaint({ complaintId: "c2" }),
      "complaintRefs/UF-2026-ABCDEF": { complaintId: "c2" },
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
    body: atomicCreate({ title: "Bad" }),
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: atomicCreate({ title: "T".repeat(101) }),
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: atomicCreate({ description: "Too short." }),
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: atomicCreate({ description: "D".repeat(1001) }),
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c3": complaint({ complaintId: "c3", photoStoragePath: "uploads/c3.jpg" }),
      "complaintRefs/UF-2026-GHIJKL": { complaintId: "c3" },
      "complaintUpdates/c3/u1": { ...history("u1", "student_1", "", "submitted", now), complaintId: "c3" },
      "studentComplaints/student_1/c3": true,
      "notifications/student_1/n3": notification("n3", "complaint_submitted", now, "c3"),
    },
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c4": complaint({ complaintId: "c4" }),
      "complaintRefs/UF-2026-MNOPQR": { complaintId: "c4" },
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

  const staleAssignment = {
    ...underReview,
    status: "assigned",
    verifiedAt: now + 2,
    verifiedBy: "admin_2",
    assignedStaffId: "staff_2",
    assignedStaffName: "Second Staff",
    assignedAt: now + 3,
    updatedAt: now + 3,
  };
  await expectDenied("PATCH", "", {
    uid: "admin_2",
    body: {
      "complaints/c1": staleAssignment,
      "complaintUpdates/c1/u_stale": history(
        "u_stale",
        "admin_2",
        "under_review",
        "assigned",
        now + 3),
      "studentComplaints/student_1/c1": true,
      "notifications/student_1/n_stale": notification(
        "n_stale",
        "complaint_assigned",
        now + 3),
      "complaintCommits/c1": {
        updateId: "u_stale",
        notificationId: "n_stale",
        updatedAt: now + 3,
      },
      "staffAssignments/staff_2/c1": true,
      "staffAssignments/staff_1/c1": null,
    },
  });

  const inactiveAssignment = {
    ...assigned,
    status: "assigned",
    assignedStaffId: "inactive_staff",
    assignedStaffName: "Inactive Staff",
    assignedAt: now + 3,
    updatedAt: now + 3,
  };
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: {
      "complaints/c1": inactiveAssignment,
      "complaintUpdates/c1/u_inactive": history(
        "u_inactive",
        "admin_1",
        "assigned",
        "assigned",
        now + 3),
      "studentComplaints/student_1/c1": true,
      "notifications/student_1/n_inactive": notification(
        "n_inactive",
        "complaint_assigned",
        now + 3),
      "complaintCommits/c1": {
        updateId: "u_inactive",
        notificationId: "n_inactive",
        updatedAt: now + 3,
      },
      "staffAssignments/inactive_staff/c1": true,
      "staffAssignments/staff_1/c1": null,
    },
  });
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
  await expectDenied("GET", "complaints/c1", { uid: "staff_1" });
  await expectDenied("PUT", "complaints/c1/status", {
    uid: "staff_1",
    body: "in_progress",
  });
  const startBeforeAccept = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "assigned",
    newStatus: "in_progress",
    updateId: "u_unaccepted",
    notificationId: "n_unaccepted",
    createdAt: now + 4,
    complaintUpdates: { ...reassigned, status: "in_progress" },
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(
    startBeforeAccept.status < 200 || startBeforeAccept.status >= 300,
    JSON.stringify(startBeforeAccept));

  const acceptResult = await request("PATCH", "", {
    uid: "staff_2",
    body: {
      "complaints/c1/acceptedAt": now + 4,
      "complaints/c1/updatedAt": now + 4,
    },
  });
  assert.ok(acceptResult.status >= 200 && acceptResult.status < 300, JSON.stringify(acceptResult));
  await expectDenied("PATCH", "", {
    uid: "staff_2",
    body: {
      "complaints/c1/acceptedAt": now + 5,
      "complaints/c1/updatedAt": now + 5,
    },
  });

  const accepted = { ...reassigned, acceptedAt: now + 4, updatedAt: now + 4 };
  const inProgress = { ...accepted, status: "in_progress", updatedAt: now + 5 };
  const startResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "assigned",
    newStatus: "in_progress",
    updateId: "u5",
    notificationId: "n5",
    createdAt: now + 5,
    complaintUpdates: inProgress,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(startResult.status >= 200 && startResult.status < 300, JSON.stringify(startResult));

  const progressResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "in_progress",
    updateId: "u6",
    notificationId: "n6",
    createdAt: now + 6,
    complaintUpdates: inProgress,
    notes: "Checked the electrical connection and ordered a replacement part.",
    type: "progress_update",
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(progressResult.status >= 200 && progressResult.status < 300, JSON.stringify(progressResult));
  const emptyProgressResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "in_progress",
    updateId: "u_empty_progress",
    notificationId: "n_empty_progress",
    createdAt: now + 7,
    complaintUpdates: inProgress,
    notes: "",
    type: "progress_update",
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(
    emptyProgressResult.status < 200 || emptyProgressResult.status >= 300,
    JSON.stringify(emptyProgressResult));
  await expectDenied("PATCH", "", {
    uid: "staff_2",
    body: {
      "complaints/c1": { ...inProgress, updatedAt: now + 7 },
      "complaintUpdates/c1/u_short": history(
        "u_short",
        "staff_2",
        "in_progress",
        "in_progress",
        now + 7,
        "short"),
      "studentComplaints/student_1/c1": true,
      "notifications/student_1/n_short": notification(
        "n_short",
        "progress_update",
        now + 7),
      "complaintCommits/c1": {
        updateId: "u_short",
        notificationId: "n_short",
        updatedAt: now + 7,
      },
      "staffAssignments/staff_2/c1": true,
    },
  });

  const resolved = {
    ...inProgress,
    status: "resolved",
    resolutionNotes: "Replaced the faulty ceiling fan capacitor.",
    resolvedAt: now + 8,
    updatedAt: now + 8,
  };
  const shortResolutionResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "resolved",
    updateId: "u_short_resolution",
    notificationId: "n_short_resolution",
    createdAt: now + 8,
    complaintUpdates: {
      ...inProgress,
      status: "resolved",
      resolutionNotes: "Too short.",
      resolvedAt: now + 8,
    },
    notes: "Too short.",
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(
    shortResolutionResult.status < 200 || shortResolutionResult.status >= 300,
    JSON.stringify(shortResolutionResult));
  const resolveResult = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "resolved",
    updateId: "u7",
    notificationId: "n7",
    createdAt: now + 9,
    complaintUpdates: resolved,
    notes: resolved.resolutionNotes,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(resolveResult.status >= 200 && resolveResult.status < 300, JSON.stringify(resolveResult));
  const duplicateResolve = await atomicStatusUpdate({
    uid: "staff_2",
    oldStatus: "in_progress",
    newStatus: "resolved",
    updateId: "u_duplicate_resolve",
    notificationId: "n_duplicate_resolve",
    createdAt: now + 10,
    complaintUpdates: resolved,
    notes: resolved.resolutionNotes,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(
    duplicateResolve.status < 200 || duplicateResolve.status >= 300,
    JSON.stringify(duplicateResolve));
  await expectDenied("PUT", "complaints/c1/status", {
    uid: "staff_2",
    body: "resolved",
  });
  const closed = { ...resolved, status: "closed", closedAt: now + 11, updatedAt: now + 11 };
  const closeResult = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "resolved",
    newStatus: "closed",
    updateId: "u8",
    notificationId: "n8",
    createdAt: now + 11,
    complaintUpdates: closed,
    staffUpdate: { uid: "staff_2" },
  });
  assert.ok(closeResult.status >= 200 && closeResult.status < 300, JSON.stringify(closeResult));
  const studentView = await expectAllowed("GET", "complaints/c1", { uid: "student_1" });
  const adminView = await expectAllowed("GET", "complaints/c1", { uid: "admin_1" });
  assert.equal(studentView.status, "closed");
  assert.equal(adminView.resolutionNotes, resolved.resolutionNotes);
  const studentHistory = await expectAllowed("GET", "complaintUpdates/c1", { uid: "student_1" });
  const adminHistory = await expectAllowed("GET", "complaintUpdates/c1", { uid: "admin_1" });
  assert.equal(studentHistory.u6.notes, "Checked the electrical connection and ordered a replacement part.");
  assert.equal(studentHistory.u7.newStatus, "resolved");
  assert.equal(adminHistory.u8.newStatus, "closed");

  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: { "complaints/c1": { ...closed, status: "submitted", updatedAt: now + 6 } },
  });
});

test("admin rejection requires a reason and catalog writes are admin-only", async () => {
  const category = {
    categoryId: "cat_electrical",
    name: "Electrical & Lighting Updated",
    description: "Fans and power",
    isActive: true,
    createdAt: now,
    updatedAt: now + 1,
  };
  await expectAllowed("PUT", "categories/cat_electrical", { uid: "admin_1", body: category });
  await expectDenied("PUT", "categories/cat_electrical", { uid: "student_1", body: category });
  await expectDenied("PUT", "categories/cat_electrical", { uid: "staff_1", body: category });

  await createComplaint();
  await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "submitted",
    newStatus: "under_review",
    updateId: "u2",
    notificationId: "n2",
    createdAt: now + 1,
    complaintUpdates: complaint({
      status: "under_review",
      reviewedAt: now + 1,
      updatedAt: now + 1,
    }),
  });
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: {
      "complaints/c1": complaint({
        status: "rejected",
        reviewedAt: now + 1,
        rejectedAt: now + 2,
        rejectedBy: "admin_1",
        updatedAt: now + 2,
      }),
      "complaintUpdates/c1/u3": history(
        "u3",
        "admin_1",
        "under_review",
        "rejected",
        now + 2),
      "studentComplaints/student_1/c1": true,
      "notifications/student_1/n3": notification("n3", "complaint_rejected", now + 2),
      "complaintCommits/c1": {
        updateId: "u3",
        notificationId: "n3",
        updatedAt: now + 2,
      },
    },
  });
  const rejected = await atomicStatusUpdate({
    uid: "admin_1",
    oldStatus: "under_review",
    newStatus: "rejected",
    updateId: "u4",
    notificationId: "n4",
    createdAt: now + 3,
    complaintUpdates: complaint({
      status: "rejected",
      reviewedAt: now + 1,
      rejectedAt: now + 3,
      rejectedBy: "admin_1",
      rejectionReason: "Insufficient information",
      updatedAt: now + 3,
    }),
  });
  assert.ok(rejected.status >= 200 && rejected.status < 300, JSON.stringify(rejected));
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

test("Lost & Found reports and private claim evidence follow current catalog and photo rules", async () => {
  const lost = {
    itemId: "lost_1",
    reference: "LF-2026-ABCDEF",
    reporterId: "student_1",
    name: "Blue calculator",
    nameNormalized: "blue calculator",
    itemCategory: "cat_lf_electronics",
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
  await expectDenied("PUT", "lostItems/bad_reference", {
    uid: "student_1",
    body: { ...lost, itemId: "bad_reference", reference: "not-a-reference" },
  });
  await expectAllowed("PUT", "lostItems/lost_2", {
    uid: "student_2",
    body: { ...lost, itemId: "lost_2", reporterId: "student_2" },
  });
  const found = {
    itemId: "found_1",
    reference: "LF-2026-GHIJKL",
    reporterId: "student_1",
    name: "Blue calculator",
    nameNormalized: "blue calculator",
    itemCategory: "cat_lf_electronics",
    description: "Blue scientific calculator found in the reading hall.",
    locationId: "loc_library_hall",
    foundAt: now,
    custodyStatus: "pending_handover",
    status: "open",
    createdAt: now,
  };
  const foundPhoto = { ownerId: "student_1", data: "aGVsbG8=", createdAt: now };
  await expectAllowed("PATCH", "", {
    uid: "student_1",
    body: {
      "foundItems/found_1": found,
      "images/foundItems/found_1": foundPhoto,
      "imageThumbs/foundItems/found_1": { ...foundPhoto, data: "dA==" },
      "notifications/student_1/found_submitted_found_1": notification(
        "found_submitted_found_1",
        "found_submitted",
        now,
        "found_1",
      ),
    },
  });
  await expectAllowed("GET", "lostItems", { uid: "student_2" });
  await expectAllowed("GET", "foundItems", { uid: "student_2" });
  await expectDenied("GET", "lostItems", { uid: "inactive_1" });
  const invalidCustodyFound = {
    ...found,
    itemId: "found_invalid_custody",
    reference: "LF-2026-ZYXWVU",
    custodyStatus: "received",
  };
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "foundItems/found_invalid_custody": invalidCustodyFound,
      "images/foundItems/found_invalid_custody": foundPhoto,
      "imageThumbs/foundItems/found_invalid_custody": { ...foundPhoto, data: "dA==" },
    },
  });

  const receipt = {
    receivedAt: now + 1,
    receivedBy: "admin_1",
    storageLocation: "Administration office, cabinet A",
    internalNotes: "",
  };
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "foundItems/found_1/custodyStatus": "received",
      "custody/found_1": receipt,
      "custodyHistory/found_1/received": {
        action: "received",
        actorUid: "admin_1",
        createdAt: now + 1,
      },
      "notifications/student_1/found_received_found_1": notification(
        "found_received_found_1",
        "found_received",
        now + 1,
        "found_1",
      ),
    },
  });

  const match = {
    matchId: "lost_1_found_1",
    lostItemId: "lost_1",
    foundItemId: "found_1",
    status: "possible",
    score: 90,
    reasons: {
      category: "Category (+25/25)",
      name: "Name similarity 100% (+30/30)",
      description: "Description similarity 75% (+15/20)",
      location: "Same location (+15/15)",
      time: "Found 0 day(s) after loss (+10/10)",
    },
    matchingVersion: "weighted-v1",
    createdAt: now,
    updatedAt: now,
  };
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemMatches/lost_1_found_1": match,
      "userMatches/student_1/lost_1_found_1": true,
      "notifications/student_1/match_found_lost_1_found_1": notification(
        "match_found_lost_1_found_1",
        "match_found",
        now,
        "lost_1_found_1",
      ),
    },
  });
  await expectDenied("PUT", "userMatches/student_1/lost_1_found_1", {
    uid: "student_2",
    body: false,
  });
  await expectAllowed("PUT", "userMatches/student_1/lost_1_found_1", {
    uid: "student_1",
    body: false,
  });
  await expectDenied("PUT", "userMatches/student_1/lost_1_found_1", {
    uid: "student_1",
    body: true,
  });
  await expectDenied("PUT", "itemMatches/lost_1_found_1_missing_score", {
    uid: "admin_1",
    body: {
      ...match,
      matchId: "lost_1_found_1_missing_score",
      score: undefined,
    },
  });
  await expectDenied("PUT", "itemMatches/lost_1_found_1_bad_score", {
    uid: "admin_1",
    body: {
      ...match,
      matchId: "lost_1_found_1_bad_score",
      score: 101,
    },
  });
  const refreshedMatch = { ...match, score: 92, updatedAt: now + 1 };
  await expectAllowed("PUT", "itemMatches/lost_1_found_1", {
    uid: "admin_1",
    body: refreshedMatch,
  });
  await expectAllowed("PUT", "itemMatches/lost_1_found_1", {
    uid: "admin_1",
    body: { ...refreshedMatch, status: "under_review", updatedAt: now + 2 },
  });
  await expectDenied("PUT", "itemMatches/lost_1_found_1", {
    uid: "admin_1",
    body: { ...refreshedMatch, status: "returned", updatedAt: now + 3 },
  });
  await expectDenied("PUT", "itemMatches/lost_2_found_1", {
    uid: "student_2",
    body: {
      ...match,
      matchId: "lost_2_found_1",
      lostItemId: "lost_2",
    },
  });
  const secondMatchId = "lost_2_found_1";
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      [`itemMatches/${secondMatchId}`]: {
        ...match,
        matchId: secondMatchId,
        lostItemId: "lost_2",
      },
      [`userMatches/student_1/${secondMatchId}`]: true,
      [`userMatches/student_2/${secondMatchId}`]: true,
      "notifications/student_1/match_found_lost_2_found_1": notification(
        "match_found_lost_2_found_1",
        "match_found",
        now + 1,
        secondMatchId,
      ),
      "notifications/student_2/match_found_lost_2_found_1": notification(
        "match_found_lost_2_found_1",
        "match_found",
        now + 1,
        secondMatchId,
      ),
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemMatches/lost_2_found_1/status": "under_review",
      "itemMatches/lost_2_found_1/updatedAt": now + 2,
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "itemMatches/lost_2_found_1/status": "verified",
      "itemMatches/lost_2_found_1/updatedAt": now + 3,
    },
  });

  await expectAllowed("PUT", "lostItems/lost_3", {
    uid: "student_3",
    body: {
      ...lost,
      itemId: "lost_3",
      reference: "LF-2026-LMNOPQ",
      reporterId: "student_3",
    },
  });
  const thirdMatchId = "lost_3_found_1";
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      [`itemMatches/${thirdMatchId}`]: {
        ...match,
        matchId: thirdMatchId,
        lostItemId: "lost_3",
      },
      [`userMatches/student_1/${thirdMatchId}`]: true,
      [`userMatches/student_3/${thirdMatchId}`]: true,
      "notifications/student_1/match_found_lost_3_found_1": notification(
        "match_found_lost_3_found_1",
        "match_found",
        now + 1,
        thirdMatchId,
      ),
      "notifications/student_3/match_found_lost_3_found_1": notification(
        "match_found_lost_3_found_1",
        "match_found",
        now + 1,
        thirdMatchId,
      ),
    },
  });

  const claim = {
    evidence: "The serial number ends in 4281 and the initials are on the battery cover.",
    status: "pending",
    createdAt: now,
  };
  await expectDenied("PUT", "claims/found_1/student_2", {
    uid: "student_2",
    body: { ...claim, matchId: "lost_2_found_1" },
  });
  await expectDenied("PATCH", "", {
    uid: "student_2",
    body: {
      "claims/found_1/student_2": { ...claim, lostItemId: "lost_1" },
      "myClaims/student_2/found_1": true,
      "notifications/student_2/claim_submitted_found_1": notification(
        "claim_submitted_found_1",
        "claim_submitted",
        now,
        "found_1",
      ),
    },
  });
  const studentTwoClaim = {
    ...claim,
    lostItemId: "lost_2",
    matchId: secondMatchId,
  };
  await expectAllowed("PATCH", "", {
    uid: "student_2",
    body: {
      "claims/found_1/student_2": studentTwoClaim,
      "myClaims/student_2/found_1": true,
      "notifications/student_2/claim_submitted_found_1": notification(
        "claim_submitted_found_1",
        "claim_submitted",
        now,
        "found_1",
      ),
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "student_3",
    body: {
      "claims/found_1/student_3": {
        ...claim,
        lostItemId: "lost_3",
        matchId: thirdMatchId,
        createdAt: now + 1,
      },
      "myClaims/student_3/found_1": true,
      "notifications/student_3/claim_submitted_found_1": notification(
        "claim_submitted_found_1",
        "claim_submitted",
        now + 1,
        "found_1",
      ),
    },
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "claims/found_1/student_3/status": "more_evidence",
      "claims/found_1/student_3/adminRequest": "Please describe another identifying detail.",
      "verificationRequests/student_3/request_1": {
        requestId: "request_1",
        foundItemId: "found_1",
        claimantUid: "student_3",
        message: "Please describe another identifying detail.",
        status: "pending",
        createdAt: now + 2,
        createdBy: "admin_1",
      },
      "notifications/student_3/claim_more_evidence_found_1_student_3": notification(
        "claim_more_evidence_found_1_student_3",
        "claim_more_evidence",
        now + 2,
        "found_1",
      ),
    },
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "claims/found_1/student_1": claim,
      "myClaims/student_1/found_1": true,
    },
  });
  await expectDenied("PATCH", "", {
    uid: "inactive_1",
    body: {
      "claims/found_1/inactive_1": claim,
      "myClaims/inactive_1/found_1": true,
    },
  });
  await expectDenied("PUT", "claims/found_1/student_2", { uid: "student_2", body: claim });
  await expectAllowed("GET", "claims/found_1/student_2", { uid: "student_2" });
  await expectAllowed("GET", "myClaims/student_2", { uid: "student_2" });
  await expectDenied("GET", "myClaims/student_2", { uid: "student_1" });
  await expectDenied("GET", "claims/found_1/student_2", { uid: "student_1" });
  await expectDenied("GET", "claims/found_1", { uid: "student_2" });
  await expectDenied("GET", "claims/found_1", { uid: "student_1" });
  await expectDenied("GET", "claims", { uid: "admin_1" });
  await expectAllowed("GET", "claims/found_1/student_2", { uid: "admin_1" });
  await expectDenied("PUT", "claims/found_1/student_2", { uid: "student_2", body: { ...claim, status: "approved" } });
  await expectDenied("GET", "verificationRequests/student_2", { uid: "student_1" });
  await expectAllowed("GET", "verificationRequests/student_2", { uid: "admin_1" });
  await expectDenied("PUT", "verificationRequests/student_2/forged_request", {
    uid: "student_2",
    body: {
      requestId: "forged_request",
      foundItemId: "found_1",
      claimantUid: "student_2",
      message: "Please add one identifying detail.",
      status: "pending",
      createdAt: now + 2,
      createdBy: "admin_1",
    },
  });
  const firstEvidenceRequest = {
    requestId: "request_1",
    foundItemId: "found_1",
    claimantUid: "student_2",
    message: "Please describe the scratch near the charging port.",
    status: "pending",
    createdAt: now + 3,
    createdBy: "admin_1",
  };
  const moreEvidenceClaim = {
    ...studentTwoClaim,
    status: "more_evidence",
    adminRequest: firstEvidenceRequest.message,
  };
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "claims/found_1/student_2/status": "more_evidence",
      "claims/found_1/student_2/adminRequest": moreEvidenceClaim.adminRequest,
      "verificationRequests/student_2/request_1": firstEvidenceRequest,
      "notifications/student_2/claim_more_evidence_found_1_student_2": notification(
        "claim_more_evidence_found_1_student_2",
        "claim_more_evidence",
        now + 3,
        "found_1",
      ),
    },
  });
  await expectAllowed("GET", "verificationRequests/student_2", { uid: "student_2" });
  await expectDenied("GET", "verificationRequests/student_2", { uid: "student_1" });
  await expectDenied("PUT", "verificationRequests/student_2/request_1/message", {
    uid: "admin_1",
    body: "An admin cannot rewrite prior request history.",
  });
  const additionalEvidence = "The scratch is a small diagonal mark beside the charging port.";
  await expectAllowed("PATCH", "", {
    uid: "student_2",
    body: {
      "claims/found_1/student_2/additionalEvidence": additionalEvidence,
      "verificationRequests/student_2/request_1/status": "responded",
      "verificationRequests/student_2/request_1/response": additionalEvidence,
      "verificationRequests/student_2/request_1/respondedAt": now + 4,
    },
  });
  await expectDenied("PUT", "verificationRequests/student_2/request_1/response", {
    uid: "student_2",
    body: "A second response that should not replace the first.",
  });
  await expectDenied("PUT", "verificationRequests/student_2/request_1/message", {
    uid: "student_2",
    body: "Changed admin request.",
  });
  await expectAllowed("PATCH", "", {
    uid: "admin_1",
    body: {
      "claims/found_1/student_2/status": "more_evidence",
      "claims/found_1/student_2/adminRequest": "Please share one additional identifying detail.",
      "verificationRequests/student_2/request_2": {
        requestId: "request_2",
        foundItemId: "found_1",
        claimantUid: "student_2",
        message: "Please share one additional identifying detail.",
        status: "pending",
        createdAt: now + 5,
        createdBy: "admin_1",
      },
      "notifications/student_2/claim_more_evidence_found_1_student_2/isRead": false,
      "notifications/student_2/claim_more_evidence_found_1_student_2/createdAt": now + 5,
    },
  });
  await expectDenied("PUT", "claims/found_1/student_2/evidence", {
    uid: "student_2",
    body: "A replacement evidence payload that was not requested.",
  });
  await expectDenied("PUT", "lostItems/future_lost", {
    uid: "student_1",
    body: {
      itemId: "future_lost",
      reference: "LF-2026-MNOPQR",
      reporterId: "student_1",
      name: "Future laptop",
      nameNormalized: "future laptop",
      itemCategory: "cat_lf_electronics",
      description: "A public lost-item description.",
      locationId: "loc_library_hall",
      lostAt: 3000000000000,
      status: "open",
      createdAt: now,
    },
  });
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: {
      "foundItems/found_1/custodyStatus": "received",
      "custody/found_1": receipt,
      "custodyHistory/found_1/received": {
        action: "received",
        actorUid: "admin_1",
        createdAt: now + 5,
      },
    },
  });
  await expectDenied("GET", "custody/found_1", { uid: "student_2" });
  const approvals = await Promise.all([
    request("PATCH", "", {
      uid: "admin_1",
      body: {
        "claims/found_1/student_2/status": "approved",
        "claims/found_1/student_2/approvedAt": now + 6,
        "claimWinners/found_1": "student_2",
        "foundItems/found_1/custodyStatus": "reserved",
        "notifications/student_2/claim_approved_found_1_student_2": notification(
          "claim_approved_found_1_student_2", "claim_approved", now + 6, "found_1"),
      },
    }),
    request("PATCH", "", {
      uid: "admin_1",
      body: {
        "claims/found_1/student_3/status": "approved",
        "claims/found_1/student_3/approvedAt": now + 6,
        "claimWinners/found_1": "student_3",
        "foundItems/found_1/custodyStatus": "reserved",
        "notifications/student_3/claim_approved_found_1_student_3": notification(
          "claim_approved_found_1_student_3", "claim_approved", now + 6, "found_1"),
      },
    }),
  ]);
  assert.equal(
    approvals.filter((result) => result.status >= 200 && result.status < 300).length,
    1,
    "Exactly one simultaneous ownership approval may commit.",
  );
  const winningUid = await expectAllowed("GET", "claimWinners/found_1", { uid: "admin_1" });
  assert.ok(winningUid === "student_2" || winningUid === "student_3");
  const otherUid = winningUid === "student_2" ? "student_3" : "student_2";
  const winningLostId = winningUid === "student_2" ? "lost_2" : "lost_3";
  const winningMatchId = `${winningLostId}_found_1`;
  const lostReporterUid = winningUid;
  const returnNotifications = {
    [`notifications/${winningUid}/item_returned_found_1_${winningUid}`]: notification(
      `item_returned_found_1_${winningUid}`,
      "item_returned",
      now + 7,
      "found_1",
    ),
  };
  if (lostReporterUid !== winningUid) {
    returnNotifications[
      `notifications/${lostReporterUid}/item_returned_found_1_${lostReporterUid}`
    ] = notification(
      `item_returned_found_1_${lostReporterUid}`,
      "item_returned",
      now + 7,
      "found_1",
    );
  }
  const returnUpdates = {
    "foundItems/found_1/status": "returned",
    "foundItems/found_1/custodyStatus": "returned",
    [`lostItems/${winningLostId}/status`]: "returned",
    [`itemMatches/${winningMatchId}/status`]: "returned",
    [`itemMatches/${winningMatchId}/updatedAt`]: now + 7,
    "custody/found_1/returnedAt": now + 7,
    "custody/found_1/returnedBy": "admin_1",
    "custody/found_1/claimantUid": winningUid,
    "custody/found_1/returnNotes": "",
    "custodyHistory/found_1/returned": {
      action: "returned",
      actorUid: "admin_1",
      createdAt: now + 7,
    },
    [`claims/found_1/${winningUid}/status`]: "completed",
    [`claims/found_1/${winningUid}/completedAt`]: now + 7,
    [`claims/found_1/${otherUid}/status`]: "rejected",
    [`claims/found_1/${otherUid}/rejectionReason`]:
      "The item was returned to another verified claimant.",
    [`claims/found_1/${otherUid}/rejectedAt`]: now + 7,
    [`verificationRequests/student_2/request_2/status`]: "closed",
    [`verificationRequests/student_2/request_2/closedAt`]: now + 7,
    [`verificationRequests/student_3/request_1/status`]: "closed",
    [`verificationRequests/student_3/request_1/closedAt`]: now + 7,
    [`notifications/${otherUid}/claim_rejected_found_1_${otherUid}`]: notification(
      `claim_rejected_found_1_${otherUid}`,
      "claim_rejected",
      now + 7,
      "found_1",
    ),
    ...returnNotifications,
  };
  await expectDenied("PATCH", "", { uid: "student_2", body: returnUpdates });
  await expectDenied("PATCH", "", { uid: "inactive_admin", body: returnUpdates });
  await expectAllowed("PATCH", "", { uid: "admin_1", body: returnUpdates });
  await expectDenied("PATCH", "", {
    uid: "admin_1",
    body: {
      "foundItems/found_1/status": "returned",
      "foundItems/found_1/custodyStatus": "returned",
      [`lostItems/${winningLostId}/status`]: "returned",
      [`itemMatches/${winningMatchId}/status`]: "returned",
      [`itemMatches/${winningMatchId}/updatedAt`]: now + 8,
      "custody/found_1/returnedAt": now + 8,
      "custody/found_1/returnedBy": "admin_1",
      "custody/found_1/claimantUid": winningUid,
      "custody/found_1/returnNotes": "",
      "custodyHistory/found_1/returned": {
        action: "returned",
        actorUid: "admin_1",
        createdAt: now + 8,
      },
      [`notifications/${winningUid}/item_returned_found_1_${winningUid}`]: notification(
        `item_returned_found_1_${winningUid}`, "item_returned", now + 8, "found_1"),
    },
  });
  const [returnedFound, returnedLost, returnedMatch, completedClaim, returnedHistory, returnNotice] =
    await Promise.all([
      expectAllowed("GET", "foundItems/found_1", { uid: "admin_1" }),
      expectAllowed("GET", `lostItems/${winningLostId}`, { uid: "admin_1" }),
      expectAllowed("GET", `itemMatches/${winningMatchId}`, { uid: "admin_1" }),
      expectAllowed("GET", `claims/found_1/${winningUid}`, { uid: "admin_1" }),
      expectAllowed("GET", "custodyHistory/found_1", { uid: "admin_1" }),
      expectAllowed("GET", `notifications/${winningUid}/item_returned_found_1_${winningUid}`, {
        uid: "admin_1",
      }),
    ]);
  assert.equal(returnedFound.status, "returned");
  assert.equal(returnedFound.custodyStatus, "returned");
  assert.equal(returnedLost.status, "returned");
  assert.equal(returnedMatch.status, "returned");
  assert.equal(completedClaim.status, "completed");
  assert.equal(returnedHistory.returned.createdAt, now + 7);
  assert.equal(returnNotice.createdAt, now + 7);
  await expectDenied("PUT", "claimWinners/found_1", {
    uid: "admin_1",
    body: "student_1",
  });
});

test("active students can browse campus reports and read the published Lost & Found office details", async () => {
  const settings = {
    officeName: "Campus Lost & Found",
    officeLocation: "Administration Building, Room 12",
    handoverInstructions: "Submit the item at the office desk.",
    collectionInstructions: "Bring your student ID for collection.",
  };
  await expectAllowed("PUT", "settings/lostFound", {
    uid: "admin_1",
    body: settings,
  });
  await expectAllowed("GET", "settings/lostFound", { uid: "student_1" });
  await expectDenied("PUT", "settings/lostFound", {
    uid: "student_1",
    body: settings,
  });
  await expectDenied("GET", "settings/lostFound", { uid: "inactive_1" });
  await expectDenied("GET", "foundItems", { uid: "inactive_1" });
});

test("phase 10 notifications and feedback are owned and bounded", async () => {
  await createComplaint();
  await expectDenied("PUT", "notifications/student_1/forged", {
    uid: "student_1",
    body: {
      notificationId: "forged",
      title: "Forged event",
      message: "A client-created notification.",
      type: "complaint_closed",
      relatedRecordId: "c1",
      isRead: false,
      createdAt: now,
    },
  });
  await expectDenied("PUT", "feedback/c1", {
    uid: "student_1",
    body: {
      complaintId: "c1",
      studentId: "student_1",
      rating: 6,
      comment: "Invalid rating.",
      createdAt: now,
    },
  });
  await expectDenied("PUT", "feedback/c1", {
    uid: "student_1",
    body: {
      complaintId: "c1",
      studentId: "student_1",
      rating: 5,
      comment: "x".repeat(501),
      createdAt: now,
    },
  });
  await expectDenied("PUT", "feedback/c1", {
    uid: "student_1",
    body: {
      complaintId: "c1",
      studentId: "student_1",
      rating: 5,
      createdAt: now,
    },
  });
  await expectDenied("PUT", "feedback/c1", {
    uid: "student_2",
    body: {
      complaintId: "c1",
      studentId: "student_2",
      rating: 5,
      createdAt: now,
    },
  });
  await expectDenied("PATCH", "", {
    uid: "student_1",
    body: {
      "complaints/c1/status": "closed",
      "complaints/c1/closedAt": now + 1,
      "complaints/c1/updatedAt": now + 1,
    },
  });
  await expectDenied("PUT", "notifications/student_1/n1", {
    uid: "student_1",
    body: {
      notificationId: "n1",
      title: "Complaint submitted",
      message: "Your complaint was submitted.",
      type: "complaint_submitted",
      relatedRecordId: "c1",
      isRead: false,
      createdAt: now,
    },
  });
});
