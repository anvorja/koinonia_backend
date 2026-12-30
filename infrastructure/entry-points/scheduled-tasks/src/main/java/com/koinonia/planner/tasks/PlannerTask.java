package com.koinonia.planner.tasks;

import com.koinonia.planner.usecase.CallForHomesUseCase;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
class PlannerTask {
    private final CallForHomesUseCase calls;

    PlannerTask(CallForHomesUseCase calls) {
        this.calls = calls;
    }

    @Scheduled(initialDelay = 31, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    void forget() {
        calls.forgetOld();
    }
}
