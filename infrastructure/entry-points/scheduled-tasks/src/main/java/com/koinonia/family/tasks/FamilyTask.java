package com.koinonia.family.tasks;

import com.koinonia.family.usecase.ReadFamilyHistoryUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one deletes, the other does not find. */
@Configuration
class FamilyTask {
    private static final Logger LOG = LoggerFactory.getLogger(FamilyTask.class);

    private final ReadFamilyHistoryUseCase history;

    FamilyTask(ReadFamilyHistoryUseCase history) {
        this.history = history;
    }

    @Scheduled(initialDelay = 19, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = history.deleteOld();
        if (count > 0) {
            LOG.info("Old family ties and home stays deleted: {}", count);
        }
    }
}
