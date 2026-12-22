export function authErrorMessage(error: unknown): string {
  const code = typeof error === "object" && error !== null && "code" in error
      ? String(error.code).toLowerCase()
      : typeof error === "object" && error !== null && "message" in error
        ? String(error.message).toLowerCase()
        : "";
  const inactiveField = code.includes("isactive") || code.includes("inactive");
  if (inactiveField) {
    return "Your account has been deactivated. Contact the campus administrator.";
  }

  switch (code) {
    case "auth/invalid-email":
      return "Enter a valid email address.";
    case "auth/email-already-in-use":
      return "An account already uses this email address.";
    case "auth/weak-password":
      return "Choose a stronger password with at least 6 characters.";
    case "auth/invalid-credential":
    case "auth/user-not-found":
    case "auth/wrong-password":
      return "The email or password is incorrect.";
    case "auth/user-disabled":
      return "This account is inactive. Contact your campus administrator.";
    case "auth/too-many-requests":
      return "Too many attempts. Please wait a while and try again.";
    case "auth/network-request-failed":
    case "database/connection":
    case "database/offline":
    case "network_error":
    case "disconnected":
      return "Check your internet connection and try again.";
    case "permission_denied":
    case "permission-denied":
    case "database/permission-denied":
      return "You do not have permission to perform this operation.";
    case "auth/user-token-expired":
    case "auth/user-token-revoked":
    case "auth/session-cookie-expired":
      return "Your session has expired. Please sign in again.";
    case "database/signed-out":
      return "Your administrator session is signed out or expired.";
    case "database/missing-profile":
      return "The administrator profile is missing. Verify users/{uid} exists and uid matches the signed-in UID.";
    case "database/invalid-profile":
      return "The administrator profile has invalid fields. uid, role, and isActive must be the correct types.";
    case "database/inactive":
      return "The administrator profile is inactive. users/{uid}/isActive must be Boolean true.";
    case "database/not-admin":
      return "The administrator profile role is not admin.";
    case "staff/profile-save-rollback-failed":
      return "The staff profile could not be saved and the temporary Auth account could not be removed. Contact support before retrying.";
    case "auth/operation-not-allowed":
      return "Email and password sign-in is unavailable. Contact your campus administrator.";
    default:
      return "We couldn't complete that request. Please try again.";
  }
}

export function isUnknownEmailError(error: unknown): boolean {
  return (
    typeof error === "object" &&
    error !== null &&
    "code" in error &&
    String(error.code) === "auth/user-not-found"
  );
}
