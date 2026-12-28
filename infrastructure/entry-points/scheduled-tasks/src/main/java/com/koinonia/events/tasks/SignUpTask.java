package com.koinonia.events.tasks;

import com.koinonia.events.usecase.EraseSignUpsUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one deletes, the other does not find. */
@Configuration
class SignUpTask {
    private static final Logger LOG = LoggerFactory.getLogger(SignUpTask.class);

    private final EraseSignUpsUseCase eraseSignUps;

    SignUpTask(EraseSignUpsUseCase eraseSignUps) {
        this.eraseSignUps = eraseSignUps;
    }

    @Scheduled(initialDelay = 16, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = eraseSignUps.deleteOld();
        if (count > 0) {
            LOG.info("Old event sign-ups deleted: {}", count);
        }
    }
}
