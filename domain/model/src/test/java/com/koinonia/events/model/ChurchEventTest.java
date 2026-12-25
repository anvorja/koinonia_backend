package com.koinonia.events.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChurchEventTest {
    @Test
    void descriptionAndPlaceAreOptionalButTheAudienceIsNot() {
        final Instant start = Instant.EPOCH;
        assertThat(new ChurchEvent(UUID.randomUUID(), "Culto", null, start, start.plusSeconds(1), null,
                EventAudience.PUBLIC).place()).isNull();
        assertThatNullPointerException().isThrownBy(() -> new ChurchEvent(UUID.randomUUID(), "Culto", null, start,
                start.plusSeconds(1), null, null));
    }
}
