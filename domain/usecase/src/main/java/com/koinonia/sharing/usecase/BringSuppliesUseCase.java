package com.koinonia.sharing.usecase;

import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import java.util.List;
import java.util.UUID;

/** For who wants to help: what is needed today, and saying what they will bring. */
public class BringSuppliesUseCase {
    static final int MAX_OFFERS = 10;

    private final KeepSharingUseCase keep;
    private final KeepStoreUseCase store;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public BringSuppliesUseCase(KeepSharingUseCase keep, KeepStoreUseCase store, SupplyRepository supplies,
                                UnitOfWork unitOfWork) {
        this.keep = keep;
        this.store = store;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    /** Anyone may read it. It never says how much there is. */
    public List<Wanted> wanted() {
        return supplies.findWanted();
    }

    public List<SupplyOffer> own(String subject) {
        return supplies.findOffersOf(keep.caller(subject));
    }

    /** @param fit of a medicine: closed, in its box, without special control and out of the fridge */
    public void offer(String subject, Supply supply, int quantity, boolean fit) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            if (supplies.findOffersOf(caller).stream().filter(SupplyOffer::isExpected).count() >= MAX_OFFERS) {
                throw SharingException.tooMany(MAX_OFFERS);
            }
            final SupplyOffer offer = SupplyOffer.make(caller, supply, quantity, fit, keep.now());
            supplies.addOffer(offer);
            keep.log(offer.id(), Kind.SUPPLIES_OFFERED, caller);
            store.tellTeam(supply.isMedicine(), caller);
            return offer;
        });
    }

    /** Until it arrives. */
    public void withdraw(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final SupplyOffer offer = supplies.findOfferForChange(id).filter(each -> each.giverId().equals(caller))
                    .orElseThrow(SharingException::notFound);
            KeepSharingUseCase.require(offer.isExpected());
            supplies.deleteOffer(id);
            keep.log(id, Kind.SUPPLIES_WITHDRAWN, caller);
            return id;
        });
    }
}
