package com.koinonia.sharing.usecase;

import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.GiftRepository;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.sharing.usecase.KeepSharingUseCase.Requirement;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** For who gives and for who needs. Neither learns who the other is: the church is in between. */
public class GiveUseCase {
    static final int MAX_GIFTS = 10;
    static final int MAX_NEEDS = 5;

    private final KeepSharingUseCase keep;
    private final KeepStoreUseCase store;
    private final GiftRepository gifts;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public GiveUseCase(KeepSharingUseCase keep, KeepStoreUseCase store, GiftRepository gifts,
                       SupplyRepository supplies, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.store = store;
        this.gifts = gifts;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    /** What anyone of the community may ask for. Medicines are never here. */
    public List<Gift> available(String subject) {
        keep.community(subject);
        return gifts.findOpen().stream()
                .filter(each -> each.status() == Gift.Status.AVAILABLE && !each.isMedicine()).toList();
    }

    public Own own(String subject) {
        final UUID caller = keep.caller(subject);
        return new Own(gifts.findByGiver(caller), gifts.findNeedsOf(caller).stream().map(each -> new Asked(each,
                each.giftId() == null ? null : gifts.find(each.giftId()).orElse(null),
                each.deliveryId() == null ? null : supplies.findDelivery(each.deliveryId()).orElse(null))).toList(),
                keep.requirement(caller).orElse(null));
    }

    public void offer(String subject, String title, String details, Gift.Medicine medicine) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            if (gifts.findByGiver(caller).stream().filter(GiveUseCase::isOpen).count() >= MAX_GIFTS) {
                throw SharingException.tooMany(MAX_GIFTS);
            }
            final Gift gift = Gift.offer(caller, title, details, medicine, keep.today(), keep.now());
            gifts.add(gift);
            keep.log(gift.id(), Kind.GIFT_OFFERED, caller);
            keep.tellOffice(caller);
            return gift;
        });
    }

    private static boolean isOpen(Gift gift) {
        return gift.status() != Gift.Status.RETURNED && gift.status() != Gift.Status.HANDED;
    }

    /** Until it is handed over. Whoever was going to receive it waits for something else. */
    public void withdraw(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Gift gift = gifts.findForChange(id).filter(each -> each.giverId().equals(caller))
                    .orElseThrow(SharingException::notFound);
            if (gift.status() == Gift.Status.HANDED) {
                throw SharingException.changed();
            }
            forget(gift, caller);
            return id;
        });
    }

    /** With the gift locked. */
    void forget(Gift gift, UUID by) {
        releaseReceiver(gift, by);
        gifts.delete(gift.id());
        keep.log(gift.id(), Kind.GIFT_WITHDRAWN, by);
    }

    /** With the gift locked. The office looks for something else for that person. */
    void releaseReceiver(Gift gift, UUID by) {
        gifts.findReceiverForChange(gift.id()).filter(each -> each.status() == Need.Status.ASSIGNED)
                .ifPresent(need -> {
                    KeepSharingUseCase.require(gifts.updateNeed(need.release(keep.now())));
                    keep.log(need.id(), Kind.NEED_RELEASED, by);
                    keep.tell(NoticeKind.SHARING_CHANGED, need.accountId());
                    keep.tellOffice(by);
                });
    }

    /** @param giftId what the person saw; {@code null} when they ask for something else */
    public void ask(String subject, UUID giftId, String what, boolean medicine) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            if (gifts.findNeedsOf(caller).stream().filter(Need::isOpen).count() >= MAX_NEEDS) {
                throw SharingException.tooMany(MAX_NEEDS);
            }
            final Optional<Gift> wanted = giftId == null ? Optional.empty() : Optional.of(gifts.find(giftId)
                    .filter(each -> each.status() == Gift.Status.AVAILABLE && !each.isMedicine()
                            && !each.giverId().equals(caller))
                    .orElseThrow(SharingException::notFound));
            final Need need = Need.ask(caller, giftId, wanted.map(Gift::title).orElse(what),
                    medicine && wanted.isEmpty(), keep.now());
            gifts.addNeed(need);
            keep.log(need.id(), Kind.NEED_ASKED, caller);
            keep.tellOffice(caller);
            return need;
        });
    }

    /** Until they receive it. */
    public void stopAsking(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Pair pair = lock(id).filter(each -> each.need().accountId().equals(caller))
                    .orElseThrow(SharingException::notFound);
            if (pair.need().status() == Need.Status.HANDED) {
                throw SharingException.changed();
            }
            forget(pair, caller);
            return id;
        });
    }

    void forget(Pair pair, UUID by) {
        if (pair.need().status() == Need.Status.ASSIGNED && pair.gift() != null) {
            KeepSharingUseCase.require(gifts.update(pair.gift().release(keep.now())));
            keep.tellOffice(by);
        }
        putBack(pair.need(), by);
        gifts.deleteNeed(pair.need().id());
        keep.log(pair.need().id(), Kind.NEED_WITHDRAWN, by);
    }

    /** With the need locked. What was set apart goes back to the inventory. */
    void putBack(Need need, UUID by) {
        if (need.status() == Need.Status.ASSIGNED && need.deliveryId() != null) {
            store.putBack(need.deliveryId(), by);
        }
    }

    public void confirm(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Need need = gifts.findNeedForChange(id).filter(each -> each.accountId().equals(caller))
                    .orElseThrow(SharingException::notFound);
            KeepSharingUseCase.require(gifts.updateNeed(need.confirm(keep.now())));
            keep.log(id, Kind.NEED_CONFIRMED, caller);
            return need;
        });
    }

    /** The gift first and then who receives it, as everyone does, so nobody waits for ever. */
    Optional<Pair> lock(UUID needId) {
        return gifts.findNeed(needId).map(seen -> {
            final Gift gift = seen.status() == Need.Status.ASSIGNED && seen.giftId() != null
                    ? gifts.findForChange(seen.giftId()).orElse(null) : null;
            final Need need = gifts.findNeedForChange(needId).orElseThrow(SharingException::notFound);
            KeepSharingUseCase.require(need.version() == seen.version());
            return new Pair(need, gift);
        });
    }

    /** @param gift {@code null} until the church chooses one */
    record Pair(Need need, Gift gift) {
    }

    /**
     * @param gift     what the person chose or receives; {@code null} without one
     * @param delivery what waits for them from the inventory; {@code null} without it
     */
    public record Asked(Need need, Gift gift, Delivery delivery) {
    }

    /** @param requirement what the person has to do before taking part; {@code null} when nothing */
    public record Own(List<Gift> gifts, List<Asked> needs, Requirement requirement) {
    }

    /** For a medicine; every other gift passes {@code null}. */
    public static Gift.Medicine medicine(LocalDate expiresOn, boolean prescription, boolean fit) {
        return Gift.Medicine.offered(expiresOn, prescription, fit);
    }
}
