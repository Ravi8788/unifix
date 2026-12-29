import assert from "node:assert/strict";
import test from "node:test";
import {
  invokeQrHandler,
  parseServiceAccount,
} from "../lib/qr-login-runtime.mjs";

test("service-account parsing normalizes escaped private-key newlines", () => {
  const input = JSON.stringify({
    project_id: "unifix-da87c",
    client_email: "admin@example.test",
    private_key: "-----BEGIN PRIVATE KEY-----\\nkey\\n-----END PRIVATE KEY-----\\n",
  });

  const serviceAccount = parseServiceAccount(input);

  assert.equal(
    serviceAccount.private_key,
    "-----BEGIN PRIVATE KEY-----\nkey\n-----END PRIVATE KEY-----\n",
  );
});

test("missing service-account configuration returns a clear response and safe log", async () => {
  const originalValue = process.env.FIREBASE_SERVICE_ACCOUNT;
  const hadOriginalValue = Object.hasOwn(process.env, "FIREBASE_SERVICE_ACCOUNT");
  const originalConsoleError = console.error;
  const logs = [];
  delete process.env.FIREBASE_SERVICE_ACCOUNT;
  console.error = (...args) => logs.push(args);

  try {
    const result = await invokeQrHandler("create", {
      httpMethod: "POST",
      headers: {},
      body: "{}",
    });

    assert.equal(result.statusCode, 503);
    assert.equal(
      JSON.parse(result.body).error,
      "QR login is not configured. Contact the site administrator.",
    );
    assert.equal(JSON.parse(result.body).reasonCode, "CONFIG");
    assert.equal(result.headers["X-UniFix-Reason-Code"], "CONFIG");
    assert.equal(logs.length, 1);
    assert.deepEqual(logs[0][1], {
      step: "configuration",
      reasonCode: "CONFIG",
      errorCode: "MISSING_FIREBASE_SERVICE_ACCOUNT",
    });
  } finally {
    console.error = originalConsoleError;
    if (hadOriginalValue) process.env.FIREBASE_SERVICE_ACCOUNT = originalValue;
    else delete process.env.FIREBASE_SERVICE_ACCOUNT;
  }
});
