package com.koinonia.welcome.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Publishers;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.welcome.model.WelcomeDraft;
import com.koinonia.welcome.model.WelcomePage;
import com.koinonia.welcome.model.WelcomeText;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageWelcomeUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final Identity ANA = new Identity(UUID.randomUUID(), "Ana", "00000001");
    private static final WelcomeText TEXT = new WelcomeText("Horarios", "Cuándo", "Domingos");
    private static final WelcomeDraft DRAFT = new WelcomeDraft("horarios", TEXT, ANA.id(), NOW, 2);
    private final Publishers publishers = mock(Publishers.class);
    private final People people = mock(People.class);
    private final WelcomeContentRepository contents = mock(WelcomeContentRepository.class);
    private final ManageWelcomeUseCase useCase =
            new ManageWelcomeUseCase(publishers, people, contents, new UnitOfWork() {
                @Override
                public <T> T run(Supplier<T> work) {
                    return work.get();
                }
            }, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void aWriterAndAnApprover() {
        when(publishers.welcomeWriter("ana")).thenReturn(ANA);
        when(publishers.welcomeApprover("ana")).thenReturn(ANA);
        when(people.findAll(any())).thenReturn(List.of(ANA));
        when(contents.saveDraft(any())).thenReturn(true);
        when(contents.deleteDraft(anyString(), anyInt())).thenReturn(true);
        when(contents.hide(any(), any(), any())).thenReturn(true);
    }

    @Test
    void eachTextHasItsOwnAddressAndThereIsALimit() {
        pages(page("horarios", true, DRAFT), page("horarios-2", true, null));
        assertThat(useCase.create("ana", TEXT)).isEqualTo("horarios-3");
        assertThat(useCase.list("ana")).extracting(ManageWelcomeUseCase.Prepared::writer).containsExactly(ANA, null);
        pages(IntStream.range(0, ManageWelcomeUseCase.MAX_PAGES).mapToObj(each -> page("t" + each, true, null))
                .toArray(WelcomePage[]::new));
        assertThatThrownBy(() -> useCase.create("ana", TEXT)).hasMessageContaining("máximo");
    }

    @Test
    void onlyWhatWasReadIsPublished() {
        pages(page("horarios", true, DRAFT));
        when(contents.findDraft("horarios")).thenReturn(Optional.of(DRAFT));
        assertThatThrownBy(() -> useCase.approve("ana", "horarios", 1)).hasMessageContaining("Otra persona");
        assertThatThrownBy(() -> useCase.approve("ana", "otro", 1)).hasMessageContaining("No encontramos");
        assertThatThrownBy(() -> useCase.write("ana", "horarios", TEXT, 1)).hasMessageContaining("Otra persona");
        verify(contents, never()).publish(any(), any(), any());
        useCase.write("ana", "horarios", TEXT, 2);
        useCase.approve("ana", "horarios", 2);
        verify(contents).publish(DRAFT, ANA.id(), NOW);
        when(contents.saveDraft(any())).thenReturn(false);
        assertThatThrownBy(() -> useCase.write("ana", "horarios", TEXT, 2)).hasMessageContaining("Otra persona");
        when(contents.deleteDraft(anyString(), anyInt())).thenReturn(false);
        assertThatThrownBy(() -> useCase.approve("ana", "horarios", 2)).hasMessageContaining("Otra persona");
        assertThatThrownBy(() -> useCase.discard("ana", "horarios", 2)).hasMessageContaining("Otra persona");
    }

    @Test
    void whatIsTakenOutNeverErasesADraft() {
        pages(page("horarios", true, DRAFT));
        useCase.hide("ana", "horarios");
        verify(contents, never()).saveDraft(any());
        pages(page("horarios", true, null));
        useCase.hide("ana", "horarios");
        verify(contents).saveDraft(new WelcomeDraft("horarios", TEXT, ANA.id(), NOW, 1));
        when(contents.hide(any(), any(), any())).thenReturn(false);
        assertThatThrownBy(() -> useCase.hide("ana", "horarios")).hasMessageContaining("Otra persona");
        assertThatThrownBy(() -> useCase.hide("ana", "otro")).hasMessageContaining("No encontramos");
    }

    @Test
    void theOrderHasEveryPublicTextOnce() {
        pages(page("a", true, null), page("b", true, null), page("c", false, null));
        useCase.sort("ana", List.of("b", "a"));
        verify(contents).sort(List.of("b", "a"));
        for (final List<String> wrong : List.of(List.of("a"), List.of("a", "a"), List.of("a", "c"))) {
            assertThatThrownBy(() -> useCase.sort("ana", wrong)).hasMessageContaining("Otra persona");
        }
    }

    private void pages(WelcomePage... pages) {
        when(contents.findPages()).thenReturn(List.of(pages));
    }

    private static WelcomePage page(String slug, boolean visible, WelcomeDraft draft) {
        return new WelcomePage(slug, TEXT, NOW, visible, draft);
    }
}
