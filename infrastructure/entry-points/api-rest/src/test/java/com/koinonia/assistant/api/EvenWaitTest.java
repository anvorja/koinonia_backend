package com.koinonia.assistant.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantBusyException;
import com.koinonia.assistant.usecase.AskAssistantUseCase.Asked;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class EvenWaitTest {
    private static final Asked ASKED = new Asked(Answer.UNKNOWN, Duration.ofMillis(60));

    @Test
    void whatIsReadyWaits() {
        final long start = System.nanoTime();
        assertThat(new EvenWait(true).answer("ana", () -> ASKED)).isEqualTo(ASKED);
        assertThat(System.nanoTime() - start).isGreaterThanOrEqualTo(Duration.ofMillis(60).toNanos());
    }

    /** Before, only a question that was in a company made the next one wait. */
    @Test
    void oneAtATimeWhoeverAnswers() {
        final EvenWait wait = new EvenWait(false);
        wait.answer("ana", () -> {
            assertThatThrownBy(() -> wait.answer("ana", () -> ASKED)).isInstanceOf(AssistantBusyException.class);
            assertThat(wait.answer("beto", () -> ASKED)).isEqualTo(ASKED);
            return ASKED;
        });
        assertThat(wait.answer("ana", () -> ASKED)).isEqualTo(ASKED);
        assertThatThrownBy(() -> wait.answer("ana", () -> {
            throw new IllegalStateException();
        })).isInstanceOf(IllegalStateException.class);
        assertThat(wait.answer("ana", () -> ASKED)).isEqualTo(ASKED);
    }
}
