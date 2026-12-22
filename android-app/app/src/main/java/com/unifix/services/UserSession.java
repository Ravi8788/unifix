package com.unifix.services;

import androidx.annotation.Nullable;

import com.unifix.models.User;

public final class UserSession {
    @Nullable
    private static User currentUser;

    private UserSession() {
    }

    @Nullable
    public static User getCurrentUser() {
        return currentUser;
    }

    public static void setCurrentUser(User user) {
        currentUser = user;
    }

    public static void clear() {
        currentUser = null;
    }
}
