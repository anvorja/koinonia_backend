package com.koinonia.newcomers.tasks;

import com.koinonia.newcomers.usecase.AccompanyUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one marks, the other does not find. */
@Configuration
class NewcomerTask {
    private static final Logger LOG = LoggerFactory.getLogger(NewcomerTask.class);

    private final AccompanyUseCase accompany;

    NewcomerTask(AccompanyUseCase accompany) {
        this.accompany = accompany;
    }

    @Scheduled(initialDelay = 18, fixedDelay = 6 * 60, timeUnit = TimeUnit.MINUTES)
    void review() {
        final int count = accompany.review();
        if (count > 0) {
            LOG.info("People who are new reminded, released or forgotten: {}", count);
        }
    }
}
