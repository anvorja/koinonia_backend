package com.koinonia.sharing.model.gateways;

import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The inventory of the church. Lock the lots in the order of their identifiers, and after everything else. */
public interface SupplyRepository {
    List<Wanted> findWanted();

    void saveWanted(Wanted wanted);

    /** The one that waits longest goes first. */
    List<SupplyOffer> findExpectedOffers();

    List<SupplyOffer> findOffersOf(UUID accountId);

    /** Nobody else changes it until the current transaction ends. */
    Optional<SupplyOffer> findOfferForChange(UUID id);

    /** Whether this person brought some of this lot. */
    boolean isFrom(UUID lotId, UUID accountId);

    void addOffer(SupplyOffer offer);

    /** @return {@code false} when someone changed it before */
    boolean updateOffer(SupplyOffer offer);

    void deleteOffer(UUID id);

    /** Those with something left. What expires first goes first. */
    List<Lot> findLots();

    /** Nobody else changes it until the current transaction ends. */
    Optional<Lot> findLotForChange(UUID id);

    void addLot(Lot lot);

    boolean updateLot(Lot lot);

    /** The last one goes first. */
    List<Movement> findMovements(UUID lotId);

    void addMovement(Movement movement);

    /** One for an institution takes the next number. */
    void addDelivery(Delivery delivery);

    Optional<Delivery> findDelivery(UUID id);

    /** What left the church for an institution or for many. The last one goes first. */
    List<Delivery> findDeliveries(int most);

    void finishDelivery(UUID id);

    void deleteDelivery(UUID id);

    /**
     * @param ended     offers that ended before are deleted
     * @param forgotten and so are those that nobody attended since then
     * @param old       deliveries and empty lots since then
     */
    int deleteBefore(Instant ended, Instant forgotten, Instant old);
}
