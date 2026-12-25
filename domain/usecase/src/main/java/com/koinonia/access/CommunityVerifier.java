package com.koinonia.access;

import java.util.UUID;

/** Public API of the access module to welcome someone after the church confirmed who they are. */
public interface CommunityVerifier {
    /** Only for those who verify people. Nothing happens if the account was already verified. */
    void verify(String subject, UUID accountId);

    /** Someone withdrew it before, so it needs more care. */
    boolean wasWithdrawn(UUID accountId);
}
