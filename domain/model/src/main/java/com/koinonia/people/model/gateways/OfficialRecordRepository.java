package com.koinonia.people.model.gateways;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.RecordTotals;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface OfficialRecordRepository {
    Optional<OfficialRecord> findByAccount(UUID accountId);

    /** By account, only of those who have a record. */
    Map<UUID, Membership> findMemberships(Collection<UUID> accountIds);

    /** By account, only of those who have one. */
    default Map<UUID, OfficialRecord> findByAccounts(Collection<UUID> accountIds) {
        final Map<UUID, OfficialRecord> found = new HashMap<>();
        accountIds.forEach(each -> findByAccount(each).ifPresent(record -> found.put(each, record)));
        return found;
    }

    Optional<OfficialRecord> findById(UUID id);

    /** Everyone who could be one of these people: same code, name, email or birth date. */
    List<OfficialRecord> findCandidates(Collection<String> sourceCodes, Collection<RecordFacts> facts);

    /** By name. @param name part of it, or empty for everyone */
    List<OfficialRecord> search(String name, int limit, int offset);

    /** By name. */
    List<OfficialRecord> findByMembership(Collection<Membership> memberships);

    int count(String name);

    RecordTotals totals();

    /** Newest first. */
    List<RecordChange> history(UUID recordId);

    /** @return {@code false} when someone else changed the record after {@code expectedVersion} */
    boolean save(RecordChange change, int expectedVersion);

    /** @return {@code false} when the record or the account already belong to another */
    boolean link(UUID recordId, UUID accountId, Instant when);

    /** The person looked at their own record. */
    void markReviewed(UUID recordId, Instant when);

    /** Leaves evidence that someone of the office looked at a person. Either id may be missing. */
    void registerAccess(UUID recordId, UUID accountId, UUID readBy, Instant when);
}
