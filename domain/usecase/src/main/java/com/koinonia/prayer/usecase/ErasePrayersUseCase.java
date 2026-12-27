package com.koinonia.prayer.usecase;

import com.koinonia.prayer.model.gateways.PrayerListRepository;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/** Nothing that a person asked stays longer than it is needed. */
public class ErasePrayersUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(90);

    private final PrayerRepository prayers;
    private final PrayerListRepository lists;
    private final Clock clock;

    public ErasePrayersUseCase(PrayerRepository prayers, PrayerListRepository lists, Clock clock) {
        this.prayers = prayers;
        this.lists = lists;
        this.clock = clock;
    }

    @Override
    public void erase(UUID accountId) {
        prayers.deleteAll(accountId);
        lists.deleteAll(accountId);
    }

    public int deleteOld() {
        return prayers.deleteEndedBefore(clock.instant().minus(KEPT));
    }
}
