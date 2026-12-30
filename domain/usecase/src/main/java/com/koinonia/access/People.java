package com.koinonia.access;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Public API of the access module: who is asking, and who the others are. */
public interface People {
    /** The caller, registered as a visitor the first time. Fails when the account is suspended. */
    Identity caller(String subject);

    /** The caller, only if they keep the official records of the church. Fails otherwise. */
    Identity recordKeeper(String subject);

    List<Identity> findAll(Collection<UUID> accountIds);

    /** Active and verified, so they belong to the community. */
    boolean isInCommunity(UUID accountId);

    /** Of these people, those who belong. */
    default Set<UUID> inCommunity(Collection<UUID> accountIds) {
        return accountIds.stream().filter(this::isInCommunity).collect(Collectors.toSet());
    }
}
