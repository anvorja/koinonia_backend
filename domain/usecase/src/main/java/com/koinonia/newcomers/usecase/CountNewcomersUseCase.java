package com.koinonia.newcomers.usecase;

import com.koinonia.newcomers.NewcomerFigures;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.gateways.WelcomeRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public class CountNewcomersUseCase implements NewcomerFigures {
    static final int DAYS = 30;

    private final WelcomeRepository welcomes;
    private final Clock clock;

    public CountNewcomersUseCase(WelcomeRepository welcomes, Clock clock) {
        this.welcomes = welcomes;
        this.clock = clock;
    }

    @Override
    public Count today() {
        final List<Welcome> all = welcomes.findAll();
        final Map<String, Integer> interests = new LinkedHashMap<>();
        for (final Interest interest : Interest.values()) {
            interests.put(interest.name(), count(all, each -> each.request().interests().contains(interest)));
        }
        return new Count(DAYS, welcomes.countArrivedSince(clock.instant().minus(Duration.ofDays(DAYS))),
                count(all, Welcome::isWaiting),
                count(all, each -> !each.isWaiting() && each.contactedAt() == null),
                count(all, each -> !each.isWaiting() && each.contactedAt() != null), interests);
    }

    private static int count(List<Welcome> all, Predicate<Welcome> which) {
        return (int) all.stream().filter(which).count();
    }
}
