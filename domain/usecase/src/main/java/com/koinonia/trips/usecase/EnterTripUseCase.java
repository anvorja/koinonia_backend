package com.koinonia.trips.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripException;
import com.koinonia.volunteers.Drivers;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Who may travel with others: verified adults that let the church keep their data. A driver needs a pastor too. */
public class EnterTripUseCase {
    private final People people;
    private final Consents consents;
    private final Safeguards safeguards;
    private final MinorRecords records;
    private final Drivers drivers;

    public EnterTripUseCase(People people, Consents consents, Safeguards safeguards, MinorRecords records,
                            Drivers drivers) {
        this.people = people;
        this.consents = consents;
        this.safeguards = safeguards;
        this.records = records;
        this.drivers = drivers;
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw TripException.onlyCommunity();
        }
        return caller;
    }

    UUID requireCommunity(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw TripException.onlyCommunity();
        }
        return caller;
    }

    UUID requireReady(String subject) {
        final UUID caller = requireCommunity(subject);
        need(caller).ifPresent(need -> {
            throw TripException.notReady(need.message);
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

    /** The driver may take people that day. The church did not hide them either. */
    boolean isDriven(Trip trip) {
        return trip.driverId() != null && isReady(trip.driverId()) && !safeguards.isProfileHidden(trip.driverId())
                && drivers.mayDrive(trip.driverId(), trip.day());
    }

    /** Call it before locking a trip: withdrawing the consent goes in that order too, so nobody waits for ever. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw TripException.notReady("Esa persona ya no permite guardar sus datos.");
        }
    }

    boolean areApart(UUID one, UUID other) {
        return safeguards.areApart(one, other);
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("El transporte es para mayores de edad. Escribe tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
