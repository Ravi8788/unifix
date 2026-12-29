import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createQrLoginHandlers } from "../lib/qr-login-core.mjs";

function makeHarness({ nullFirstSessionTransaction = false } = {}) {
  const records = new Map();
  const users = {
    "admin-uid": { uid: "admin-uid", role: "admin", isActive: true },
    "other-admin-uid": { uid: "other-admin-uid", role: "admin", isActive: true },
    "student-uid": { uid: "student-uid", role: "student", isActive: true },
  };
  let time = 1_700_000_000_000;
  let randomByte = 1;
  let tokenCount = 0;
  let sendNullSessionTransaction = nullFirstSessionTransaction;
  const sessionTransactionCalls = [];

  const snapshot = (value) => ({
    exists: () => value !== undefined,
    val: () => value === undefined ? null : structuredClone(value),
  });
  const database = {
    ref(path) {
      return {
        async get() {
          const parts = path.split("/");
          const value = parts[0] === "users"
            ? users[parts[1]]
            : records.get(parts[1]);
          if (parts[0] === "qrLoginSessions" && parts.length > 2
            && value !== undefined) {
            return snapshot(parts.slice(2).reduce((current, part) => current?.[part], value));
          }
          return snapshot(value);
        },
        async set(value) {
          const parts = path.split("/");
          if (parts[0] === "users") {
            users[parts[1]] = value;
          } else if (parts.length === 2) {
            records.set(parts[1], structuredClone(value));
          } else {
            const record = records.get(parts[1]);
            if (record) record[parts[2]] = value;
          }
        },
        async transaction(update) {
          const parts = path.split("/");
          const current = records.get(parts[1]);
          const isSessionTransaction = parts[0] === "qrLoginSessions";
          const inputs = [];
          if (isSessionTransaction) sessionTransactionCalls.push(inputs);
          const runUpdate = (value) => {
            if (isSessionTransaction) inputs.push(value == null ? null : structuredClone(value));
            return update(value);
          };
          if (parts[0] === "qrLoginSessions" && sendNullSessionTransaction) {
            sendNullSessionTransaction = false;
            let next = runUpdate(null);
            if (current !== undefined && next === null) {
              const serverValue = structuredClone(current);
              next = runUpdate(serverValue);
            }
            if (next === undefined) {
              return { committed: false, snapshot: snapshot(undefined) };
            }
            if (next === null) {
              records.delete(parts[1]);
              return { committed: true, snapshot: snapshot(undefined) };
            }
            records.set(parts[1], structuredClone(next));
            return { committed: true, snapshot: snapshot(next) };
          }
          const input = current === undefined ? null : structuredClone(current);
          const next = runUpdate(input);
          if (next === undefined) return { committed: false, snapshot: snapshot(current) };
          if (next === null) {
            records.delete(parts[1]);
            return { committed: true, snapshot: snapshot(undefined) };
          }
          records.set(parts[1], structuredClone(next));
          return { committed: true, snapshot: snapshot(next) };
        },
      };
    },
  };
  const handlers = createQrLoginHandlers({
    database,
    auth: {
      async verifyIdToken(token) {
        if (token === "invalid") throw new Error("bad token");
        const uid = token === "student-token" ? "student-uid"
          : token === "other-admin-token" ? "other-admin-uid" : "admin-uid";
        return { uid };
      },
    },
    async createCustomToken(uid) {
      tokenCount += 1;
      return `custom-${uid}-${tokenCount}`;
    },
    hashMatchCode(sessionId, code) {
      return createHash("sha256").update(`${sessionId}:${code}`).digest("hex");
    },
    now: () => time,
    bytes(length) {
      return Buffer.alloc(length, randomByte++);
    },
    integer: () => 7,
  });

  const post = (handler, body = {}, token = "admin-token") => handler({
    httpMethod: "POST",
    headers: {
      authorization: `Bearer ${token}`,
      "user-agent": "Chrome/123 Windows",
    },
    body: JSON.stringify(body),
  });
  const createSession = async () => {
    const response = await post(handlers.create);
    assert.equal(response.statusCode, 201);
    return JSON.parse(response.body);
  };
  const decide = (session, code = session.matchCode, decision = "approve", token) => (
    post(handlers.decide, { sessionId: session.sessionId, code, decision }, token)
  );
  const poll = (session) => post(handlers.poll, {
    sessionId: session.sessionId,
    secret: session.browserSecret,
  }, "");

  return {
    handlers,
    users,
    records,
    post,
    createSession,
    decide,
    poll,
    sessionTransactionCalls: () => sessionTransactionCalls,
    advance(milliseconds) {
      time += milliseconds;
    },
    tokenCount: () => tokenCount,
  };
}

test("creates a short-lived session with only hashes persisted", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const stored = harness.records.get(session.sessionId);

  assert.equal(session.matchCode, "07");
  assert.equal(session.expiresAt - 1_700_000_000_000, 180_000);
  assert.equal(stored.failedCodeAttempts, 0);
  assert.equal(stored.secretHash, createHash("sha256")
    .update(session.browserSecret).digest("hex"));
  assert.equal("browserSecret" in stored, false);
  assert.equal("matchCode" in stored, false);
  assert.equal("customToken" in stored, false);
});

test("session details and pending browser checks do not consume a session", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const details = await harness.post(
    harness.handlers.info,
    { sessionId: session.sessionId },
  );
  const browserStatus = JSON.parse((await harness.poll(session)).body);

  assert.equal(JSON.parse(details.body).status, "pending");
  assert.equal(JSON.parse(details.body).attemptsRemaining, 3);
  assert.equal(browserStatus.status, "pending");
  assert.equal(harness.records.get(session.sessionId).status, "pending");
  assert.equal(harness.tokenCount(), 0);
});

test("active admin approval yields one custom token and later polling cannot reuse it", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const decision = JSON.parse((await harness.decide(session)).body);
  assert.equal(decision.status, "approved");

  const first = JSON.parse((await harness.poll(session)).body);
  const second = JSON.parse((await harness.poll(session)).body);
  const repeatedApproval = JSON.parse((await harness.decide(session)).body);
  const otherAdminApproval = JSON.parse((await harness.decide(
    session, session.matchCode, "approve", "other-admin-token",
  )).body);
  const detailsAfterSuccess = JSON.parse((await harness.post(
    harness.handlers.info,
    { sessionId: session.sessionId },
  )).body);
  assert.equal(first.status, "used");
  assert.equal(first.reasonCode, "OK");
  assert.equal(first.customToken, "custom-admin-uid-1");
  assert.equal(second.status, "used");
  assert.equal(second.reasonCode, "ALREADY_USED");
  assert.equal("customToken" in second, false);
  assert.equal(repeatedApproval.status, "already_approved");
  assert.equal(repeatedApproval.reasonCode, "OK");
  assert.equal(otherAdminApproval.status, "used");
  assert.equal(otherAdminApproval.reasonCode, "ALREADY_USED");
  assert.equal(detailsAfterSuccess.status, "already_approved");
  assert.equal(harness.tokenCount(), 1);
  assert.equal("customToken" in harness.records.get(session.sessionId), false);
});

test("create, details, approval, and browser status survive a null-first transaction callback", async () => {
  const harness = makeHarness({ nullFirstSessionTransaction: true });
  const session = await harness.createSession();
  const details = JSON.parse((await harness.post(
    harness.handlers.info,
    { sessionId: session.sessionId },
  )).body);
  const approval = JSON.parse((await harness.decide(session)).body);
  const browserStatus = JSON.parse((await harness.poll(session)).body);

  assert.equal(details.status, "pending");
  assert.equal(details.reasonCode, "OK");
  assert.equal(approval.status, "approved");
  assert.equal(approval.reasonCode, "OK");
  assert.equal(browserStatus.status, "used");
  assert.equal(browserStatus.reasonCode, "OK");
  assert.equal(browserStatus.customToken, "custom-admin-uid-1");
  assert.deepEqual(
    harness.sessionTransactionCalls()[0].map((input) => input?.status ?? null),
    [null, "pending"],
  );
  assert.equal(harness.records.get(session.sessionId).status, "used");
});

test("decisions distinguish approved and used sessions from expired sessions", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  await harness.decide(session);

  const repeatedApproval = JSON.parse((await harness.decide(session)).body);
  assert.equal(repeatedApproval.status, "already_approved");

  await harness.poll(session);
  const reusedSession = JSON.parse((await harness.decide(session)).body);
  assert.equal(reusedSession.status, "already_approved");
});

test("simultaneous approval requests are idempotent and both report success", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();

  const responses = await Promise.all([
    harness.decide(session),
    harness.decide(session),
  ]);
  const states = responses.map((response) => JSON.parse(response.body).status).sort();

  assert.deepEqual(states, ["already_approved", "approved"]);
  assert.equal(harness.records.get(session.sessionId).status, "approved");
});

test("admin rejection ends the session without issuing a token", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const decision = JSON.parse((await harness.decide(session, session.matchCode, "reject")).body);
  const result = JSON.parse((await harness.poll(session)).body);

  assert.equal(decision.status, "rejected");
  assert.equal(decision.reasonCode, "CANCELLED");
  assert.equal(result.reason, "admin_rejected");
  assert.equal(harness.tokenCount(), 0);
});

test("wrong match codes allow three attempts and do not end the session early", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const first = JSON.parse((await harness.decide(session, "99")).body);
  const second = JSON.parse((await harness.decide(session, "98")).body);
  const third = JSON.parse((await harness.decide(session, "97")).body);
  const result = JSON.parse((await harness.poll(session)).body);

  assert.deepEqual(first, {
    status: "pending",
    reason: "wrong_code",
    reasonCode: "WRONG_CODE",
    attemptsRemaining: 2,
  });
  assert.deepEqual(second, {
    status: "pending",
    reason: "wrong_code",
    reasonCode: "WRONG_CODE",
    attemptsRemaining: 1,
  });
  assert.deepEqual(third, {
    status: "rejected",
    reason: "too_many_wrong_codes",
    reasonCode: "WRONG_CODE",
    attemptsRemaining: 0,
  });
  assert.equal(result.status, "rejected");
  assert.equal(result.reason, "too_many_wrong_codes");
  assert.equal(harness.records.get(session.sessionId).failedCodeAttempts, 3);
  assert.equal(harness.tokenCount(), 0);
});

test("an empty match code does not consume an attempt or close the session", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const response = await harness.decide(session, "");

  assert.equal(response.statusCode, 400);
  assert.equal(harness.records.get(session.sessionId).status, "pending");
  assert.equal(harness.records.get(session.sessionId).failedCodeAttempts, 0);
});

test("missing sessions and non-admin requests return stable reason codes", async () => {
  const harness = makeHarness();
  const missing = await harness.post(
    harness.handlers.info,
    { sessionId: "A".repeat(32) },
  );
  const missingDecision = await harness.decide({
    sessionId: "B".repeat(32),
    matchCode: "07",
  });
  const session = await harness.createSession();
  const notAdmin = await harness.decide(
    session,
    session.matchCode,
    "approve",
    "student-token",
  );

  assert.equal(JSON.parse(missing.body).reasonCode, "NOT_FOUND");
  assert.equal(JSON.parse(missingDecision.body).reasonCode, "NOT_FOUND");
  assert.equal(harness.records.has("B".repeat(32)), false);
  assert.equal(JSON.parse(notAdmin.body).reasonCode, "NOT_ADMIN");
});

test("expired sessions cannot be approved or exchanged", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  harness.advance(180_001);

  const decision = JSON.parse((await harness.decide(session)).body);
  const result = JSON.parse((await harness.poll(session)).body);
  assert.equal(decision.status, "expired");
  assert.equal(decision.reasonCode, "EXPIRED");
  assert.equal(result.status, "expired");
  assert.equal(result.reasonCode, "EXPIRED");
  assert.equal(harness.tokenCount(), 0);
});

test("approved sessions expire according to server time before the phone reports success", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  await harness.decide(session);
  harness.advance(180_001);

  const info = await harness.post(
    harness.handlers.info,
    { sessionId: session.sessionId },
  );
  const decision = JSON.parse((await harness.decide(session)).body);

  assert.equal(JSON.parse(info.body).status, "expired");
  assert.equal(JSON.parse(info.body).reasonCode, "EXPIRED");
  assert.equal(decision.status, "expired");
  assert.equal(decision.reasonCode, "EXPIRED");
  assert.equal(harness.records.get(session.sessionId).status, "expired");
});

test("student, invalid-token, and inactive-admin requests cannot approve", async () => {
  const harness = makeHarness();
  const studentSession = await harness.createSession();
  const inspect = await harness.post(
    harness.handlers.info,
    { sessionId: studentSession.sessionId },
    "student-token",
  );
  assert.equal(inspect.statusCode, 403);
  const student = await harness.decide(studentSession, studentSession.matchCode, "approve", "student-token");
  assert.equal(student.statusCode, 403);

  const invalidSession = await harness.createSession();
  const invalid = await harness.decide(invalidSession, invalidSession.matchCode, "approve", "invalid");
  assert.equal(invalid.statusCode, 403);

  const inactiveSession = await harness.createSession();
  harness.users["admin-uid"].isActive = false;
  const inactive = await harness.decide(inactiveSession, inactiveSession.matchCode);
  assert.equal(inactive.statusCode, 403);
  assert.equal(harness.tokenCount(), 0);
});

test("authorization failures return a stable code and log no token", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const originalWarn = console.warn;
  const originalError = console.error;
  const logs = [];
  console.warn = (...args) => logs.push(args);
  console.error = (...args) => logs.push(args);

  try {
    const response = await harness.decide(session, session.matchCode, "approve", "invalid");
    assert.equal(response.statusCode, 403);
    assert.equal(JSON.parse(response.body).reasonCode, "NOT_ADMIN");
  } finally {
    console.warn = originalWarn;
    console.error = originalError;
  }

  assert.ok(logs.some((entry) => JSON.stringify(entry).includes("admin-id-token-verification")));
  assert.ok(logs.every((entry) => !JSON.stringify(entry).includes("invalid")));
});

test("RTDB clients are explicitly denied session and rate-limit access", async () => {
  const contents = await readFile(
    new URL("../../../firebase/database.rules.json", import.meta.url),
    "utf8",
  );
  const rules = JSON.parse(contents).rules;
  for (const path of ["qrLoginSessions", "qrLoginRateLimits"]) {
    assert.equal(rules[path]?.[".read"], false);
    assert.equal(rules[path]?.[".write"], false);
  }
});

test("simultaneous browser polls mint only one deliverable token", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  await harness.decide(session);

  const responses = await Promise.all([harness.poll(session), harness.poll(session)]);
  const bodies = responses.map((response) => JSON.parse(response.body));
  assert.equal(harness.tokenCount(), 1);
  assert.equal(bodies.filter((body) => typeof body.customToken === "string").length, 1);
});

test("status-change logs include reasons and exclude session secrets and codes", async () => {
  const harness = makeHarness();
  const originalInfo = console.info;
  const logs = [];
  console.info = (...args) => logs.push(args);
  let session;
  try {
    session = await harness.createSession();
    const details = await harness.post(
      harness.handlers.info,
      { sessionId: session.sessionId },
    );
    assert.equal(JSON.parse(details.body).status, "pending");
    await harness.decide(session);
    const status = JSON.parse((await harness.poll(session)).body);
    assert.equal(status.status, "used");
    assert.equal(typeof status.customToken, "string");
  } finally {
    console.info = originalInfo;
  }

  assert.deepEqual(logs.map((entry) => {
    const { from, to, reason, reasonCode } = entry[1];
    return { from, to, reason, reasonCode };
  }), [
    { from: null, to: "pending", reason: "session_created", reasonCode: "OK" },
    { from: "pending", to: "approved", reason: "admin_approved", reasonCode: "OK" },
    { from: "approved", to: "claiming", reason: "browser_claimed", reasonCode: "OK" },
    { from: "claiming", to: "used", reason: "token_issued", reasonCode: "OK" },
  ]);
  const expectedSessionRef = createHash("sha256")
    .update(session.sessionId).digest("hex").slice(0, 16);
  assert.ok(logs.every((entry) => entry[1].sessionRef === expectedSessionRef));
  const serialized = JSON.stringify(logs);
  assert.equal(serialized.includes(session.sessionId), false);
  assert.equal(serialized.includes(session.browserSecret), false);
  assert.equal(serialized.includes(session.matchCode), false);
  assert.equal(serialized.includes("custom-admin-uid"), false);
});
