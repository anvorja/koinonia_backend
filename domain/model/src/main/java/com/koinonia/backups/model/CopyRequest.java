package com.koinonia.backups.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.UUID;

/**
 * A computer asks for a copy and waits for the app of the same person. The number is only seen in that computer:
 * writing it in the app proves that what they approve is what they have in front of them, and not what someone else
 * asked for.
 *
 * @param window mark of the session of the browser that asked
 * @param wrong  numbers that were not this one
 */
public record CopyRequest(UUID id, UUID accountId, String number, String window, Origin origin, Instant askedAt,
                          Instant until, int wrong) {
    public static final int MAX_WRONG = 3;

    public boolean isNumber(String written) {
        return written != null && MessageDigest.isEqual(number.getBytes(StandardCharsets.UTF_8),
                written.strip().getBytes(StandardCharsets.UTF_8));
    }
}
