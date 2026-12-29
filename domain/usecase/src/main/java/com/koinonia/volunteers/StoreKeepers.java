package com.koinonia.volunteers;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API of the volunteers module: who a pastor let keep the inventory of what people give. */
public interface StoreKeepers {
    List<UUID> keepers(LocalDate day);

    boolean mayKeep(UUID accountId, LocalDate day);
}
