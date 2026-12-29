package com.koinonia.emergency.tasks;

import com.koinonia.emergency.usecase.LeadEmergencyUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Forgets what people wrote some days after an emergency ends. */
@Configuration
class EmergencyTask {
    private static final Logger LOG = LoggerFactory.getLogger(EmergencyTask.class);

    private final LeadEmergencyUseCase emergencies;

    EmergencyTask(LeadEmergencyUseCase emergencies) {
        this.emergencies = emergencies;
    }

    @Scheduled(initialDelay = 27, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void erase() {
        final int count = emergencies.eraseOld();
        if (count > 0) {
            LOG.info("Emergencies whose answers were erased: {}", count);
        }
    }
}
