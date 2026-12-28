package com.koinonia.access;

import java.util.List;
import java.util.UUID;

/** Public API of the access module: who recognizes those who registered by themselves. */
public interface VerificationDesk {
    /**
     * The caller, about to ask for it. Fails when they did it too many times in a while: anyone can register, and each
     * request reaches the phones of the office. Call it outside a transaction.
     */
    void ask(String subject);

    /** Everyone who answers today, to tell them that someone waits. */
    List<UUID> attendants();
}
