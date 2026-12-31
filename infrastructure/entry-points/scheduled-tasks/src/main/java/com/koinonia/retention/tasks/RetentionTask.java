package com.koinonia.retention.tasks;

import com.koinonia.retention.usecase.ReviewExpiredUseCase;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Only tells: a person erases. */
@Configuration
class RetentionTask {
    private final ReviewExpiredUseCase review;

    RetentionTask(ReviewExpiredUseCase review) {
        this.review = review;
    }

    @Scheduled(initialDelay = 37, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void remind() {
        review.remind();
    }
}
