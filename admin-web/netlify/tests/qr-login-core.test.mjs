import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createQrLoginHandlers } from "../lib/qr-login-core.mjs";

function makeHarness() {
  const records = new Map();
  const users = {
    "admin-uid": { uid: "admin-uid", role: "admin", isActive: true },
    "student-uid": { uid: "student-uid", role: "student", isActive: true },
  };
  let time = 1_700_000_000_000;
  let randomByte = 1;
  let tokenCount = 0;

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
          const next = update(current === undefined ? null : structuredClone(current));
          if (next === undefined) return { committed: false, snapshot: snapshot(current) };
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
        return { uid: token === "student-token" ? "student-uid" : "admin-uid" };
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
  assert.equal(session.expiresAt - 1_700_000_000_000, 120_000);
  assert.equal(stored.secretHash, createHash("sha256")
    .update(session.browserSecret).digest("hex"));
  assert.equal("browserSecret" in stored, false);
  assert.equal("matchCode" in stored, false);
  assert.equal("customToken" in stored, false);
});

test("active admin approval yields one custom token and later polling cannot reuse it", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const decision = JSON.parse((await harness.decide(session)).body);
  assert.equal(decision.status, "approved");

  const first = JSON.parse((await harness.poll(session)).body);
  const second = JSON.parse((await harness.poll(session)).body);
  assert.equal(first.status, "used");
  assert.equal(first.customToken, "custom-admin-uid-1");
  assert.equal(second.status, "used");
  assert.equal("customToken" in second, false);
  assert.equal(harness.tokenCount(), 1);
  assert.equal("customToken" in harness.records.get(session.sessionId), false);
});

test("admin rejection ends the session without issuing a token", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const decision = JSON.parse((await harness.decide(session, session.matchCode, "reject")).body);
  const result = JSON.parse((await harness.poll(session)).body);

  assert.equal(decision.status, "rejected");
  assert.equal(result.reason, "admin_rejected");
  assert.equal(harness.tokenCount(), 0);
});

test("wrong match code rejects the session without issuing a token", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  const decision = JSON.parse((await harness.decide(session, "99")).body);
  const result = JSON.parse((await harness.poll(session)).body);

  assert.equal(decision.reason, "wrong_code");
  assert.equal(result.reason, "wrong_code");
  assert.equal(harness.tokenCount(), 0);
});

test("expired sessions cannot be approved or exchanged", async () => {
  const harness = makeHarness();
  const session = await harness.createSession();
  harness.advance(120_001);

  const decision = JSON.parse((await harness.decide(session)).body);
  const result = JSON.parse((await harness.poll(session)).body);
  assert.equal(decision.status, "expired");
  assert.equal(result.status, "expired");
  assert.equal(harness.tokenCount(), 0);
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
