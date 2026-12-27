package com.koinonia.prayer.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class PrayerTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(60);

    @Test
    void theCommunitySeesItOnlyAfterAReviewAndForAWeek() {
        final Prayer written = write(Audience.COMMUNITY, true);
        assertThat(written.status()).isEqualTo(PrayerStatus.IN_REVIEW);
        assertThat(written.anonymous()).isTrue();
        assertThat(written.isShown(NOW)).isFalse();
        final Prayer published = written.publish(NOW);
        assertThat(published.isShown(NOW)).isTrue();
        assertThat(published.isShown(NOW.plus(Prayer.CYCLE))).isFalse();
        assertThat(published.renew(LATER).until()).isEqualTo(LATER.plus(Prayer.CYCLE));
        assertThat(published.version()).isEqualTo(2);
        changed(() -> published.publish(NOW));
        changed(() -> written.renew(NOW));
    }

    @Test
    void whatChangesIsReviewedAgain() {
        final Prayer edited = write(Audience.COMMUNITY, false).publish(NOW)
                .edit(new Prayer.Draft(Audience.COMMUNITY, null, false, "Por mi salud", " Ya estoy bien "), LATER);
        assertThat(edited.status()).isEqualTo(PrayerStatus.IN_REVIEW);
        assertThat(edited.thanks()).isEqualTo("Ya estoy bien");
        assertThat(edited.until()).isNull();
        assertThat(edited.createdAt()).isEqualTo(NOW);
    }

    @Test
    void aFlaggedOneStaysUntilAPastorDecides() {
        final Prayer published = write(Audience.COMMUNITY, false).publish(NOW);
        final Prayer flagged = published.flag(LATER);
        assertThat(flagged.isShown(LATER)).isTrue();
        assertThat(flagged.publish(LATER)).satisfies(each -> {
            assertThat(each.flagged()).isFalse();
            assertThat(each.until()).isEqualTo(published.until());
        });
        final Prayer returned = flagged.giveBack(" Quita el nombre ", LATER);
        assertThat(returned.status()).isEqualTo(PrayerStatus.RETURNED);
        assertThat(returned.note()).isEqualTo("Quita el nombre");
        assertThat(returned.isShown(LATER)).isFalse();
        changed(() -> returned.flag(LATER));
        assertThatThrownBy(() -> flagged.giveBack(null, LATER)).isInstanceOf(PrayerException.class);
    }

    @Test
    void aGroupReadsItAtOnceUntilSomeoneAsksToReviewIt() {
        final UUID group = UUID.randomUUID();
        final Prayer.Draft draft = new Prayer.Draft(Audience.GROUP, group, false, "Por mi salud", null);
        final Prayer written = Prayer.write(UUID.randomUUID(), draft, NOW);
        assertThat(written.isShown(NOW)).isTrue();
        assertThat(written.groupId()).isEqualTo(group);
        assertThat(written.isInReview()).isFalse();
        assertThat(written.edit(draft, LATER).until()).isEqualTo(LATER.plus(Prayer.CYCLE));
        final Prayer flagged = written.flag(LATER);
        assertThat(flagged.isInReview()).isTrue();
        assertThat(flagged.edit(draft, LATER).status()).isEqualTo(PrayerStatus.IN_REVIEW);
        assertThat(flagged.edit(draft, LATER).edit(draft, LATER).isShown(LATER)).isFalse();
        assertThat(flagged.giveBack("Quita el nombre", LATER).edit(draft, LATER).isInReview()).isTrue();
        assertThat(written.edit(new Prayer.Draft(Audience.ONLY_ME, group, false, "Por mi salud", null), LATER)
                .groupId()).isNull();
        assertThatThrownBy(() -> write(Audience.GROUP, false)).hasMessageContaining("grupo");
        assertThat(PrayerException.notInGroup()).hasMessageContaining("grupo");
    }

    @Test
    void oneForThePastorsIsReceivedOnce() {
        final Prayer written = write(Audience.PASTORS, false);
        assertThat(written.status()).isEqualTo(PrayerStatus.OPEN);
        final Prayer received = written.receive(NOW);
        assertThat(received.status()).isEqualTo(PrayerStatus.RECEIVED);
        changed(() -> received.receive(NOW));
        changed(() -> written.publish(NOW));
        changed(() -> write(Audience.ONLY_ME, false).receive(NOW));
        final Prayer ended = received.end(NOW);
        assertThat(ended.status()).isEqualTo(PrayerStatus.ENDED);
        changed(() -> ended.end(NOW));
    }

    @Test
    void theTextAndTheAudienceAreNeeded() {
        assertThat(write(Audience.ONLY_ME, true).anonymous()).isFalse();
        for (final String text : new String[] {null, " a ", "a".repeat(601)}) {
            assertThatThrownBy(() -> Prayer.write(UUID.randomUUID(),
                    new Prayer.Draft(Audience.PASTORS, null, false, text, null), NOW)).hasMessageContaining("Petición");
        }
        assertThatThrownBy(() -> write(null, false)).hasMessageContaining("quién");
        assertThatThrownBy(() -> Prayer.write(UUID.randomUUID(),
                new Prayer.Draft(Audience.PASTORS, null, false, "Por mi salud", "ya"), NOW))
                .hasMessageContaining("Agradecimiento");
    }

    private static Prayer write(Audience audience, boolean anonymous) {
        return Prayer.write(UUID.randomUUID(), new Prayer.Draft(audience, null, anonymous, " Por mi salud ", " "), NOW);
    }

    private static void changed(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(PrayerException.class).hasMessageContaining("cambió");
    }
}
