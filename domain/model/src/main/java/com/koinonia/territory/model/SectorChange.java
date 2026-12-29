package com.koinonia.territory.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Which areas a sector has since then. It is written once: the last one counts. */
public record SectorChange(UUID sectorId, List<String> areas, String mapVersion, UUID doneBy, Instant doneAt) {
    public SectorChange {
        areas = List.copyOf(areas);
    }
}
