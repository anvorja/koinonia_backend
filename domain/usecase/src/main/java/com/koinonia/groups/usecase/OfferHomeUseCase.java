package com.koinonia.groups.usecase;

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
import java.util.UUID;

/** Someone offers their home for meetings. Whoever does not is never asked again nor suggested to anybody. */
public class OfferHomeUseCase {
    private final EnterGroupsUseCase enter;
    private final Pastors pastors;
    private final HomeAreas areas;
    private final HomeOfferRepository homes;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public OfferHomeUseCase(EnterGroupsUseCase enter, Pastors pastors, HomeAreas areas, HomeOfferRepository homes,
                            Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.pastors = pastors;
        this.areas = areas;
        this.homes = homes;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Own own(String subject) {
        final UUID caller = enter.requireCommunity(subject);
        return new Own(enter.need(caller).orElse(null), areas.named(List.of(caller)).get(caller),
                homes.findByAccount(caller).orElse(null));
    }

    /** @param version of the one they saw; {@code null} when they had none */
    public void offer(String subject, HomeOffer.Terms terms, boolean othersAgree, Integer version) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        unitOfWork.run(() -> {
            // It also makes two requests of the same person wait for each other.
            enter.holdConsents(caller);
            final HomeOffer current = homes.findByAccount(caller).orElse(null);
            if (current == null != (version == null)) {
                throw GroupException.offerChanged();
            }
            final HomeOffer next;
            if (current == null) {
                next = HomeOffer.of(caller, terms, othersAgree, OrganizeMeetingsUseCase.today(clock),
                        clock.instant());
                homes.add(next);
                log(next, HomeOfferEvent.Kind.OFFERED);
            } else {
                next = current.change(terms, othersAgree, version, OrganizeMeetingsUseCase.today(clock),
                        clock.instant());
                save(next, HomeOfferEvent.Kind.CHANGED);
            }
            final boolean read = current != null && current.status() == HomeOffer.Status.WAITING;
            if (next.status() == HomeOffer.Status.WAITING && !read) {
                notices.send(NoticeKind.HOME_OFFER_WAITING, pastors.all().stream().filter(Pastors.Pastor::readsPrivate)
                        .map(Pastors.Pastor::id).filter(each -> !each.equals(caller)).toList());
            }
            return next;
        });
    }

    /** Nobody has to say why. */
    public void pause(String subject, boolean stop, int version) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            final HomeOffer next = homes.findByAccount(caller).orElseThrow(GroupException::offerNotFound)
                    .pause(stop, version, clock.instant());
            save(next, stop ? HomeOfferEvent.Kind.PAUSED : HomeOfferEvent.Kind.RESUMED);
            return next;
        });
    }

    /** It is erased at once. */
    public void withdraw(String subject) {
        homes.deleteByAccount(enter.caller(subject));
    }

    private void save(HomeOffer next, HomeOfferEvent.Kind kind) {
        if (!homes.update(next)) {
            throw GroupException.offerChanged();
        }
        log(next, kind);
    }

    private void log(HomeOffer offer, HomeOfferEvent.Kind kind) {
        homes.log(new HomeOfferEvent(offer.id(), kind, offer.accountId(), clock.instant()));
    }

    /**
     * @param need  what to do before offering it; {@code null} when nothing
     * @param area  their neighborhood; {@code null} when it is not known
     * @param offer {@code null} when they offer nothing
     */
    public record Own(EnterGroupsUseCase.Need need, String area, HomeOffer offer) {
    }
}
