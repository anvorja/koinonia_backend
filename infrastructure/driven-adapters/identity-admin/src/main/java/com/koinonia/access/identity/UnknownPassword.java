package com.koinonia.access.identity;

import java.security.SecureRandom;
import java.util.Base64;

/** A password that is thrown away: it only takes the place of another one. */
final class UnknownPassword {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int BYTES = 48;
    /** Satisfies any policy of character kinds; the rest is what makes it impossible to guess. */
    private static final String KINDS = "aA1!";

    private UnknownPassword() {
    }

    static String next() {
        final byte[] bytes = new byte[BYTES];
        RANDOM.nextBytes(bytes);
        return KINDS + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
