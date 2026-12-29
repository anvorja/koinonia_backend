package com.koinonia.events.usecase;

import com.koinonia.events.Agenda;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ReadAgendaUseCase implements Agenda {
    private static final int LIMIT = 50;

    private final ChurchEventRepository events;
    private final Clock clock;

    public ReadAgendaUseCase(ChurchEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Override
    public List<Meeting> upcoming() {
        return events.findNotEnded(clock.instant(), EnumSet.allOf(EventAudience.class),
                Set.of(EventStatus.PUBLISHED), LIMIT).stream().map(ReadAgendaUseCase::meeting).toList();
    }

    @Override
    public Optional<Meeting> find(UUID eventId) {
        final Instant now = clock.instant();
        return events.findById(eventId)
                .filter(each -> each.status() == EventStatus.PUBLISHED && each.endsAt().isAfter(now))
                .map(ReadAgendaUseCase::meeting);
    }

    @Override
    public List<Announcement> announced(boolean community) {
        final Set<EventAudience> audiences = community ? EnumSet.allOf(EventAudience.class)
                : EnumSet.of(EventAudience.PUBLIC);
        return events.findNotEnded(clock.instant(), audiences, Set.of(EventStatus.PUBLISHED), LIMIT).stream()
                .map(each -> new Announcement(each.details().title(), each.startsAt(), each.details().place(),
                        each.details().description())).toList();
    }

    private static Meeting meeting(ChurchEvent event) {
        return new Meeting(event.id(), event.details().title(), event.startsAt(), event.endsAt());
    }
}
