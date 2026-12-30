package com.koinonia.groups.model.gateways;

import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.model.HomeOfferEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomeOfferRepository {
    Optional<HomeOffer> findByAccount(UUID accountId);

    Optional<HomeOffer> findForChange(UUID id);

    /** The oldest first. */
    List<HomeOffer> findAll();

    void add(HomeOffer offer);

    /** @return whether nobody changed it in between */
    boolean update(HomeOffer offer);

    void deleteByAccount(UUID accountId);

    /** Those only for some days, when they passed. */
    int deleteEndedBefore(LocalDate day);

    void log(HomeOfferEvent event);
}
