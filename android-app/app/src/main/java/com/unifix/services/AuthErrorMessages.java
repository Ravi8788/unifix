package com.unifix.services;

import android.util.Log;

import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.database.DatabaseError;

public final class AuthErrorMessages {
    private static final String TAG = "AuthErrorMessages";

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
                case "ERROR_USER_TOKEN_EXPIRED":
                case "ERROR_INVALID_USER_TOKEN":
                case "ERROR_TOKEN_EXPIRED":
                    return "Your session has expired. Please sign in again.";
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
        return fromDatabase(error, "unknown");
    }

    public static String fromDatabase(DatabaseError error, String path) {
        if (error == null) {
            Log.e(TAG, "RTDB request failed path=" + path + " error=unknown");
            return "We couldn't load this information. Please try again.";
        }
        Log.e(TAG, "RTDB request failed path=" + path
                + " code=" + error.getCode()
                + " details=" + error.getMessage(), error.toException());
        switch (error.getCode()) {
            case DatabaseError.PERMISSION_DENIED:
                return "You don't have permission to access this information. Contact your campus administrator if you think this is wrong.";
            case DatabaseError.NETWORK_ERROR:
            case DatabaseError.DISCONNECTED:
                return "Check your internet connection and try again.";
            default:
                return "We couldn't load this information. Please try again.";
        }
    }

    public static String fromDatabase(Exception exception) {
        return fromDatabase(exception, "unknown");
    }

    public static String fromDatabase(Exception exception, String path) {
        DatabaseError databaseError = exception == null
                ? null
                : DatabaseError.fromException(exception);
        if (databaseError != null) {
            return fromDatabase(databaseError, path);
        }
        if (exception == null) {
            Log.e(TAG, "RTDB request failed path=" + path + " error=unknown");
            return "We couldn't complete this request. Please try again.";
        }
        Log.e(TAG, "RTDB request failed path=" + path, exception);
        return "We couldn't complete this request. Please try again.";
    }
}
