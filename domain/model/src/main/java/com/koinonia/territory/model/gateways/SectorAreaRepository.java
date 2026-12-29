package com.koinonia.territory.model.gateways;

import com.koinonia.territory.model.SectorChange;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface SectorAreaRepository {
    /** Codes that each sector has now. One that nobody drew is not in the map. */
    Map<UUID, List<String>> current();

    void add(SectorChange change);
}
