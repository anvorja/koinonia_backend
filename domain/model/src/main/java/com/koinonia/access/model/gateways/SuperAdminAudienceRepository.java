package com.koinonia.access.model.gateways;

import com.koinonia.access.model.SuperAdminAudience;
import java.time.Instant;
import java.util.UUID;

public interface SuperAdminAudienceRepository {
    SuperAdminAudience find();

    void save(SuperAdminAudience audience, UUID changedBy, Instant when);
}
