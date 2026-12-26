package com.koinonia.access;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the access module for those who protect the community. */
public interface Protection {
    /** The caller, about to report something. Fails when they did it too many times in a while. */
    Identity reporter(String subject);

    /** The caller, only if they attend reports. Fails otherwise. */
    Protector protector(String subject);

    /** Everyone who attends reports today, to tell them that one arrived. */
    List<Protector> protectors();

    /** @param code short code of the account, never part of a name */
    Optional<Identity> findByCode(String code);

    boolean isSuspended(UUID accountId);
}
