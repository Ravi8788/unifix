import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import test from "node:test";

const projectId = "demo-unifix-campus";
const authUrl = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1";
const databaseNamespace = `${projectId}-default-rtdb`;
const databaseUrl = "http://127.0.0.1:9000";

async function postJson(url, body) {
  const response = await fetch(url, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body),
  });
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  assert.ok(response.ok, `POST ${url} failed (${response.status}): ${JSON.stringify(data)}`);
  return data;
}

test("Email/Password Auth emulator signs in a student who can access their RTDB profile", async () => {
  const email = `student-${randomUUID()}@example.test`;
  const password = `LocalTestOnly-${randomUUID()}-A1!`;
  const signUp = await postJson(
    `${authUrl}/accounts:signUp?key=fake-api-key`,
    { email, password, returnSecureToken: true },
  );
  const signIn = await postJson(
    `${authUrl}/accounts:signInWithPassword?key=fake-api-key`,
    { email, password, returnSecureToken: true },
  );

  assert.equal(signIn.localId, signUp.localId);
  assert.ok(signIn.idToken);

  const profile = {
    uid: signIn.localId,
    name: "Local Emulator Student",
    email,
    role: "student",
    isActive: true,
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };
  const path = `/users/${encodeURIComponent(signIn.localId)}.json`;
  const url = `${databaseUrl}${path}?ns=${databaseNamespace}&auth=${encodeURIComponent(signIn.idToken)}`;
  const write = await fetch(url, {
    method: "PUT",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(profile),
  });
  assert.ok(write.ok, `Student profile write failed (${write.status}): ${await write.text()}`);

  const read = await fetch(url);
  assert.ok(read.ok, `Student profile read failed (${read.status})`);
  assert.equal((await read.json()).uid, signIn.localId);

  const privilegeEscalation = await fetch(url, {
    method: "PUT",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ ...profile, role: "admin" }),
  });
  assert.equal(privilegeEscalation.status, 401, "Student profile must not self-escalate to admin");
});

test("Provisioned admin and staff accounts can sign in and read their active RTDB profiles", async () => {
  for (const role of ["admin", "staff"]) {
    const email = `${role}-${randomUUID()}@example.test`;
    const password = `LocalTestOnly-${randomUUID()}-A1!`;
    const signUp = await postJson(
      `${authUrl}/accounts:signUp?key=fake-api-key`,
      { email, password, returnSecureToken: true },
    );
    const signIn = await postJson(
      `${authUrl}/accounts:signInWithPassword?key=fake-api-key`,
      { email, password, returnSecureToken: true },
    );
    assert.equal(signIn.localId, signUp.localId);

    const profile = {
      uid: signIn.localId,
      name: `Local Emulator ${role}`,
      email,
      role,
      isActive: true,
      createdAt: Date.now(),
      updatedAt: Date.now(),
    };
    const path = `/users/${encodeURIComponent(signIn.localId)}.json`;
    const ownerUrl = `${databaseUrl}${path}?ns=${databaseNamespace}`;
    const provision = await fetch(ownerUrl, {
      method: "PUT",
      headers: {
        authorization: "Bearer owner",
        "content-type": "application/json",
      },
      body: JSON.stringify(profile),
    });
    assert.ok(provision.ok, `${role} profile provisioning failed (${provision.status})`);

    const profileUrl = `${ownerUrl}&auth=${encodeURIComponent(signIn.idToken)}`;
    const read = await fetch(profileUrl);
    assert.ok(read.ok, `${role} profile read failed (${read.status})`);
    assert.equal((await read.json()).role, role);
  }
});

test("Admin provisions staff without losing the admin session and duplicate email is rejected", async () => {
  const adminEmail = `admin-${randomUUID()}@example.test`;
  const adminPassword = `LocalTestOnly-${randomUUID()}-A1!`;
  const adminCreated = await postJson(
    `${authUrl}/accounts:signUp?key=fake-api-key`,
    { email: adminEmail, password: adminPassword, returnSecureToken: true },
  );
  const adminProfile = {
    uid: adminCreated.localId,
    name: "Local Emulator Admin",
    email: adminEmail,
    role: "admin",
    isActive: true,
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };
  const adminProfileUrl =
    `${databaseUrl}/users/${encodeURIComponent(adminCreated.localId)}.json?ns=${databaseNamespace}`;
  const adminProvision = await fetch(adminProfileUrl, {
    method: "PUT",
    headers: {
      authorization: "Bearer owner",
      "content-type": "application/json",
    },
    body: JSON.stringify(adminProfile),
  });
  assert.ok(adminProvision.ok, "Admin profile setup failed");

  const adminLogin = await postJson(
    `${authUrl}/accounts:signInWithPassword?key=fake-api-key`,
    { email: adminEmail, password: adminPassword, returnSecureToken: true },
  );
  const staffEmail = `staff-${randomUUID()}@example.test`;
  const staffPassword = `LocalTestOnly-${randomUUID()}-A1!`;
  const staffCreated = await postJson(
    `${authUrl}/accounts:signUp?key=fake-api-key`,
    { email: staffEmail, password: staffPassword, returnSecureToken: true },
  );
  const staffProfile = {
    uid: staffCreated.localId,
    name: "Local Emulator Staff",
    email: staffEmail,
    phone: "5551234567",
    role: "staff",
    department: "Facilities",
    rollNumber: "",
    academicYear: "",
    specialization: "Electrical",
    isActive: true,
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };
  const staffProfileUrl =
    `${databaseUrl}/users/${encodeURIComponent(staffCreated.localId)}.json?ns=${databaseNamespace}&auth=${encodeURIComponent(adminLogin.idToken)}`;
  const staffProfileWrite = await fetch(staffProfileUrl, {
    method: "PUT",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(staffProfile),
  });
  assert.ok(
    staffProfileWrite.ok,
    `Admin could not create the staff profile (${staffProfileWrite.status}): ${await staffProfileWrite.text()}`,
  );

  const adminStillSignedIn = await fetch(
    `${adminProfileUrl}&auth=${encodeURIComponent(adminLogin.idToken)}`,
  );
  assert.ok(adminStillSignedIn.ok, "Admin session was lost while creating staff");
  assert.equal((await adminStillSignedIn.json()).role, "admin");

  const staffLogin = await postJson(
    `${authUrl}/accounts:signInWithPassword?key=fake-api-key`,
    { email: staffEmail, password: staffPassword, returnSecureToken: true },
  );
  assert.equal(staffLogin.localId, staffCreated.localId);
  assert.ok(staffLogin.idToken);

  const resetEmail = await postJson(
    `${authUrl}/accounts:sendOobCode?key=fake-api-key`,
    { requestType: "PASSWORD_RESET", email: staffEmail },
  );
  assert.equal(resetEmail.email, staffEmail);

  const duplicateResponse = await fetch(
    `${authUrl}/accounts:signUp?key=fake-api-key`,
    {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ email: staffEmail, password: staffPassword, returnSecureToken: true }),
    },
  );
  const duplicateResult = await duplicateResponse.json();
  assert.equal(duplicateResponse.status, 400);
  assert.equal(duplicateResult.error?.message, "EMAIL_EXISTS");

  const deactivateResponse = await fetch(staffProfileUrl, {
    method: "PATCH",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ isActive: false, updatedAt: Date.now() }),
  });
  assert.ok(deactivateResponse.ok, "Admin could not deactivate staff");
  const restrictedAccess = await fetch(
    `${databaseUrl}/categories.json?ns=${databaseNamespace}&auth=${encodeURIComponent(staffLogin.idToken)}`,
  );
  assert.equal(restrictedAccess.status, 401, "Inactive staff must lose application data access");
  const inactiveStaffLogin = await postJson(
    `${authUrl}/accounts:signInWithPassword?key=fake-api-key`,
    { email: staffEmail, password: staffPassword, returnSecureToken: true },
  );
  assert.equal(inactiveStaffLogin.localId, staffCreated.localId);
});
