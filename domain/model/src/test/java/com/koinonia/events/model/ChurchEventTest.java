package com.koinonia.events.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ChurchEventTest {
    private static final LocalDateTime START = LocalDateTime.parse("2026-12-27T09:00");
    private static final Instant BEFORE = Instant.parse("2026-12-26T12:00:00Z");
    private static final Instant AFTER = Instant.parse("2026-12-28T12:00:00Z");

    @Test
    void theHoursAreThoseOfTheChurchAndTheTextIsTidy() {
        final ChurchEvent event = ChurchEvent.draft(new EventDetails("  Culto   de  celebración ", "  ", " ", START,
                START.plusHours(2), EventAudience.PUBLIC));
        assertThat(event.startsAt()).isEqualTo("2026-12-27T14:00:00Z");
        assertThat(event.endsAt()).isEqualTo("2026-12-27T16:00:00Z");
        assertThat(event.details().title()).isEqualTo("Culto de celebración");
        assertThat(event.details().place()).isNull();
        assertThat(event.details().description()).isNull();
        assertThat(event.details().weeksLater(1).startsAt()).isEqualTo("2027-01-03T09:00");
    }

    @Test
    void whatIsMissingOrImpossibleIsExplained() {
        refused(details(null, null, null, START, START.plusHours(1), EventAudience.PUBLIC), "título");
        refused(details("a".repeat(101), null, null, START, START.plusHours(1), EventAudience.PUBLIC), "título");
        refused(details("Culto", "a".repeat(601), null, START, START.plusHours(1), EventAudience.PUBLIC),
                "descripción");
        refused(details("Culto", null, "a".repeat(121), START, START.plusHours(1), EventAudience.PUBLIC), "lugar");
        refused(details("Culto", null, null, null, START, EventAudience.PUBLIC), "Elige el día");
        refused(details("Culto", null, null, START, null, EventAudience.PUBLIC), "Elige el día");
        refused(details("Culto", null, null, START, START, EventAudience.PUBLIC), "después de empezar");
        refused(details("Culto", null, null, START, START.plusDays(16), EventAudience.PUBLIC), "15 días");
        refused(details("Culto", null, null, START, START.plusHours(1), null), "quién puede verlo");
    }

    @Test
    void whatPeopleSawIsCancelledAndNeverErased() {
        final ChurchEvent draft = ChurchEvent.draft(culto());
        draft.requireDraft();
        assertThatThrownBy(draft::cancel).hasMessageContaining("publicado");
        final ChurchEvent published = draft.publish(BEFORE);
        assertThat(published.status()).isEqualTo(EventStatus.PUBLISHED);
        assertThat(published.version()).isEqualTo(2);
        assertThatThrownBy(published::requireDraft).hasMessageContaining("Cancélalo");
        assertThatThrownBy(() -> published.publish(BEFORE)).hasMessageContaining("Ya está publicado");
        final ChurchEvent cancelled = published.cancel();
        assertThatThrownBy(() -> cancelled.edit(culto(), BEFORE)).hasMessageContaining("cancelado");
        assertThat(cancelled.publish(BEFORE).status()).isEqualTo(EventStatus.PUBLISHED);
    }

    @Test
    void nothingThatEndedIsPublished() {
        final ChurchEvent draft = ChurchEvent.draft(culto());
        assertThatThrownBy(() -> draft.publish(AFTER)).isInstanceOf(EventException.class);
        assertThat(draft.edit(culto(), AFTER).status()).isEqualTo(EventStatus.DRAFT);
        final ChurchEvent published = draft.publish(BEFORE);
        assertThatThrownBy(() -> published.edit(culto(), AFTER)).hasMessageContaining("ya terminó");
        assertThat(EventException.notFound()).hasMessageContaining("No encontramos");
        assertThat(EventException.changed()).hasMessageContaining("Otra persona");
    }

    @Test
    void theCapacityIsOptionalAndForgottenWithoutSignUp() {
        assertThat(withSignUp(true, 30).spots(28)).isEqualTo(2);
        assertThat(withSignUp(true, 30).spots(40)).isZero();
        assertThat(withSignUp(true, null).spots(40)).isNull();
        assertThat(withSignUp(false, 30).details().capacity()).isNull();
        for (final int wrong : new int[] {0, 5001}) {
            assertThatThrownBy(() -> withSignUp(true, wrong)).hasMessageContaining("cupos");
        }
        final ChurchEvent published = withSignUp(true, 30).publish(BEFORE);
        assertThat(published.takesSignUps(BEFORE)).isTrue();
        assertThat(published.takesSignUps(published.startsAt())).isFalse();
        assertThat(published.cancel().takesSignUps(BEFORE)).isFalse();
        assertThat(published.details().weeksLater(1).signUp()).isTrue();
    }

    private static ChurchEvent withSignUp(boolean open, Integer capacity) {
        return ChurchEvent.draft(new EventDetails("Retiro", null, null, START, START.plusHours(2),
                EventAudience.PUBLIC, open, capacity));
    }

    private static EventDetails culto() {
        return details("Culto", null, null, START, START.plusHours(2), EventAudience.PUBLIC);
    }

    private static EventDetails details(String title, String description, String place, LocalDateTime starts,
                                        LocalDateTime ends, EventAudience audience) {
        return new EventDetails(title, description, place, starts, ends, audience);
    }

    private static void refused(EventDetails details, String reason) {
        assertThatThrownBy(details::validate).isInstanceOf(EventException.class).hasMessageContaining(reason);
    }
}
