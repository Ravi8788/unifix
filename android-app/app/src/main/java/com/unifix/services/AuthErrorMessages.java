package com.unifix.services;

import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.database.DatabaseError;

public final class AuthErrorMessages {
    private AuthErrorMessages() {
    }

    public static String fromAuth(Exception exception) {
        if (exception instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) exception).getErrorCode();
            if (code == null) {
                return "We couldn't complete that request. Please try again.";
            }
            switch (code) {
                case "ERROR_INVALID_EMAIL":
                    return "Enter a valid email address.";
                case "ERROR_EMAIL_ALREADY_IN_USE":
                    return "An account already uses this email address.";
                case "ERROR_WEAK_PASSWORD":
                    return "Choose a stronger password with at least 6 characters.";
                case "ERROR_USER_NOT_FOUND":
                case "ERROR_WRONG_PASSWORD":
                case "ERROR_INVALID_CREDENTIAL":
                    return "The email or password is incorrect.";
                case "ERROR_USER_DISABLED":
                    return "This account is inactive. Contact your campus administrator.";
                case "ERROR_TOO_MANY_REQUESTS":
                    return "Too many attempts. Please wait a while and try again.";
                case "ERROR_NETWORK_REQUEST_FAILED":
                    return "Check your internet connection and try again.";
                case "ERROR_OPERATION_NOT_ALLOWED":
                    return "This sign-in method is unavailable. Contact your campus administrator.";
                default:
                    return "We couldn't complete that request. Please try again.";
            }
        }
        return "We couldn't complete that request. Please try again.";
    }

    public static String fromDatabase(DatabaseError error) {
        if (error == null) {
            return "We couldn't load your account. Please try again.";
        }
        switch (error.getCode()) {
            case DatabaseError.PERMISSION_DENIED:
                return "This account is inactive or its session has expired. Sign in again or contact your campus administrator.";
            case DatabaseError.NETWORK_ERROR:
            case DatabaseError.DISCONNECTED:
                return "Check your internet connection and try again.";
            default:
                return "We couldn't load your account. Please try again.";
        }
    }

    public static String fromDatabase(Exception exception) {
        DatabaseError databaseError = exception == null
                ? null
                : DatabaseError.fromException(exception);
        if (databaseError != null) {
            if (databaseError.getCode() == DatabaseError.PERMISSION_DENIED) {
                return fromDatabase(databaseError);
            }
            if (databaseError.getCode() == DatabaseError.NETWORK_ERROR
                    || databaseError.getCode() == DatabaseError.DISCONNECTED) {
                return fromDatabase(databaseError);
            }
        }
        String name = exception == null ? "" : exception.getClass().getSimpleName();
        if (name.contains("Network")) {
            return "Check your internet connection and try again.";
        }
        if (name.contains("Permission")) {
            return "Your account doesn't have permission to do that.";
        }
        return "We couldn't save your account details. Please try again.";
    }
}
