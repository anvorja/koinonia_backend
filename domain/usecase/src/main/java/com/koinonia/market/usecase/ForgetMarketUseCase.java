package com.koinonia.market.usecase;

import com.koinonia.market.model.Ad;
import com.koinonia.market.model.Application;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.gateways.AdRepository;
import com.koinonia.market.model.gateways.ApplicationRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.shared.UnitOfWork;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Nothing about people stays longer than what they accepted. */
public class ForgetMarketUseCase implements PersonalDataHolder {
    private static final Duration AFTER_CLOSED = Duration.ofDays(30);
    private static final int IDLE_MONTHS = 6;

    private final KeepMarketUseCase keep;
    private final AdsUseCase publishing;
    private final AdRepository ads;
    private final ApplicationRepository applications;
    private final UnitOfWork unitOfWork;

    public ForgetMarketUseCase(KeepMarketUseCase keep, AdsUseCase publishing, AdRepository ads,
                               ApplicationRepository applications, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.publishing = publishing;
        this.ads = ads;
        this.applications = applications;
        this.unitOfWork = unitOfWork;
    }

    @Override
    public void erase(UUID accountId) {
        applications.deleteByAccount(accountId);
        ads.findByOwner(accountId).stream().map(Ad::id).sorted().forEach(id -> ads.findForChange(id)
                .ifPresent(ad -> {
                    if (ad.status() != Ad.Status.CLOSED) {
                        keep.tell(NoticeKind.JOB_CHANGED, applications.findByAd(id).stream()
                                .map(Application::accountId).toList(), accountId);
                    }
                    ads.delete(id);
                }));
    }

    /** A job lasts 30 days. */
    public int closeOld() {
        final List<Ad> over = ads.findOverJobs(keep.today());
        over.forEach(each -> unitOfWork.run(() -> {
            // Read again: its owner may have closed it meanwhile.
            ads.findForChange(each.id()).filter(ad -> ad.status() == Ad.Status.PUBLISHED)
                    .ifPresent(ad -> publishing.closed(ad.expire(keep.now()), MarketEvent.Kind.CLOSED, null));
            return each;
        }));
        return over.size();
    }

    /** Whoever does not confirm a business stops showing it. */
    public int remind() {
        return unitOfWork.run(() -> {
            final List<Ad> ending = ads.takeEnding(keep.today().plusDays(Ad.NOTICE_DAYS));
            keep.tell(NoticeKind.BUSINESS_ENDING, ending.stream().map(Ad::ownerId).toList(), null);
            return ending.size();
        });
    }

    public int forgetOld() {
        return unitOfWork.run(() -> ads.forget(keep.now().minus(AFTER_CLOSED),
                keep.today().minusMonths(IDLE_MONTHS)));
    }
}
