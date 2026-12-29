package com.koinonia.market.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Quotas;
import com.koinonia.market.model.Ad;
import com.koinonia.market.model.AdDetails;
import com.koinonia.market.model.Application;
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

/** Businesses and jobs. The church does not charge, nor takes part in what people agree. */
public class AdsUseCase {
    private final KeepMarketUseCase keep;
    private final Quotas quotas;
    private final AdRepository ads;
    private final ApplicationRepository applications;
    private final UnitOfWork unitOfWork;

    public AdsUseCase(KeepMarketUseCase keep, Quotas quotas, AdRepository ads, ApplicationRepository applications,
                      UnitOfWork unitOfWork) {
        this.keep = keep;
        this.quotas = quotas;
        this.ads = ads;
        this.applications = applications;
        this.unitOfWork = unitOfWork;
    }

    public Market list(String subject) {
        final UUID caller = keep.community(subject);
        final List<Ad> own = ads.findByOwner(caller);
        final List<Ad> others = ads.findShown(keep.today()).stream()
                .filter(each -> !each.ownerId().equals(caller) && keep.mayMeet(caller, each.ownerId())).toList();
        final Map<UUID, Identity> names = keep.names(Stream.concat(Stream.of(caller),
                others.stream().map(Ad::ownerId)).toList());
        final Map<UUID, Integer> received = applications.count(own.stream().map(Ad::id).toList());
        return new Market(keep.need(caller).orElse(null), keep.isOfficer(subject),
                others.stream().map(each -> new Shown(each, names.get(each.ownerId()))).toList(),
                own.stream().map(each -> new Own(each, received.getOrDefault(each.id(), 0),
                        each.status() == Ad.Status.PUBLISHED && !each.isShown(keep.today()),
                        each.mayConfirm(keep.today()))).toList());
    }

    public void propose(String subject, AdDetails details) {
        final UUID caller = keep.ready(subject);
        final Ad ad = Ad.propose(caller, details, keep.now());
        quotas.offerService(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            if (ads.findByOwner(caller).stream().filter(each -> each.status() != Ad.Status.CLOSED).count()
                    >= Ad.MAX_PER_PERSON) {
                throw MarketException.full("Ya tienes " + Ad.MAX_PER_PERSON + " anuncios. Cierra uno primero.");
            }
            ads.add(ad);
            keep.log(ad.id(), MarketEvent.Kind.PROPOSED, caller);
            keep.tellOffice(caller);
            return ad;
        });
    }

    /** The office reads it again after each change. */
    public void edit(String subject, UUID id, AdDetails details, int version) {
        final UUID caller = keep.ready(subject);
        quotas.offerService(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Ad next = own(caller, id).edit(details, version);
            KeepMarketUseCase.require(ads.update(next));
            keep.log(id, MarketEvent.Kind.PROPOSED, caller);
            keep.tellOffice(caller);
            return next;
        });
    }

    public void confirm(String subject, UUID id, int version) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            final Ad next = own(caller, id).confirm(version, keep.today());
            KeepMarketUseCase.require(ads.update(next));
            keep.log(id, MarketEvent.Kind.CONFIRMED, caller);
            return next;
        });
    }

    /** Nobody needs permission to stop. */
    public void close(String subject, UUID id, int version) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Ad next = own(caller, id).close(version, keep.now());
            closed(next, MarketEvent.Kind.CLOSED, caller);
            return next;
        });
    }

    /** Whoever applied learns that it is over. */
    void closed(Ad ad, MarketEvent.Kind kind, UUID by) {
        KeepMarketUseCase.require(ads.update(ad));
        keep.log(ad.id(), kind, by);
        keep.tell(NoticeKind.JOB_CHANGED, applications.findByAd(ad.id()).stream()
                .filter(each -> each.status() != Application.Status.DECLINED).map(Application::accountId).toList(), by);
    }

    private Ad own(UUID caller, UUID id) {
        return ads.findForChange(id).filter(each -> each.ownerId().equals(caller))
                .orElseThrow(MarketException::notFound);
    }

    /** @param need what to do before publishing or applying; {@code null} when nothing */
    public record Market(KeepMarketUseCase.Need need, boolean office, List<Shown> ads, List<Own> own) {
    }

    public record Shown(Ad ad, Identity owner) {
    }

    /**
     * @param lapsed     nobody sees it because its time passed
     * @param mayConfirm it is time to say that it is still true
     */
    public record Own(Ad ad, int applications, boolean lapsed, boolean mayConfirm) {
    }
}
