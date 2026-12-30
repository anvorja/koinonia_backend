package com.koinonia.groups;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RhythmTest {
    private static final LocalDate FRIDAY = LocalDate.parse("2027-01-01");

    @Test
    void eachOneMeetsOnItsDays() {
        assertThat(days(Rhythm.EVERY_WEEK)).hasSize(9);
        assertThat(days(Rhythm.TWICE_A_MONTH)).containsExactly(1, 15, 5, 19);
        assertThat(days(Rhythm.ONCE_A_MONTH)).containsExactly(1, 5);
        assertThat(days(Rhythm.LAST_WEEK)).containsExactly(29, 26);
    }

    private static List<Integer> days(Rhythm rhythm) {
        return Stream.iterate(FRIDAY, day -> day.plusDays(7)).limit(9).filter(rhythm::meets)
                .map(LocalDate::getDayOfMonth).toList();
    }

    @Test
    void whatSomeoneOffersIsNeverExceeded() {
        assertThat(Rhythm.EVERY_WEEK.allows(Rhythm.EVERY_WEEK, false, List.of(Rhythm.EVERY_WEEK))).isTrue();
        assertThat(Rhythm.EVERY_WEEK.allows(Rhythm.EVERY_WEEK, true, List.of())).isFalse();
        assertThat(Rhythm.EVERY_WEEK.allows(Rhythm.TWICE_A_MONTH, true, List.of())).isTrue();
        assertThat(Rhythm.EVERY_WEEK.allows(Rhythm.ONCE_A_MONTH, true, List.of(Rhythm.ONCE_A_MONTH))).isFalse();
        assertThat(Rhythm.TWICE_A_MONTH.allows(Rhythm.ONCE_A_MONTH, false, List.of(Rhythm.ONCE_A_MONTH))).isTrue();
        assertThat(Rhythm.TWICE_A_MONTH.allows(Rhythm.TWICE_A_MONTH, false, List.of(Rhythm.LAST_WEEK))).isFalse();
        assertThat(Rhythm.ONCE_A_MONTH.allows(Rhythm.LAST_WEEK, false, List.of())).isTrue();
        assertThat(Rhythm.LAST_WEEK.allows(Rhythm.ONCE_A_MONTH, false, List.of())).isFalse();
        assertThat(Rhythm.LAST_WEEK.allows(Rhythm.LAST_WEEK, false, List.of())).isTrue();
    }
}
