package com.koinonia.people.model.gateways;

import com.koinonia.people.model.PersonalData;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PersonalDataRepository {
    Optional<PersonalData> find(UUID accountId);

    /** What each of them wrote as their neighbourhood. Who wrote nothing is not in the map. */
    Map<UUID, String> findNeighborhoods(Collection<UUID> accountIds);

    void save(UUID accountId, PersonalData data, Instant when);

    void delete(UUID accountId);
}
