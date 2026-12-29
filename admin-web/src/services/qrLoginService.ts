export type QrLoginSession = {
  sessionId: string;
  browserSecret: string;
  matchCode: string;
  expiresAt: number;
  reasonCode: QrLoginReasonCode;
};

export type QrLoginReasonCode =
  | "OK"
  | "NOT_FOUND"
  | "EXPIRED"
  | "ALREADY_USED"
  | "CANCELLED"
  | "WRONG_CODE"
  | "NOT_ADMIN"
  | "CONFIG"
  | "INVALID_REQUEST"
  | "RATE_LIMITED"
  | "SERVER_ERROR"
  | "NETWORK_ERROR";

const QR_LOGIN_REASON_CODES = new Set<string>([
  "OK",
  "NOT_FOUND",
  "EXPIRED",
  "ALREADY_USED",
  "CANCELLED",
  "WRONG_CODE",
  "NOT_ADMIN",
  "CONFIG",
  "INVALID_REQUEST",
  "RATE_LIMITED",
  "SERVER_ERROR",
  "NETWORK_ERROR",
]);

function isQrLoginReasonCode(value: unknown): value is QrLoginReasonCode {
  return typeof value === "string" && QR_LOGIN_REASON_CODES.has(value);
}

export type QrLoginPollResult =
  | { status: "pending"; reasonCode: QrLoginReasonCode }
  | { status: "used"; reasonCode: QrLoginReasonCode; customToken?: string }
  | { status: "expired"; reasonCode: QrLoginReasonCode }
  | { status: "rejected"; reasonCode: QrLoginReasonCode; reason?: string }
  | { status: "claiming"; reasonCode: QrLoginReasonCode };

export class QrLoginServiceError extends Error {
  constructor(message: string, public readonly reasonCode: QrLoginReasonCode) {
    super(message);
    this.name = "QrLoginServiceError";
  }
}

const FUNCTION_PATH = "/.netlify/functions";

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

async function postFunction(
  name: string,
  body: Record<string, string>,
): Promise<Record<string, unknown>> {
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), 10_000);
  let response: Response;
  try {
    response = await fetch(`${FUNCTION_PATH}/${name}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      cache: "no-store",
      body: JSON.stringify(body),
      signal: controller.signal,
    });
  } catch {
    throw new QrLoginServiceError(
      "QR sign-in is unavailable. Check the network and Netlify Functions deployment.",
      "NETWORK_ERROR",
    );
  } finally {
    window.clearTimeout(timeout);
  }
  if (!response.headers.get("content-type")?.includes("application/json")) {
    throw new QrLoginServiceError(
      "QR sign-in service is unavailable. Check the network and Netlify Functions deployment.",
      "SERVER_ERROR",
    );
  }
  let value: unknown;
  try {
    value = await response.json();
  } catch {
    throw new QrLoginServiceError("QR sign-in service returned an invalid response.", "SERVER_ERROR");
  }
  if (!isRecord(value)) {
    throw new QrLoginServiceError("QR sign-in service returned an invalid response.", "SERVER_ERROR");
  }
  const reasonCode = isQrLoginReasonCode(value.reasonCode)
    ? value.reasonCode
    : null;
  if (!response.ok) {
    const message = typeof value.error === "string"
      ? value.error
      : "QR sign-in could not be completed. Try again.";
    throw new QrLoginServiceError(message, reasonCode ?? "SERVER_ERROR");
  }
  if (!reasonCode) {
    throw new QrLoginServiceError("QR sign-in service returned no reason code.", "SERVER_ERROR");
  }
  return { ...value, reasonCode };
}

export async function createQrLoginSession(): Promise<QrLoginSession> {
  const value = await postFunction("qr-session-create", {});
  if (!isRecord(value)
    || typeof value.sessionId !== "string" || !/^[A-Za-z0-9_-]{32}$/.test(value.sessionId)
    || typeof value.browserSecret !== "string"
    || value.browserSecret.length < 40 || value.browserSecret.length > 100
    || typeof value.matchCode !== "string" || !/^[0-9]{2}$/.test(value.matchCode)
    || typeof value.expiresAt !== "number" || !Number.isFinite(value.expiresAt)
    || value.reasonCode !== "OK") {
    throw new Error("QR sign-in service returned an invalid session.");
  }
  return {
    sessionId: value.sessionId,
    browserSecret: value.browserSecret,
    matchCode: value.matchCode,
    expiresAt: value.expiresAt,
    reasonCode: value.reasonCode,
  };
}

export async function pollQrLoginSession(
  sessionId: string,
  browserSecret: string,
): Promise<QrLoginPollResult> {
  const value = await postFunction("qr-session-poll", {
    sessionId,
    secret: browserSecret,
  });
  if (!isRecord(value) || typeof value.status !== "string") {
    throw new Error("QR sign-in service returned an invalid session state.");
  }
  if (!isQrLoginReasonCode(value.reasonCode)) {
    throw new QrLoginServiceError("QR sign-in service returned no reason code.", "SERVER_ERROR");
  }
  const reasonCode = value.reasonCode;
  switch (value.status) {
    case "pending":
    case "claiming":
    case "expired":
      return { status: value.status, reasonCode };
    case "rejected":
      return {
        status: "rejected",
        reasonCode,
        ...(typeof value.reason === "string" ? { reason: value.reason } : {}),
      };
    case "used":
      return {
        status: "used",
        reasonCode,
        ...(typeof value.customToken === "string" ? { customToken: value.customToken } : {}),
      };
    default:
      throw new Error("QR sign-in service returned an unknown session state.");
  }
}
