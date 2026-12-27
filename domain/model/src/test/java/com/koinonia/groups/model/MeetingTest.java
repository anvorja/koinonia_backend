package com.koinonia.groups.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MeetingTest {
    /** A Sunday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);
    private static final LocalTime EVENING = LocalTime.of(19, 30);
    private final Group group = Group.atHome(UUID.randomUUID(), new Group.Details("Norte", "Leemos la Biblia",
            "Centro", DayOfWeek.THURSDAY, EVENING, 8), "Calle falsa 123", Instant.EPOCH);

    @Test
    void theNextFourWeeksAreThereWithoutWritingThem() {
        assertThat(Meeting.upcoming(group, List.of(), TODAY)).extracting(Meeting::day).containsExactly(THURSDAY,
                THURSDAY.plusWeeks(1), THURSDAY.plusWeeks(2), THURSDAY.plusWeeks(3));
        assertThat(Meeting.upcoming(group, List.of(), THURSDAY).getFirst().day()).isEqualTo(THURSDAY);
        assertThat(Meeting.upcoming(group, List.of(), THURSDAY.plusDays(1)).getFirst().day())
                .isEqualTo(THURSDAY.plusWeeks(1));
    }

    @Test
    void whatTheLeaderChangesReplacesTheUsualOne() {
        final Meeting cancelled = plan(THURSDAY, null, null, true);
        final Meeting extra = plan(TODAY.plusDays(1), LocalTime.of(8, 0), " Oración ", false);
        assertThat(cancelled.extra()).isFalse();
        assertThat(extra.extra()).isTrue();
        assertThat(extra.topic()).isEqualTo("Oración");
        assertThat(extra.timeOr(EVENING)).isEqualTo(LocalTime.of(8, 0));
        final Meeting past = new Meeting(group.id(), TODAY.minusDays(1), null, null, true, false);
        // It was changed when the group met on another day of the week.
        final Meeting old = new Meeting(group.id(), TODAY.plusDays(2), null, "Tema", false, false);
        final List<Meeting> next = Meeting.upcoming(group, List.of(cancelled, extra, past, old), TODAY);
        assertThat(next).hasSize(5).startsWith(extra, cancelled);
        assertThat(plan(THURSDAY, EVENING, " ", false)).satisfies(each -> {
            assertThat(each.time()).isNull();
            assertThat(each.topic()).isNull();
            assertThat(each.timeOr(EVENING)).isEqualTo(EVENING);
        });
    }

    @Test
    void onlyTheNextDaysArePlanned() {
        for (final LocalDate wrong : List.of(TODAY.minusDays(1), TODAY.plusDays(61))) {
            assertThatThrownBy(() -> plan(wrong, null, null, false)).isInstanceOf(GroupException.class);
        }
        assertThat(plan(TODAY.plusDays(60), null, null, false).cancelled()).isFalse();
        assertThatThrownBy(() -> plan(THURSDAY, null, "x".repeat(121), false)).hasMessageContaining("Tema");
        assertThat(new Attendance(group.id(), group.hostId(), THURSDAY, true).going()).isTrue();
    }

    private Meeting plan(LocalDate day, LocalTime time, String topic, boolean cancelled) {
        return Meeting.plan(group, day, new Meeting.Change(time, topic, cancelled), TODAY);
    }
}
