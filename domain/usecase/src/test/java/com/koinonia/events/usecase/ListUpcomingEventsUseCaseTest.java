package com.koinonia.events.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.events.model.EventAudience;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListUpcomingEventsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private final List<Set<EventAudience>> asked = new ArrayList<>();
    private final ListUpcomingEventsUseCase useCase = new ListUpcomingEventsUseCase((now, audiences, limit) -> {
        assertThat(now).isEqualTo(NOW);
        assertThat(limit).isEqualTo(ListUpcomingEventsUseCase.MAX_EVENTS);
        asked.add(audiences);
        return List.of();
    }, "verificada"::equals, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void onlyPeopleWithCommunityAccessSeeCommunityEvents() {
        useCase.list("verificada");
        useCase.list("visitante");
        useCase.list(null);
        assertThat(asked).containsExactly(Set.of(EventAudience.PUBLIC, EventAudience.COMMUNITY),
                Set.of(EventAudience.PUBLIC), Set.of(EventAudience.PUBLIC));
    }
}
