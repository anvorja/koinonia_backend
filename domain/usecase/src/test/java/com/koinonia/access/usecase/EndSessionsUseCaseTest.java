package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.AccessException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EndSessionsUseCaseTest {
    private final List<String> closed = new ArrayList<>();

    @Test
    void thePhonesAndTheBrowsersAreClosed() {
        new EndSessionsUseCase(subject -> closed.add("provider " + subject), subject -> closed.add("web " + subject))
                .endAll("ana");
        assertThat(closed).containsExactly("provider ana", "web ana");
    }

    @Test
    void nothingIsHalfClosedWhenTheProviderDoesNotAnswer() {
        final EndSessionsUseCase end = new EndSessionsUseCase(subject -> {
            throw AccessException.unavailable();
        }, closed::add);
        assertThatThrownBy(() -> end.endAll("ana")).isInstanceOf(AccessException.class);
        assertThat(closed).isEmpty();
    }
}
