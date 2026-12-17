package de.ct.manager.schedule.event;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.stream.Collectors;

/** The code that lets members join an event: short enough to type in, without characters that look alike (0/O, 1/I/L). */
final class JoinCode {

    static final int LENGTH = 8;
    private static final String CHARACTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private JoinCode() {
    }

    static String create() {
        return RANDOM.ints(LENGTH, 0, CHARACTERS.length()).mapToObj(index -> String.valueOf(CHARACTERS.charAt(index))).collect(Collectors.joining());
    }

    /** As typed in: lower case, with spaces or hyphens between. */
    static String normalize(String typed) {
        return typed.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }
}
