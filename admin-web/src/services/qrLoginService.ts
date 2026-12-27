export type QrLoginSession = {
  sessionId: string;
  browserSecret: string;
  matchCode: string;
  expiresAt: number;
};

export type QrLoginPollResult =
  | { status: "pending" }
  | { status: "used"; customToken?: string }
  | { status: "expired" }
  | { status: "rejected"; reason?: string }
  | { status: "claiming" };

const FUNCTION_PATH = "/.netlify/functions";

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

async function postFunction(name: string, body: Record<string, string>): Promise<unknown> {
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
  } catch (error) {
    throw new Error(
      "QR sign-in is unavailable. Check the network and Netlify Functions deployment.",
      { cause: error },
    );
  } finally {
    window.clearTimeout(timeout);
  }
  if (!response.headers.get("content-type")?.includes("application/json")) {
    throw new Error(
      "QR sign-in service is unavailable. Check the network and Netlify Functions deployment.",
    );
  }
  let value: unknown;
  try {
    value = await response.json();
  } catch (error) {
    throw new Error("QR sign-in service returned an invalid response.", { cause: error });
  }
  if (!response.ok) {
    const message = isRecord(value) && typeof value.error === "string"
      ? value.error
      : "QR sign-in could not be completed. Try again.";
    throw new Error(message);
  }
  return value;
}

export async function createQrLoginSession(): Promise<QrLoginSession> {
  const value = await postFunction("qr-session-create", {});
  if (!isRecord(value)
    || typeof value.sessionId !== "string" || !/^[A-Za-z0-9_-]{32}$/.test(value.sessionId)
    || typeof value.browserSecret !== "string"
    || value.browserSecret.length < 40 || value.browserSecret.length > 100
    || typeof value.matchCode !== "string" || !/^[0-9]{2}$/.test(value.matchCode)
    || typeof value.expiresAt !== "number" || !Number.isFinite(value.expiresAt)) {
    throw new Error("QR sign-in service returned an invalid session.");
  }
  return {
    sessionId: value.sessionId,
    browserSecret: value.browserSecret,
    matchCode: value.matchCode,
    expiresAt: value.expiresAt,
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
  switch (value.status) {
    case "pending":
    case "claiming":
    case "expired":
      return { status: value.status };
    case "rejected":
      return {
        status: "rejected",
        ...(typeof value.reason === "string" ? { reason: value.reason } : {}),
      };
    case "used":
      return {
        status: "used",
        ...(typeof value.customToken === "string" ? { customToken: value.customToken } : {}),
      };
    default:
      throw new Error("QR sign-in service returned an unknown session state.");
  }
}
