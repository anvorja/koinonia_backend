package com.koinonia.people.model.gateways;

import com.koinonia.people.model.DataRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DataRequestRepository {
    /** Newest first. */
    List<DataRequest> findByAccount(UUID accountId, int limit);

    /** Oldest first, so nobody is left behind. */
    List<DataRequest> findOpen(int limit);

    Optional<DataRequest> findById(UUID id);

    void add(DataRequest request);

    /** @return {@code false} when it already had an answer */
    boolean resolve(DataRequest request, UUID resolvedBy);
}
