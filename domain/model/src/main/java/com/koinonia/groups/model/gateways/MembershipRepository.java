package com.koinonia.groups.model.gateways;

import com.koinonia.groups.model.Membership;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository {
    Optional<Membership> find(UUID groupId, UUID accountId);

    /** Those who are in and those who asked, oldest first. */
    List<Membership> findByGroup(UUID groupId);

    List<Membership> findByAccount(UUID accountId);

    /** How many are in each of these groups. */
    Map<UUID, Integer> count(Collection<UUID> groupIds);

    void save(Membership membership);

    void delete(UUID groupId, UUID accountId);

    void deleteAll(UUID accountId);

    int deleteDeclinedBefore(Instant when);
}
