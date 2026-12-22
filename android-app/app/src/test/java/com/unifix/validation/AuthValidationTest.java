package com.unifix.validation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public final class AuthValidationTest {
    @Test
    public void validatesEmailAndMobileBeforeRegistration() {
        assertNull(AuthValidation.validateEmail("student@campus.edu"));
        assertEquals("Enter a valid email address.", AuthValidation.validateEmail("not-an-email"));
        assertNull(AuthValidation.validatePhone("+1 (555) 123-4567"));
        assertEquals("Enter a valid mobile number.", AuthValidation.validatePhone("12"));
    }

    @Test
    public void requiresStrongEnoughMatchingPasswords() {
        assertNull(AuthValidation.validatePassword("local-pass-1"));
        assertEquals(
                "Use a password with at least 6 characters.",
                AuthValidation.validatePassword("short"));
        assertNull(AuthValidation.validatePasswordConfirmation("secret1", "secret1"));
        assertEquals(
                "The passwords do not match.",
                AuthValidation.validatePasswordConfirmation("secret1", "secret2"));
    }
}
