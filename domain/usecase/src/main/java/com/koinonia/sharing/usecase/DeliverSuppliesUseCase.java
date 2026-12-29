package com.koinonia.sharing.usecase;

import com.koinonia.access.NeedsOffice;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.GiftRepository;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.sharing.usecase.KeepStoreUseCase.Team;
import com.koinonia.sharing.usecase.KeepStoreUseCase.Wish;
import com.koinonia.volunteers.MedicineCheckers;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What leaves the inventory: for a public institution, for many of the church or for one person who asked for help. */
public class DeliverSuppliesUseCase {
    static final int SHOWN = 200;

    private final KeepSharingUseCase keep;
    private final KeepStoreUseCase store;
    private final ManageStoreUseCase manage;
    private final NeedsOffice office;
    private final MedicineCheckers checkers;
    private final GiftRepository gifts;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public DeliverSuppliesUseCase(KeepSharingUseCase keep, KeepStoreUseCase store, ManageStoreUseCase manage,
                                  NeedsOffice office, MedicineCheckers checkers, GiftRepository gifts,
                                  SupplyRepository supplies, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.store = store;
        this.manage = manage;
        this.office = office;
        this.checkers = checkers;
        this.gifts = gifts;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    /** @return what is printed and signed */
    public UUID toInstitution(String subject, String institution, String recipient, String role, List<Wish> wishes) {
        final Team team = store.worker(subject);
        return unitOfWork.run(() -> save(Delivery.toInstitution(institution, recipient, role,
                store.take(wishes, team), team.id(), keep.now()), team.id()));
    }

    /** A medicine that needs a prescription is never for many. */
    public UUID within(String subject, String purpose, List<Wish> wishes) {
        final Team team = store.worker(subject);
        return unitOfWork.run(() -> {
            final Delivery delivery = Delivery.within(purpose, store.take(wishes, team), team.id(), keep.now());
            delivery.requireGood(false, keep.today());
            requireHealth(delivery, team.id());
            return save(delivery, team.id());
        });
    }

    /** It is set apart for someone who asked for help. Only the office decides who. */
    public void prepare(String subject, UUID needId, List<Wish> wishes, int version) {
        final UUID caller = office.officer(subject).id();
        final Team team = store.worker(subject);
        unitOfWork.run(() -> {
            final Need need = gifts.findNeedForChange(needId).orElseThrow(SharingException::notFound);
            requireAnother(caller, need);
            KeepSharingUseCase.require(need.version() == version);
            final Delivery delivery = Delivery.toPerson(store.take(wishes, team), caller, keep.now());
            final Need prepared = need.prepare(delivery, keep.now());
            supplies.addDelivery(delivery);
            KeepSharingUseCase.require(gifts.updateNeed(prepared));
            keep.log(needId, Kind.NEED_ASSIGNED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, need.accountId());
            store.tellTeam(isMedicine(need, delivery), caller);
            return need;
        });
    }

    /** Who comes for what. Who hands it over never reads what the person wrote. */
    public List<Handover> handovers(String subject) {
        final Team team = store.worker(subject);
        final List<Prepared> all = prepared(team);
        all.forEach(each -> keep.log(each.need().id(), Kind.NEEDS_READ, team.id()));
        final Map<UUID, String> names = keep.names(all.stream().map(each -> each.need().accountId()).toList());
        return all.stream().map(each -> new Handover(each.need().id(), names.get(each.need().accountId()),
                each.delivery(), each.need().accountId().equals(team.id()),
                !each.delivery().hasMedicines() || team.health(), each.need().version())).toList();
    }

    /** How much waits for the caller, without reading the name of anyone. */
    public int waiting(String subject) {
        final Team team = store.team(subject);
        return team.works() ? manage.waiting(team) + (int) prepared(team).stream()
                .filter(each -> !each.need().accountId().equals(team.id())).count() : 0;
    }

    private List<Prepared> prepared(Team team) {
        return gifts.findOpenNeeds().stream()
                .filter(each -> each.status() == Need.Status.ASSIGNED && each.deliveryId() != null)
                .flatMap(each -> supplies.findDelivery(each.deliveryId()).map(found -> new Prepared(each, found))
                        .stream())
                .filter(each -> team.sees(isMedicine(each.need(), each.delivery()))).toList();
    }

    /** @param prescriptionSeen the person showed a valid one; no copy is kept */
    public void hand(String subject, UUID needId, boolean prescriptionSeen, int version) {
        final Team team = store.worker(subject);
        unitOfWork.run(() -> {
            final Need need = gifts.findNeedForChange(needId).filter(each -> each.deliveryId() != null)
                    .orElseThrow(SharingException::notFound);
            final Delivery delivery = supplies.findDelivery(need.deliveryId())
                    .filter(each -> team.sees(isMedicine(need, each))).orElseThrow(SharingException::notFound);
            requireAnother(team.id(), need);
            KeepSharingUseCase.require(need.version() == version);
            requireHealth(delivery, team.id());
            delivery.requireGood(prescriptionSeen, keep.today());
            KeepSharingUseCase.require(gifts.updateNeed(need.hand(keep.now())));
            supplies.finishDelivery(delivery.id());
            if (delivery.needsPrescription()) {
                keep.log(needId, Kind.PRESCRIPTION_SEEN, team.id());
            }
            keep.log(needId, Kind.NEED_HANDED, team.id());
            keep.tell(NoticeKind.SHARING_CHANGED, need.accountId());
            return need;
        });
    }

    /** What went to institutions and to many. What went to one person is never here. */
    public List<Signed> deliveries(String subject) {
        final Team team = store.worker(subject);
        return named(supplies.findDeliveries(SHOWN).stream().filter(each -> isSeen(each, team)).toList());
    }

    public Signed delivery(String subject, UUID id) {
        final Team team = store.worker(subject);
        return named(supplies.findDelivery(id)
                .filter(each -> each.kind() != Delivery.Kind.PERSON && isSeen(each, team)).stream().toList())
                .stream().findFirst().orElseThrow(SharingException::notFound);
    }

    private static boolean isSeen(Delivery delivery, Team team) {
        return delivery.lines().stream().allMatch(each -> team.sees(each.supply().isMedicine()));
    }

    private List<Signed> named(List<Delivery> all) {
        final Map<UUID, String> names = keep.names(all.stream().map(Delivery::by).toList());
        return all.stream().map(each -> new Signed(each, names.get(each.by()))).toList();
    }

    private UUID save(Delivery delivery, UUID by) {
        supplies.addDelivery(delivery);
        keep.log(delivery.id(), Kind.SUPPLIES_DELIVERED, by);
        return delivery.id();
    }

    private void requireHealth(Delivery delivery, UUID caller) {
        if (delivery.hasMedicines() && !checkers.mayCheckUntilCommit(caller, keep.today())) {
            throw SharingException.onlyHealth();
        }
    }

    /** Asking for a medicine is private even if what is given is something else. */
    private static boolean isMedicine(Need need, Delivery delivery) {
        return need.medicine() || delivery.hasMedicines();
    }

    private static void requireAnother(UUID caller, Need need) {
        if (caller.equals(need.accountId())) {
            throw SharingException.someoneElse();
        }
    }

    private record Prepared(Need need, Delivery delivery) {
    }

    /**
     * @param person {@code null} without a name
     * @param mine   someone else has to attend it
     * @param able   the reader may hand it over
     */
    public record Handover(UUID needId, String person, Delivery delivery, boolean mine, boolean able, int version) {
        @Override
        public String toString() {
            return "Handover[hidden]";
        }
    }

    /** @param who gave it in the name of the church */
    public record Signed(Delivery delivery, String who) {
    }
}
