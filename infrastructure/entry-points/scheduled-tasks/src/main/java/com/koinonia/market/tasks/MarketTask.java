package com.koinonia.market.tasks;

import com.koinonia.market.usecase.ForgetMarketUseCase;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** Closes the jobs that are over, asks who has a business to confirm it, and forgets what nobody uses. */
@Configuration
class MarketTask {
    private static final Logger LOG = LoggerFactory.getLogger(MarketTask.class);

    private final ForgetMarketUseCase market;

    MarketTask(ForgetMarketUseCase market) {
        this.market = market;
    }

    @Scheduled(initialDelay = 31, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void close() {
        final int closed = market.closeOld();
        final int reminded = market.remind();
        final int forgotten = market.forgetOld();
        if (closed + reminded + forgotten > 0) {
            LOG.info("Businesses and jobs: {} closed, {} reminded, {} erased", closed, reminded, forgotten);
        }
    }
}
