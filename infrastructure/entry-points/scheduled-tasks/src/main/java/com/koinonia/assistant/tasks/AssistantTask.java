package com.koinonia.assistant.tasks;

import com.koinonia.assistant.usecase.AskPersonUseCase;
import com.koinonia.assistant.usecase.GuardAssistantUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Forgets the questions that a person answered long ago, and the pauses. */
@Configuration
class AssistantTask {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantTask.class);

    private final AskPersonUseCase questions;
    private final GuardAssistantUseCase guard;

    AssistantTask(AskPersonUseCase questions, GuardAssistantUseCase guard) {
        this.questions = questions;
        this.guard = guard;
    }

    @Scheduled(initialDelay = 37, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int forgotten = questions.forgetOld();
        if (forgotten > 0) {
            LOG.info("Questions answered by a person: {} erased", forgotten);
        }
    }

    /** Often enough for a pause to be kept 7 days and not much more. */
    @Scheduled(initialDelay = 11, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void forgetPauses() {
        guard.forgetOld();
    }
}
