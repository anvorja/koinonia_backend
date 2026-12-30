package com.koinonia.safety;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Public API of the safety module. Whatever shows a person to another asks here first. */
public interface Safeguards {
    /** One of them blocked the other. It never says who. */
    boolean areApart(UUID one, UUID other);

    /** Of these people, those who are apart from {@code one}. */
    default Set<UUID> apartFrom(UUID one, Collection<UUID> others) {
        return others.stream().filter(each -> areApart(one, each)).collect(Collectors.toSet());
    }

    /** Of these people, those whose profile the church took out. */
    default Set<UUID> hiddenAmong(Collection<UUID> accountIds) {
        return accountIds.stream().filter(this::isProfileHidden).collect(Collectors.toSet());
    }

    /** The church took the profile out of the community. */
    boolean isProfileHidden(UUID accountId);
}
