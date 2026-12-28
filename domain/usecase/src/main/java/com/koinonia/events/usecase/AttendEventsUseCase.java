package com.koinonia.events.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Publishers;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventException;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.SignUp;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.events.model.gateways.SignUpRepository;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The office receives people with the list of who signed up. */
public class AttendEventsUseCase {
    private final Publishers publishers;
    private final People people;
    private final ChurchEventRepository events;
    private final SignUpRepository signUps;
    private final Clock clock;

    public AttendEventsUseCase(Publishers publishers, People people, ChurchEventRepository events,
                               SignUpRepository signUps, Clock clock) {
        this.publishers = publishers;
        this.people = people;
        this.events = events;
        this.signUps = signUps;
        this.clock = clock;
    }

    public List<Guest> guests(String subject, UUID eventId) {
        publishers.agendaEditor(subject);
        events.findById(eventId).orElseThrow(EventException::notFound);
        final List<SignUp> found = signUps.findByEvent(eventId);
        final Map<UUID, Identity> names = people.findAll(found.stream().map(SignUp::accountId).toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
        return found.stream().filter(each -> names.containsKey(each.accountId()))
                .map(each -> new Guest(names.get(each.accountId()), each.came()))
                .sorted(Comparator.comparing(each -> each.person().displayName(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))).toList();
    }

    /** @param came {@code null} to take back what was written down by mistake */
    public void mark(String subject, UUID eventId, UUID accountId, Boolean came) {
        publishers.agendaEditor(subject);
        final ChurchEvent event = events.findById(eventId).orElseThrow(EventException::notFound);
        if (event.status() != EventStatus.PUBLISHED || event.startsAt().isAfter(clock.instant())) {
            throw EventException.notAllowedNow("La asistencia se anota cuando empieza el encuentro.");
        }
        if (!signUps.mark(eventId, accountId, came)) {
            throw EventException.notSignedUp();
        }
    }

    public record Guest(Identity person, Boolean came) {
    }
}
