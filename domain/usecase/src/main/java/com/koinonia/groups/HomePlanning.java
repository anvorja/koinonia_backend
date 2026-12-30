package com.koinonia.groups;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Public API of the groups module for who plans new ones: which homes people offered, and who waits. Whoever did not
 * offer theirs is never here.
 */
public interface HomePlanning {
    Homes homes(Slot slot);

    /** What each person who waits needs. Tell nobody who they are: only how many. */
    Map<UUID, Needs> seekers();

    /**
     * Prepares a group in that home. Who lives there is asked first, and a pastor approves it afterwards.
     *
     * @param name       of the group
     * @param leaderCode who would lead it
     */
    void prepare(UUID offerId, Slot slot, String name, String leaderCode, int most);

    /** Those that already meet and have places left. */
    List<Going> going();

    /** Tells them that there is one near, once in a while. @return how many were told */
    int tell(Collection<UUID> seekers, UUID groupId);

    /** On which other days that hour works, first where there are more homes. */
    List<Fit> alternatives(LocalTime time);

    /** Of these people, the adults who offer no home. */
    List<UUID> mayBeInvited(Collection<UUID> accounts);

    /** Whether who asks offers their home already. */
    boolean offers(String subject);

    record Slot(DayOfWeek day, LocalTime time, Rhythm rhythm) {
    }

    record Fit(DayOfWeek day, Rhythm rhythm, int homes) {
    }

    record Needs(boolean near, boolean stepFree) {
    }

    /**
     * @param offered every approved home that is not paused
     * @param fit     those that may be used on that day
     * @param others  who offers the rest, only to count them by area
     */
    record Homes(int offered, List<Home> fit, List<UUID> others) {
    }

    /** @param groups that it already hosts */
    record Home(UUID offerId, UUID hostId, String host, int capacity, boolean stepFree, boolean parking,
                boolean children, boolean askFirst, int groups) {
    }

    /** A group that already meets, with places left. */
    record Going(UUID id, String name, UUID hostId, int free, boolean stepFree) {
    }
}
