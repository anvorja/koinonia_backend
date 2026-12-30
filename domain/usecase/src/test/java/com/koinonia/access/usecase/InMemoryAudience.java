package com.koinonia.access.usecase;

import com.koinonia.access.model.Role;
import com.koinonia.access.model.SuperAdminAudience;
import com.koinonia.access.model.gateways.SuperAdminAudienceRepository;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

class InMemoryAudience implements SuperAdminAudienceRepository {
    SuperAdminAudience current = new SuperAdminAudience(Set.of(Role.CHURCH_ADMIN), Set.of());

    @Override
    public SuperAdminAudience find() {
        return current;
    }

    @Override
    public void save(SuperAdminAudience audience, UUID changedBy, Instant when) {
        current = audience;
    }
}
