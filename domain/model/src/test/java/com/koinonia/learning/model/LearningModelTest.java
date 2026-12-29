package com.koinonia.learning.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.learning.model.Mentoring.Status;
import com.koinonia.learning.model.Mentoring.Terms;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LearningModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 9, 0);
    private static final UUID LEO = UUID.randomUUID();
    private static final UUID ANA = UUID.randomUUID();
    private static final Terms TERMS = new Terms("Aprender Excel", 4);
    private static final String REASON = "Falta el lugar";

    @Test
    void aWorkshopSaysWhatWhereAndWhen() {
        assertThat(Workshop.propose(LEO, details(" Pan casero ", START, START.plusHours(2), 10), NOW).details().title())
                .isEqualTo("Pan casero");
        for (final WorkshopDetails wrong : List.of(details("Pan", START, START.plusHours(2), 10),
                details("Pan casero", null, START, 10), details("Pan casero", START, null, 10),
                details("Pan casero", START.minusMonths(1), START, 10), details("Pan casero", START, START, 10),
                details("Pan casero", START, START.plusDays(121), 10),
                details("Pan casero", START, START.plusHours(2), 0),
                details("Pan casero", START, START.plusHours(2), 301))) {
            fails("INVALID_LEARNING", () -> Workshop.propose(LEO, wrong, NOW));
        }
        fails("INVALID_LEARNING", () -> Workshop.propose(LEO,
                new WorkshopDetails(null, "Una tarde de pan", "Salón 2", START, START.plusHours(1), 3, false), NOW));
    }

    @Test
    void whatPeopleReadIsCancelledAndNeverChanged() {
        final Workshop waiting = Workshop.propose(LEO, details("Pan casero", START, START.plusHours(2), 10), NOW);
        assertThat(waiting.isOpen(NOW)).isFalse();
        fails("LEARNING_CHANGED", () -> waiting.publish(7, NOW));
        final Workshop open = waiting.publish(1, NOW);
        assertThat(open.isOpen(NOW)).isTrue();
        assertThat(open.isOpen(open.startsAt())).isFalse();
        fails("LEARNING_CHANGED", () -> open.edit(open.details(), 2, NOW));
        fails("LEARNING_CHANGED", () -> open.publish(2, NOW));
        fails("LEARNING_CHANGED", () -> open.reject(REASON, 2));
        fails("LEARNING_CHANGED", () -> open.cancel(REASON, 2, open.startsAt().plus(Duration.ofDays(1))));
        fails("INVALID_LEARNING", () -> open.cancel(" ", 2, NOW));
        assertThat(open.cancel(REASON, 2, NOW).answer()).isEqualTo(REASON);
        fails("LEARNING_CHANGED", () -> open.cancel(REASON, 2, NOW).cancel(REASON, 3, NOW));
        final Workshop rejected = waiting.reject(REASON, 1);
        assertThat(rejected.status()).isEqualTo(Review.REJECTED);
        assertThat(rejected.edit(rejected.details(), 2, NOW).answer()).isNull();
        assertThat(waiting.edit(waiting.details(), 1, NOW).status()).isEqualTo(Review.WAITING);
    }

    @Test
    void theOfficeReadsAMentorBeforeTheCommunity() {
        final Mentor mentor = Mentor.offer(LEO, Set.of(Area.STUDY), "Ayudo con matemáticas", 2, false, 0, NOW);
        assertThat(mentor.isPublished()).isFalse();
        assertThat(mentor.publish(1).isPublished()).isTrue();
        fails("LEARNING_CHANGED", () -> mentor.publish(2));
        fails("LEARNING_CHANGED", () -> mentor.publish(1).publish(2));
        assertThat(mentor.publish(1).reject(REASON, 2).answer()).isEqualTo(REASON);
        fails("LEARNING_CHANGED", () -> mentor.reject(REASON, 2));
        fails("LEARNING_CHANGED", () -> mentor.reject(REASON, 1).reject(REASON, 2));
        for (final int places : List.of(0, 6)) {
            fails("INVALID_LEARNING", () -> Mentor.offer(LEO, Set.of(Area.WORK), "Ayudo a buscar empleo", places,
                    false, 0, NOW));
        }
        fails("INVALID_LEARNING", () -> Mentor.offer(LEO, Set.of(), "Ayudo a buscar empleo", 1, false, 0, NOW));
        fails("INVALID_LEARNING", () -> Mentor.offer(LEO, null, "Ayudo a buscar empleo", 1, false, 0, NOW));
    }

    @Test
    void bothAgreeOnTheTopicAndTheTime() {
        final Mentoring asked = Mentoring.ask(LEO, ANA, null, TERMS, true, NOW);
        final Mentoring agreed = asked.answer(LEO, TERMS, false, 1, TODAY);
        assertThat(agreed.status()).isEqualTo(Status.ACTIVE);
        assertThat(agreed.endsOn()).isEqualTo(TODAY.plusWeeks(4));
        assertThat(agreed.showsPhoneTo(LEO)).isTrue();
        assertThat(agreed.showsPhoneTo(ANA)).isFalse();
        assertThat(asked.showsPhoneTo(LEO)).isFalse();

        final Terms shorter = new Terms("Aprender Excel", 2);
        final Mentoring proposed = asked.answer(LEO, shorter, true, 1, TODAY);
        assertThat(proposed.status()).isEqualTo(Status.PROPOSED);
        assertThat(asked.answer(LEO, new Terms("Aprender Word", 4), true, 1, TODAY).isActive()).isFalse();
        fails("LEARNING_CHANGED", () -> proposed.answer(LEO, shorter, true, 2, TODAY));
        fails("LEARNING_CHANGED", () -> proposed.answer(ANA, TERMS, true, 2, TODAY));
        assertThat(proposed.answer(ANA, shorter, false, 2, TODAY).endsOn()).isEqualTo(TODAY.plusWeeks(2));
        fails("LEARNING_CHANGED", () -> asked.answer(ANA, TERMS, true, 1, TODAY));
        fails("LEARNING_CHANGED", () -> asked.answer(LEO, TERMS, true, 9, TODAY));
        fails("NOT_FOUND", () -> asked.answer(UUID.randomUUID(), TERMS, true, 1, TODAY));
        fails("INVALID_LEARNING", () -> Mentoring.ask(LEO, LEO, null, TERMS, true, NOW));
        for (final int weeks : List.of(0, 27)) {
            fails("INVALID_LEARNING", () -> Mentoring.ask(LEO, ANA, null, new Terms("Aprender", weeks), true, NOW));
        }
    }

    @Test
    void anyOfThemStopsAndThePhonesAreNoLongerShown() {
        final Mentoring asked = Mentoring.ask(LEO, ANA, null, TERMS, true, NOW);
        assertThat(asked.close(ANA, 1, NOW).status()).isEqualTo(Status.DECLINED);
        final Mentoring agreed = asked.answer(LEO, TERMS, true, 1, TODAY);
        final Mentoring ended = agreed.close(ANA, 2, NOW);
        assertThat(ended.status()).isEqualTo(Status.ENDED);
        assertThat(ended.showsPhoneTo(ANA)).isFalse();
        fails("LEARNING_CHANGED", () -> ended.close(LEO, 3, NOW));
        fails("LEARNING_CHANGED", () -> ended.end(NOW));
        fails("LEARNING_CHANGED", () -> agreed.close(LEO, 1, NOW));

        assertThat(asked.isOver(TODAY, NOW)).isFalse();
        assertThat(asked.isOver(TODAY, NOW.plus(Duration.ofDays(31)))).isTrue();
        assertThat(agreed.isOver(TODAY.plusWeeks(4), NOW)).isFalse();
        assertThat(agreed.isOver(TODAY.plusWeeks(5), NOW)).isTrue();
        assertThat(ended.isOver(TODAY.plusWeeks(5), NOW)).isFalse();
    }

    private static WorkshopDetails details(String title, LocalDateTime starts, LocalDateTime ends, int capacity) {
        return new WorkshopDetails(title, "Una mañana para aprender", "Salón 2", starts, ends, capacity, false);
    }

    private static void fails(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(LearningException.class).extracting("code").isEqualTo(code);
    }
}
