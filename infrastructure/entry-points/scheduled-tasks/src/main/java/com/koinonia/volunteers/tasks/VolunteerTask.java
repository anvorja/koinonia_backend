package com.koinonia.volunteers.tasks;

import com.koinonia.volunteers.usecase.EraseServiceUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one deletes, the other does not find. */
@Configuration
class VolunteerTask {
    private static final Logger LOG = LoggerFactory.getLogger(VolunteerTask.class);

    private final EraseServiceUseCase eraseService;

    VolunteerTask(EraseServiceUseCase eraseService) {
        this.eraseService = eraseService;
    }

    @Scheduled(initialDelay = 16, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = eraseService.deleteOld();
        if (count > 0) {
            LOG.info("Ended services, old answers and expired clearances deleted: {}", count);
        }
    }
}
