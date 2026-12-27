import { createHash, randomBytes, randomInt, timingSafeEqual } from "node:crypto";

const SESSION_ID_PATTERN = /^[A-Za-z0-9_-]{32}$/;
const SESSION_LIFETIME_MS = 2 * 60 * 1000;
const MAX_BODY_BYTES = 4096;

export class HttpError extends Error {
  constructor(statusCode, message) {
    super(message);
    this.statusCode = statusCode;
  }
}

function response(statusCode, data) {
  return {
    statusCode,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store, max-age=0",
      Pragma: "no-cache",
      "X-Content-Type-Options": "nosniff",
    },
    body: JSON.stringify(data),
  };
}

function optionsResponse() {
  return headersNoCache({
    statusCode: 204,
    headers: {},
    body: "",
  });
}

function bodyOf(event) {
  const body = event.body ?? "";
  if (Buffer.byteLength(body, "utf8") > MAX_BODY_BYTES) {
    throw new HttpError(413, "Request is too large.");
  }
  if (!body) return {};
  try {
    const parsed = JSON.parse(body);
    if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
      throw new Error("invalid");
    }
    return parsed;
  } catch {
    throw new HttpError(400, "Invalid request.");
  }
}

function bearerToken(event) {
  const authorization = event.headers?.authorization ?? event.headers?.Authorization ?? "";
  const match = /^Bearer ([^\s]+)$/i.exec(authorization);
  if (!match) throw new HttpError(401, "Sign in with an active administrator account.");
  return match[1];
}

function safeDigestEqual(left, right) {
  const leftBuffer = Buffer.from(left, "hex");
  const rightBuffer = Buffer.from(right, "hex");
  return leftBuffer.length === rightBuffer.length
    && leftBuffer.length > 0
    && timingSafeEqual(leftBuffer, rightBuffer);
}

function browserLabel(userAgent) {
  const browser = /Edg\//.test(userAgent) ? "Edge"
    : /Firefox\//.test(userAgent) ? "Firefox"
      : /Chrome\//.test(userAgent) ? "Chrome"
        : /Safari\//.test(userAgent) ? "Safari" : "Browser";
  const platform = /Windows/.test(userAgent) ? "Windows"
    : /Macintosh|Mac OS/.test(userAgent) ? "macOS"
      : /Android/.test(userAgent) ? "Android"
        : /iPhone|iPad/.test(userAgent) ? "iOS"
          : /Linux/.test(userAgent) ? "Linux" : "device";
  return `${browser} on ${platform}`;
}

function headersNoCache(responseObject) {
  responseObject.headers = {
    ...responseObject.headers,
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
  };
  return responseObject;
}

function logUnexpectedFailure(step, error) {
  if (error instanceof HttpError) return;
  const candidate = error && typeof error === "object" && "code" in error
    ? String(error.code)
    : error instanceof Error ? error.name : "UNKNOWN";
  const code = /^[A-Za-z0-9_./-]{1,80}$/.test(candidate) ? candidate : "UNKNOWN";
  console.error("[qr-login] operation failed", { step, code });
}

export function createQrLoginHandlers({
  database,
  auth,
  createCustomToken,
  hashMatchCode,
  rateLimit = async () => undefined,
  now = Date.now,
  bytes = randomBytes,
  integer = randomInt,
}) {
  async function requireActiveAdmin(event) {
    let decoded;
    try {
      decoded = await auth.verifyIdToken(bearerToken(event), true);
    } catch {
      throw new HttpError(403, "Only an active UniFix administrator can approve web sign-in.");
    }
    const profileSnapshot = await database.ref(`users/${decoded.uid}`).get();
    const profile = profileSnapshot.val();
    if (!profile || profile.uid !== decoded.uid || profile.role !== "admin"
      || profile.isActive !== true) {
      throw new HttpError(403, "Only an active UniFix administrator can approve web sign-in.");
    }
    return decoded.uid;
  }

  function readSessionId(body) {
    if (typeof body.sessionId !== "string" || !SESSION_ID_PATTERN.test(body.sessionId)) {
      throw new HttpError(400, "This QR session is unavailable.");
    }
    return body.sessionId;
  }

  async function getSession(sessionId) {
    const snapshot = await database.ref(`qrLoginSessions/${sessionId}`).get();
    if (!snapshot.exists()) throw new HttpError(404, "This QR session is unavailable.");
    return snapshot.val();
  }

  async function expireSession(sessionId) {
    const sessionRef = database.ref(`qrLoginSessions/${sessionId}`);
    const result = await sessionRef.transaction((current) => {
      if (current && current.status === "pending" && current.expiresAt <= now()) {
        return { ...current, status: "expired" };
      }
      return;
    });
    return result.snapshot.val();
  }

  async function create(event) {
    if (event.httpMethod === "OPTIONS") return headersNoCache(response(204, {}));
    if (event.httpMethod !== "POST") return headersNoCache(response(405, { error: "Method not allowed." }));
    try {
      await rateLimit("create", event);
      bodyOf(event);
      const currentTime = now();
      const sessionId = bytes(24).toString("base64url");
      const browserSecret = bytes(32).toString("base64url");
      const matchCode = String(integer(100)).padStart(2, "0");
      const userAgent = String(
        event.headers?.["user-agent"] ?? event.headers?.["User-Agent"] ?? "",
      ).slice(0, 500);
      const expiresAt = currentTime + SESSION_LIFETIME_MS;
      await database.ref(`qrLoginSessions/${sessionId}`).set({
        status: "pending",
        secretHash: createHash("sha256").update(browserSecret).digest("hex"),
        matchCodeHash: hashMatchCode(sessionId, matchCode),
        browser: browserLabel(userAgent),
        createdAt: currentTime,
        expiresAt,
      });
      return headersNoCache(response(201, {
        sessionId,
        browserSecret,
        matchCode,
        expiresAt,
      }));
    } catch (error) {
      return headersNoCache(handleError(error, "create"));
    }
  }

  async function info(event) {
    if (event.httpMethod === "OPTIONS") return optionsResponse();
    if (event.httpMethod !== "POST") return headersNoCache(response(405, { error: "Method not allowed." }));
    try {
      await rateLimit("phone", event);
      await requireActiveAdmin(event);
      const sessionId = readSessionId(bodyOf(event));
      const session = await getSession(sessionId);
      if (session.status !== "pending") {
        return headersNoCache(response(200, {
          status: session.status,
          ...(session.reason ? { reason: session.reason } : {}),
        }));
      }
      if (session.expiresAt <= now()) {
        await expireSession(sessionId);
        return headersNoCache(response(200, { status: "expired" }));
      }
      return headersNoCache(response(200, {
        status: "pending",
        browser: session.browser,
        createdAt: session.createdAt,
        expiresAt: session.expiresAt,
      }));
    } catch (error) {
      return headersNoCache(handleError(error, "info"));
    }
  }

  async function decide(event) {
    if (event.httpMethod === "OPTIONS") return optionsResponse();
    if (event.httpMethod !== "POST") return headersNoCache(response(405, { error: "Method not allowed." }));
    try {
      await rateLimit("phone", event);
      const uid = await requireActiveAdmin(event);
      const body = bodyOf(event);
      const sessionId = readSessionId(body);
      if (typeof body.code !== "string" || !/^[0-9]{2}$/.test(body.code)
        || (body.decision !== "approve" && body.decision !== "reject")) {
        throw new HttpError(400, "Unable to process this QR sign-in.");
      }
      const sessionRef = database.ref(`qrLoginSessions/${sessionId}`);
      const session = await getSession(sessionId);
      if (session.status !== "pending" || session.expiresAt <= now()) {
        if (session.status === "pending") await expireSession(sessionId);
        return headersNoCache(response(200, { status: "expired" }));
      }
      const submittedCodeHash = hashMatchCode(sessionId, body.code);
      const codeMatches = safeDigestEqual(session.matchCodeHash, submittedCodeHash);
      const result = await sessionRef.transaction((current) => {
        if (!current || current.status !== "pending") return;
        if (current.expiresAt <= now()) return { ...current, status: "expired" };
        if (!codeMatches) {
          return { ...current, status: "rejected", reason: "wrong_code", decidedAt: now() };
        }
        if (body.decision === "reject") {
          return {
            ...current,
            status: "rejected",
            reason: "admin_rejected",
            decidedAt: now(),
            adminUid: uid,
          };
        }
        return {
          ...current,
          status: "approved",
          approvedAt: now(),
          adminUid: uid,
        };
      });
      const updated = result.snapshot.val();
      if (!updated) throw new HttpError(404, "This QR session is unavailable.");
      return headersNoCache(response(200, {
        status: updated.status,
        ...(updated.status === "rejected" ? { reason: updated.reason } : {}),
      }));
    } catch (error) {
      return headersNoCache(handleError(error, "decide"));
    }
  }

  async function poll(event) {
    if (event.httpMethod === "OPTIONS") return optionsResponse();
    if (event.httpMethod !== "POST") return headersNoCache(response(405, { error: "Method not allowed." }));
    try {
      await rateLimit("poll", event);
      const body = bodyOf(event);
      const sessionId = readSessionId(body);
      if (typeof body.secret !== "string" || body.secret.length < 40
        || body.secret.length > 100) {
        throw new HttpError(401, "Unable to continue this QR sign-in.");
      }
      let session = await getSession(sessionId);
      const suppliedHash = createHash("sha256").update(body.secret).digest("hex");
      if (typeof session.secretHash !== "string"
        || !safeDigestEqual(session.secretHash, suppliedHash)) {
        throw new HttpError(401, "Unable to continue this QR sign-in.");
      }
      if (session.status === "pending" && session.expiresAt <= now()) {
        session = await expireSession(sessionId);
      }
      if (session.status === "pending") {
        return headersNoCache(response(200, {
          status: "pending",
          expiresAt: session.expiresAt,
        }));
      }
      if (session.status === "approved") {
        const adminSnapshot = await database.ref(`users/${session.adminUid}`).get();
        const admin = adminSnapshot.val();
        if (!admin || admin.uid !== session.adminUid || admin.role !== "admin"
          || admin.isActive !== true) {
          await database.ref(`qrLoginSessions/${sessionId}`).transaction((current) => (
            current?.status === "approved"
              ? {
                ...current,
                status: "rejected",
                reason: "admin_unavailable",
                decidedAt: now(),
              }
              : undefined
          ));
          return headersNoCache(response(200, {
            status: "rejected",
            reason: "admin_unavailable",
          }));
        }
        const sessionRef = database.ref(`qrLoginSessions/${sessionId}`);
        const claim = await sessionRef.transaction((current) => {
          if (!current || current.status !== "approved") return;
          if (current.expiresAt <= now()) return { ...current, status: "expired" };
          return { ...current, status: "claiming", claimedAt: now() };
        });
        const claimed = claim.snapshot.val();
        if (claimed?.status === "expired") {
          return headersNoCache(response(200, { status: "expired" }));
        }
        if (!claim.committed || !claimed || claimed.status !== "claiming") {
          return headersNoCache(response(200, { status: claimed?.status ?? "used" }));
        }
        let customToken;
        try {
          customToken = await createCustomToken(session.adminUid);
        } catch {
          await sessionRef.transaction((current) => (
            current?.status === "claiming" ? { ...current, status: "used" } : undefined
          ));
          throw new HttpError(503, "Unable to complete sign-in. Start a new QR session.");
        }
        const used = await sessionRef.transaction((current) => (
          current?.status === "claiming" ? { ...current, status: "used", usedAt: now() } : undefined
        ));
        if (!used.committed) {
          throw new HttpError(503, "Unable to complete sign-in. Start a new QR session.");
        }
        return headersNoCache(response(200, {
          status: "used",
          customToken,
        }));
      }
      if (session.status === "claiming") {
        return headersNoCache(response(200, { status: "pending" }));
      }
      return headersNoCache(response(200, {
        status: session.status,
        ...(session.reason ? { reason: session.reason } : {}),
      }));
    } catch (error) {
      return headersNoCache(handleError(error, "poll"));
    }
  }

  function handleError(error, step) {
    logUnexpectedFailure(step, error);
    if (error instanceof HttpError) {
      return response(error.statusCode, { error: error.message });
    }
    return response(500, { error: "QR sign-in could not be completed. Try a new QR code." });
  }

  return { create, info, decide, poll };
}
