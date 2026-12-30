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
        new EndSessionsUseCase(token -> closed.add("provider " + token), subject -> closed.add("web " + subject))
                .endAll("ana", "token");
        assertThat(closed).containsExactly("provider token", "web ana");
    }

    @Test
    void nothingIsHalfClosedWhenTheProviderDoesNotAnswer() {
        final EndSessionsUseCase end = new EndSessionsUseCase(token -> {
            throw AccessException.unavailable();
        }, closed::add);
        assertThatThrownBy(() -> end.endAll("ana", "token")).isInstanceOf(AccessException.class);
        assertThat(closed).isEmpty();
    }
}
