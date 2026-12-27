package com.koinonia.prayer.tasks;

import com.koinonia.prayer.usecase.ErasePrayersUseCase;
import com.koinonia.prayer.usecase.PrayTogetherUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Several servers may do it at once: each person is reminded once a week. */
@Configuration
class PrayerTask {
    private static final Logger LOG = LoggerFactory.getLogger(PrayerTask.class);

    private final PrayTogetherUseCase prayTogether;
    private final ErasePrayersUseCase erasePrayers;

    PrayerTask(PrayTogetherUseCase prayTogether, ErasePrayersUseCase erasePrayers) {
        this.prayTogether = prayTogether;
        this.erasePrayers = erasePrayers;
    }

    @Scheduled(initialDelay = 5, fixedDelay = 15, timeUnit = TimeUnit.MINUTES)
    void remind() {
        prayTogether.remindEveryone();
    }

    @Scheduled(initialDelay = 12, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        final int count = erasePrayers.deleteOld();
        if (count > 0) {
            LOG.info("Old prayer requests deleted: {}", count);
        }
    }
}
