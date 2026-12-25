package com.koinonia.welcome.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.welcome.model.WelcomeContent;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListWelcomeContentUseCaseTest {
    @Test
    void returnsTheApprovedContentsInOrder() {
        final List<WelcomeContent> approved = List.of(new WelcomeContent("a", "A", "a", "a"),
                new WelcomeContent("b", "B", "b", "b"));
        assertThat(new ListWelcomeContentUseCase(() -> approved).list()).isEqualTo(approved);
    }
}
