package com.koinonia.market.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Quotas;
import com.koinonia.market.model.Ad;
import com.koinonia.market.model.Application;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.MarketException;
import com.koinonia.market.model.gateways.AdRepository;
import com.koinonia.market.model.gateways.ApplicationRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Who wants a job decides what to share, and only who published it reads it. */
public class ApplyUseCase {
    private final KeepMarketUseCase keep;
    private final Quotas quotas;
    private final CommunityProfiles profiles;
    private final AdRepository ads;
    private final ApplicationRepository applications;
    private final UnitOfWork unitOfWork;

    public ApplyUseCase(KeepMarketUseCase keep, Quotas quotas, CommunityProfiles profiles, AdRepository ads,
                        ApplicationRepository applications, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.quotas = quotas;
        this.profiles = profiles;
        this.ads = ads;
        this.applications = applications;
        this.unitOfWork = unitOfWork;
    }

    public void apply(String subject, UUID adId, String message, boolean phone) {
        final UUID caller = keep.ready(subject);
        if (phone && profiles.phone(caller).isEmpty()) {
            throw MarketException.notReady("Primero escribe tu teléfono en «Tus datos».");
        }
        final Application sent = Application.send(adId, caller, message, phone, keep.now());
        quotas.askForContact(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Ad job = ads.findForChange(adId).filter(each -> each.isJob() && each.isShown(keep.today())
                    && keep.mayMeet(caller, each.ownerId())).orElseThrow(MarketException::notFound);
            if (job.ownerId().equals(caller)) {
                throw MarketException.invalid("Este empleo lo publicaste tú.");
            }
            if (applications.findByAccount(caller).stream()
                    .filter(each -> each.status() == Application.Status.SENT).count() >= Application.MAX_OPEN) {
                throw MarketException.full("Ya tienes " + Application.MAX_OPEN + " postulaciones sin respuesta.");
            }
            if (!applications.add(sent)) {
                throw MarketException.already("Ya te postulaste a este empleo. Mira «Mis postulaciones».");
            }
            keep.tell(NoticeKind.JOB_APPLIED, List.of(job.ownerId()), caller);
            return sent;
        });
    }

    public List<Sent> mine(String subject) {
        final UUID caller = keep.community(subject);
        return applications.findByAccount(caller).stream().flatMap(each -> ads.find(each.adId()).stream()
                .map(ad -> new Sent(each, ad))).toList();
    }

    /** It is theirs, so it disappears at once. */
    public void withdraw(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            applications.find(id).filter(each -> each.accountId().equals(caller))
                    .orElseThrow(MarketException::notFound);
            applications.delete(id);
            return id;
        });
    }

    /** Only for who published the job, not even for the office. */
    public List<Received> received(String subject, UUID adId) {
        final UUID caller = keep.ready(subject);
        requireOwn(caller, ads.find(adId));
        final List<Application> all = applications.findByAd(adId).stream()
                .filter(each -> keep.mayMeet(caller, each.accountId())).toList();
        final Map<UUID, Identity> names = keep.names(all.stream().map(Application::accountId).toList());
        return all.stream().map(each -> new Received(each, names.get(each.accountId()),
                each.phone() ? profiles.phone(each.accountId()) : Optional.empty())).toList();
    }

    public void answer(String subject, UUID id, boolean chosen, String reply) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            final UUID adId = applications.find(id).orElseThrow(MarketException::notFound).adId();
            requireOwn(caller, ads.findForChange(adId));
            // Read again: the job is held now, so two answers at once come one after the other.
            final Application next = applications.find(id).filter(each -> keep.mayMeet(caller, each.accountId()))
                    .orElseThrow(MarketException::notFound).answer(chosen, reply);
            applications.update(next);
            keep.log(adId, MarketEvent.Kind.ANSWERED, caller);
            keep.tell(NoticeKind.JOB_CHANGED, List.of(next.accountId()), caller);
            return next;
        });
    }

    private static void requireOwn(UUID caller, Optional<Ad> job) {
        job.filter(each -> each.isJob() && each.ownerId().equals(caller)).orElseThrow(MarketException::notFound);
    }

    public record Sent(Application application, Ad job) {
    }

    /** @param phone only when they share it */
    public record Received(Application application, Identity person, Optional<String> phone) {
        @Override
        public String toString() {
            return "Received[hidden]";
        }
    }
}
