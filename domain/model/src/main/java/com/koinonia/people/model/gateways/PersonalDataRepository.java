package com.koinonia.people.model.gateways;

import com.koinonia.people.model.PersonalData;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PersonalDataRepository {
    Optional<PersonalData> find(UUID accountId);

    void save(UUID accountId, PersonalData data, Instant when);

    void delete(UUID accountId);
}
