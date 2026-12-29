package com.koinonia.learning.tasks;

import com.koinonia.learning.usecase.ForgetLearningUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Closes what is over, and forgets the people some months later. */
@Configuration
class LearningTask {
    private static final Logger LOG = LoggerFactory.getLogger(LearningTask.class);

    private final ForgetLearningUseCase learning;

    LearningTask(ForgetLearningUseCase learning) {
        this.learning = learning;
    }

    @Scheduled(initialDelay = 29, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void close() {
        final int closed = learning.closeOld();
        final int forgotten = learning.forgetOld();
        if (closed + forgotten > 0) {
            LOG.info("Workshops and mentoring: {} closed, {} erased", closed, forgotten);
        }
    }
}
