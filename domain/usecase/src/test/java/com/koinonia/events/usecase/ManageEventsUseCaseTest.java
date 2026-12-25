package com.koinonia.events.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.Publishers;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventException;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageEventsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final LocalDateTime START = LocalDateTime.parse("2026-12-27T09:00");
    private static final EventDetails CULTO =
            new EventDetails("Culto", null, null, START, START.plusHours(2), EventAudience.PUBLIC);
    private final Publishers publishers = mock(Publishers.class);
    private final ChurchEventRepository events = mock(ChurchEventRepository.class);
    private final ManageEventsUseCase useCase = new ManageEventsUseCase(publishers, events, new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void anEditor() {
        when(publishers.agendaEditor("ana")).thenReturn(new Identity(UUID.randomUUID(), "Ana", "00000001"));
        when(events.save(any(), any(), any())).thenReturn(true);
    }

    @Test
    void eachWeekIsItsOwnEvent() {
        assertThat(useCase.create("ana", CULTO, 2, false)).extracting(each -> each.details().startsAt())
                .containsExactly(START, START.plusWeeks(1));
        assertThat(useCase.create("ana", CULTO, 1, true)).extracting(ChurchEvent::status)
                .containsExactly(EventStatus.PUBLISHED);
        for (final int weeks : new int[] {0, 13}) {
            assertThatThrownBy(() -> useCase.create("ana", CULTO, weeks, false)).isInstanceOf(EventException.class);
        }
        useCase.list("ana");
        verify(events).findManaged(NOW, ManageEventsUseCase.SHOWN);
    }

    @Test
    void nobodyOverwritesWhatTheyDidNotSee() {
        final ChurchEvent draft = stored(ChurchEvent.draft(CULTO));
        useCase.edit("ana", draft.id(), CULTO, 1);
        useCase.publish("ana", draft.id(), 1);
        assertThatThrownBy(() -> useCase.publish("ana", draft.id(), 2)).hasMessageContaining("Otra persona");
        when(events.save(any(), any(), any())).thenReturn(false);
        assertThatThrownBy(() -> useCase.publish("ana", draft.id(), 1)).hasMessageContaining("Otra persona");
        assertThatThrownBy(() -> useCase.cancel("ana", UUID.randomUUID(), 1)).hasMessageContaining("No encontramos");
    }

    @Test
    void onlyDraftsAreDeleted() {
        final ChurchEvent draft = stored(ChurchEvent.draft(CULTO));
        assertThatThrownBy(() -> useCase.delete("ana", draft.id(), 1)).hasMessageContaining("Otra persona");
        when(events.deleteDraft(any(), anyInt())).thenReturn(true);
        useCase.delete("ana", draft.id(), 1);
        final ChurchEvent published = stored(draft.publish(NOW));
        assertThatThrownBy(() -> useCase.delete("ana", published.id(), 2)).hasMessageContaining("borradores");
        useCase.cancel("ana", published.id(), 2);
        assertThat(List.of(published.version())).containsExactly(2);
    }

    private ChurchEvent stored(ChurchEvent event) {
        when(events.findById(event.id())).thenReturn(Optional.of(event));
        return event;
    }
}
