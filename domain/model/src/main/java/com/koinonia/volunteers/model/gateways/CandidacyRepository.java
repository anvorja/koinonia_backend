package com.koinonia.volunteers.model.gateways;

import com.koinonia.volunteers.model.Candidacy;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CandidacyRepository {
    Optional<Candidacy> find(UUID opportunityId, UUID accountId);

    /** Without those that were declined, oldest first. */
    List<Candidacy> findIn(Collection<UUID> opportunityIds);

    List<Candidacy> findByAccount(UUID accountId);

    void save(Candidacy candidacy);

    void delete(UUID opportunityId, UUID accountId);

    void deleteAll(UUID accountId);

    int deleteDeclinedBefore(Instant when);
}
