package com.koinonia.prayer.model.gateways;

import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrayerRepository {
    Optional<Prayer> find(UUID id);

    /** Newest first. */
    List<Prayer> findByAccount(UUID accountId);

    /** What the community may see now, newest first. */
    List<Prayer> findShown(Instant now, int limit);

    /** The same, for those of these groups. */
    List<Prayer> findShownIn(Collection<UUID> groupIds, Instant now, int limit);

    /** What waits for a pastor, oldest first: to review, or written for them. */
    List<Prayer> findWaiting(Instant now);

    void add(Prayer prayer);

    /** @return {@code false} when it changed after it was read */
    boolean update(Prayer prayer);

    void delete(UUID id);

    void log(PrayerEvent event);

    void deleteAll(UUID accountId);

    /** Those that ended, or whose week ended, before that moment. */
    int deleteEndedBefore(Instant when);
}
