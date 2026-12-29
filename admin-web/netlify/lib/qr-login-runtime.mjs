import { createHmac, createHash } from "node:crypto";
import { cert, getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getDatabase } from "firebase-admin/database";
import { createQrLoginHandlers, HttpError } from "./qr-login-core.mjs";

const APP_NAME = "unifix-netlify-qr-login";
const DATABASE_URL = "https://unifix-da87c-default-rtdb.firebaseio.com";
let handlers;

export class QrLoginConfigurationError extends Error {
  constructor(code) {
    super("QR login is not configured.");
    this.name = "QrLoginConfigurationError";
    this.code = code;
    this.reasonCode = "CONFIG";
  }
}

function safeErrorCode(error, fallback = "UNKNOWN") {
  const candidate = error && typeof error === "object" && "code" in error
    ? String(error.code)
    : error instanceof Error ? error.name : fallback;
  return /^[A-Za-z0-9_./-]{1,80}$/.test(candidate) ? candidate : fallback;
}

function logFailure(step, error, fallbackCode, reasonCode) {
  console.error("[qr-login] operation failed", {
    step,
    reasonCode: reasonCode
      ?? (error instanceof QrLoginConfigurationError ? "CONFIG" : "SERVER_ERROR"),
    errorCode: safeErrorCode(error, fallbackCode),
  });
}

export function parseServiceAccount(serviceAccountText) {
  let serviceAccount;
  try {
    serviceAccount = JSON.parse(serviceAccountText);
  } catch (error) {
    logFailure("service-account-parse", error, "INVALID_JSON", "CONFIG");
    throw new QrLoginConfigurationError("INVALID_SERVICE_ACCOUNT_JSON");
  }
  if (!serviceAccount || typeof serviceAccount !== "object" || Array.isArray(serviceAccount)
    || typeof serviceAccount.project_id !== "string"
    || typeof serviceAccount.private_key !== "string"
    || typeof serviceAccount.client_email !== "string") {
    logFailure("service-account-validate", null, "INVALID_SERVICE_ACCOUNT", "CONFIG");
    throw new QrLoginConfigurationError("INVALID_SERVICE_ACCOUNT");
  }
  return {
    ...serviceAccount,
    private_key: serviceAccount.private_key.replace(/\\n/g, "\n"),
  };
}

function getHandlers() {
  if (handlers) return handlers;
  const serviceAccountText = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!serviceAccountText?.trim()) {
    logFailure("configuration", null, "MISSING_FIREBASE_SERVICE_ACCOUNT", "CONFIG");
    throw new QrLoginConfigurationError("MISSING_FIREBASE_SERVICE_ACCOUNT");
  }

  const serviceAccount = parseServiceAccount(serviceAccountText);
  let app;
  try {
    app = getApps().find((candidate) => candidate.name === APP_NAME)
      ?? initializeApp({
        credential: cert(serviceAccount),
        databaseURL: DATABASE_URL,
        projectId: serviceAccount.project_id,
      }, APP_NAME);
  } catch (error) {
    logFailure("admin-sdk-initialize", error, "ADMIN_SDK_INITIALIZATION_FAILED", "CONFIG");
    throw new QrLoginConfigurationError("ADMIN_SDK_INITIALIZATION_FAILED");
  }

  let database;
  let auth;
  try {
    database = getDatabase(app);
    auth = getAuth(app);
  } catch (error) {
    logFailure("admin-sdk-services", error, "ADMIN_SDK_SERVICE_INITIALIZATION_FAILED", "CONFIG");
    throw new QrLoginConfigurationError("ADMIN_SDK_SERVICE_INITIALIZATION_FAILED");
  }
  const privateKey = serviceAccount.private_key;
  handlers = createQrLoginHandlers({
    database,
    auth,
    createCustomToken: (uid) => auth.createCustomToken(uid),
    hashMatchCode: (sessionId, code) => createHmac("sha256", privateKey)
      .update(`${sessionId}:${code}`)
      .digest("hex"),
    rateLimit: async (scope, event) => {
      const forwardedIp = event.headers?.["x-nf-client-connection-ip"]
        ?? event.headers?.["x-forwarded-for"]
        ?? "unknown";
      const ip = String(forwardedIp).split(",")[0].trim().slice(0, 100);
      const ipHash = createHash("sha256").update(ip).digest("hex").slice(0, 32);
      const limits = {
        create: { max: 8, windowMs: 10 * 60 * 1000 },
        phone: { max: 20, windowMs: 10 * 60 * 1000 },
        poll: { max: 150, windowMs: 2 * 60 * 1000 },
      };
      const limit = limits[scope];
      if (!limit) throw new HttpError(429, "Too many requests. Try again shortly.");
      const path = `qrLoginRateLimits/${scope}/${ipHash}`;
      const result = await database.ref(path).transaction((current) => {
        const now = Date.now();
        if (!current || typeof current.windowStarted !== "number"
          || current.windowStarted + limit.windowMs <= now) {
          return { windowStarted: now, count: 1 };
        }
        if (typeof current.count !== "number" || current.count >= limit.max) return;
        return { ...current, count: current.count + 1 };
      });
      if (!result.committed) {
        throw new HttpError(429, "Too many requests. Try again shortly.");
      }
    },
  });
  return handlers;
}

export async function invokeQrHandler(name, event) {
  try {
    return await getHandlers()[name](event);
  } catch (error) {
    if (error instanceof QrLoginConfigurationError) {
      return {
        statusCode: 503,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store, max-age=0",
          "X-Content-Type-Options": "nosniff",
          "X-UniFix-Reason-Code": "CONFIG",
        },
        body: JSON.stringify({
          error: "QR login is not configured. Contact the site administrator.",
          reasonCode: "CONFIG",
        }),
      };
    }
    logFailure("handler-dispatch", error, "HANDLER_DISPATCH_FAILED");
    return {
      statusCode: 500,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store, max-age=0",
        "X-Content-Type-Options": "nosniff",
        "X-UniFix-Reason-Code": "SERVER_ERROR",
      },
      body: JSON.stringify({
        error: "QR sign-in could not be completed. Try a new QR code.",
        reasonCode: "SERVER_ERROR",
      }),
    };
  }
}
