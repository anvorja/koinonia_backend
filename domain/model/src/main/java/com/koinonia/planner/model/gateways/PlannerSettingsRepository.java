package com.koinonia.planner.model.gateways;

import com.koinonia.planner.model.PlannerSettings;
import java.time.Instant;
import java.util.UUID;

public interface PlannerSettingsRepository {
    PlannerSettings find();

    /** @return whether nobody changed them in between */
    boolean update(PlannerSettings settings, UUID by, Instant when);
}
