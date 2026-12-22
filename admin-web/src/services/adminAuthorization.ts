import { get, ref } from "@firebase/database";
import { auth, database } from "../config/firebase";

export type AdminAuthorizationErrorCode =
  | "database/signed-out"
  | "database/missing-profile"
  | "database/invalid-profile"
  | "database/inactive"
  | "database/not-admin"
  | "database/permission-denied";

export class AdminAuthorizationError extends Error {
  readonly code: AdminAuthorizationErrorCode;

  constructor(code: AdminAuthorizationErrorCode, message: string) {
    super(message);
    this.name = "AdminAuthorizationError";
    this.code = code;
  }
}

export async function ensureActiveAdmin(): Promise<string> {
  const uid = auth.currentUser?.uid;
  if (!uid) {
    throw new AdminAuthorizationError(
      "database/signed-out",
      "Your administrator session is signed out or expired.",
    );
  }
  let snapshot;
  try {
    snapshot = await get(ref(database, `users/${uid}`));
  } catch (error) {
    const code = typeof error === "object" && error !== null && "code" in error
      ? String(error.code)
      : "";
    if (code.includes("permission-denied")) {
      throw new AdminAuthorizationError(
        "database/permission-denied",
        `Firebase denied users/${uid}. The published rules may not allow this admin profile read.`,
      );
    }
    throw error;
  }
  if (!snapshot.exists()) {
    throw new AdminAuthorizationError(
      "database/missing-profile",
      `Missing profile: users/${uid}.`,
    );
  }
  const value = snapshot.val() as Record<string, unknown>;
  if (typeof value.isActive !== "boolean" || typeof value.role !== "string"
    || typeof value.uid !== "string") {
    throw new AdminAuthorizationError(
      "database/invalid-profile",
      `Invalid profile fields at users/${uid}: uid, role, and isActive must be the correct types.`,
    );
  }
  if (value.uid !== uid) {
    throw new AdminAuthorizationError(
      "database/invalid-profile",
      `Invalid users/${uid}/uid: expected ${uid}, received ${String(value.uid)}.`,
    );
  }
  if (value.isActive !== true) {
    throw new AdminAuthorizationError(
      "database/inactive",
      `users/${uid}/isActive must be Boolean true; received ${String(value.isActive)}.`,
    );
  }
  if (value.role !== "admin") {
    throw new AdminAuthorizationError(
      "database/not-admin",
      `users/${uid}/role must be String "admin"; received ${String(value.role)}.`,
    );
  }
  return uid;
}
