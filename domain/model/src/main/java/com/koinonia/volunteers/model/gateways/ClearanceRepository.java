package com.koinonia.volunteers.model.gateways;

import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClearanceRepository {
    /** It cannot be taken away until the current transaction ends. */
    Optional<Clearance> findUntilCommit(UUID accountId, Risk risk);

    List<Clearance> findAll();

    List<Clearance> findByAccount(UUID accountId);

    /** Replaces the one of the same kind. */
    void save(Clearance clearance);

    /** @return false when there was none */
    boolean delete(UUID accountId, Risk risk);

    void deleteAll(UUID accountId);

    int deleteExpiredBefore(LocalDate day);
}
