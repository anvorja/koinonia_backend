package com.koinonia.backups.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A computer or phone that proves with its own lock that the person is there. The fingerprint or the face never leaves
 * it: what is kept here is a public key, which only serves to check its answers.
 *
 * @param handle  how the device calls this key
 * @param usableFrom a new one waits, so whoever did not add it has time to know
 * @param uses    count that the device sends; one that goes back is a copied key
 */
public record DeviceKey(UUID id, UUID accountId, String name, byte[] handle, PublicKeyData key, long uses,
                        Instant createdAt, Instant usableFrom, Instant lastUsedAt) {
    private static final int NAME_MAX = 40;

    public static String name(String text) {
        final String clean = text == null ? "" : text.replaceAll("\\p{Cntrl}", " ").strip();
        if (clean.isEmpty() || clean.length() > NAME_MAX) {
            throw BackupException.invalidDevice();
        }
        return clean;
    }

    /** @param algorithm as numbered by COSE: -7 or -257 */
    public record PublicKeyData(byte[] encoded, int algorithm) {
    }
}
