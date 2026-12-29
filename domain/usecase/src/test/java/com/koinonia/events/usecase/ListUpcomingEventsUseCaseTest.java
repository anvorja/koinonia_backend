package com.koinonia.events.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.koinonia.access.CommunityAccess;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.events.model.gateways.SignUpRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListUpcomingEventsUseCaseTest {
    private static final CommunityAccess ONLY_VERIFIED = new CommunityAccess() {
        @Override
        public boolean isGranted(String subject) {
            return "verificada".equals(subject);
        }

        @Override
        public boolean canRead(String subject) {
            return isGranted(subject);
        }
    };
    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private final ChurchEventRepository events = mock(ChurchEventRepository.class);
    private final ListUpcomingEventsUseCase useCase =
            new ListUpcomingEventsUseCase(events, mock(SignUpRepository.class), ONLY_VERIFIED,
                    Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void onlyPeopleWithCommunityAccessSeeCommunityEvents() {
        useCase.list("verificada", false);
        useCase.list("visitante", false);
        useCase.list(null, false);
        verify(events).findNotEnded(NOW, Set.of(EventAudience.PUBLIC, EventAudience.COMMUNITY),
                Set.of(EventStatus.PUBLISHED), ListUpcomingEventsUseCase.MAX_EVENTS);
        verify(events, times(2)).findNotEnded(NOW, Set.of(EventAudience.PUBLIC), Set.of(EventStatus.PUBLISHED),
                ListUpcomingEventsUseCase.MAX_EVENTS);
    }

    @Test
    void draftsAreNeverAskedFor() {
        useCase.list(null, true);
        verify(events).findNotEnded(any(), any(), eq(Set.of(EventStatus.PUBLISHED, EventStatus.CANCELLED)),
                eq(ListUpcomingEventsUseCase.MAX_EVENTS));
    }
}
