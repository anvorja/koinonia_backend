package com.koinonia.prayer.model.gateways;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The private list of each person: nobody else ever knows what is in it. */
public interface PrayerListRepository {
    Set<UUID> saved(UUID accountId);

    void save(UUID accountId, UUID prayerId, Instant when);

    void remove(UUID accountId, UUID prayerId);

    boolean isReminded(UUID accountId);

    /** @param week the one that is not reminded any more */
    void remind(UUID accountId, LocalDate week);

    void stopReminding(UUID accountId);

    /** Marks and gives who has something to pray for and was not reminded this week yet. */
    List<UUID> takeForWeek(LocalDate week, Instant now);

    void deleteAll(UUID accountId);
}
