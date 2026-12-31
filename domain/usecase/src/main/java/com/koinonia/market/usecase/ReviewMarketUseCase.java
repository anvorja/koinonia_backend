package com.koinonia.market.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Supervision;
import com.koinonia.market.model.Ad;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.MarketException;
import com.koinonia.market.model.gateways.AdRepository;
import com.koinonia.market.model.gateways.ApplicationRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** The office reads each ad before the community does, and may take it back. It never reads the applications. */
public class ReviewMarketUseCase {
    private final KeepMarketUseCase keep;
    private final Supervision supervision;
    private final AdsUseCase publishing;
    private final AdRepository ads;
    private final ApplicationRepository applications;
    private final UnitOfWork unitOfWork;

    public ReviewMarketUseCase(KeepMarketUseCase keep, Supervision supervision, AdsUseCase publishing,
                               AdRepository ads, ApplicationRepository applications, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.supervision = supervision;
        this.publishing = publishing;
        this.ads = ads;
        this.applications = applications;
        this.unitOfWork = unitOfWork;
    }

    public Board board(String subject) {
        final UUID officer = keep.officer(subject);
        final List<Ad> all = Stream.concat(ads.findWaiting().stream(), ads.findShown(keep.today()).stream()).toList();
        return new Board(officer, all, applications.count(all.stream().map(Ad::id).toList()),
                keep.names(all.stream().map(Ad::ownerId).toList()));
    }

    /** @param reason why not; taking back what was published also needs one */
    public void decide(String subject, UUID id, boolean publish, String reason, int version) {
        final UUID officer = keep.officer(subject);
        unitOfWork.run(() -> {
            final Ad current = ads.findForChange(id).orElseThrow(MarketException::notFound);
            // Nobody decides about what is theirs.
            if (current.ownerId().equals(officer)) {
                throw MarketException.ownAd();
            }
            if (publish) {
                decided(current.publish(version, keep.today()), MarketEvent.Kind.PUBLISHED, officer);
            } else if (current.status() == Ad.Status.PUBLISHED) {
                publishing.closed(current.withdraw(reason, version, keep.now()), MarketEvent.Kind.WITHDRAWN, officer);
            } else {
                decided(current.reject(reason, version), MarketEvent.Kind.REJECTED, officer);
            }
            keep.tell(NoticeKind.MARKET_ANSWERED, List.of(current.ownerId()), officer);
            return current;
        });
    }

    /** Who runs the platform takes back what the community already sees. They neither publish nor see who applied. */
    public void remove(String subject, UUID id, String reason) {
        supervision.check(subject);
        final UUID by = keep.caller(subject);
        unitOfWork.run(() -> {
            final Ad current = ads.findForChange(id).orElseThrow(MarketException::notFound);
            publishing.closed(current.withdraw(reason, current.version(), keep.now()), MarketEvent.Kind.WITHDRAWN, by);
            keep.tell(NoticeKind.MARKET_ANSWERED, List.of(current.ownerId()), by);
            return current;
        });
    }

    private void decided(Ad next, MarketEvent.Kind kind, UUID officer) {
        KeepMarketUseCase.require(ads.update(next));
        keep.log(next.id(), kind, officer);
    }

    /**
     * @param officer      who reads it: they do not decide about what is theirs
     * @param applications how many people applied to each job
     */
    public record Board(UUID officer, List<Ad> ads, Map<UUID, Integer> applications, Map<UUID, Identity> names) {
    }
}
