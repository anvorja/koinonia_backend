package com.koinonia.people.model.gateways;

import com.koinonia.people.model.PersonalData;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PersonalDataRepository {
    Optional<PersonalData> find(UUID accountId);

    /** What each of them wrote as their neighbourhood. Who wrote nothing is not in the map. */
    Map<UUID, String> findNeighborhoods(Collection<UUID> accountIds);

    /** Of many people. Who wrote nothing is not in the map. */
    default Map<UUID, PersonalData> findAll(Collection<UUID> accountIds) {
        final Map<UUID, PersonalData> found = new HashMap<>();
        accountIds.forEach(each -> find(each).ifPresent(data -> found.put(each, data)));
        return found;
    }

    void save(UUID accountId, PersonalData data, Instant when);

    void delete(UUID accountId);
}
