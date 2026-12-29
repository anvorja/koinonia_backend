package com.koinonia.market.model.gateways;

import com.koinonia.market.model.Ad;
import com.koinonia.market.model.MarketEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdRepository {
    void add(Ad ad);

    /** @return {@code false} when someone changed it before */
    boolean update(Ad ad);

    Optional<Ad> find(UUID id);

    /** Nobody else changes it, nor applies to it, until the transaction ends. */
    Optional<Ad> findForChange(UUID id);

    List<Ad> findByOwner(UUID accountId);

    /** Published, whose last day has not passed. */
    List<Ad> findShown(LocalDate today);

    List<Ad> findWaiting();

    /** Published jobs whose last day passed. */
    List<Ad> findOverJobs(LocalDate today);

    /** Published businesses that end by that day and whose owner was not told yet. Each one comes only once. */
    List<Ad> takeEnding(LocalDate by);

    /** With its applications and its trace. */
    void delete(UUID id);

    /**
     * @param closedBefore closed ads
     * @param idleSince    ads nobody published or confirmed since that day
     */
    int forget(Instant closedBefore, LocalDate idleSince);

    void log(MarketEvent event);
}
