package com.koinonia.assistant.api;

import com.koinonia.assistant.model.AssistantBusyException;
import com.koinonia.assistant.usecase.AskAssistantUseCase;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Nothing that reaches the browser tells whether a company was asked: each answer takes as long as the others, and each
 * person asks one thing at a time, whoever answers it.
 */
@Component
class EvenWait {
    private static final Duration SOON = Duration.ofSeconds(5);

    private final boolean waits;
    private final Set<String> asking = ConcurrentHashMap.newKeySet();

    EvenWait(@Value("${koinonia.assistant.even-wait}") boolean waits) {
        this.waits = waits;
    }

    AskAssistantUseCase.Asked answer(String subject, Supplier<AskAssistantUseCase.Asked> ask) {
        if (!asking.add(subject)) {
            throw AssistantBusyException.together(SOON);
        }
        try {
            final long start = System.nanoTime();
            final AskAssistantUseCase.Asked asked = ask.get();
            if (waits) {
                sleep(start + asked.atLeast().toNanos());
            }
            return asked;
        } finally {
            asking.remove(subject);
        }
    }

    private static void sleep(long until) {
        long left = until - System.nanoTime();
        while (left > 0 && !Thread.currentThread().isInterrupted()) {
            LockSupport.parkNanos(left);
            left = until - System.nanoTime();
        }
    }
}
