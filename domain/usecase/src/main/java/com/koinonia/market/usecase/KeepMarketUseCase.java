package com.koinonia.market.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.MarketException;
import com.koinonia.market.model.gateways.AdRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What the others of this module share: who may take part, the trace and the notices. */
public class KeepMarketUseCase {
    static final ZoneId CHURCH = ZoneId.of("America/Bogota");

    private final People people;
    private final NeedsOffice office;
    private final Consents consents;
    private final MinorRecords records;
    private final Safeguards safeguards;
    private final AdRepository ads;
    private final Notices notices;
    private final Clock clock;

    public KeepMarketUseCase(People people, NeedsOffice office, Consents consents, MinorRecords records,
                             Safeguards safeguards, AdRepository ads, Notices notices, Clock clock) {
        this.people = people;
        this.office = office;
        this.consents = consents;
        this.records = records;
        this.safeguards = safeguards;
        this.ads = ads;
        this.notices = notices;
        this.clock = clock;
    }

    Instant now() {
        return clock.instant();
    }

    LocalDate today() {
        return LocalDate.ofInstant(now(), CHURCH);
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw MarketException.onlyCommunity();
        }
        return caller;
    }

    UUID community(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw MarketException.onlyCommunity();
        }
        return caller;
    }

    /** Only adults publish or apply. */
    UUID ready(String subject) {
        final UUID caller = community(subject);
        need(caller).ifPresent(need -> {
            throw MarketException.notReady(need.message);
        });
        return caller;
    }

    Optional<Need> need(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    /** First in the transaction: withdrawing the consent locks in that order too. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw MarketException.notReady(Need.CONSENT.message);
        }
    }

    UUID officer(String subject) {
        return office.officer(subject).id();
    }

    boolean isOfficer(String subject) {
        return office.isOfficer(subject);
    }

    boolean mayMeet(UUID reader, UUID other) {
        return reader.equals(other) || people.isInCommunity(other) && !safeguards.isProfileHidden(other)
                && !safeguards.areApart(reader, other);
    }

    void log(UUID ad, MarketEvent.Kind kind, UUID by) {
        ads.log(new MarketEvent(ad, kind, by, now()));
    }

    void tell(NoticeKind kind, Collection<UUID> whom, UUID by) {
        final List<UUID> others = whom.stream().distinct().filter(each -> !each.equals(by)).toList();
        if (!others.isEmpty()) {
            notices.send(kind, others);
        }
    }

    void tellOffice(UUID by) {
        tell(NoticeKind.MARKET_WAITING, office.officers().stream().map(Identity::id).toList(), by);
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    static void require(boolean saved) {
        if (!saved) {
            throw MarketException.changed();
        }
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Esto es para mayores de edad. Si eres adulto, escribe tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
