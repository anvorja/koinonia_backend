package com.koinonia.groups.tasks;

import com.koinonia.groups.usecase.EraseGroupsUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: what one deletes, the other does not find. */
@Configuration
class GroupTask {
    private static final Logger LOG = LoggerFactory.getLogger(GroupTask.class);

    private final EraseGroupsUseCase eraseGroups;

    GroupTask(EraseGroupsUseCase eraseGroups) {
        this.eraseGroups = eraseGroups;
    }

    @Scheduled(initialDelay = 14, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = eraseGroups.deleteOld();
        if (count > 0) {
            LOG.info("Closed groups and old answers deleted: {}", count);
        }
    }
}
