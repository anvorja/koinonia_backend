package com.koinonia.events.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Publishers;
import com.koinonia.access.Quotas;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.SignUp;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.events.model.gateways.SignUpRepository;
import com.koinonia.events.usecase.SignUpForEventsUseCase.Need;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignUpUseCasesTest {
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
    private static final LocalDateTime START = LocalDateTime.parse("2026-12-27T09:00");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID BETO = UUID.randomUUID();
    private final People people = mock(People.class);
    private final Consents consents = mock(Consents.class);
    private final MinorRecords records = mock(MinorRecords.class);
    private final ChurchEventRepository events = mock(ChurchEventRepository.class);
    private final SignUpRepository signUps = mock(SignUpRepository.class);
    private final Quotas quotas = mock(Quotas.class);
    private final SignUpForEventsUseCase signUp = new SignUpForEventsUseCase(people, ONLY_VERIFIED, quotas,
            consents, records, events, signUps, new UnitOfWork() {
                @Override
                public <T> T run(Supplier<T> work) {
                    return work.get();
                }
            }, CLOCK);

    @BeforeEach
    void someoneReady() {
        when(people.caller(any())).thenReturn(new Identity(ANA, "Ana", "00000001"));
        when(consents.given(ANA)).thenReturn(Set.of(Purpose.PERSONAL_DATA));
        when(consents.givenUntilCommit(ANA)).thenReturn(Set.of(Purpose.PERSONAL_DATA));
        when(records.isAdult(ANA)).thenReturn(true);
    }

    @Test
    void aPlaceIsTakenOnceAndOnlyWhileThereIsOne() {
        final UUID id = stored(EventAudience.PUBLIC, START, true, 2);
        when(signUps.count(List.of(id))).thenReturn(Map.of(id, 1));
        signUp.signUp("visitante", id);
        verify(signUps).add(new SignUp(id, ANA, NOW, null));
        verify(quotas).signUpForEvent("visitante");

        when(signUps.count(List.of(id))).thenReturn(Map.of(id, 2));
        assertThatThrownBy(() -> signUp.signUp("visitante", id)).hasMessageContaining("cupos");
        // Whoever is already in gets no error, even when it is full.
        when(signUps.findEvents(ANA)).thenReturn(List.of(id));
        signUp.signUp("visitante", id);
        verify(signUps).add(any());
        assertThat(signUp.own("visitante")).isEqualTo(new SignUpForEventsUseCase.Own(List.of(id), null));
        signUp.leave("visitante", id);
        verify(signUps).remove(id, ANA);
    }

    @Test
    void anEventWithoutLimitTakesAnyoneWhoMaySeeIt() {
        final UUID id = stored(EventAudience.COMMUNITY, START, true, null);
        assertThatThrownBy(() -> signUp.signUp("visitante", id)).hasMessageContaining("No encontramos");
        verify(signUps, never()).add(any());
        signUp.signUp("verificada", id);
        verify(signUps).add(any());
    }

    @Test
    void nobodySignsUpWhenItIsClosedOrStarted() {
        final UUID closed = stored(EventAudience.PUBLIC, START, false, null);
        final UUID started = stored(EventAudience.PUBLIC, LocalDateTime.parse("2026-12-24T06:30"), true, null);
        for (final UUID id : List.of(closed, started)) {
            assertThatThrownBy(() -> signUp.signUp("verificada", id)).hasMessageContaining("cerrada");
        }
        assertThatThrownBy(() -> signUp.signUp("verificada", UUID.randomUUID())).hasMessageContaining("No encontramos");
    }

    @Test
    void whatIsMissingBeforeSigningUpIsSaid() {
        final UUID id = stored(EventAudience.PUBLIC, START, true, null);
        when(consents.givenUntilCommit(ANA)).thenReturn(Set.of());
        assertThatThrownBy(() -> signUp.signUp("ana", id)).hasMessageContaining("Guardar mis datos");
        when(records.isAdult(ANA)).thenReturn(false);
        assertThat(signUp.own("ana").need()).isEqualTo(Need.ADULT);
        when(consents.given(ANA)).thenReturn(Set.of());
        assertThat(signUp.own("ana").need()).isEqualTo(Need.CONSENT);
        when(people.caller(any())).thenReturn(new Identity(ANA, null, "00000001"));
        assertThatThrownBy(() -> signUp.signUp("ana", id)).hasMessageContaining("tu nombre");
        verify(signUps, never()).add(any());
    }

    @Test
    void theOfficeWritesWhoCameOnlyOnceItStarted() {
        final AttendEventsUseCase attend = new AttendEventsUseCase(mock(Publishers.class), people, events, signUps,
                CLOCK);
        final UUID later = stored(EventAudience.PUBLIC, START, true, null);
        final UUID started = stored(EventAudience.PUBLIC, LocalDateTime.parse("2026-12-24T06:30"), true, null);
        when(signUps.findByEvent(later)).thenReturn(List.of(new SignUp(later, BETO, NOW, null),
                new SignUp(later, ANA, NOW, true), new SignUp(later, UUID.randomUUID(), NOW, null)));
        when(people.findAll(any())).thenReturn(List.of(new Identity(BETO, "beto", "2"), new Identity(ANA, "Ana", "1")));
        assertThat(attend.guests("secretaria", later)).extracting(each -> each.person().displayName())
                .containsExactly("Ana", "beto");
        assertThatThrownBy(() -> attend.mark("secretaria", later, ANA, true)).hasMessageContaining("empieza");
        assertThatThrownBy(() -> attend.mark("secretaria", started, ANA, true)).hasMessageContaining("inscrita");
        when(signUps.mark(started, ANA, true)).thenReturn(true);
        attend.mark("secretaria", started, ANA, true);
    }

    @Test
    void theListIsErasedWithTheConsentAndAMonthLater() {
        final EraseSignUpsUseCase erase = new EraseSignUpsUseCase(signUps, CLOCK);
        erase.erase(ANA);
        verify(signUps).removeAll(ANA);
        when(signUps.removeEndedBefore(NOW.minus(EraseSignUpsUseCase.KEPT))).thenReturn(3);
        assertThat(erase.deleteOld()).isEqualTo(3);
    }

    private UUID stored(EventAudience audience, LocalDateTime starts, boolean open, Integer capacity) {
        final ChurchEvent event = ChurchEvent.draft(new EventDetails("Retiro", null, null, starts, starts.plusHours(4),
                audience, open, capacity)).publish(NOW);
        when(events.findById(event.id())).thenReturn(Optional.of(event));
        when(events.findForChange(event.id())).thenReturn(Optional.of(event));
        return event.id();
    }
}
