package com.koinonia.backups.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Evidence of what was done with the copies of the data. It is written once: not even the application can change it.
 *
 * @param copyId what joins a copy with its delivery
 * @param device name of the one that confirmed; {@code null} when it is not known
 * @param file   {@code null} when no copy was made
 */
public record BackupEvent(UUID id, UUID copyId, Kind kind, UUID madeBy, Instant at, Origin origin, String device,
                          CopyFile file) {
    /** In the order in which they happen. */
    public enum Kind {
        DEVICE_ADDED,
        DEVICE_REMOVED,
        /** A device answered wrong: someone may be trying. */
        REFUSED,
        /** A computer waits for the app. */
        REQUESTED,
        PERMITTED,
        COPY_MADE,
        COPY_DELIVERED
    }

    /**
     * @param name   the one they chose. A browser never says in which folder
     * @param digest SHA-256 of the encrypted file, to know whether another one is the same
     */
    public record CopyFile(String name, long size, String digest) {
        private static final int NAME_MAX = 120;

        public CopyFile {
            final String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").strip();
            name = clean.length() > NAME_MAX ? clean.substring(0, NAME_MAX) : clean;
        }
    }
}
