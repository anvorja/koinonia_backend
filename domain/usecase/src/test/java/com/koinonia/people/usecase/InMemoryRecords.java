package com.koinonia.people.usecase;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.Names;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.RecordTotals;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryRecords implements OfficialRecordRepository {
    final Map<UUID, OfficialRecord> stored = new LinkedHashMap<>();
    final List<UUID> reads = new ArrayList<>();
    /** Someone else wins every race. */
    boolean busy;
    private final List<RecordChange> changes = new ArrayList<>();

    @Override
    public Map<UUID, Membership> findMemberships(Collection<UUID> accountIds) {
        final Map<UUID, Membership> found = new LinkedHashMap<>();
        stored.values().stream().filter(each -> accountIds.contains(each.accountId()))
                .forEach(each -> found.put(each.accountId(), each.facts().membership()));
        return found;
    }

    @Override
    public Optional<OfficialRecord> findByAccount(UUID accountId) {
        return stored.values().stream().filter(each -> accountId.equals(each.accountId())).findFirst();
    }

    @Override
    public Optional<OfficialRecord> findById(UUID id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public List<OfficialRecord> findCandidates(Collection<String> sourceCodes, Collection<RecordFacts> facts) {
        return List.copyOf(stored.values());
    }

    @Override
    public List<OfficialRecord> search(String name, int limit, int offset) {
        return stored.values().stream().filter(each -> Names.fold(each.facts().legalName()).contains(name))
                .skip(offset).limit(limit).toList();
    }

    @Override
    public List<OfficialRecord> findByMembership(Collection<Membership> memberships) {
        return stored.values().stream().filter(each -> memberships.contains(each.facts().membership())).toList();
    }

    @Override
    public int count(String name) {
        return search(name, Integer.MAX_VALUE, 0).size();
    }

    @Override
    public RecordTotals totals() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<RecordChange> history(UUID recordId) {
        return changes.stream().filter(change -> change.result().id().equals(recordId)).toList().reversed();
    }

    @Override
    public boolean save(RecordChange change, int expectedVersion) {
        final int current = findById(change.result().id()).map(OfficialRecord::version).orElse(0);
        if (busy || current != expectedVersion) {
            return false;
        }
        stored.put(change.result().id(), change.result());
        return changes.add(change);
    }

    @Override
    public boolean link(UUID recordId, UUID accountId, Instant when) {
        final OfficialRecord old = stored.get(recordId);
        if (busy || old.accountId() != null) {
            return false;
        }
        stored.put(recordId, new OfficialRecord(recordId, accountId, old.sourceCode(), old.facts(), old.reviewed(),
                old.version()));
        return true;
    }

    @Override
    public void markReviewed(UUID recordId, Instant when) {
        final OfficialRecord old = stored.get(recordId);
        stored.put(recordId, new OfficialRecord(recordId, old.accountId(), old.sourceCode(), old.facts(), true,
                old.version()));
    }

    @Override
    public void registerAccess(UUID recordId, UUID accountId, UUID readBy, Instant when) {
        reads.add(accountId);
    }
}
