package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API of the volunteers module: whom a pastor trusts in an emergency. */
public interface Responders {
    /** Those who may start and lead one. */
    List<UUID> leaders(LocalDate day);

    /** Those who may go to help. */
    List<UUID> helpers(LocalDate day);

    /** May go, and nobody takes it away until the current transaction ends. */
    boolean mayHelpUntilCommit(UUID accountId, LocalDate day);
}
