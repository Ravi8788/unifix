package com.unifix.utils;

import java.security.SecureRandom;
import java.util.Calendar;

public final class LostFoundReferenceGenerator {
    private static final char[] ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private LostFoundReferenceGenerator() {
    }

    public static String generateCurrentYear() {
        StringBuilder reference = new StringBuilder("LF-")
                .append(Calendar.getInstance().get(Calendar.YEAR))
                .append('-');
        for (int index = 0; index < 6; index++) {
            reference.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return reference.toString();
    }
}
