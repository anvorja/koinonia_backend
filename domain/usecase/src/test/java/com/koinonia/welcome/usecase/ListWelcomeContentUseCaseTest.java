package com.koinonia.welcome.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListWelcomeContentUseCaseTest {
    @Test
    void returnsTheApprovedContentsInOrder() {
        final List<WelcomeContent> approved = List.of(new WelcomeContent("a", "A", "a", "a"),
                new WelcomeContent("b", "B", "b", "b"));
        final WelcomeContentRepository contents = mock(WelcomeContentRepository.class);
        when(contents.findApproved()).thenReturn(approved);
        assertThat(new ListWelcomeContentUseCase(contents).list()).isEqualTo(approved);
    }
}
