package com.koinonia.care.tasks;

import com.koinonia.care.usecase.CoordinateCareUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one changes, the other finds changed. */
@Configuration
class CareTask {
    private static final Logger LOG = LoggerFactory.getLogger(CareTask.class);

    private final CoordinateCareUseCase care;

    CareTask(CoordinateCareUseCase care) {
        this.care = care;
    }

    @Scheduled(initialDelay = 23, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void review() {
        final int count = care.review();
        if (count > 0) {
            LOG.info("Care at home reminded, released or deleted: {}", count);
        }
    }
}
