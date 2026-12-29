package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API of the volunteers module: whom a pastor let be with vulnerable people. */
public interface HomeCompanions {
    List<UUID> cleared(LocalDate day);

    boolean isCleared(UUID accountId, LocalDate day);

    /** Nobody takes it away until the current transaction ends. */
    boolean isClearedUntilCommit(UUID accountId, LocalDate day);
}
