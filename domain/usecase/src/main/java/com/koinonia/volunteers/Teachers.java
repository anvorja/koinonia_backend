package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.UUID;

/** Public API of the volunteers module: whom a pastor let be with children and teenagers. */
public interface Teachers {
    boolean mayTeachMinors(UUID accountId, LocalDate day);

    /** Nobody takes it away until the current transaction ends. */
    boolean mayTeachMinorsUntilCommit(UUID accountId, LocalDate day);
}
