package com.koinonia.retention.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.notices.NoticeKind;
import com.koinonia.retention.model.Erasure;
import com.koinonia.retention.model.Expired;
import com.koinonia.retention.model.RetentionException;
import com.koinonia.retention.model.gateways.ExpiredData;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ReviewExpiredUseCaseTest {
    private static final UUID BOSS = UUID.randomUUID();
    private final Supervision supervision = Mockito.mock(Supervision.class);
    private final People people = Mockito.mock(People.class);
    private final Clock clock = Mockito.mock(Clock.class);
    private final Data data = new Data();
    private final List<UUID> told = new ArrayList<>();
    private final ReviewExpiredUseCase review = new ReviewExpiredUseCase(supervision, people, data, (kind, who) -> {
        assertThat(kind).isEqualTo(NoticeKind.ERASURE_WAITING);
        told.addAll(who);
    }, new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }, clock);
    private Instant now = Instant.parse("2027-04-01T12:00:00Z");

    @BeforeEach
    void someone() {
        Mockito.when(clock.instant()).thenAnswer(asked -> now);
        Mockito.when(people.caller("boss")).thenReturn(new Identity(BOSS, "Kandres", "0000AAAA"));
        Mockito.when(supervision.supervisors()).thenReturn(List.of(BOSS));
        Mockito.doThrow(RetentionException.notAccepted()).when(supervision).check("pastor");
    }

    @Test
    void nothingIsErasedUntilTheRightQuantityIsAccepted() {
        data.waiting.put(Expired.REPORTS, 3);
        assertThat(review.read("boss").due()).hasSize(Expired.values().length)
                .contains(new ReviewExpiredUseCase.Due(Expired.REPORTS, 3),
                        new ReviewExpiredUseCase.Due(Expired.VISITS, 0));
        assertThatThrownBy(() -> review.erase("boss", "REPORTS", 3, false)).hasMessageContaining("aceptas");
        assertThatThrownBy(() -> review.erase("boss", "REPORTS", 0, true)).hasMessageContaining("aceptas");
        assertThatThrownBy(() -> review.erase("boss", "ALL", 3, true)).hasMessageContaining("aceptas");
        assertThatThrownBy(() -> review.erase("boss", "REPORTS", 2, true)).hasMessageContaining("No se borró");
        assertThat(data.waiting).containsEntry(Expired.REPORTS, 3);
        review.erase("boss", "REPORTS", 3, true);
        assertThat(review.read("boss").done()).singleElement().extracting(Erasure::amount).isEqualTo(3);
        assertThat(data.by).isEqualTo(BOSS);
    }

    @Test
    void onlyWhoRunsThePlatformReadsAndErases() {
        data.waiting.put(Expired.VISITS, 1);
        assertThatThrownBy(() -> review.read("pastor")).isNotNull();
        assertThatThrownBy(() -> review.erase("pastor", "VISITS", 1, true)).isNotNull();
        assertThat(data.waiting).containsEntry(Expired.VISITS, 1);
    }

    @Test
    void theyAreToldOnceAWeekWhileSomethingWaits() {
        assertThat(review.remind()).isFalse();
        data.waiting.put(Expired.INVITATIONS, 2);
        assertThat(review.remind()).isTrue();
        now = now.plus(Duration.ofDays(6));
        assertThat(review.remind()).isFalse();
        now = now.plus(Duration.ofDays(2));
        assertThat(review.remind()).isTrue();
        assertThat(told).containsExactly(BOSS, BOSS);
        assertThat(data.waiting).containsEntry(Expired.INVITATIONS, 2);
        now = now.plus(Duration.ofDays(8));
        Mockito.when(supervision.supervisors()).thenReturn(List.of());
        assertThat(review.remind()).isFalse();
    }

    private final class Data implements ExpiredData {
        private final Map<Expired, Integer> waiting = new EnumMap<>(Expired.class);
        private final List<Erasure> done = new ArrayList<>();
        private Instant reminded;
        private UUID by;

        @Override
        public int count(Expired kind) {
            return waiting.getOrDefault(kind, 0);
        }

        @Override
        public boolean erase(Expired kind, int amount, UUID person) {
            if (count(kind) != amount) {
                return false;
            }
            by = person;
            waiting.remove(kind);
            return done.add(new Erasure(kind, amount, now));
        }

        @Override
        public List<Erasure> findLast(int most) {
            return done;
        }

        @Override
        public Optional<Instant> lastReminder() {
            return Optional.ofNullable(reminded);
        }

        @Override
        public void reminded(Instant when) {
            reminded = when;
        }
    }
}
