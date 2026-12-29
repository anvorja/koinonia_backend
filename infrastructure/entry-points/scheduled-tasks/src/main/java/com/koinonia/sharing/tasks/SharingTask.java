package com.koinonia.sharing.tasks;

import com.koinonia.sharing.usecase.ReviewSharingUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one changes, the other finds changed. */
@Configuration
class SharingTask {
    private static final Logger LOG = LoggerFactory.getLogger(SharingTask.class);

    private final ReviewSharingUseCase sharing;

    SharingTask(ReviewSharingUseCase sharing) {
        this.sharing = sharing;
    }

    @Scheduled(initialDelay = 27, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void review() {
        final int count = sharing.review();
        if (count > 0) {
            LOG.info("Loans reminded or ended, and old gifts and loans deleted: {}", count);
        }
    }
}
