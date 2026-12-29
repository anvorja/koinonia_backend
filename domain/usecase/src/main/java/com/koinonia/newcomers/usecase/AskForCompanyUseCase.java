package com.koinonia.newcomers.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Welcomers;
import com.koinonia.newcomers.model.NewcomerException;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.WelcomeEvent;
import com.koinonia.newcomers.model.gateways.WelcomeRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.HomeAddresses;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** For who is new. It needs no verified account, and they leave whenever they want. */
public class AskForCompanyUseCase implements PersonalDataHolder {
    private final People people;
    private final Welcomers welcomers;
    private final Quotas quotas;
    private final Consents consents;
    private final HomeAddresses residents;
    private final Safeguards safeguards;
    private final WelcomeRepository welcomes;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AskForCompanyUseCase(People people, Welcomers welcomers, Quotas quotas, Consents consents,
                                HomeAddresses residents, Safeguards safeguards, WelcomeRepository welcomes,
                                Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.welcomers = welcomers;
        this.quotas = quotas;
        this.consents = consents;
        this.residents = residents;
        this.safeguards = safeguards;
        this.welcomes = welcomes;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Optional<Own> own(String subject) {
        return welcomes.findOf(people.caller(subject).id()).map(welcome -> new Own(welcome, name(welcome)));
    }

    /**
     * Also corrects what the person asked before.
     *
     * @param adult what the person says. A birth date that the church knows weighs more
     */
    public void ask(String subject, Request request, boolean adult) {
        final UUID caller = people.caller(subject).id();
        if (!adult || !residents.find(caller, null).map(HomeAddresses.Resident::adult).orElse(true)) {
            throw NewcomerException.onlyAdults();
        }
        quotas.askForCompany(subject);
        unitOfWork.run(() -> {
            if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
                throw NewcomerException.consentNeeded();
            }
            final Optional<Welcome> before = welcomes.findOf(caller);
            final Welcome welcome = before.map(each -> each.correct(request, clock.instant()))
                    .orElseGet(() -> Welcome.ask(caller, request, clock.instant()));
            if (before.isPresent() ? !welcomes.update(welcome) : !welcomes.add(welcome)) {
                throw NewcomerException.changed();
            }
            log(welcome, before.isPresent() ? WelcomeEvent.Kind.CORRECTED : WelcomeEvent.Kind.ASKED, caller);
            if (before.isEmpty()) {
                notices.send(NoticeKind.WELCOME_WAITING, welcomers.team().stream().map(Identity::id)
                        .filter(each -> !each.equals(caller) && !safeguards.areApart(each, caller)).toList());
            } else if (!welcome.isWaiting()) {
                notices.send(NoticeKind.WELCOME_FOLLOW_UP, List.of(welcome.companionId()));
            }
            return welcome;
        });
    }

    public void withdraw(String subject) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            leave(caller, welcomes.findOf(caller).orElseThrow(NewcomerException::notFound));
            return caller;
        });
    }

    /** Runs in the transaction that withdraws the consent. */
    @Override
    public void erase(UUID accountId) {
        welcomes.findOf(accountId).ifPresent(welcome -> leave(accountId, welcome));
    }

    private void leave(UUID caller, Welcome welcome) {
        if (!welcomes.delete(welcome.id(), welcome.version())) {
            throw NewcomerException.changed();
        }
        log(welcome, WelcomeEvent.Kind.WITHDRAWN, caller);
        if (!welcome.isWaiting()) {
            notices.send(NoticeKind.WELCOME_WITHDRAWN, List.of(welcome.companionId()));
        }
    }

    private void log(Welcome welcome, WelcomeEvent.Kind kind, UUID by) {
        welcomes.log(new WelcomeEvent(welcome.id(), kind, by, welcome.companionId(), clock.instant()));
    }

    private String name(Welcome welcome) {
        return welcome.isWaiting() ? null : people.findAll(List.of(welcome.companionId())).stream()
                .map(Identity::displayName).filter(name -> name != null).findFirst().orElse(null);
    }

    /** @param companion {@code null} until someone accompanies them */
    public record Own(Welcome welcome, String companion) {
    }
}
