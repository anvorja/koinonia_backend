package com.koinonia.assistant.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class EvenWaitTest {
    @Test
    void whatIsReadyWaitsAndWhatTookLongDoesNot() {
        final EvenWait wait = new EvenWait(Duration.ofMillis(60), Duration.ofMillis(10));
        final long start = System.nanoTime();
        wait.until(start);
        assertThat(System.nanoTime() - start).isGreaterThanOrEqualTo(Duration.ofMillis(60).toNanos());
        final long again = System.nanoTime();
        wait.until(again - Duration.ofSeconds(5).toNanos());
        assertThat(System.nanoTime() - again).isLessThan(Duration.ofMillis(50).toNanos());
    }

    @Test
    void aNegativeWaitIsAMistake() {
        assertThatThrownBy(() -> new EvenWait(Duration.ofMillis(-1), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EvenWait(Duration.ZERO, Duration.ofMillis(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
