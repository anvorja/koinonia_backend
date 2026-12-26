package com.koinonia.notices.tasks;

import com.koinonia.notices.usecase.DeliverNoticesUseCase;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Every few seconds. Several servers may do it at once: each notice is taken by only one. */
@Configuration
class DeliverNoticesTask {
    private final DeliverNoticesUseCase deliverNotices;

    DeliverNoticesTask(DeliverNoticesUseCase deliverNotices) {
        this.deliverNotices = deliverNotices;
    }

    @Scheduled(initialDelay = 15, fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
    void deliver() {
        deliverNotices.deliver();
    }
}
