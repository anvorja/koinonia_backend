package com.koinonia.access;

import java.util.UUID;

/** Public API of the access module to give an account to someone the church already knows. */
public interface AccountOpener {
    /** Only for those who verify people. The account starts verified. */
    Opened open(String subject, String email, String name);

    /** Only while the person has not chosen their own password. */
    Opened renew(String subject, UUID accountId);

    /** @param temporaryPassword only known now: it is not stored */
    record Opened(UUID accountId, String temporaryPassword) {
        @Override
        public String toString() {
            return "Opened[" + accountId + "]";
        }
    }
}
