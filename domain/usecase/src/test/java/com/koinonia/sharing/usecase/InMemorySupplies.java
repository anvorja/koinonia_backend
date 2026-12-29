package com.koinonia.sharing.usecase;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemorySupplies implements SupplyRepository {
    final Map<Category, Wanted> wanted = new EnumMap<>(Category.class);
    final Map<UUID, SupplyOffer> offers = new LinkedHashMap<>();
    final Map<UUID, Lot> lots = new LinkedHashMap<>();
    final Map<UUID, Delivery> deliveries = new LinkedHashMap<>();
    final List<Movement> movements = new ArrayList<>();
    final List<UUID> finished = new ArrayList<>();

    @Override
    public List<Wanted> findWanted() {
        return List.copyOf(wanted.values());
    }

    @Override
    public void saveWanted(Wanted given) {
        wanted.put(given.category(), given);
    }

    @Override
    public List<SupplyOffer> findExpectedOffers() {
        return offers.values().stream().filter(SupplyOffer::isExpected).toList();
    }

    @Override
    public List<SupplyOffer> findOffersOf(UUID accountId) {
        return offers.values().stream().filter(each -> each.giverId().equals(accountId)).toList();
    }

    @Override
    public Optional<SupplyOffer> findOfferForChange(UUID id) {
        return Optional.ofNullable(offers.get(id));
    }

    @Override
    public boolean isFrom(UUID lotId, UUID accountId) {
        return findOffersOf(accountId).stream().anyMatch(each -> lotId.equals(each.lotId()));
    }

    @Override
    public void addOffer(SupplyOffer offer) {
        offers.put(offer.id(), offer);
    }

    @Override
    public boolean updateOffer(SupplyOffer offer) {
        return offers.get(offer.id()).version() == offer.version() - 1 && offers.put(offer.id(), offer) != null;
    }

    @Override
    public void deleteOffer(UUID id) {
        offers.remove(id);
    }

    @Override
    public List<Lot> findLots() {
        return lots.values().stream().filter(each -> each.quantity() > 0).toList();
    }

    @Override
    public Optional<Lot> findLotForChange(UUID id) {
        return Optional.ofNullable(lots.get(id));
    }

    @Override
    public void addLot(Lot lot) {
        lots.put(lot.id(), lot);
    }

    @Override
    public boolean updateLot(Lot lot) {
        return lots.get(lot.id()).version() == lot.version() - 1 && lots.put(lot.id(), lot) != null;
    }

    @Override
    public List<Movement> findMovements(UUID lotId) {
        return movements.stream().filter(each -> each.lotId().equals(lotId)).toList().reversed();
    }

    @Override
    public void addMovement(Movement movement) {
        movements.add(movement);
    }

    @Override
    public void addDelivery(Delivery delivery) {
        deliveries.put(delivery.id(), delivery);
    }

    @Override
    public Optional<Delivery> findDelivery(UUID id) {
        return Optional.ofNullable(deliveries.get(id));
    }

    @Override
    public List<Delivery> findDeliveries(int most) {
        return deliveries.values().stream().filter(each -> each.kind() != Delivery.Kind.PERSON).limit(most).toList();
    }

    @Override
    public void finishDelivery(UUID id) {
        finished.add(id);
    }

    @Override
    public void deleteDelivery(UUID id) {
        deliveries.remove(id);
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten, Instant old) {
        final int before = offers.size();
        offers.values().removeIf(each -> each.changedAt().isBefore(each.isExpected() ? forgotten : ended));
        return before - offers.size();
    }
}
