package com.koinonia.care.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CareModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final UUID ROSA = UUID.randomUUID();
    private static final UUID PASTOR = UUID.randomUUID();
    private static final List<UUID> TWO = List.of(UUID.randomUUID(), UUID.randomUUID());

    @Test
    void aCaseNeedsHelpAndSomeoneElseResponsible() {
        rejected("INVALID_CARE", () -> CareCase.open(ROSA, null, null, NOW));
        final CareCase care = CareCase.open(ROSA, null, Set.of(Help.COMPANY), NOW);
        rejected("INVALID_CARE", () -> care.needing(Set.of()));
        rejected("CANNOT_LEAD", () -> care.giveTo(ROSA));
        final CareCase given = care.giveTo(PASTOR);
        assertThat(given.isLedBy(PASTOR)).isTrue();
        assertThat(given.release().isLedBy(PASTOR)).isFalse();
        rejected("CARE_CHANGED", given::talked);
        assertThat(given.visited().talkPending()).isTrue();
        assertThat(given.visited().talked().talkPending()).isFalse();
        final CareCase closed = given.needing(Set.of(Help.PRAYER)).close(NOW);
        assertThat(closed.isOpen()).isFalse();
        assertThat(closed.version()).isEqualTo(4);
        rejected("CARE_CHANGED", () -> closed.close(NOW));
    }

    @Test
    void aVisitHasADayAnHourAndPeople() {
        rejected("INVALID_CARE", () -> Outing.propose(ROSA, TODAY.minusDays(1), TEN, TWO, true, NOW));
        rejected("INVALID_CARE", () -> Outing.propose(ROSA, TODAY.plusDays(61), TEN, TWO, true, NOW));
        rejected("INVALID_CARE", () -> Outing.propose(ROSA, TODAY, null, TWO, true, NOW));
        rejected("INVALID_CARE", () -> Outing.propose(ROSA, TODAY, TEN, null, false, NOW));
        rejected("TWO_PEOPLE", () -> Outing.propose(ROSA, TODAY, TEN, List.of(PASTOR, PASTOR), true, NOW));
        assertThat(Outing.propose(ROSA, TODAY, TEN, List.of(PASTOR), false, NOW).isFor(PASTOR)).isTrue();
    }

    @Test
    void theAddressIsSeenOnlyWhileAnAcceptedVisitLasts() {
        final Outing proposed = Outing.propose(ROSA, TODAY, TEN, TWO, true, NOW);
        assertThat(proposed.showsAddress(NOW)).isFalse();
        final Outing accepted = proposed.answer(true, NOW);
        assertThat(accepted.showsAddress(NOW)).isTrue();
        assertThat(accepted.showsAddress(NOW.plus(Duration.ofDays(2)))).isFalse();
        assertThat(accepted.finish(NOW).showsAddress(NOW)).isFalse();
        assertThat(proposed.answer(false, NOW).status()).isEqualTo(OutingStatus.DECLINED);
        rejected("CARE_CHANGED", () -> proposed.answer(true, NOW.plus(Duration.ofDays(1))));
        rejected("CARE_CHANGED", () -> accepted.cancel().cancel());
        rejected("CARE_CHANGED", () -> proposed.finish(NOW));
        rejected("INVALID_CARE", () -> Outing.propose(ROSA, TODAY.plusDays(1), TEN, TWO, true, NOW)
                .answer(true, NOW).finish(NOW));
    }

    @Test
    void whomAnIncidentIsAboutDoesNotReadIt() {
        final CareCase care = CareCase.open(ROSA, null, Set.of(Help.HOUSE), NOW);
        rejected("INVALID_CARE", () -> Incident.report(care, ROSA, ROSA, "Algo que pasó en la visita", NOW));
        rejected("INVALID_CARE", () -> Incident.report(care, ROSA, null, " corto ", NOW));
        rejected("INVALID_CARE", () -> Incident.report(care, ROSA, null, null, NOW));
        final Incident incident = Incident.report(care, ROSA, PASTOR, "Algo que pasó en la visita", NOW);
        assertThat(incident.mayBeReadBy(PASTOR)).isFalse();
        assertThat(incident.mayBeReadBy(ROSA)).isFalse();
        assertThat(incident.mayBeReadBy(TWO.getFirst())).isTrue();
        assertThat(incident).asString().doesNotContain("visita");
        final Incident reviewed = incident.review(TWO.getFirst(), "Hablamos con la familia", NOW);
        assertThat(reviewed.isReviewed()).isTrue();
        rejected("CARE_CHANGED", () -> reviewed.review(TWO.getFirst(), "Hablamos con la familia", NOW));
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(CareException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
