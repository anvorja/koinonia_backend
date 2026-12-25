package com.koinonia.access.tasks;

import com.koinonia.access.usecase.CleanAccessUseCase;
import com.koinonia.shared.DomainException;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Every hour. Several servers may do it at once: the work of each one is safe to repeat. */
@Configuration
@EnableScheduling
class CleanAccessTask {
    private static final Logger LOG = LoggerFactory.getLogger(CleanAccessTask.class);

    private final CleanAccessUseCase cleanAccess;

    CleanAccessTask(CleanAccessUseCase cleanAccess) {
        this.cleanAccess = cleanAccess;
    }

    @Scheduled(initialDelay = 5, fixedDelay = 60, timeUnit = TimeUnit.MINUTES)
    void clean() {
        attempt("Temporary passwords ended", cleanAccess::endTemporaryPasswords);
        attempt("Unconfirmed registrations deleted", cleanAccess::deleteUnconfirmed);
    }

    /** One failure does not stop the other work, and the next hour tries again. */
    private static void attempt(String done, IntSupplier work) {
        try {
            final int count = work.getAsInt();
            if (count > 0) {
                LOG.info("{}: {}", done, count);
            }
        } catch (DomainException failure) {
            LOG.warn("{}: not now ({})", done, failure.getCode());
        }
    }
}
