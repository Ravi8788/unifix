package com.unifix.services;

import android.util.Log;

import androidx.annotation.Nullable;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseException;
import com.google.firebase.database.DatabaseError;
import com.unifix.models.User;

public final class UserSession {
    private static final String TAG = "UserSession";

    public enum State {
        LOADING,
        ACTIVE,
        MISSING_PROFILE,
        INACTIVE,
        SIGNED_OUT_OR_EXPIRED,
        PERMISSION_DENIED,
        OFFLINE,
        INVALID_PROFILE,
        INCORRECT_ROLE,
        ERROR
    }

    @Nullable
    private static User currentUser;
    private static State state = State.SIGNED_OUT_OR_EXPIRED;

    private UserSession() {
    }

    @Nullable
    public static User getCurrentUser() {
        return currentUser;
    }

    public static State getState() {
        return state;
    }

    public static void setCurrentUser(User user) {
        currentUser = user;
        state = State.ACTIVE;
    }

    public static void setState(State nextState) {
        state = nextState;
        if (nextState != State.ACTIVE) {
            currentUser = null;
        }
    }

    public static State resolveProfile(String expectedUid, @Nullable DataSnapshot snapshot) {
        String path = "users/" + expectedUid;
        if (snapshot == null || !snapshot.exists()) {
            Log.i(TAG, "Profile missing at " + path);
            setState(State.MISSING_PROFILE);
            return state;
        }

        Object storedUid = snapshot.child("uid").getValue();
        Object role = snapshot.child("role").getValue();
        Object active = snapshot.child("isActive").getValue();
        if (!(storedUid instanceof String) || !expectedUid.equals(storedUid)) {
            logInvalidField(path + "/uid", "String matching the authenticated UID", storedUid);
            setState(State.INVALID_PROFILE);
            return state;
        }
        if (!(role instanceof String) || !isSupportedRole((String) role)) {
            if (role instanceof String) {
                Log.e(TAG, "Incorrect role at " + path + "/role: received "
                        + role);
                setState(State.INCORRECT_ROLE);
                return state;
            }
            logInvalidField(path + "/role", "supported role String", role);
            setState(State.INVALID_PROFILE);
            return state;
        }
        if (!(active instanceof Boolean)) {
            logInvalidField(path + "/isActive", "Boolean", active);
            setState(State.INVALID_PROFILE);
            return state;
        }
        if (!((Boolean) active)) {
            Log.w(TAG, "Inactive account at " + path + "/isActive");
            setState(State.INACTIVE);
            return state;
        }

        try {
            User user = snapshot.getValue(User.class);
            if (user == null) {
                Log.e(TAG, "Profile could not be mapped at " + path);
                setState(State.INVALID_PROFILE);
                return state;
            }
            setCurrentUser(user);
            return state;
        } catch (DatabaseException exception) {
            Log.e(TAG, "Profile mapping failed at " + path, exception);
            setState(State.INVALID_PROFILE);
            return state;
        }
    }

    public static State recordDatabaseError(@Nullable DatabaseError error) {
        if (error == null) {
            setState(State.ERROR);
        } else if (error.getCode() == DatabaseError.PERMISSION_DENIED) {
            setState(State.PERMISSION_DENIED);
        } else if (error.getCode() == DatabaseError.NETWORK_ERROR
                || error.getCode() == DatabaseError.DISCONNECTED) {
            setState(State.OFFLINE);
        } else {
            setState(State.ERROR);
        }
        return state;
    }

    public static void clear() {
        currentUser = null;
        state = State.SIGNED_OUT_OR_EXPIRED;
    }

    private static boolean isSupportedRole(String role) {
        return User.ROLE_STUDENT.equals(role)
                || User.ROLE_ADMIN.equals(role)
                || User.ROLE_STAFF.equals(role);
    }

    private static void logInvalidField(String path, String expectedType, @Nullable Object value) {
        String actualType = value == null ? "missing" : value.getClass().getSimpleName();
        Log.e(TAG, "Invalid profile field " + path + ": expected " + expectedType
                + ", received " + actualType);
    }
}
