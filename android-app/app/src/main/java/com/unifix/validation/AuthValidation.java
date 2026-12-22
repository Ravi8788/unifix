package com.unifix.validation;

import java.util.regex.Pattern;

public final class AuthValidation {
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^\\+?[0-9][0-9 ()-]{5,18}[0-9]$");

    private AuthValidation() {
    }

    public static String validateEmail(String value) {
        String email = value == null ? "" : value.trim();
        return EMAIL_PATTERN.matcher(email).matches()
                ? null
                : "Enter a valid email address.";
    }

    public static String validateName(String value) {
        String name = value == null ? "" : value.trim();
        return name.length() >= 2 && name.length() <= 100
                ? null
                : "Enter your name (2-100 characters).";
    }

    public static String validateRequired(String value, String label, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            return "Enter your " + label + ".";
        }
        return text.length() <= maxLength
                ? null
                : "Your " + label + " is too long.";
    }

    public static String validatePhone(String value) {
        String phone = value == null ? "" : value.trim();
        return PHONE_PATTERN.matcher(phone).matches()
                ? null
                : "Enter a valid mobile number.";
    }

    public static String validateOptionalPhone(String value) {
        return value == null || value.trim().isEmpty() ? null : validatePhone(value);
    }

    public static String validateOptional(String value, String label, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            return null;
        }
        return text.length() <= maxLength
                ? null
                : "Your " + label + " is too long.";
    }

    public static String validatePassword(String value) {
        String password = value == null ? "" : value;
        if (password.length() < 6) {
            return "Use a password with at least 6 characters.";
        }
        if (password.length() > 128) {
            return "Your password is too long.";
        }
        return null;
    }

    public static String validatePasswordConfirmation(String password, String confirmation) {
        return password != null && password.equals(confirmation)
                ? null
                : "The passwords do not match.";
    }
}
