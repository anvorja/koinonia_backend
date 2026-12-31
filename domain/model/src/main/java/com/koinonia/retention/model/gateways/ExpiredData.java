package com.koinonia.retention.model.gateways;

import com.koinonia.retention.model.Erasure;
import com.koinonia.retention.model.Expired;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpiredData {
    /** How many reached their time. */
    int count(Expired kind);

    /** @return {@code false}, without erasing anything, when there are not exactly {@code amount} */
    boolean erase(Expired kind, int amount, UUID by);

    /** Newest first. */
    List<Erasure> findLast(int most);

    Optional<Instant> lastReminder();

    void reminded(Instant when);
}
