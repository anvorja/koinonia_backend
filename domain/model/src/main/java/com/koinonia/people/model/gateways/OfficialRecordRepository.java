package com.koinonia.people.model.gateways;

import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordChange;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OfficialRecordRepository {
    Optional<OfficialRecord> findByAccount(UUID accountId);

    /** Newest first. */
    List<RecordChange> history(UUID recordId);

    /** @return {@code false} when someone else changed the record after {@code expectedVersion} */
    boolean save(RecordChange change, int expectedVersion);

    /** Leaves evidence that someone of the office looked at a person. */
    void registerAccess(UUID accountId, UUID readBy, Instant when);
}
