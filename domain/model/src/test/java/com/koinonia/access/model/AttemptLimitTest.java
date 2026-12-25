package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AttemptLimitTest {
    private static final Instant START = Instant.parse("2026-12-25T12:00:00Z");
    private final Account rosa = Account.visitor(UUID.randomUUID(), "rosa");

    @Test
    void onlyWhatGoesOverTheLimitIsStopped() {
        final AttemptLimit limit = new AttemptLimit(2, Duration.ofMinutes(2));
        assertThatCode(() -> check(limit, 2, 0)).doesNotThrowAnyException();
        assertThatThrownBy(() -> check(limit, 3, 0)).hasMessageContaining("Espera 2 minutos");
        assertThatThrownBy(() -> check(limit, 3, 90)).hasMessageContaining("Espera 1 minuto y");
        assertThatThrownBy(() -> check(limit, 3, 120)).hasMessageContaining("Espera 1 minuto y");
    }

    @Test
    void aLimitThatWouldCloseOrOpenEverythingIsRejected() {
        assertThatThrownBy(() -> new AttemptLimit(0, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AttemptLimit(1, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AttemptLimit(1, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }

    private void check(AttemptLimit limit, int count, int seconds) {
        limit.check(LimitedAction.PEOPLE_SEARCH, rosa, count, START, START.plusSeconds(seconds));
    }
}
