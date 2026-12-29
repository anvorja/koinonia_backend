package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API of the volunteers module: who, of the health field, a pastor let check the medicines that people give. */
public interface MedicineCheckers {
    List<UUID> cleared(LocalDate day);

    boolean mayCheck(UUID accountId, LocalDate day);

    /** Nobody takes it away until the current transaction ends. */
    boolean mayCheckUntilCommit(UUID accountId, LocalDate day);
}
