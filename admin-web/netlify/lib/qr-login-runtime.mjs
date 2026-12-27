import { createHmac, createHash } from "node:crypto";
import { cert, getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getDatabase } from "firebase-admin/database";
import { createQrLoginHandlers, HttpError } from "./qr-login-core.mjs";

let handlers;

function getHandlers() {
  if (handlers) return handlers;
  const serviceAccountText = process.env.FIREBASE_SERVICE_ACCOUNT;
  const databaseURL = process.env.FIREBASE_DATABASE_URL;
  if (!serviceAccountText || !databaseURL) {
    throw new Error("QR sign-in server configuration is missing.");
  }
  let serviceAccount;
  try {
    serviceAccount = JSON.parse(serviceAccountText);
  } catch {
    throw new Error("QR sign-in server configuration is invalid.");
  }
  if (typeof serviceAccount.project_id !== "string"
    || typeof serviceAccount.private_key !== "string"
    || typeof serviceAccount.client_email !== "string") {
    throw new Error("QR sign-in server configuration is invalid.");
  }
  const appName = "unifix-netlify-qr-login";
  const app = getApps().find((candidate) => candidate.name === appName)
    ?? initializeApp({
      credential: cert(serviceAccount),
      databaseURL,
      projectId: serviceAccount.project_id,
    }, appName);
  const database = getDatabase(app);
  const auth = getAuth(app);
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
  } catch {
    return {
      statusCode: 500,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store, max-age=0",
        "X-Content-Type-Options": "nosniff",
      },
      body: JSON.stringify({
        error: "QR sign-in could not be completed. Try a new QR code.",
      }),
    };
  }
}
