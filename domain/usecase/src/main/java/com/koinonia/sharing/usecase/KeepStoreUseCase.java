package com.koinonia.sharing.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.notices.NoticeKind;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.volunteers.MedicineCheckers;
import com.koinonia.volunteers.StoreKeepers;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** What the others of the inventory have in common: who works in it, and that every change leaves a movement. */
public class KeepStoreUseCase {
    private static final int MAX_LINES = 50;

    private final KeepSharingUseCase keep;
    private final NeedsOffice office;
    private final StoreKeepers keepers;
    private final MedicineCheckers checkers;
    private final SupplyRepository supplies;

    public KeepStoreUseCase(KeepSharingUseCase keep, NeedsOffice office, StoreKeepers keepers,
                            MedicineCheckers checkers, SupplyRepository supplies) {
        this.keep = keep;
        this.office = office;
        this.keepers = keepers;
        this.checkers = checkers;
        this.supplies = supplies;
    }

    /** What the caller may do in the inventory, maybe nothing. */
    public Team team(String subject) {
        final UUID caller = keep.caller(subject);
        return new Team(caller, office.isOfficer(subject), keepers.mayKeep(caller, keep.today()),
                checkers.mayCheck(caller, keep.today()));
    }

    Team worker(String subject) {
        final Team team = team(subject);
        if (!team.works()) {
            throw SharingException.notAllowed();
        }
        return team;
    }

    /** Whoever works with this kind of thing. */
    void tellTeam(boolean medicine, UUID except) {
        final Collection<UUID> cleared = medicine ? checkers.cleared(keep.today()) : keepers.keepers(keep.today());
        keep.tell(NoticeKind.STORE_WAITING, Stream.concat(office.officers().stream().map(Identity::id),
                cleared.stream()).distinct().filter(each -> !each.equals(except)).toList());
    }

    void tellCheckers(UUID except) {
        keep.tell(NoticeKind.MEDICINE_WAITING, checkers.cleared(keep.today()).stream()
                .filter(each -> !each.equals(except)).toList());
    }

    /** Nothing leaves unless there is enough of everything. Call it inside a transaction, after any other lock. */
    List<Delivery.Line> take(List<Wish> wishes, Team team) {
        if (wishes == null || wishes.isEmpty() || wishes.size() > MAX_LINES) {
            throw SharingException.invalid("Elige entre 1 y " + MAX_LINES + " cosas del inventario.");
        }
        if (wishes.stream().map(Wish::lotId).distinct().count() < wishes.size()) {
            throw SharingException.invalid("Elegiste dos veces lo mismo. Déjalo una sola vez, con el total.");
        }
        return wishes.stream().sorted(Comparator.comparing(Wish::lotId)).map(wish -> {
            final Lot lot = lock(wish.lotId(), team);
            save(lot, lot.take(wish.quantity(), keep.today(), keep.now()), Movement.Kind.DELIVERED, team.id());
            return Delivery.Line.of(lot, wish.quantity());
        }).toList();
    }

    /** Nobody took it. Call it inside a transaction, after any other lock. */
    void putBack(UUID deliveryId, UUID by) {
        supplies.findDelivery(deliveryId).ifPresent(delivery -> {
            delivery.lines().stream().sorted(Comparator.comparing(Delivery.Line::lotId))
                    .forEach(line -> supplies.findLotForChange(line.lotId()).ifPresent(lot ->
                            save(lot, lot.add(line.quantity(), keep.now()), Movement.Kind.PUT_BACK, by)));
            supplies.deleteDelivery(deliveryId);
        });
    }

    /** What the reader may not see is not there. */
    Lot lock(UUID id, Team team) {
        return supplies.findLotForChange(id).filter(each -> team.sees(each.supply().isMedicine()))
                .orElseThrow(SharingException::notFound);
    }

    void save(Lot before, Lot after, Movement.Kind kind, UUID by) {
        save(after, new Movement(before.id(), kind, after.quantity() - before.quantity(), null, by, keep.now()));
    }

    void save(Lot after, Movement movement) {
        KeepSharingUseCase.require(supplies.updateLot(after));
        supplies.addMovement(movement);
    }

    /** @param quantity how much of that lot */
    public record Wish(UUID lotId, int quantity) {
    }

    /**
     * @param officer pastor or secretary
     * @param keeper  a pastor let them keep the inventory. They never see medicines
     * @param health  a pastor let them check medicines. They see nothing else
     */
    public record Team(UUID id, boolean officer, boolean keeper, boolean health) {
        public boolean works() {
            return officer || keeper || health;
        }

        boolean sees(boolean medicine) {
            return officer || (medicine ? health : keeper);
        }
    }
}
