package com.koinonia.groups.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.groups.model.HomeOffer.Access;
import com.koinonia.groups.model.HomeOffer.Availability;
import com.koinonia.groups.model.HomeOffer.Frequency;
import com.koinonia.groups.model.HomeOffer.Status;
import com.koinonia.groups.model.HomeOffer.Terms;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HomeOfferTest {
    private static final Instant NOW = Instant.parse("2026-12-30T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-30");
    private static final UUID HOST = UUID.randomUUID();
    private static final Set<DayOfWeek> FRIDAY = Set.of(DayOfWeek.FRIDAY);
    private static final LocalTime SIX = LocalTime.of(18, 0);
    private static final LocalTime NINE = LocalTime.of(21, 0);

    @Test
    void itsTimeChangesFreelyAndTheHomeIsReadAgain() {
        final HomeOffer offered = HomeOffer.of(HOST, terms(10, Frequency.ONCE_A_MONTH), true, TODAY, NOW);
        assertThat(offered.status()).isEqualTo(Status.WAITING);
        final HomeOffer approved = offered.approve(1, NOW);
        assertThat(approved.change(terms(10, Frequency.LAST_WEEK), true, 2, TODAY, NOW).status())
                .isEqualTo(Status.APPROVED);
        assertThat(approved.change(terms(11, Frequency.LAST_WEEK), true, 2, TODAY, NOW).status())
                .isEqualTo(Status.WAITING);
        assertThatThrownBy(() -> approved.approve(2, NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> approved.approve(1, NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> approved.giveBack(" no ", 2, NOW)).hasMessageContaining("Motivo");
        assertThatThrownBy(() -> approved.giveBack(null, 2, NOW)).hasMessageContaining("Motivo");
        assertThatThrownBy(() -> approved.giveBack("x".repeat(301), 2, NOW)).hasMessageContaining("Motivo");
        final HomeOffer returned = approved.giveBack("Hablemos primero", 2, NOW);
        assertThat(returned.note()).isEqualTo("Hablemos primero");
        assertThatThrownBy(() -> returned.giveBack("Otra vez", 3, NOW)).isInstanceOf(GroupException.class);
        assertThat(returned.change(returned.terms(), true, 3, TODAY, NOW).status()).isEqualTo(Status.WAITING);
    }

    @Test
    void theDatesAreOnlyForWhoOffersSomeDays() {
        assertThat(HomeOffer.of(HOST, dates(TODAY, TODAY.plusDays(9)), true, TODAY, NOW).terms().lastDay())
                .isEqualTo(TODAY.plusDays(9));
        final Terms always = new Terms(Availability.ALWAYS, 8, FRIDAY, SIX, NINE, Frequency.EVERY_WEEK, false, true,
                true, Access.ELEVATOR, TODAY, TODAY);
        assertThat(HomeOffer.of(HOST, always, true, TODAY, NOW).terms().firstDay()).isNull();
        refused(dates(null, TODAY), "fechas");
        refused(dates(TODAY, null), "fechas");
        refused(dates(TODAY, TODAY.minusDays(1)), "fechas");
        refused(dates(TODAY.minusDays(3), TODAY.minusDays(1)), "fechas");
        refused(dates(TODAY, TODAY.plusYears(2)), "fechas");
    }

    @Test
    void whatIsMissingIsSaid() {
        refused(terms(1, Frequency.EVERY_WEEK), "Personas");
        refused(terms(51, Frequency.EVERY_WEEK), "Personas");
        refused(terms(8, null), "cada cuánto");
        refused(when(null, SIX, NINE), "día de la semana");
        refused(when(Set.of(), SIX, NINE), "día de la semana");
        refused(when(FRIDAY, NINE, SIX), "horario");
        refused(when(FRIDAY, null, SIX), "horario");
        refused(when(FRIDAY, SIX, null), "horario");
        refused(new Terms(null, 8, FRIDAY, SIX, NINE, Frequency.EVERY_WEEK, false, true, true, Access.STAIRS, null,
                null), "Elige");
        refused(new Terms(Availability.ASK_FIRST, 8, FRIDAY, SIX, NINE, Frequency.EVERY_WEEK, false, true, true,
                null, null, null), "Elige");
        assertThatThrownBy(() -> HomeOffer.of(HOST, terms(8, Frequency.EVERY_WEEK), false, TODAY, NOW))
                .hasMessageContaining("demás adultos");
    }

    private static void refused(Terms terms, String why) {
        assertThatThrownBy(() -> HomeOffer.of(HOST, terms, true, TODAY, NOW)).isInstanceOf(GroupException.class)
                .hasMessageContaining(why);
    }

    private static Terms terms(int capacity, Frequency frequency) {
        return new Terms(Availability.SOMETIMES, capacity, FRIDAY, SIX, NINE, frequency, false, true, true,
                Access.NO_STAIRS, null, null);
    }

    private static Terms when(Set<DayOfWeek> days, LocalTime from, LocalTime until) {
        return new Terms(Availability.ALWAYS, 8, days, from, until, Frequency.EVERY_WEEK, false, true, true,
                Access.NO_STAIRS, null, null);
    }

    private static Terms dates(LocalDate first, LocalDate last) {
        return new Terms(Availability.DATES, 8, FRIDAY, SIX, NINE, Frequency.EVERY_WEEK, false, true, true,
                Access.NO_STAIRS, first, last);
    }
}
