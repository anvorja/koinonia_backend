package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.UUID;

/** Public API of the volunteers module: a pastor let this person take others in their car. */
public interface Drivers {
    boolean mayDrive(UUID accountId, LocalDate day);

    /** Nobody takes it away until the current transaction ends. */
    boolean mayDriveUntilCommit(UUID accountId, LocalDate day);
}
