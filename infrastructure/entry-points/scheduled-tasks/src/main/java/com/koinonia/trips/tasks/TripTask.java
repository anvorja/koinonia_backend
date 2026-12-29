package com.koinonia.trips.tasks;

import com.koinonia.trips.usecase.KeepTripsUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: each trip is reviewed by one at a time. */
@Configuration
class TripTask {
    private static final Logger LOG = LoggerFactory.getLogger(TripTask.class);

    private final KeepTripsUseCase keepTrips;

    TripTask(KeepTripsUseCase keepTrips) {
        this.keepTrips = keepTrips;
    }

    @Scheduled(initialDelay = 3, fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    void review() {
        final int count = keepTrips.review();
        if (count > 0) {
            LOG.info("Trips changed, ended or forgotten: {}", count);
        }
    }
}
