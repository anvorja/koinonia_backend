package com.koinonia.sharing.usecase;

import com.koinonia.access.NeedsOffice;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.sharing.usecase.KeepStoreUseCase.Team;
import com.koinonia.volunteers.MedicineCheckers;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** For who works in the inventory: what arrives, what there is and what is no longer good. */
public class ManageStoreUseCase {
    private final KeepSharingUseCase keep;
    private final KeepStoreUseCase store;
    private final NeedsOffice office;
    private final MedicineCheckers checkers;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public ManageStoreUseCase(KeepSharingUseCase keep, KeepStoreUseCase store, NeedsOffice office,
                              MedicineCheckers checkers, SupplyRepository supplies, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.store = store;
        this.office = office;
        this.checkers = checkers;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    public Desk desk(String subject) {
        final Team team = store.worker(subject);
        final List<SupplyOffer> offers = offers(team);
        final Map<UUID, String> names = keep.names(offers.stream().map(SupplyOffer::giverId).toList());
        final LocalDate today = keep.today();
        return new Desk(team, offers.stream().map(each -> new Expected(each, names.get(each.giverId()),
                each.giverId().equals(team.id()))).toList(),
                lots(team).stream().map(each -> new Shelved(each, each.isExpired(today), isSoon(each, today)))
                        .toList());
    }

    /** What arrives and the medicines that wait to be checked. */
    int waiting(Team team) {
        return (int) (offers(team).stream().filter(each -> !each.giverId().equals(team.id())).count()
                + (team.health() ? lots(team).stream().filter(Lot::needsCheck).count() : 0));
    }

    /** Who gives a medicine is only for the office. */
    private List<SupplyOffer> offers(Team team) {
        return supplies.findExpectedOffers().stream()
                .filter(each -> team.officer() || team.keeper() && !each.supply().isMedicine()).toList();
    }

    private List<Lot> lots(Team team) {
        return supplies.findLots().stream().filter(each -> team.sees(each.supply().isMedicine())).toList();
    }

    static boolean isSoon(Lot lot, LocalDate today) {
        return lot.expiresOn() != null && !lot.expiresOn().isAfter(today.plusDays(ReviewSharingUseCase.WARN_DAYS));
    }

    public void want(String subject, Category category, Wanted.Level level, String note) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            supplies.saveWanted(Wanted.say(category, level, note, keep.now()));
            keep.log(caller, Kind.SUPPLIES_WANTED, caller);
            return category;
        });
    }

    /** Someone brought it without saying it before. */
    public void receive(String subject, Arrival arrival) {
        final Team team = store.worker(subject);
        requireSeen(team, arrival.supply());
        unitOfWork.run(() -> shelve(team, arrival, null));
    }

    /** Counted by hand: it may be more or less than what the person said. */
    public void receive(String subject, UUID offerId, Arrival arrival) {
        final Team team = store.worker(subject);
        requireSeen(team, arrival.supply());
        unitOfWork.run(() -> {
            final SupplyOffer offer = expected(team, offerId);
            final UUID lot = shelve(team, arrival, offer.giverId());
            KeepSharingUseCase.require(supplies.updateOffer(offer.receive(lot, keep.now())));
            keep.tell(NoticeKind.SHARING_CHANGED, offer.giverId());
            return lot;
        });
    }

    public void decline(String subject, UUID offerId, String reason) {
        final Team team = store.worker(subject);
        unitOfWork.run(() -> {
            final SupplyOffer offer = expected(team, offerId);
            KeepSharingUseCase.require(supplies.updateOffer(offer.decline(reason, keep.now())));
            keep.log(offerId, Kind.SUPPLIES_DECLINED, team.id());
            keep.tell(NoticeKind.SHARING_CHANGED, offer.giverId());
            return offer;
        });
    }

    private SupplyOffer expected(Team team, UUID id) {
        final SupplyOffer offer = supplies.findOfferForChange(id)
                .filter(each -> team.officer() || team.keeper() && !each.supply().isMedicine())
                .orElseThrow(SharingException::notFound);
        if (offer.giverId().equals(team.id())) {
            throw SharingException.someoneElse();
        }
        KeepSharingUseCase.require(offer.isExpected());
        return offer;
    }

    private static void requireSeen(Team team, Supply supply) {
        if (!team.sees(supply.isMedicine())) {
            throw SharingException.notAllowed();
        }
    }

    private UUID shelve(Team team, Arrival arrival, UUID giver) {
        final Lot arrived = Lot.receive(arrival.supply(), arrival.quantity(), arrival.expiresOn(),
                arrival.prescription(), arrival.fit(), keep.today(), keep.now());
        final Lot lot = supplies.findLots().stream().filter(each -> isSame(each, arrived)).findFirst()
                .flatMap(each -> supplies.findLotForChange(each.id())).filter(each -> isSame(each, arrived))
                .orElse(null);
        final UUID id = lot == null ? arrived.id() : lot.id();
        final Movement movement = new Movement(id, Movement.Kind.RECEIVED, arrived.quantity(), null, team.id(),
                keep.now());
        if (lot == null) {
            supplies.addLot(arrived);
            supplies.addMovement(movement);
        } else {
            store.save(lot.add(arrived.quantity(), keep.now()), movement);
        }
        keep.log(id, Kind.SUPPLIES_RECEIVED, team.id());
        if (arrived.needsCheck()) {
            store.tellCheckers(giver);
        }
        return id;
    }

    private static boolean isSame(Lot shelved, Lot arrived) {
        return shelved.supply().isSame(arrived.supply()) && shelved.needsCheck() == arrived.needsCheck()
                && shelved.prescription() == arrived.prescription()
                && Objects.equals(shelved.expiresOn(), arrived.expiresOn());
    }

    /** @param found what is really on the shelf */
    public void count(String subject, UUID lotId, int found, String reason, int version) {
        final Team team = store.worker(subject);
        unitOfWork.run(() -> {
            final Lot lot = current(lotId, team, version);
            if (found == lot.quantity()) {
                throw SharingException.invalid("Es la misma cantidad que ya está anotada.");
            }
            return adjust(lot, found, Movement.Kind.COUNTED, reason, team);
        });
    }

    /** It is expired, broken or cannot be given. */
    public void discard(String subject, UUID lotId, int quantity, String reason, int version) {
        final Team team = store.worker(subject);
        unitOfWork.run(() -> {
            final Lot lot = current(lotId, team, version);
            if (quantity < 1 || quantity > lot.quantity()) {
                throw SharingException.notEnough(lot.supply().describe(lot.quantity()));
            }
            return adjust(lot, lot.quantity() - quantity, Movement.Kind.DISCARDED, reason, team);
        });
    }

    private Lot adjust(Lot lot, int left, Movement.Kind kind, String reason, Team team) {
        store.save(lot.count(left, keep.now()), Movement.explained(lot.id(), kind, left - lot.quantity(), reason,
                team.id(), keep.now()));
        return lot;
    }

    private Lot current(UUID id, Team team, int version) {
        final Lot lot = store.lock(id, team);
        KeepSharingUseCase.require(lot.version() == version);
        return lot;
    }

    /** Someone of the health field looked at it. Nobody checks what they gave. */
    public void approve(String subject, UUID lotId, boolean prescription) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Lot lot = unchecked(caller, lotId);
            KeepSharingUseCase.require(supplies.updateLot(lot.check(caller, prescription, keep.today(),
                    keep.now())));
            keep.log(lotId, Kind.MEDICINE_CHECKED, caller);
            return lot;
        });
    }

    /** It must not reach anyone. */
    public void refuse(String subject, UUID lotId, String reason) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Lot lot = unchecked(caller, lotId);
            store.save(lot.count(0, keep.now()), Movement.explained(lotId, Movement.Kind.DISCARDED, -lot.quantity(),
                    reason, caller, keep.now()));
            keep.log(lotId, Kind.MEDICINE_REFUSED, caller);
            return lot;
        });
    }

    private Lot unchecked(UUID caller, UUID id) {
        if (!checkers.mayCheckUntilCommit(caller, keep.today())) {
            throw SharingException.notFound();
        }
        final Lot lot = supplies.findLotForChange(id).filter(each -> each.needsCheck() && each.quantity() > 0)
                .orElseThrow(SharingException::notFound);
        if (supplies.isFrom(id, caller)) {
            throw SharingException.someoneElse();
        }
        return lot;
    }

    public List<Moved> movements(String subject, UUID lotId) {
        final Team team = store.worker(subject);
        unitOfWork.run(() -> store.lock(lotId, team));
        final List<Movement> all = supplies.findMovements(lotId);
        final Map<UUID, String> names = keep.names(all.stream().map(Movement::by).filter(Objects::nonNull).toList());
        return all.stream().map(each -> new Moved(each, each.by() == null ? null : names.get(each.by()))).toList();
    }

    /**
     * What someone counted.
     *
     * @param fit of a medicine: closed, in its box, without special control and out of the fridge
     */
    public record Arrival(Supply supply, int quantity, LocalDate expiresOn, boolean prescription, boolean fit) {
    }

    /** @param mine someone else has to attend it */
    public record Expected(SupplyOffer offer, String giver, boolean mine) {
    }

    /** @param soon it expires in less than a month, or it already did */
    public record Shelved(Lot lot, boolean expired, boolean soon) {
    }

    /** @param who {@code null} when it was the application, or without a name */
    public record Moved(Movement movement, String who) {
    }

    public record Desk(Team team, List<Expected> offers, List<Shelved> lots) {
    }
}
