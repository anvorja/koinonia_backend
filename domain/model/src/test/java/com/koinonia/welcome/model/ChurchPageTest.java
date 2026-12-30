package com.koinonia.welcome.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ChurchPageTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 7);

    @Test
    void daysInARowWithTheSameHoursAreSaidTogether() {
        final List<OfficeHour> hours = new ArrayList<>();
        for (int day = 5; day >= 1; day--) {
            hours.add(hour(day, "14:00", "17:30"));
            hours.add(hour(day, "08:00", "12:00"));
        }
        hours.add(hour(7, "00:15", "11:00"));
        assertThat(new OfficeWeek(hours).validate().lines()).containsExactly(
                new OfficeWeek.Line("Lunes a viernes", "8:00 a. m. a 12:00 p. m. y 2:00 p. m. a 5:30 p. m."),
                new OfficeWeek.Line("Domingo", "12:15 a. m. a 11:00 a. m."));
        assertThat(new OfficeWeek(List.of(hour(6, "08:00", "09:00"), hour(7, "08:00", "09:00"))).lines())
                .extracting(OfficeWeek.Line::days).containsExactly("Sábado y domingo");
        assertThat(new OfficeWeek(List.of()).validate().lines()).isEmpty();
    }

    @Test
    void aWeekHasToMakeSense() {
        wrong("se cruzan", hour(1, "08:00", "12:00"), hour(1, "11:00", "13:00"));
        wrong("a qué hora termina", hour(1, "12:00", "08:00"));
        wrong("a qué hora termina", new OfficeHour(null, LocalTime.NOON, LocalTime.MAX));
        wrong("a qué hora termina", new OfficeHour(DayOfWeek.MONDAY, null, LocalTime.MAX));
        wrong("a qué hora termina", new OfficeHour(DayOfWeek.MONDAY, LocalTime.NOON, null));
        wrong("máximo 3", hour(1, "08:00", "09:00"), hour(1, "09:00", "10:00"), hour(1, "10:00", "11:00"),
                hour(1, "11:00", "12:00"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "2027-01-07 | 2027-01-07 | el jueves 7 de enero de 2027",
        "2027-01-05 | 2027-01-12 | del 5 al 12 de enero de 2027",
        "2027-01-28 | 2027-02-03 | del 28 de enero al 3 de febrero de 2027",
        "2026-12-28 | 2027-01-08 | del 28 de diciembre de 2026 al 8 de enero de 2027"})
    void aClosureSaysItsDays(LocalDate from, LocalDate to, String said) {
        assertThat(closure(from, to, null).validate(TODAY).text()).isEqualTo("La secretaría no atiende " + said + ".");
    }

    @Test
    void aClosureThatEndedOrIsUpsideDownIsNotTaken() {
        wrong(closure(TODAY.minusDays(3), TODAY.minusDays(1), ""), "ya pasaron");
        wrong(closure(TODAY, TODAY.minusDays(1), ""), "primer día");
        wrong(closure(null, TODAY, ""), "primer día");
        wrong(closure(TODAY, null, ""), "primer día");
        wrong(closure(TODAY, TODAY.plusDays(400), ""), "un año");
        wrong(closure(TODAY, TODAY, "x".repeat(201)), "200");
        assertThat(closure(TODAY, TODAY, "  Va\n caciones ").validate(TODAY).reason()).isEqualTo("Va caciones");
    }

    @Test
    void knowsWhenItIsClosedAndWhatItSays() {
        final ChurchText mission = ChurchText.none(ChurchTopic.MISSION).changed("  Servir ", Instant.EPOCH);
        assertThat(mission.version()).isEqualTo(1);
        final ChurchPage page = new ChurchPage(List.of(mission), new OfficeWeek(List.of()),
                List.of(closure(TODAY, TODAY.plusDays(1), "")));
        assertThat(page.text(ChurchTopic.MISSION)).isEqualTo("Servir");
        assertThat(page.text(ChurchTopic.LIVE)).isEmpty();
        assertThat(page.isClosed(TODAY.plusDays(1))).isTrue();
        assertThat(page.isClosed(TODAY.minusDays(1))).isFalse();
        assertThat(page.isClosed(TODAY.plusDays(2))).isFalse();
        final OfficeClosure closure = page.closures().getFirst();
        assertThat(closure.isNear(TODAY.minusDays(7))).isTrue();
        assertThat(closure.isNear(TODAY.plusDays(1))).isTrue();
        assertThat(closure.isNear(TODAY.minusDays(8))).isFalse();
        assertThat(closure.isNear(TODAY.plusDays(2))).isFalse();
        assertThat(mission.changed(null, Instant.EPOCH).body()).isEmpty();
        final String tooLong = "x".repeat(ChurchText.MAX + 1);
        assertThatThrownBy(() -> mission.changed(tooLong, Instant.EPOCH)).isInstanceOf(WelcomeException.class);
    }

    private static OfficeHour hour(int day, String opens, String closes) {
        return new OfficeHour(DayOfWeek.of(day), LocalTime.parse(opens), LocalTime.parse(closes));
    }

    private static OfficeClosure closure(LocalDate from, LocalDate to, String reason) {
        return new OfficeClosure(UUID.randomUUID(), from, to, reason);
    }

    private static void wrong(String message, OfficeHour... hours) {
        final OfficeWeek week = new OfficeWeek(List.of(hours));
        assertThatThrownBy(week::validate).isInstanceOf(WelcomeException.class).hasMessageContaining(message);
    }

    private static void wrong(OfficeClosure closure, String message) {
        assertThatThrownBy(() -> closure.validate(TODAY)).isInstanceOf(WelcomeException.class)
                .hasMessageContaining(message);
    }
}
