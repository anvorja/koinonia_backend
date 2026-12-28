package com.koinonia.events.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventException;
import com.koinonia.events.model.SignUp;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.events.model.gateways.SignUpRepository;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Each one signs up and leaves by themselves. Nobody else in the community sees who comes. */
public class SignUpForEventsUseCase {
    private final People people;
    private final CommunityAccess communityAccess;
    private final Quotas quotas;
    private final Consents consents;
    private final MinorRecords records;
    private final ChurchEventRepository events;
    private final SignUpRepository signUps;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public SignUpForEventsUseCase(People people, CommunityAccess communityAccess, Quotas quotas, Consents consents,
                                  MinorRecords records, ChurchEventRepository events, SignUpRepository signUps,
                                  UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.communityAccess = communityAccess;
        this.quotas = quotas;
        this.consents = consents;
        this.records = records;
        this.events = events;
        this.signUps = signUps;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Own own(String subject) {
        final Identity caller = people.caller(subject);
        return new Own(signUps.findEvents(caller.id()), need(caller));
    }

    /** Doing it twice takes one place. */
    public void signUp(String subject, UUID eventId) {
        final Identity caller = people.caller(subject);
        final Need need = need(caller);
        if (need != null) {
            throw EventException.notReady(need.message);
        }
        final boolean community = communityAccess.isGranted(subject);
        quotas.signUpForEvent(subject);
        unitOfWork.run(() -> {
            // Before locking the event: withdrawing the consent goes in that order too, so two never wait for each other.
            if (!consents.givenUntilCommit(caller.id()).contains(Purpose.PERSONAL_DATA)) {
                throw EventException.notReady(Need.CONSENT.message);
            }
            final Instant now = clock.instant();
            // One at a time: the last place is given only once.
            final ChurchEvent event = events.findForChange(eventId)
                    .filter(each -> community || each.details().audience() == EventAudience.PUBLIC)
                    .orElseThrow(EventException::notFound);
            if (signUps.findEvents(caller.id()).contains(eventId)) {
                return eventId;
            }
            if (!event.takesSignUps(now)) {
                throw EventException.signUpClosed();
            }
            final Integer spots = event.spots(signUps.count(List.of(eventId)).getOrDefault(eventId, 0));
            if (spots != null && spots == 0) {
                throw EventException.full();
            }
            signUps.add(new SignUp(eventId, caller.id(), now, null));
            return eventId;
        });
    }

    public void leave(String subject, UUID eventId) {
        signUps.remove(eventId, people.caller(subject).id());
    }

    private Need need(Identity caller) {
        if (caller.displayName() == null) {
            return Need.NAME;
        }
        if (!consents.given(caller.id()).contains(Purpose.PERSONAL_DATA)) {
            return Need.CONSENT;
        }
        return records.isAdult(caller.id()) ? null : Need.ADULT;
    }

    /** @param need what the reader has to do before signing up; {@code null} when nothing */
    public record Own(List<UUID> events, Need need) {
    }

    public enum Need {
        NAME("Primero escribe tu nombre en Perfil."),
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("La inscripción es para mayores de edad. Escribe tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
