package com.koinonia.access;

import java.time.Instant;
import java.util.UUID;

/** Public API of the access module to give an account to someone the church already knows. */
public interface AccountOpener {
    /** Only for those who verify people. The account starts verified. */
    Opened open(String subject, String email, String name);

    /** Only while the person has not chosen their own password. */
    Opened renew(String subject, UUID accountId);

    /** Whether the person already chose their own password, so nobody can give them another one. */
    boolean hasOwnPassword(String subject, UUID accountId);

    /**
     * @param temporaryPassword only known now: it is not stored
     * @param expiresAt         from then on it does not work, unless the person already changed it
     */
    record Opened(UUID accountId, String temporaryPassword, Instant expiresAt) {
        @Override
        public String toString() {
            return "Opened[" + accountId + "]";
        }
    }
}
