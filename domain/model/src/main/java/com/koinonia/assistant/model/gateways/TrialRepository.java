package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.TrialTurn;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Each time that the super administrator tried the assistant. */
public interface TrialRepository {
    /** The one that is open since {@code start}. Two questions at once wait for each other. */
    Optional<UUID> findOpen(Instant start);

    void start(UUID id, Instant at);

    /** Does nothing when none is open. */
    void end(Instant at);

    void add(UUID trial, TrialTurn turn);

    /** Newest first. */
    List<Trial> findLast(int most);

    Optional<Trial> find(UUID id);

    /** Newest first. */
    List<TrialTurn> turns(UUID trial, int most);

    boolean review(UUID turn, TrialTurn.Review review, String note);

    boolean delete(UUID id);

    /**
     * @param endedAt  {@code null} while it is open
     * @param totals   how its questions ended, with the time of the companies
     * @param reviewed how many were looked at
     * @param wrong    of those, how many have to be corrected
     */
    record Trial(UUID id, Instant startedAt, Instant endedAt, Map<Tally, Long> totals, long cost, int reviewed,
                 int wrong) {
    }
}
