package com.koinonia.volunteers.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.MinistryLeaders;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.volunteers.model.VolunteerException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Who may serve: verified adults that let the church keep their data. */
public class EnterServiceUseCase {
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");

    private final People people;
    private final Protection protection;
    private final Consents consents;
    private final Safeguards safeguards;
    private final MinorRecords records;

    public EnterServiceUseCase(People people, Protection protection, Consents consents, Safeguards safeguards,
                               MinorRecords records) {
        this.people = people;
        this.protection = protection;
        this.consents = consents;
        this.safeguards = safeguards;
        this.records = records;
    }

    static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), CHURCH);
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw VolunteerException.onlyCommunity();
        }
        return caller;
    }

    UUID requireCommunity(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw VolunteerException.onlyCommunity();
        }
        return caller;
    }

    UUID requireReady(String subject) {
        final UUID caller = requireCommunity(subject);
        need(caller).ifPresent(need -> {
            throw VolunteerException.notReady(need.message);
        });
        return caller;
    }

    Optional<Need> need(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    boolean isReady(UUID accountId) {
        return people.isInCommunity(accountId) && need(accountId).isEmpty();
    }

    /** @throws VolunteerException the same one for whoever does not exist and for whoever cannot serve */
    UUID find(String code) {
        return protection.findByCode(code == null ? "" : code.strip()).map(Identity::id).filter(this::isReady)
                .orElseThrow(VolunteerException::personNotFound);
    }

    /** Call it before locking a service: withdrawing the consent goes in that order too, so nobody waits for ever. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw VolunteerException.notReady("Esa persona ya no permite guardar sus datos.");
        }
    }

    /** Someone who leads it and this person are blocked, in either direction. */
    boolean isApart(UUID accountId, MinistryLeaders.Led ministry) {
        return ministry.leaders().stream().map(Identity::id)
                .anyMatch(leader -> !leader.equals(accountId) && safeguards.areApart(accountId, leader));
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        final List<UUID> asked = accounts.stream().distinct().toList();
        return people.findAll(asked).stream().collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Servir es para mayores de edad. Escribe tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
