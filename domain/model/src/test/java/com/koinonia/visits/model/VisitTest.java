package com.koinonia.visits.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VisitTest {
    private final UUID ana = UUID.randomUUID();
    private final UUID leader = UUID.randomUUID();
    private final Visit asked = Visit.open(ana, null, Instant.EPOCH);

    @Test
    void theAddressIsOnlyForWhoGoesAndOnlyUntilItEnds() {
        assertThat(asked.isFor(leader)).isFalse();
        final Visit assigned = asked.assign(leader);
        assertThat(assigned.isFor(leader)).isTrue();
        assertThat(assigned.isFor(ana)).isFalse();
        assertThat(assigned.assign(UUID.randomUUID()).isFor(leader)).isFalse();
        assertThat(assigned.close(true).isFor(leader)).isFalse();
        assertThat(assigned.close(false).status()).isEqualTo(VisitStatus.CANCELLED);
    }

    @Test
    void refusesWhatMakesNoSense() {
        assertThatThrownBy(() -> asked.assign(ana)).isInstanceOf(VisitException.class);
        assertThatThrownBy(() -> asked.close(true)).isInstanceOf(VisitException.class);
        final Visit ended = asked.close(false);
        assertThatThrownBy(() -> ended.assign(leader)).isInstanceOf(VisitException.class);
        assertThatThrownBy(() -> ended.close(false)).isInstanceOf(VisitException.class);
    }
}
