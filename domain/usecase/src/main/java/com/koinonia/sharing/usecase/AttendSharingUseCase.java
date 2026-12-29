package com.koinonia.sharing.usecase;

import com.koinonia.access.NeedsOffice;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.model.gateways.GiftRepository;
import com.koinonia.sharing.model.gateways.LoanRepository;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.sharing.usecase.GiveUseCase.Pair;
import com.koinonia.volunteers.MedicineCheckers;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The pastors and the secretary read what is offered before the community, and decide who receives each gift. */
public class AttendSharingUseCase {
    private final KeepSharingUseCase keep;
    private final NeedsOffice office;
    private final MedicineCheckers checkers;
    private final GiveUseCase give;
    private final GiftRepository gifts;
    private final LoanRepository loans;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public AttendSharingUseCase(KeepSharingUseCase keep, NeedsOffice office, MedicineCheckers checkers,
                                GiveUseCase give, GiftRepository gifts, LoanRepository loans,
                                SupplyRepository supplies, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.office = office;
        this.checkers = checkers;
        this.give = give;
        this.gifts = gifts;
        this.loans = loans;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    public Desk desk(String subject) {
        final UUID caller = office.officer(subject).id();
        final List<Gift> given = gifts.findOpen();
        final List<Need> needs = gifts.findOpenNeeds();
        final List<Thing> things = loans.findOpen().stream()
                .filter(each -> each.status() == Thing.Status.WAITING).toList();
        needs.forEach(each -> keep.log(each.id(), Kind.NEEDS_READ, caller));
        final Map<UUID, String> names = keep.names(Stream.of(given.stream().map(Gift::giverId),
                needs.stream().map(Need::accountId), things.stream().map(Thing::ownerId))
                .flatMap(each -> each).toList());
        final Map<UUID, Gift> byId = given.stream().collect(Collectors.toMap(Gift::id, each -> each));
        return new Desk(
                given.stream().map(each -> new Offered(each, names.get(each.giverId()),
                        each.giverId().equals(caller))).toList(),
                needs.stream().map(each -> new Asked(each, names.get(each.accountId()),
                        each.giftId() == null ? null : byId.get(each.giftId()), each.deliveryId() == null ? null
                        : supplies.findDelivery(each.deliveryId()).orElse(null), each.accountId().equals(caller)))
                        .toList(),
                things.stream().map(each -> new Lent(each, names.get(each.ownerId()),
                        each.ownerId().equals(caller))).toList(),
                !checkers.cleared(keep.today()).isEmpty());
    }

    /** How much waits for the caller, without reading what anyone needs. */
    public int waiting(String subject) {
        final UUID caller = office.officer(subject).id();
        return (int) (gifts.findOpen().stream().filter(each -> each.status() == Gift.Status.WAITING
                && !each.giverId().equals(caller)).count()
                + gifts.findOpenNeeds().stream().filter(each -> each.status() == Need.Status.WAITING
                && !each.accountId().equals(caller)).count()
                + loans.findOpen().stream().filter(each -> each.status() == Thing.Status.WAITING
                && !each.ownerId().equals(caller)).count());
    }

    public void publish(String subject, UUID id, int version) {
        change(subject, id, version, Kind.GIFT_PUBLISHED, each -> each.publish(keep.now()));
    }

    public void refuse(String subject, UUID id, String reason, int version) {
        change(subject, id, version, Kind.GIFT_RETURNED, each -> {
            final Gift refused = each.reject(reason, keep.now());
            give.releaseReceiver(each, null);
            return refused;
        });
    }

    /** It is at the church. If it is a medicine, someone of the health field looks at it first. */
    public void arrived(String subject, UUID id, int version) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Gift gift = current(id, version).arrive(keep.now());
            KeepSharingUseCase.require(gifts.update(gift));
            keep.log(id, Kind.GIFT_ARRIVED, caller);
            if (gift.needsCheck()) {
                keep.tell(NoticeKind.MEDICINE_WAITING, checkers.cleared(keep.today()).stream()
                        .filter(each -> !each.equals(gift.giverId())).toList());
            }
            tellIfReady(gift);
            return gift;
        });
    }

    public void assign(String subject, UUID needId, UUID giftId, int version) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Gift gift = gifts.findForChange(giftId).orElseThrow(SharingException::notFound);
            final Need need = gifts.findNeedForChange(needId).orElseThrow(SharingException::notFound);
            requireAnother(caller, need.accountId());
            KeepSharingUseCase.require(need.version() == version);
            final Gift assigned = gift.assign(keep.now());
            KeepSharingUseCase.require(gifts.updateNeed(need.assign(gift, keep.now())) && gifts.update(assigned));
            keep.log(needId, Kind.NEED_ASSIGNED, caller);
            if (gift.atChurch()) {
                tellIfReady(assigned);
            } else {
                keep.tell(NoticeKind.SHARING_CHANGED, List.of(gift.giverId(), need.accountId()));
            }
            return need;
        });
    }

    /** The person still needs it, but will not receive that one. */
    public void release(String subject, UUID needId, int version) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Pair pair = pair(caller, needId, version);
            KeepSharingUseCase.require(gifts.updateNeed(pair.need().release(keep.now())));
            give.putBack(pair.need(), caller);
            if (pair.gift() != null) {
                KeepSharingUseCase.require(gifts.update(pair.gift().release(keep.now())));
            }
            keep.log(needId, Kind.NEED_RELEASED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, pair.need().accountId());
            return pair;
        });
    }

    /** @param prescriptionSeen the person showed a valid one; no copy is kept */
    public void hand(String subject, UUID needId, boolean prescriptionSeen, int version) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Pair pair = pair(caller, needId, version);
            if (pair.gift() == null) {
                throw SharingException.changed();
            }
            final Gift handed = pair.gift().hand(prescriptionSeen, keep.today(), keep.now());
            KeepSharingUseCase.require(gifts.update(handed) && gifts.updateNeed(pair.need().hand(keep.now())));
            if (handed.isMedicine() && handed.medicine().prescription()) {
                keep.log(needId, Kind.PRESCRIPTION_SEEN, caller);
            }
            keep.log(needId, Kind.NEED_HANDED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, List.of(pair.need().accountId(), handed.giverId()));
            return pair;
        });
    }

    public void decline(String subject, UUID needId, String reason, int version) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Pair pair = pair(caller, needId, version);
            KeepSharingUseCase.require(gifts.updateNeed(pair.need().decline(reason, keep.now())));
            keep.log(needId, Kind.NEED_DECLINED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, pair.need().accountId());
            return pair;
        });
    }

    public void publishThing(String subject, UUID id, int version) {
        changeThing(subject, id, version, Kind.THING_PUBLISHED, each -> each.publish(keep.now()));
    }

    public void refuseThing(String subject, UUID id, String reason, int version) {
        changeThing(subject, id, version, Kind.THING_RETURNED, each -> each.reject(reason, keep.now()));
    }

    private void change(String subject, UUID id, int version, Kind kind, UnaryOperator<Gift> change) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Gift before = current(id, version);
            requireAnother(caller, before.giverId());
            KeepSharingUseCase.require(gifts.update(change.apply(before)));
            keep.log(id, kind, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, before.giverId());
            return before;
        });
    }

    private void changeThing(String subject, UUID id, int version, Kind kind, UnaryOperator<Thing> change) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Thing before = loans.findForChange(id).orElseThrow(SharingException::notFound);
            requireAnother(caller, before.ownerId());
            KeepSharingUseCase.require(before.version() == version && loans.update(change.apply(before)));
            keep.log(id, kind, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, before.ownerId());
            return before;
        });
    }

    /** With the gift locked. */
    void tellIfReady(Gift gift) {
        if (gift.isReady()) {
            gifts.findReceiverForChange(gift.id())
                    .ifPresent(each -> keep.tell(NoticeKind.SHARING_CHANGED, each.accountId()));
        }
    }

    private Gift current(UUID id, int version) {
        final Gift gift = gifts.findForChange(id).orElseThrow(SharingException::notFound);
        KeepSharingUseCase.require(gift.version() == version);
        return gift;
    }

    private Pair pair(UUID caller, UUID needId, int version) {
        final Pair pair = give.lock(needId).orElseThrow(SharingException::notFound);
        requireAnother(caller, pair.need().accountId());
        KeepSharingUseCase.require(pair.need().version() == version);
        return pair;
    }

    private static void requireAnother(UUID caller, UUID person) {
        if (caller.equals(person)) {
            throw SharingException.someoneElse();
        }
    }

    /** @param mine someone else has to attend it */
    public record Offered(Gift gift, String giver, boolean mine) {
    }

    /**
     * @param gift     what the person chose or receives; {@code null} without one
     * @param delivery what waits for them from the inventory; {@code null} without it
     */
    public record Asked(Need need, String person, Gift gift, Delivery delivery, boolean mine) {
    }

    public record Lent(Thing thing, String owner, boolean mine) {
    }

    /** @param medicinesChecked a pastor cleared someone of the health field to check medicines */
    public record Desk(List<Offered> gifts, List<Asked> needs, List<Lent> things, boolean medicinesChecked) {
    }
}
