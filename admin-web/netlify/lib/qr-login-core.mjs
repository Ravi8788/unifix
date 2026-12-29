import { createHash, randomBytes, randomInt, timingSafeEqual } from "node:crypto";

const SESSION_ID_PATTERN = /^[A-Za-z0-9_-]{32}$/;
const SESSION_LIFETIME_MS = 3 * 60 * 1000;
const MAX_MATCH_CODE_ATTEMPTS = 3;
const MAX_BODY_BYTES = 4096;

export class HttpError extends Error {
  constructor(statusCode, message, code = "QR_REQUEST_FAILED") {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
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

function safeErrorCode(errorOrCode) {
  const candidate = typeof errorOrCode === "string" ? errorOrCode
    : errorOrCode && typeof errorOrCode === "object" && "code" in errorOrCode
    ? String(errorOrCode.code)
    : errorOrCode instanceof Error ? errorOrCode.name : "UNKNOWN";
  return /^[A-Za-z0-9_./-]{1,80}$/.test(candidate) ? candidate : "UNKNOWN";
}

function logFailure(step, errorOrCode) {
  const code = safeErrorCode(errorOrCode);
  const logger = errorOrCode instanceof Error && !(errorOrCode instanceof HttpError)
    ? console.error : console.warn;
  logger("[qr-login] operation failed", { step, code });
}

function sessionReference(sessionId) {
  return createHash("sha256").update(sessionId).digest("hex").slice(0, 16);
}

function logStatusChange(sessionId, from, to, reason) {
  console.info("[qr-login] session status changed", {
    sessionRef: sessionReference(sessionId),
    from,
    to,
    reason,
  });
}

function attemptsRemaining(session) {
  const failedAttempts = Number.isInteger(session.failedCodeAttempts)
    ? Math.max(0, session.failedCodeAttempts) : 0;
  return Math.max(0, MAX_MATCH_CODE_ATTEMPTS - failedAttempts);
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
    let token;
    try {
      token = bearerToken(event);
    } catch {
      logFailure("admin-authorization-header", "ADMIN_REQUIRED");
      throw new HttpError(
        403,
        "Only an active UniFix administrator can approve web sign-in.",
        "ADMIN_REQUIRED",
      );
    }
    let decoded;
    try {
      decoded = await auth.verifyIdToken(token, true);
    } catch {
      logFailure("admin-id-token-verification", "ADMIN_REQUIRED");
      throw new HttpError(
        403,
        "Only an active UniFix administrator can approve web sign-in.",
        "ADMIN_REQUIRED",
      );
    }
    let profileSnapshot;
    try {
      profileSnapshot = await database.ref(`users/${decoded.uid}`).get();
    } catch (error) {
      logFailure("admin-profile-read", error);
      throw new HttpError(503, "QR sign-in could not be completed. Try again.", "SERVER_ERROR");
    }
    const profile = profileSnapshot.val();
    if (!profile || profile.uid !== decoded.uid || profile.role !== "admin"
      || profile.isActive !== true) {
      logFailure("admin-role-and-active-check", "ADMIN_REQUIRED");
      throw new HttpError(
        403,
        "Only an active UniFix administrator can approve web sign-in.",
        "ADMIN_REQUIRED",
      );
    }
    return decoded.uid;
  }

  function readSessionId(body) {
    if (typeof body.sessionId !== "string" || !SESSION_ID_PATTERN.test(body.sessionId)) {
      throw new HttpError(400, "This QR session is unavailable.", "SESSION_UNAVAILABLE");
    }
    return body.sessionId;
  }

  async function getSession(sessionId) {
    const snapshot = await database.ref(`qrLoginSessions/${sessionId}`).get();
    if (!snapshot.exists()) {
      throw new HttpError(404, "This QR session is unavailable.", "SESSION_UNAVAILABLE");
    }
    return snapshot.val();
  }

  async function expireSession(sessionId, allowedStatuses = ["pending"]) {
    const sessionRef = database.ref(`qrLoginSessions/${sessionId}`);
    let previousStatus;
    const result = await sessionRef.transaction((current) => {
      if (current && allowedStatuses.includes(current.status) && current.expiresAt <= now()) {
        previousStatus = current.status;
        return { ...current, status: "expired", reason: "ttl_elapsed" };
      }
      return;
    });
    const updated = result.snapshot.val();
    if (result.committed && updated?.status === "expired" && previousStatus) {
      logStatusChange(sessionId, previousStatus, "expired", "ttl_elapsed");
    }
    return updated;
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
        failedCodeAttempts: 0,
        browser: browserLabel(userAgent),
        createdAt: currentTime,
        expiresAt,
      });
      logStatusChange(sessionId, null, "pending", "session_created");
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
      const uid = await requireActiveAdmin(event);
      const sessionId = readSessionId(bodyOf(event));
      let session = await getSession(sessionId);
      if (["pending", "approved"].includes(session.status) && session.expiresAt <= now()) {
        session = await expireSession(sessionId, [session.status]) || session;
      }
      if (session.status === "expired") {
        return headersNoCache(response(200, {
          status: "expired",
          ...(session.reason ? { reason: session.reason } : {}),
        }));
      }
      if (session.status !== "pending") {
        return headersNoCache(response(200, decisionState(session, uid)));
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
        attemptsRemaining: attemptsRemaining(session),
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
      let session = await getSession(sessionId);
      if (["pending", "approved"].includes(session.status) && session.expiresAt <= now()) {
        session = await expireSession(sessionId, [session.status]) || session;
        if (session.status === "expired") {
          return headersNoCache(response(200, { status: "expired" }));
        }
      }
      if (session.status !== "pending") {
        return headersNoCache(response(200, decisionState(session, uid)));
      }
      const submittedCodeHash = hashMatchCode(sessionId, body.code);
      const codeMatches = safeDigestEqual(session.matchCodeHash, submittedCodeHash);
      const previousFailedAttempts = Number.isInteger(session.failedCodeAttempts)
        ? session.failedCodeAttempts : 0;
      let transitionReason;
      const result = await sessionRef.transaction((current) => {
        transitionReason = undefined;
        if (!current || current.status !== "pending") return;
        if (current.expiresAt <= now()) {
          transitionReason = "ttl_elapsed";
          return { ...current, status: "expired", reason: "ttl_elapsed" };
        }
        if (!codeMatches) {
          const failedCodeAttempts = (Number.isInteger(current.failedCodeAttempts)
            ? current.failedCodeAttempts : 0) + 1;
          const remaining = Math.max(0, MAX_MATCH_CODE_ATTEMPTS - failedCodeAttempts);
          if (remaining === 0) {
            transitionReason = "too_many_wrong_codes";
            return {
              ...current,
              status: "rejected",
              reason: "too_many_wrong_codes",
              failedCodeAttempts,
              decidedAt: now(),
            };
          }
          return {
            ...current,
            failedCodeAttempts,
            lastCodeAttemptAt: now(),
          };
        }
        if (body.decision === "reject") {
          transitionReason = "admin_rejected";
          return {
            ...current,
            status: "rejected",
            reason: "admin_rejected",
            decidedAt: now(),
            adminUid: uid,
          };
        }
        transitionReason = "admin_approved";
        return {
          ...current,
          status: "approved",
          approvedAt: now(),
          adminUid: uid,
        };
      });
      const updated = result.snapshot.val();
      if (!updated) {
        throw new HttpError(404, "This QR session is unavailable.", "SESSION_UNAVAILABLE");
      }
      if (result.committed && updated.status !== "pending") {
        logStatusChange(
          sessionId,
          "pending",
          updated.status,
          transitionReason ?? "state_changed",
        );
      }
      if (!codeMatches && result.committed
        && Number.isInteger(updated.failedCodeAttempts)
        && updated.failedCodeAttempts > previousFailedAttempts) {
        const remaining = attemptsRemaining(updated);
        console.warn("[qr-login] match-code attempt rejected", {
          sessionRef: sessionReference(sessionId),
          attemptsRemaining: remaining,
        });
        if (updated.status === "pending") {
          return headersNoCache(response(200, {
            status: "pending",
            reason: "wrong_code",
            attemptsRemaining: remaining,
          }));
        }
        if (updated.status === "rejected" && updated.reason === "too_many_wrong_codes") {
          return headersNoCache(response(200, {
            status: "rejected",
            reason: "too_many_wrong_codes",
            attemptsRemaining: remaining,
          }));
        }
      }
      if (result.committed && updated.status === "approved") {
        return headersNoCache(response(200, { status: "approved" }));
      }
      if (result.committed && updated.status === "rejected") {
        return headersNoCache(response(200, {
          status: updated.status,
          ...(updated.reason ? { reason: updated.reason } : {}),
        }));
      }
      return headersNoCache(response(200, decisionState(updated, uid)));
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
          const rejected = await database.ref(`qrLoginSessions/${sessionId}`).transaction((current) => (
            current?.status === "approved"
              ? {
                ...current,
                status: "rejected",
                reason: "admin_unavailable",
                decidedAt: now(),
              }
              : undefined
          ));
          if (rejected.committed) {
            logStatusChange(sessionId, "approved", "rejected", "admin_unavailable");
          }
          return headersNoCache(response(200, {
            status: "rejected",
            reason: "admin_unavailable",
          }));
        }
        const sessionRef = database.ref(`qrLoginSessions/${sessionId}`);
        let claimReason;
        const claim = await sessionRef.transaction((current) => {
          claimReason = undefined;
          if (!current || current.status !== "approved") return;
          if (current.expiresAt <= now()) {
            claimReason = "ttl_elapsed";
            return { ...current, status: "expired", reason: "ttl_elapsed" };
          }
          claimReason = "browser_claimed";
          return { ...current, status: "claiming", claimedAt: now() };
        });
        const claimed = claim.snapshot.val();
        if (claim.committed && claimed?.status) {
          logStatusChange(
            sessionId,
            "approved",
            claimed.status,
            claimReason ?? "state_changed",
          );
        }
        if (claimed?.status === "expired") {
          return headersNoCache(response(200, { status: "expired" }));
        }
        if (!claim.committed || !claimed || claimed.status !== "claiming") {
          return headersNoCache(response(200, { status: claimed?.status ?? "used" }));
        }
        let customToken;
        try {
          customToken = await createCustomToken(session.adminUid);
        } catch (error) {
          logFailure("custom-token-create", error);
          const failed = await sessionRef.transaction((current) => (
            current?.status === "claiming"
              ? { ...current, status: "used", completionReason: "token_issue_failed" }
              : undefined
          ));
          if (failed.committed) {
            logStatusChange(sessionId, "claiming", "used", "token_issue_failed");
          }
          throw new HttpError(503, "Unable to complete sign-in. Start a new QR session.");
        }
        const used = await sessionRef.transaction((current) => (
          current?.status === "claiming"
            ? {
              ...current,
              status: "used",
              completionReason: "token_issued",
              usedAt: now(),
            }
            : undefined
        ));
        if (!used.committed) {
          throw new HttpError(503, "Unable to complete sign-in. Start a new QR session.");
        }
        logStatusChange(sessionId, "claiming", "used", "token_issued");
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
    logFailure(step, error);
    if (error instanceof HttpError) {
      return response(error.statusCode, { error: error.message, code: error.code });
    }
    return response(500, {
      error: "QR sign-in could not be completed. Try a new QR code.",
      code: "SERVER_ERROR",
    });
  }

  return { create, info, decide, poll };
}

function decisionState(session, uid) {
  if (session.status === "expired") return { status: "expired" };
  if (session.status === "rejected") {
    return {
      status: "rejected",
      ...(session.reason ? { reason: session.reason } : {}),
    };
  }
  if (session.status === "approved" || session.status === "claiming") {
    return {
      status: session.adminUid === uid ? "already_approved" : "used",
    };
  }
  if (session.status === "used") {
    return {
      status: session.adminUid === uid && session.completionReason === "token_issued"
        ? "already_approved" : "used",
    };
  }
  return { status: "unavailable" };
}
