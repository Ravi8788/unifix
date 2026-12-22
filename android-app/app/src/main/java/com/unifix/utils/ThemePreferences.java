package com.unifix.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

public final class ThemePreferences {
    public static final String SYSTEM = "system";
    public static final String LIGHT = "light";
    public static final String DARK = "dark";

    private static final String PREFERENCES_NAME = "unifix_preferences";
    private static final String THEME_KEY = "theme_mode";

    private ThemePreferences() {
    }

    @NonNull
    public static String getMode(@NonNull Context context) {
        String mode = preferences(context).getString(THEME_KEY, SYSTEM);
        return SYSTEM.equals(mode) || LIGHT.equals(mode) || DARK.equals(mode) ? mode : SYSTEM;
    }

    public static void apply(@NonNull Context context) {
        AppCompatDelegate.setDefaultNightMode(toNightMode(getMode(context)));
    }

    public static void setMode(@NonNull Context context, @NonNull String mode) {
        if (!SYSTEM.equals(mode) && !LIGHT.equals(mode) && !DARK.equals(mode)) {
            throw new IllegalArgumentException("Unsupported theme mode: " + mode);
        }
        preferences(context).edit().putString(THEME_KEY, mode).apply();
        int nightMode = toNightMode(mode);
        if (context instanceof AppCompatActivity activity) {
            activity.getDelegate().setLocalNightMode(nightMode);
        } else {
            AppCompatDelegate.setDefaultNightMode(nightMode);
        }
    }

    @NonNull
    private static SharedPreferences preferences(@NonNull Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    private static int toNightMode(@NonNull String mode) {
        if (LIGHT.equals(mode)) return AppCompatDelegate.MODE_NIGHT_NO;
        if (DARK.equals(mode)) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }
}
