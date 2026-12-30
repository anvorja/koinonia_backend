package com.koinonia.groups.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.groups.HomeAreas;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.model.HomeOfferEvent;
import com.koinonia.groups.model.gateways.HomeOfferRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** A pastor approves each home. They read who offers it and the neighborhood, never the address. */
public class ReviewHomesUseCase {
    private final EnterGroupsUseCase enter;
    private final Pastors pastors;
    private final HomeAreas areas;
    private final HomeOfferRepository homes;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewHomesUseCase(EnterGroupsUseCase enter, Pastors pastors, HomeAreas areas, HomeOfferRepository homes,
                              Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.pastors = pastors;
        this.areas = areas;
        this.homes = homes;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Whoever runs the platform reads them too, without deciding. */
    public Board board(String subject) {
        final Pastors.Pastor reader = pastors.pastor(subject);
        final List<HomeOffer> all = homes.findAll().stream().filter(each -> enter.isInCommunity(each.accountId()))
                .toList();
        final List<UUID> hosts = all.stream().map(HomeOffer::accountId).toList();
        final Map<UUID, Identity> names = enter.names(hosts);
        final Map<UUID, String> where = areas.named(hosts);
        return new Board(reader.readsPrivate(), all.stream().map(each -> new Offered(each,
                names.get(each.accountId()), where.get(each.accountId()), each.accountId().equals(reader.id())))
                .toList());
    }

    public void approve(String subject, UUID id, int version) {
        decide(subject, id, HomeOfferEvent.Kind.APPROVED, offer -> {
            if (!enter.isInCommunity(offer.accountId()) || enter.need(offer.accountId()).isPresent()) {
                throw GroupException.offerChanged();
            }
            return offer.approve(version, clock.instant());
        });
    }

    /** @param why the person who offers it reads it */
    public void giveBack(String subject, UUID id, String why, int version) {
        decide(subject, id, HomeOfferEvent.Kind.RETURNED, offer -> offer.giveBack(why, version, clock.instant()));
    }

    private void decide(String subject, UUID id, HomeOfferEvent.Kind kind, UnaryOperator<HomeOffer> change) {
        final Pastors.Pastor pastor = pastors.pastor(subject);
        if (!pastor.readsPrivate()) {
            throw GroupException.onlyPastors();
        }
        unitOfWork.run(() -> {
            final HomeOffer current = homes.findForChange(id).orElseThrow(GroupException::offerNotFound);
            if (current.accountId().equals(pastor.id())) {
                throw GroupException.ownHome();
            }
            if (!homes.update(change.apply(current))) {
                throw GroupException.offerChanged();
            }
            homes.log(new HomeOfferEvent(id, kind, pastor.id(), clock.instant()));
            notices.send(NoticeKind.HOME_OFFER_ANSWERED, List.of(current.accountId()));
            return id;
        });
    }

    /** @param decides the reader is a pastor */
    public record Board(boolean decides, List<Offered> offers) {
    }

    /**
     * @param area {@code null} when it is not known
     * @param own  the reader offers it, so another pastor decides
     */
    public record Offered(HomeOffer offer, Identity host, String area, boolean own) {
    }
}
