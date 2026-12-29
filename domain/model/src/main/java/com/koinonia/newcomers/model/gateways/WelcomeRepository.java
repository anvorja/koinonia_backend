package com.koinonia.newcomers.model.gateways;

import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.WelcomeEvent;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WelcomeRepository {
    Optional<Welcome> find(UUID id);

    Optional<Welcome> findOf(UUID accountId);

    /** The one that waits longest goes first. */
    List<Welcome> findAll();

    /** @return {@code false} when that person, or that phone of a visitor, already has one */
    boolean add(Welcome welcome);

    /** @return {@code false} when someone changed it before */
    boolean update(Welcome welcome);

    /** @return {@code false} when it is not there any more, or someone changed it before */
    boolean delete(UUID id, int version);

    /**
     * Those that nobody moved, marked so they are not told again until the same time goes by.
     *
     * @param quiet    for those who wait, or were never contacted
     * @param followed for those who already talked with someone
     */
    List<Welcome> claimForgotten(Instant now, Instant quiet, Instant followed);

    /** Also those who do not need company any more. */
    int countArrivedSince(Instant when);

    void log(WelcomeEvent event);
}
