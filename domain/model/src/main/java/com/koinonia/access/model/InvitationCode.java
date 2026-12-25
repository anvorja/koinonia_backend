package com.koinonia.access.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * Secret that proves an invitation. It has 80 random bits, so it cannot be guessed, and uses letters and digits that
 * are hard to confuse because people may type it by hand.
 */
public final class InvitationCode {
    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int LENGTH = 16;
    private static final int GROUP = 4;
    private static final Pattern VALID = Pattern.compile("[" + ALPHABET + "]{" + LENGTH + "}");

    private final String value;

    private InvitationCode(String value) {
        this.value = value;
    }

    /** @param random must be a secure source outside the tests */
    public static InvitationCode generate(RandomGenerator random) {
        final StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new InvitationCode(code.toString());
    }

    /** Accepts lower case, spaces, hyphens and the letters that look like a digit. */
    public static Optional<InvitationCode> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        final String clean = text.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "")
                .replace('O', '0').replace('I', '1').replace('L', '1');
        return VALID.matcher(clean).matches() ? Optional.of(new InvitationCode(clean)) : Optional.empty();
    }

    /** Ready to be shown, such as {@code ABCD-1234-EFGH-5678}. */
    public String formatted() {
        return String.join("-", value.split("(?<=\\G.{" + GROUP + "})"));
    }

    public String hash() {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    public String toString() {
        return "InvitationCode[hidden]";
    }
}
