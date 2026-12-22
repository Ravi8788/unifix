package com.unifix.utils;

import java.security.SecureRandom;
import java.util.Calendar;
import java.util.Random;

public final class ComplaintReferenceGenerator {
    private static final char[] ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private ComplaintReferenceGenerator() {
    }

    public static String generateCurrentYear() {
        return generateCurrentYear("UF");
    }

    public static String generateCurrentYear(String prefix) {
        return generate(prefix, Calendar.getInstance().get(Calendar.YEAR), RANDOM);
    }

    static String generate(int year, Random random) {
        return generate("UF", year, random);
    }

    static String generate(String prefix, int year, Random random) {
        StringBuilder reference = new StringBuilder(prefix)
                .append('-')
                .append(year)
                .append('-');
        for (int index = 0; index < 6; index++) {
            reference.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return reference.toString();
    }
}
