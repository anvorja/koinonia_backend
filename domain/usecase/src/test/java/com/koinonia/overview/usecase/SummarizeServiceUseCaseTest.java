package com.koinonia.overview.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.koinonia.access.People;
import com.koinonia.groups.GroupDemand;
import com.koinonia.newcomers.NewcomerFigures;
import com.koinonia.trips.TripFigures;
import com.koinonia.volunteers.ServiceFigures;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SummarizeServiceUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

    private final People people = mock(People.class);
    private final GroupDemand groups = mock(GroupDemand.class);
    private final ServiceFigures services = mock(ServiceFigures.class);
    private final TripFigures trips = mock(TripFigures.class);
    private final NewcomerFigures newcomers = mock(NewcomerFigures.class);
    private final SummarizeServiceUseCase summarize = new SummarizeServiceUseCase(people, groups, services, trips,
            newcomers, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void putsTogetherWhatEachModuleCountsAndHidesTheFew() {
        final NewcomerFigures.Count arrived = new NewcomerFigures.Count(30, 9, 1, 0, 2,
                Map.of("KNOW", 7));
        when(groups.open()).thenReturn(List.of(group(4), group(0)));
        when(services.open()).thenReturn(new ServiceFigures.Count(3, 9, 1, 4));
        when(trips.upcoming()).thenReturn(new TripFigures.Count(2, 5, 6));
        when(newcomers.today()).thenReturn(arrived);

        assertThat(summarize.summary("marta")).isEqualTo(new SummarizeServiceUseCase.Summary(NOW,
                new SummarizeServiceUseCase.Groups(2, 4, 1),
                new SummarizeServiceUseCase.Services(3, 9, 1, null),
                new SummarizeServiceUseCase.Trips(2, 5, 6),
                new SummarizeServiceUseCase.Newcomers(30, 9, 1, 0, null, Map.of("KNOW", 7))));
    }

    @Test
    void onlyWhoKeepsTheRecordsReadsIt() {
        when(people.recordKeeper("ana")).thenThrow(new IllegalStateException("no"));
        assertThatThrownBy(() -> summarize.summary("ana")).hasMessage("no");
    }

    private static GroupDemand.Open group(int free) {
        return new GroupDemand.Open(UUID.randomUUID(), "Casa", "San Antonio", free);
    }
}
