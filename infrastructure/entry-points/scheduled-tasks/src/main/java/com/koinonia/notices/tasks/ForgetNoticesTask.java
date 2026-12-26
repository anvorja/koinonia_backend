package com.koinonia.notices.tasks;

import com.koinonia.notices.usecase.SendNoticesUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Once a day. Several servers may do it at once. */
@Configuration
class ForgetNoticesTask {
    private static final Logger LOG = LoggerFactory.getLogger(ForgetNoticesTask.class);

    private final SendNoticesUseCase sendNotices;

    ForgetNoticesTask(SendNoticesUseCase sendNotices) {
        this.sendNotices = sendNotices;
    }

    @Scheduled(initialDelay = 10, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = sendNotices.forgetOld();
        if (count > 0) {
            LOG.info("Old notices deleted: {}", count);
        }
    }
}
