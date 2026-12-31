package com.koinonia.sharing.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.SharingEvent;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.SharingLog;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** What the others of this module have in common: who may take part, the trace of each step and who is told. */
public class KeepSharingUseCase {
    private final People people;
    private final Quotas quotas;
    private final NeedsOffice office;
    private final Consents consents;
    private final Safeguards safeguards;
    private final MinorRecords records;
    private final SharingLog events;
    private final Notices notices;
    private final Clock clock;

    public KeepSharingUseCase(People people, Quotas quotas, NeedsOffice office, Consents consents,
                              Safeguards safeguards, MinorRecords records, SharingLog events, Notices notices,
                              Clock clock) {
        this.people = people;
        this.quotas = quotas;
        this.office = office;
        this.consents = consents;
        this.safeguards = safeguards;
        this.records = records;
        this.events = events;
        this.notices = notices;
        this.clock = clock;
    }

    Instant now() {
        return clock.instant();
    }

    LocalDate today() {
        return LocalDate.ofInstant(now(), Loan.CHURCH);
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw SharingException.onlyCommunity();
        }
        return caller;
    }

    UUID community(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw SharingException.onlyCommunity();
        }
        return caller;
    }

    /** Verified, adult and with consent. It counts as one use, so call it outside a transaction. */
    UUID ready(String subject) {
        final UUID caller = community(subject);
        requirement(caller).ifPresent(each -> {
            throw SharingException.notReady(each.message);
        });
        quotas.share(subject);
        return caller;
    }

    Optional<Requirement> requirement(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Requirement.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Requirement.ADULT);
    }

    /** First in the transaction: withdrawing the consent locks in that order too. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw SharingException.notReady(Requirement.CONSENT.message);
        }
    }

    /** Someone else may see that this person lends something, and ask for it. */
    boolean mayMeet(UUID reader, UUID owner) {
        return reader.equals(owner) || people.isInCommunity(owner) && requirement(owner).isEmpty()
                && !safeguards.isProfileHidden(owner) && !safeguards.areApart(reader, owner);
    }

    void log(UUID subject, SharingEvent.Kind kind, UUID by) {
        events.add(new SharingEvent(subject, kind, by, now()));
    }

    void tell(NoticeKind kind, UUID who) {
        notices.send(kind, List.of(who));
    }

    void tell(NoticeKind kind, Collection<UUID> whom) {
        if (!whom.isEmpty()) {
            notices.send(kind, whom);
        }
    }

    void tellOffice(UUID except) {
        tell(NoticeKind.SHARING_WAITING, others(office.officers(), except, except));
    }

    /** Neither of the two people of a loan mediates in it. */
    void tellPastors(UUID one, UUID other) {
        tell(NoticeKind.SHARING_WAITING, others(office.pastors(), one, other));
    }

    /** Those who have not written it are not there. */
    Map<UUID, String> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .filter(each -> each.displayName() != null)
                .collect(Collectors.toMap(Identity::id, Identity::displayName));
    }

    static void require(boolean saved) {
        if (!saved) {
            throw SharingException.changed();
        }
    }

    private static List<UUID> others(List<Identity> all, UUID one, UUID other) {
        return all.stream().map(Identity::id).filter(each -> !each.equals(one) && !each.equals(other)).toList();
    }

    /** What the person has to do before taking part. */
    public enum Requirement {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Las donaciones y los préstamos son para mayores de edad. Escribe tu fecha de nacimiento en "
                + "«Tus datos».");

        private final String message;

        Requirement(String message) {
            this.message = message;
        }
    }
}
