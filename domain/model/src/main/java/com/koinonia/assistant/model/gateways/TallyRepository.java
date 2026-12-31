package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.Tally;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Totals of each day, without anyone in them. */
public interface TallyRepository {
    void add(LocalDate day, Tally what, long amount);

    /** Without what was counted before starting from zero. */
    List<Total> since(LocalDate day);

    /** From now on they are seen from zero. What was counted stays written. */
    void restart(UUID by, Instant at);

    /** When they were last seen from zero. */
    Optional<Instant> restartedAt();

    record Total(LocalDate day, Tally what, long amount) {
    }
}
